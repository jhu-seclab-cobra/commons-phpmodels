package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.databind.JsonNode
import edu.jhu.cobra.commons.value.IPrimitiveVal
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.Unsure
import edu.jhu.cobra.commons.value.asciiFold

// Design: docs/design-conditions.md#argpattern

// Jackson binds the entire sequence before validation, so its path stops before the failing element.
internal class ConditionElementException(val position: Int, message: String) : IllegalArgumentException(message)

/**
 * One decoded `when:` Condition of a Model entry. Each argument position specifies a scalar the argument must
 * equal, a Caseless prefix a string must start with, the bits an integer must have set, or a wildcard `_`.
 *
 * Equality and hashing cover all three fields. The constructor retains the supplied collections. Keep them
 * read-only for the lifetime of this pattern, its shallow copies and every key that shares them.
 *
 * @property expected The scalar required at each position, or null for a wildcard, Caseless prefix or Bit mask.
 * @property caselessPrefixes The required nonempty text by zero-based position, compared under ASCII case folding.
 * @property bitMasksByPosition The required bits by zero-based position, each mask a non-zero 64-bit integer.
 *   An integer must have all indicated bits set, including the sign bit for a negative mask. Empty by default.
 * @throws IllegalArgumentException If the pattern is empty, constrains no position, contains an [Unsure],
 *   has an empty Caseless prefix or a zero Bit mask, or places a prefix or mask outside [expected] or at
 *   a position occupied by another constraint.
 */
