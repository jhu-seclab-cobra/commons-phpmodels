package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.databind.node.JsonNodeFactory
import edu.jhu.cobra.commons.value.BoolVal
import edu.jhu.cobra.commons.value.FloatVal
import edu.jhu.cobra.commons.value.IPrimitiveVal
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.NullVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.Unsure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame

/**
 * Decode and match contract of the `when:` condition (design-conditions.md).
 *
 * - `scalar shapes narrow by yaml shape` — `_`, boolean, integer, float,
 *   null, and text elements narrow to the wildcard and the commons-value
 *   primitives; the YAML 1.1 readings (`no`, `017`, `0x1F`) are pinned.
 * - `quoted scalar keeps the string shape` — quoting forces `StrVal`.
 * - `quoted underscore is still the wildcard` — the text `_` is never a
 *   condition.
 * - `integer beyond Long range reads as a float` — the compared value never
 *   truncates silently; it widens to the float shape.
 * - `non-finite float spelling is rejected` — `.inf` is not a comparable
 *   literal.
 * - `empty pattern is rejected`, `all-wildcard pattern is rejected`,
 *   `a nested sequence fails scalar conversion`, `an invalid mapping fails mapping validation`,
 *   `unsure element is rejected` — the construction rules.
 * - `mapping condition is rejected` — the retired `port`/`is` form fails.
 * - `positions lists every non-wildcard position` — the derived view.
 * - `patterns compare by their expected list` — scalar equality and hash code.
 * - Bit masks constrain integer bits, including the sign bit. Their positions participate in
 *   validation, equality, hashing, both matching operations and the arity check.
 * - `matches …` — holds, fails, and undecidable outcomes, including a
 *   failing position deciding over an unknown one, a pattern longer than
 *   the call, cross-type inequality, and `NullVal` as a known argument.
 * - `matchesAlternatives …` — the per-position alternatives: all holding, all failing, mixed or unknown
 *   alternatives, an omitted port, independent ports, a wildcard position that is never read, a
 *   pattern longer than the call, and an omitted port read as its declared default.
 * - `caseless prefix …` — the `{caselessPrefix: text}` element: its decode and rejected shapes, its
 *   validation, its place in `positions` and equality, its match over known strings with ASCII-only
 *   folding, and its reading of an unknown alternative through the known prefixes it starts with.
 */
internal class ArgPatternTest {
    private fun condition(yaml: String): ArgPattern? =
        loadModel("- subject:\n    function: f\n  when: $yaml\n  returns: any\n").condition

    @Test
    fun `scalar shapes narrow by yaml shape`() {
        assertEquals(
            ArgPattern(
                listOf(
                    null,
                    BoolVal(true),
                    BoolVal(false),
                    IntVal(1),
                    IntVal(15),
                    IntVal(31),
                    FloatVal(1.5),
                    NullVal,
                    NullVal,
                    StrVal("x"),
                ),
            ),
            condition("[_, true, no, 1, 017, 0x1F, 1.5, null, ~, x]"),
        )
    }

    @Test
    fun `quoted scalar keeps the string shape`() {
        assertEquals(ArgPattern(listOf(StrVal("true"), StrVal("1"))), condition("[\"true\", \"1\"]"))
    }

    @Test
    fun `quoted underscore is still the wildcard`() {
        assertEquals(ArgPattern(listOf(null, IntVal(1))), condition("[\"_\", 1]"))
    }

    @Test
    fun `integer beyond Long range reads as a float`() {
        assertEquals(ArgPattern(listOf(FloatVal(1.0e26))), condition("[99999999999999999999999999]"))
    }

    @Test
    fun `non-finite float spelling is rejected`() {
        assertFailsWith<IllegalArgumentException> { condition("[.inf]") }
    }

    @Test
    fun `empty pattern is rejected`() {
        assertFailsWith<IllegalArgumentException> { condition("[]") }
        assertFailsWith<IllegalArgumentException> { ArgPattern(emptyList()) }
    }

    @Test
    fun `all-wildcard pattern is rejected`() {
        assertFailsWith<IllegalArgumentException> { condition("[_, _]") }
        assertFailsWith<IllegalArgumentException> { ArgPattern(listOf(null)) }
    }

