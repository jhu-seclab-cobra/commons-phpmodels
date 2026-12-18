package edu.jhu.cobra.commons.phpmodels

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
 *   `non-scalar element is rejected`, `unsure element is rejected` — the
 *   construction rules.
 * - `mapping condition is rejected` — the retired `port`/`is` form fails.
 * - `positions lists every non-wildcard position` — the derived view.
 * - `patterns compare by their expected list` — equality and hash code.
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
    fun `non-scalar element is rejected`() {
        assertFailsWith<IllegalArgumentException> { condition("[[1, 2]]") }
        assertFailsWith<IllegalArgumentException> { condition("[{a: 1}]") }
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
