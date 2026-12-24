package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.databind.JsonNode
import edu.jhu.cobra.commons.value.IPrimitiveVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.Unsure
import edu.jhu.cobra.commons.value.asciiFold

// Design: docs/design-conditions.md#argpattern

/**
 * One decoded `when:` condition of a model entry: per argument position the
 * scalar the argument must equal, the caseless prefix a string argument must
 * start with, or the wildcard `_` where the position does not matter.
 * Equality covers both fields — two entries carrying equal patterns state
 * alternatives of the same key.
 *
 * @property expected Position `i` holds the scalar argument `i` must equal,
 *   or null for a wildcard or a caseless prefix position.
 * @property caselessPrefixes The text a string argument at a position must
 *   start with, compared under ASCII case folding, by position.
 * @throws IllegalArgumentException If the pattern is empty, constrains no
 *   position, holds an [Unsure], or gives a caseless prefix that is empty,
 *   lies outside [expected] or shares its position with a scalar.
 */
public data class ArgPattern(
    val expected: List<IPrimitiveVal?>,
    val caselessPrefixes: Map<Int, String> = emptyMap(),
) {
    init {
        require(expected.isNotEmpty()) { "Condition pattern is empty" }
        require(expected.any { it != null } || caselessPrefixes.isNotEmpty()) {
            "Condition pattern holds only wildcards"
        }
        require(expected.none { it is Unsure }) { "Condition pattern holds an unsure value" }
        for ((position, prefix) in caselessPrefixes) {
            require(position in expected.indices && expected[position] == null) {
                "Caseless prefix at position $position needs a wildcard position of the pattern"
            }
            require(prefix.isNotEmpty()) { "Caseless prefix at position $position is empty" }
        }
    }

    /** The constrained positions in order, for the entry-level arity check. */
    public val positions: List<Int>
        get() = expected.indices.filter { expected[it] != null || it in caselessPrefixes }

    /**
     * Matches this condition against the arguments of one call.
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
     * Matches this condition against a call whose arguments each hold a set of alternatives. A constrained position
     * holds when every alternative holds, fails when all fail, and is undecidable otherwise; the positions stay
     * independent, so no combination of alternatives across positions is formed and the work is the sum of the
     * alternatives over the constrained positions. An omitted position, including one past the end of [actual], is
     * read as the default the callable declares there, as PHP binds it.
     *
     * @param actual The call's alternatives by position; a null entry marks an omitted argument, an alternative that
     *   is null or [Unsure] an unknown one. A position this pattern leaves as a wildcard is not read.
     * @param defaults The scalar default the callable declares at each position, null where it declares none.
     * @param knownPrefixes By position, the constant text each unknown alternative is known to start with, one entry
     *   per unknown alternative; read only at a caseless prefix position. A position without entries reads its
     *   unknown alternatives as starting with no known text.
     * @return `false` when a constrained position is omitted and has no declared default, or every alternative of a
     *   constrained position fails it; `true` when every alternative of every constrained position satisfies it;
     *   `null` otherwise.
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

    // One position's outcome: unknown argument → undecidable; else equality to the scalar, or for a caseless prefix
    // a string argument that starts with it.
    private fun outcomeAt(
        argument: IPrimitiveVal?,
        position: Int,
    ): Boolean? {
        val prefix = caselessPrefixes[position]
        return when {
            argument == null || argument is Unsure -> null
            prefix == null -> argument == expected[position]
            else -> argument is StrVal && argument.core.asciiFold().startsWith(prefix.asciiFold())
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
        private const val WILDCARD = "_"
        private const val CASELESS_PREFIX = "caselessPrefix"

        // The sequence arrives as raw tree nodes so each element narrows by
        // its YAML shape (impl.md); a sequence element, or a mapping other
        // than `{caselessPrefix: text}`, is rejected.
        @JvmStatic
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        internal fun decode(elements: List<JsonNode>): ArgPattern =
            ArgPattern(
                elements.map { if (it.isObject) null else scalarOf(it) },
                elements.withIndex().filter { it.value.isObject }.associate { (position, node) ->
                    position to caselessPrefixOf(node)
                },
            )

        private fun scalarOf(node: JsonNode): IPrimitiveVal? =
            if (node.isTextual && node.textValue() == WILDCARD) null else node.toPhpScalar("Condition element")

        private fun caselessPrefixOf(node: JsonNode): String {
            val text = node.get(CASELESS_PREFIX)
            require(node.size() == 1 && text != null && text.isTextual) {
                "Condition element must be a scalar or {$CASELESS_PREFIX: text}, got: $node"
            }
            return text.textValue()
        }
    }
}