    @Test
    fun `a nested sequence fails scalar conversion`() {
        val sequence = JsonNodeFactory.instance.arrayNode().add(1).add(2)
        val error = assertFailsWith<IllegalArgumentException> { ArgPattern.decode(listOf(sequence)) }
        assertEquals("Condition element must be a scalar, got: [1,2]", error.message)
    }

    @Test
    fun `an invalid mapping fails mapping validation`() {
        val mapping = JsonNodeFactory.instance.objectNode().put("bitsSet", "15")
        val error = assertFailsWith<IllegalArgumentException> { ArgPattern.decode(listOf(mapping)) }
        assertEquals(
            "Condition element must be a scalar, {caselessPrefix: text} or {bitsSet: integer}, got: $mapping",
            error.message,
        )
    }

    @Test
    fun `unsure element is rejected`() {
        assertFailsWith<IllegalArgumentException> { ArgPattern(listOf(Unsure.ANY)) }
    }

    @Test
    fun `mapping condition is rejected`() {
        assertFailsWith<IllegalArgumentException> { condition("{port: argument(0), is: true}") }
    }

    @Test
    fun `positions lists every non-wildcard position`() {
        assertEquals(listOf(0, 2), ArgPattern(listOf(IntVal(1), null, StrVal("x"))).positions)
        assertEquals(listOf(1), ArgPattern(listOf(null, IntVal(257))).positions)
    }

    @Test
    fun `patterns compare by their expected list`() {
        assertEquals(ArgPattern(listOf(null, IntVal(1))), ArgPattern(listOf(null, IntVal(1))))
        assertEquals(ArgPattern(listOf(null, IntVal(1))).hashCode(), ArgPattern(listOf(null, IntVal(1))).hashCode())
        assertNotEquals(ArgPattern(listOf(null, IntVal(1))), ArgPattern(listOf(IntVal(1))))
    }

    @Test
    fun `matches holds when every listed position is equal`() {
        val pattern = ArgPattern(listOf(null, IntVal(257)))
        assertEquals(true, pattern.matches(listOf(StrVal("v"), IntVal(257))))
        assertEquals(true, pattern.matches(listOf(null, IntVal(257), Unsure.ANY)))
    }

    @Test
    fun `matches treats NullVal as a known argument`() {
        assertEquals(true, ArgPattern(listOf(NullVal)).matches(listOf<IPrimitiveVal?>(NullVal)))
        assertEquals(false, ArgPattern(listOf(NullVal)).matches(listOf<IPrimitiveVal?>(IntVal(0))))
    }

    @Test
    fun `matches fails on a known unequal argument or a short call`() {
        val pattern = ArgPattern(listOf(null, IntVal(257)))
        assertEquals(false, pattern.matches(listOf(StrVal("v"), IntVal(258))))
        assertEquals(false, pattern.matches(listOf(StrVal("v"))))
        assertEquals(false, ArgPattern(listOf(IntVal(1))).matches(listOf<IPrimitiveVal?>(FloatVal(1.0))))
        assertEquals(false, ArgPattern(listOf(BoolVal(true))).matches(listOf<IPrimitiveVal?>(StrVal("true"))))
    }

    @Test
    fun `matches is undecidable on an unknown argument`() {
        val pattern = ArgPattern(listOf(BoolVal(true), IntVal(2)))
        assertEquals(null, pattern.matches(listOf(null, IntVal(2))))
        assertEquals(null, pattern.matches(listOf(Unsure.ANY, IntVal(2))))
    }

    @Test
    fun `failing position decides over an unknown one`() {
        val pattern = ArgPattern(listOf(BoolVal(true), IntVal(2)))
        assertEquals(false, pattern.matches(listOf(null, IntVal(3))))
    }

    @Test
    fun `matchesAlternatives holds when every alternative of every listed position holds`() {
        val pattern = ArgPattern(listOf(null, IntVal(257)))
        assertEquals(true, pattern.matchesAlternatives(listOf(setOf(StrVal("v")), setOf(IntVal(257)))))
        assertEquals(true, pattern.matchesAlternatives(listOf(null, setOf(IntVal(257)), setOf(Unsure.ANY))))
    }