public data class ArgPattern(
    val expected: List<IPrimitiveVal?>,
    val caselessPrefixes: Map<Int, String> = emptyMap(),
    val bitMasksByPosition: Map<Int, Long> = emptyMap(),
) {
    init {
        require(expected.isNotEmpty()) { "Condition pattern is empty" }
        require(expected.any { it != null } || caselessPrefixes.isNotEmpty() || bitMasksByPosition.isNotEmpty()) {
            "Condition pattern holds only wildcards"
        }
        require(expected.none { it is Unsure }) { "Condition pattern holds an unsure value" }
        for ((position, prefix) in caselessPrefixes) {
            require(position in expected.indices && expected[position] == null) {
                "Caseless prefix at position $position needs a wildcard position of the pattern"
            }
            if (prefix.isEmpty()) {
                throw ConditionElementException(position, "Caseless prefix at position $position is empty")
            }
        }
        for ((position, mask) in bitMasksByPosition) {
            require(position in expected.indices && expected[position] == null && position !in caselessPrefixes) {
                "Bit mask at position $position needs a wildcard position of the pattern"
            }
            if (mask == 0L) throw ConditionElementException(position, "Bit mask at position $position is zero")
        }
    }

    /** The constrained positions in ascending order, for the entry-level arity check. */
    public val positions: List<Int>
        get() = expected.indices.filter { expected[it] != null || it in caselessPrefixes || it in bitMasksByPosition }

    /**
     * Matches this Condition against the arguments of one call without applying defaults.
     *
     * @param actual The call's arguments by position; null or [Unsure] marks an unknown argument.
     * @return `false` when the pattern is longer than [actual] or a known argument fails its position;
     *   `true` when every constrained position holds a known argument that satisfies it; `null` when the
     *   outcome depends on an unknown argument.
     */
    public fun matches(actual: List<IPrimitiveVal?>): Boolean? {
        if (expected.size > actual.size) return false
        return combine(positions.map { outcomeAt(actual[it], it) })
    }

    /**
     * Matches this Condition against independent sets of alternatives. A nonempty set holds when every
     * alternative holds and fails when all fail. Empty, mixed or undecided sets are undecidable. At a
     * Caseless prefix position each unknown alternative is compared with every known prefix of that position.
     * An omitted position, including one past the end of [actual], uses the declared default if present.
     *
     * @param actual The call's alternatives by position; a null entry marks an omitted argument, an alternative that
     *   is null or [Unsure] an unknown one. A position this pattern leaves as a wildcard is not read.
     * @param defaults The scalar default the callable declares at each position, null where it declares none.
     * @param knownPrefixes By position, the constant text each unknown alternative is known to start with, one entry
     *   per unknown alternative. Looked up for each supplied constrained position, but used only for a
     *   Caseless prefix. Without known text an unknown alternative remains undecidable.
     * @return `false` if any constrained position fails, including an omission without a default,
     *   `true` if all hold, and `null` otherwise.
     */
    public fun matchesAlternatives(
        actual: List<Set<IPrimitiveVal?>?>,
        defaults: List<IPrimitiveVal?> = emptyList(),
        knownPrefixes: List<Set<String>?> = emptyList(),
    ): Boolean? =
        combine(
            positions.map { position ->
                val alternatives = actual.getOrNull(position)
                val default = defaults.getOrNull(position)
                when {
                    alternatives != null ->
                        alternativesOutcome(alternatives, knownPrefixes.getOrNull(position).orEmpty(), position)
                    default != null -> outcomeAt(default, position)
                    else -> false
                }
            },
        )

    // A failing position decides over an unknown one.
    private fun combine(outcomes: List<Boolean?>): Boolean? =
        when {
            outcomes.any { it == false } -> false
            outcomes.any { it == null } -> null
            else -> true
        }

    // One position's outcome over its alternatives, each read once: all true → true, all false → false, else (an
    // unknown or mixed set, or none) undecidable. At a caseless prefix position an unknown alternative is read once
    // per known prefix it may have.
    private fun alternativesOutcome(
        alternatives: Set<IPrimitiveVal?>,
        known: Set<String>,
        position: Int,
    ): Boolean? {
        val prefix = caselessPrefixes[position]
        var holds = false
        var fails = false
        for (alternative in alternatives) {
            val unknown = alternative == null || alternative is Unsure
            val outcomes =
                if (unknown && prefix != null && known.isNotEmpty()) known.map { knownPrefixOutcome(it, prefix) }
                else listOf(outcomeAt(alternative, position))
            for (outcome in outcomes) {
                when (outcome) {
                    true -> holds = true
                    false -> fails = true
                    null -> return null
                }
            }
        }
        return if (holds == fails) null else holds
    }

    private fun outcomeAt(
        argument: IPrimitiveVal?,
        position: Int,
    ): Boolean? {
        val prefix = caselessPrefixes[position]
        val mask = bitMasksByPosition[position]
        return when {
            argument == null || argument is Unsure -> null
            mask != null -> argument is IntVal && (argument.core and mask) == mask
            prefix != null -> argument is StrVal && argument.core.asciiFold().startsWith(prefix.asciiFold())
            else -> argument == expected[position]
        }
    }

    // An unknown string that starts with the constant [known]: decided by [known] once it is as long as [prefix],
    // undecidable while it is a caseless start of [prefix], failing otherwise.
    private fun knownPrefixOutcome(
        known: String,
        prefix: String,
    ): Boolean? {
        val text = known.asciiFold()
        val wanted = prefix.asciiFold()
        return when {
            text.length >= wanted.length -> text.startsWith(wanted)
            wanted.startsWith(text) -> null
            else -> false
        }
    }

    public companion object {
        // The Condition grammar fixes the wildcard and the two mapping keys.
        private const val WILDCARD = "_"
        private const val CASELESS_PREFIX = "caselessPrefix"
        private const val BITS_SET = "bitsSet"

        // Keep the integer node intact until the range check. Ordinary scalars can widen to floating point.
        @JvmStatic
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        internal fun decode(elements: List<JsonNode>): ArgPattern {
            val prefixes = HashMap<Int, String>()
            val masks = HashMap<Int, Long>()
            val expected = elements.mapIndexed { position, node ->
                if (!node.isObject) return@mapIndexed scalarOf(node, position)
                val prefix = node.path(CASELESS_PREFIX)
                val mask = node.path(BITS_SET)
                when {
                    node.size() != 1 -> invalidMapping(node, position)
                    prefix.isTextual -> prefixes[position] = prefix.textValue()
                    mask.isIntegralNumber && mask.canConvertToLong() -> masks[position] = mask.longValue()
                    else -> invalidMapping(node, position)
                }
                null
            }
            return ArgPattern(expected, caselessPrefixes = prefixes, bitMasksByPosition = masks)
        }

        private fun scalarOf(node: JsonNode, position: Int): IPrimitiveVal? =
            if (node.isTextual && node.textValue() == WILDCARD) null
            else node.toPhpScalar("Condition element") { ConditionElementException(position, it) }

        private fun invalidMapping(node: JsonNode, position: Int): Nothing =
            throw ConditionElementException(
                position,
                "Condition element must be a scalar, {$CASELESS_PREFIX: text} or {$BITS_SET: integer}, got: $node",
            )
    }
}