    @Test
    fun `matchesAlternatives fails when all alternatives of a listed position fail`() {
        val pattern = ArgPattern(listOf(IntVal(1)))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(IntVal(2), StrVal("1"), FloatVal(1.0)))))
    }

    @Test
    fun `matchesAlternatives is undecidable on mixed or unknown alternatives`() {
        val pattern = ArgPattern(listOf(IntVal(1)))
        assertEquals(null, pattern.matchesAlternatives(listOf(setOf(IntVal(1), IntVal(2)))))
        assertEquals(null, pattern.matchesAlternatives(listOf(setOf(IntVal(1), null))))
        assertEquals(null, pattern.matchesAlternatives(listOf(setOf(IntVal(2), Unsure.ANY))))
        assertEquals(null, pattern.matchesAlternatives(listOf(setOf<IPrimitiveVal?>(null))))
        assertEquals(null, pattern.matchesAlternatives(listOf(emptySet())))
    }

    @Test
    fun `matchesAlternatives fails on an omitted listed position and ignores an omitted wildcard position`() {
        val pattern = ArgPattern(listOf(null, IntVal(2)))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(IntVal(9)), null)))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf<IPrimitiveVal?>(null), null)))
        assertEquals(true, pattern.matchesAlternatives(listOf(null, setOf(IntVal(2)))))
    }

    @Test
    fun `matchesAlternatives fails on a call shorter than the pattern`() {
        val pattern = ArgPattern(listOf(null, IntVal(2)))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(IntVal(2)))))
        assertEquals(false, pattern.matchesAlternatives(emptyList()))
    }

    @Test
    fun `matchesAlternatives reads an omitted position as its declared default`() {
        val pattern = ArgPattern(listOf(null, BoolVal(false)))
        val defaults = listOf(null, BoolVal(false))
        assertEquals(true, pattern.matchesAlternatives(listOf(setOf(StrVal("v"))), defaults))
        assertEquals(true, pattern.matchesAlternatives(listOf(setOf(StrVal("v")), null), defaults))
        assertEquals(true, pattern.matchesAlternatives(listOf(setOf(StrVal("v")), setOf(BoolVal(false))), defaults))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(StrVal("v")), setOf(BoolVal(true))), defaults))
        assertEquals(
            null,
            pattern.matchesAlternatives(listOf(setOf(StrVal("v")), setOf<IPrimitiveVal?>(null)), defaults),
        )
        assertEquals(null, pattern.matchesAlternatives(listOf(setOf(StrVal("v")), setOf(Unsure.ANY)), defaults))
    }

    @Test
    fun `matchesAlternatives fails an omitted position whose default differs or is absent`() {
        val pattern = ArgPattern(listOf(null, BoolVal(true)))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(StrVal("v"))), listOf(null, BoolVal(false))))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(StrVal("v"))), listOf(null, null)))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(StrVal("v"))), listOf(null)))
    }

    @Test
    fun `matchesAlternatives reads a null default as a known value`() {
        val pattern = ArgPattern(listOf(NullVal))
        assertEquals(true, pattern.matchesAlternatives(emptyList(), listOf(NullVal)))
        assertEquals(false, pattern.matchesAlternatives(emptyList(), listOf(BoolVal(false))))
    }

    @Test
    fun `matchesAlternatives keeps the positions independent`() {
        val pattern = ArgPattern(listOf(IntVal(1), IntVal(2)))
        val both = listOf(setOf(IntVal(1), IntVal(3)), setOf(IntVal(2), IntVal(4)))
        assertEquals(null, pattern.matchesAlternatives(both))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(IntVal(1), IntVal(3)), setOf(IntVal(4)))))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(IntVal(3)), setOf(IntVal(2), IntVal(4)))))
        assertEquals(null, pattern.matchesAlternatives(listOf(setOf(IntVal(1), IntVal(3)), setOf(IntVal(2)))))
        assertEquals(true, pattern.matchesAlternatives(listOf(setOf(IntVal(1)), setOf(IntVal(2)))))
    }

    @Test
    fun `matchesAlternatives reads a singleton position as matches does`() {
        val pattern = ArgPattern(listOf(BoolVal(true), IntVal(2)))
        val calls =
            listOf(
                listOf<IPrimitiveVal?>(null, IntVal(3)),
                listOf(null, IntVal(2)),
                listOf(BoolVal(true), IntVal(2)),
            )
        for (call in calls) assertEquals(pattern.matches(call), pattern.matchesAlternatives(call.map { setOf(it) }))
    }

    @Test
    fun `Bit mask requires all indicated bits and permits extra bits only on integers`() {
        val pattern = assertNotNull(condition("[_, {bitsSet: 15}]"))
        fun match(flags: IPrimitiveVal?) = pattern.matches(listOf(StrVal("x"), flags))
        assertEquals(true, match(IntVal(15)))
        assertEquals(true, match(IntVal(143)))
        assertEquals(false, match(IntVal(1)))
        assertEquals(false, match(NullVal))
        assertEquals(false, match(StrVal("15")))
        assertEquals(false, match(FloatVal(15.0)))
        assertEquals(false, match(BoolVal.T))
        assertEquals(null, match(null))
        assertEquals(null, match(Unsure.ANY))
    }

    @Test
    fun `each Bit mask constrains its own argument`() {
        val pattern = assertNotNull(condition("[{bitsSet: 1}, {bitsSet: 2}]"))
        assertEquals(true, pattern.matches(listOf(IntVal(1), IntVal(2))))
        assertEquals(false, pattern.matches(listOf(IntVal(1), IntVal(1))))
        assertEquals(null, pattern.matches(listOf(IntVal(1), null)))
        assertEquals(null, pattern.matchesAlternatives(listOf(setOf(IntVal(1)), setOf(IntVal(2), IntVal(1)))))
    }

    @Test
    fun `Bit masks decode only signed 64-bit integers with YAML integer notation`() {
        val forms = listOf("15", "0x0F", "017", "-1", "9223372036854775807", "-9223372036854775808")
        val masks = listOf(15L, 15L, 15L, -1L, Long.MAX_VALUE, Long.MIN_VALUE)
        val yaml = forms.joinToString(prefix = "[", postfix = "]") { "{bitsSet: $it}" }
        val pattern = assertNotNull(condition(yaml))
        assertEquals(masks.indices.associateWith { masks[it] }, pattern.bitMasksByPosition)
        assertEquals(List(masks.size) { null }, pattern.expected)
    }

    @Test
    fun `Bit mask rejects invalid mappings and zero`() {
        val invalid = listOf("9223372036854775808", "-9223372036854775809", "15.0", "'15'", "null", "true", "[15]", "0")
        for (value in invalid) {
            assertFailsWith<IllegalArgumentException>(value) { condition("[{bitsSet: $value}]") }
        }
        for (mapping in listOf("{}", "{bits: 15}", "{BitsSet: 15}", "{bitsSet: 15, caselessPrefix: 'a'}")) {
            assertFailsWith<IllegalArgumentException>(mapping) { condition("[$mapping]") }
        }
    }

    @Test
    fun `Bit mask needs its own wildcard position and a nonzero value`() {
        fun misplaced(position: Int, scalar: IPrimitiveVal? = null, prefixes: Map<Int, String> = emptyMap()) {
            val error = assertFailsWith<IllegalArgumentException> {
                ArgPattern(listOf(scalar), prefixes, bitMasksByPosition = mapOf(position to 1L))
            }
            assertEquals("Bit mask at position $position needs a wildcard position of the pattern", error.message)
        }
        misplaced(-1)
        misplaced(1)
        misplaced(0, scalar = NullVal)
        misplaced(0, prefixes = mapOf(0 to "a"))
        val zero = assertFailsWith<IllegalArgumentException> {
            ArgPattern(listOf(null, null), bitMasksByPosition = mapOf(1 to 0L))
        }
        assertEquals("Bit mask at position 1 is zero", zero.message)
    }

    @Test
    fun `a copied pattern remains the same key and every constraint contributes to identity`() {
        val yaml = "[1, {bitsSet: 1}, _, {caselessPrefix: a}, {bitsSet: 3}]"
        val pattern = assertNotNull(condition(yaml))
        assertEquals(listOf(0, 1, 3, 4), pattern.positions)
        val byPattern = hashMapOf(pattern to "entry")
        val copy = pattern.copy()
        assertEquals(pattern, copy)
        assertEquals(pattern.hashCode(), copy.hashCode())
        assertEquals("entry", byPattern[copy])
        assertEquals(1, hashSetOf(pattern, copy).size)
        val fresh = assertNotNull(condition(yaml))
        assertEquals("entry", byPattern[fresh])
        assertNotSame(pattern.expected, fresh.expected)
        assertNotSame(pattern.caselessPrefixes, fresh.caselessPrefixes)
        assertNotSame(pattern.bitMasksByPosition, fresh.bitMasksByPosition)
        assertEquals(null, byPattern[pattern.copy(expected = listOf(IntVal(2), null, null, null, null))])
        assertEquals(null, byPattern[pattern.copy(caselessPrefixes = mapOf(3 to "b"))])
        assertEquals(null, byPattern[pattern.copy(bitMasksByPosition = mapOf(1 to 1L, 4 to 7L))])
    }

    @Test
    fun `negative Bit masks include the sign bit`() {
        val all = ArgPattern(listOf(null), bitMasksByPosition = mapOf(0 to -1L))
        assertEquals(true, all.matches(listOf(IntVal(-1))))
        assertEquals(false, all.matches(listOf(IntVal(15))))
        val sign = all.copy(bitMasksByPosition = mapOf(0 to Long.MIN_VALUE))
        assertEquals(true, sign.matches(listOf(IntVal(Long.MIN_VALUE))))
        assertEquals(false, sign.matches(listOf(IntVal(Long.MAX_VALUE))))
    }

    @Test
    fun `matches distinguishes a short call from an unknown Bit mask argument`() {
        val pattern = ArgPattern(listOf(IntVal(1), null), bitMasksByPosition = mapOf(1 to 15L))
        assertEquals(false, pattern.matches(listOf(IntVal(1))))
        assertEquals(null, pattern.matches(listOf(IntVal(1), null)))
        assertEquals(false, pattern.matches(listOf(IntVal(2), null)))
        assertEquals(false, pattern.matches(listOf(null, IntVal(1))))
        assertEquals(false, pattern.matchesAlternatives(listOf(setOf(IntVal(2)), setOf(null))))
    }

    @Test
    fun `Bit mask alternatives ignore known prefixes and use defaults only on omission`() {
        val pattern = ArgPattern(listOf(null, null), bitMasksByPosition = mapOf(1 to 15L))
        assertEquals(listOf(1), pattern.positions)
        val defaults = listOf(null, IntVal(15))
        for (prefixes in listOf(emptyList(), listOf(null, setOf("15")))) {
            fun outcome(vararg flags: IPrimitiveVal?) =
                pattern.matchesAlternatives(listOf(null, flags.toSet()), defaults, prefixes)
            assertEquals(true, outcome(IntVal(15), IntVal(143)))
            assertEquals(false, outcome(IntVal(1), IntVal(2)))
            assertEquals(null, outcome(IntVal(15), IntVal(1)))
            assertEquals(null, outcome(IntVal(15), StrVal("15")))
            assertEquals(null, outcome(null))
            assertEquals(null, outcome(IntVal(15), Unsure.ANY))
            assertEquals(null, outcome())
        }
        for (omitted in listOf(listOf(null, null), listOf(null))) {
            assertEquals(true, pattern.matchesAlternatives(omitted, defaults))
            assertEquals(false, pattern.matchesAlternatives(omitted, defaults = listOf(null, IntVal(0))))
            assertEquals(false, pattern.matchesAlternatives(omitted, defaults = listOf(null, NullVal)))
            assertEquals(false, pattern.matchesAlternatives(omitted))
        }
    }

    private val location = ArgPattern(listOf(null), mapOf(0 to "Location:"))

    @Test
    fun `caseless prefix decodes from its mapping element`() {
        assertEquals(location, condition("[{caselessPrefix: 'Location:'}]"))
        assertEquals(
            ArgPattern(listOf(null, BoolVal(true)), mapOf(0 to "a")),
            condition("[{caselessPrefix: a}, true]"),
        )
    }

    @Test
    fun `caseless prefix rejects other mapping shapes`() {
        assertFailsWith<IllegalArgumentException> { condition("[{caselessPrefix: 1}]") }
        assertFailsWith<IllegalArgumentException> { condition("[{caselessPrefix: a, b: c}]") }
        assertFailsWith<IllegalArgumentException> { condition("[{caselessPrefix: ''}]") }
    }

    @Test
    fun `caseless prefix needs a wildcard position of the pattern`() {
        assertFailsWith<IllegalArgumentException> { ArgPattern(listOf(IntVal(1)), mapOf(0 to "a")) }
        assertFailsWith<IllegalArgumentException> { ArgPattern(listOf(null), mapOf(1 to "a")) }
        assertFailsWith<IllegalArgumentException> { ArgPattern(listOf(null), mapOf(0 to "")) }
    }

    @Test
    fun `caseless prefix counts as a constrained position`() {
        assertEquals(listOf(0, 2), ArgPattern(listOf(null, null, IntVal(1)), mapOf(0 to "a")).positions)
        assertNotEquals(location, ArgPattern(listOf(null), mapOf(0 to "Refresh:")))
        assertNotEquals<ArgPattern>(location, ArgPattern(listOf(StrVal("Location:"))))
    }

    @Test
    fun `caseless prefix matches a known string under ASCII folding only`() {
        assertEquals(true, location.matches(listOf(StrVal("Location: /home"))))
        assertEquals(true, location.matches(listOf(StrVal("lOCATION:x"))))
        assertEquals(false, location.matches(listOf(StrVal("X-To: /home"))))
        assertEquals(false, location.matches(listOf(StrVal("Location"))))
        assertEquals(false, ArgPattern(listOf(null), mapOf(0 to "k")).matches(listOf(StrVal("K"))))
        assertEquals(false, ArgPattern(listOf(null), mapOf(0 to "1")).matches(listOf(IntVal(1))))
        assertEquals(null, location.matches(listOf(null)))
    }

    @Test
    fun `caseless prefix reads an unknown alternative through its known prefixes`() {
        fun outcome(vararg known: String) =
            location.matchesAlternatives(listOf(setOf(null)), knownPrefixes = listOf(known.toSet()))
        assertEquals(null, location.matchesAlternatives(listOf(setOf(null))))
        assertEquals(true, outcome("Location: "))
        assertEquals(true, outcome("location:https://a"))
        assertEquals(null, outcome("Loc"))
        assertEquals(null, outcome(""))
        assertEquals(false, outcome("X-"))
        assertEquals(false, outcome("Location-X"))
        assertEquals(null, outcome("Location: ", "X-"))
        assertEquals(null, outcome("Location: ", "Loc"))
        assertEquals(false, outcome("X-", "Refresh: "))
    }

    @Test
    fun `caseless prefix combines known and unknown alternatives`() {
        val known = listOf(setOf("Location: "))
        fun outcome(vararg alternatives: IPrimitiveVal?) =
            location.matchesAlternatives(listOf(alternatives.toSet()), knownPrefixes = known)
        assertEquals(true, outcome(StrVal("location: /"), null))
        assertEquals(null, outcome(StrVal("X-To: /"), null))
        assertEquals(false, outcome(StrVal("X-To: /")))
        assertEquals(true, location.matchesAlternatives(emptyList(), listOf(StrVal("Location: /"))))
    }

    @Test
    fun `known prefixes leave an equality position unchanged`() {
        val pattern = ArgPattern(listOf(StrVal("Location: /")))
        val known = listOf(setOf("Location: /"))
        assertEquals(null, pattern.matchesAlternatives(listOf(setOf(null)), knownPrefixes = known))
    }
}
