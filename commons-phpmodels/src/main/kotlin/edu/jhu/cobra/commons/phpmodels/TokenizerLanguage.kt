package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.annotation.JsonCreator

// Design: docs/design-tokenizer.md#tokenizerlanguage

/**
 * One state of a [TokenizerLanguage]: the declared state name, followed by a colon and the lowercased word it keeps,
 * a colon and the lowercased prefix spelled since entry, and a plus sign and the state of the language it embeds, as
 * far as the state carries them.
 *
 * @property name The state name; two states are the same state exactly when their names are equal.
 */
@JvmInline
public value class TokenizerState internal constructor(
    public val name: String,
)

/**
 * The deterministic lexical language of the text a value is written into, held once on the vocabulary entry
 * of a vulnerability type. A text is read as bytes; [run] gives the state it ends in, and [targets] are the
 * states at which a tainted value lands in the position the vulnerability type attacks.
 *
 * Declared as ordered rules per state: the first rule whose byte class holds the byte decides, an unmatched
 * byte takes the state's `otherwise` or stays. A state may track a word set: it then spells the bytes read
 * since entry, case-insensitively. A state may keep the word an earlier state spelled, and a rule with an `ifWord` set
 * applies only when the spelled or kept word is in that set. A state may embed a language of its own, read beside it.
 * Two languages are equal when their declarations are equal.
 *
 * @property start The state a text begins in.
 * @property targets The states at which a tainted value lands in the attacked position; empty when a value attacks at
 *   any place of the text.
 * @property states Every state some text reaches; an unknown text may end in any of them.
 */
public class TokenizerLanguage
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    internal constructor(
        private val declaration: TokenizerDecl,
    ) {
        private val automaton = TokenizerCompiler(declaration).compile()

        public val start: TokenizerState get() = automaton.names.first()

        public val targets: Set<TokenizerState> get() = automaton.targets

        public val states: Set<TokenizerState> get() = automaton.states

        /** The [targets] and the states that one byte takes to a target. */
        public val targetEntries: Set<TokenizerState> by lazy {
            val successors = automaton.successors()
            states.filterTo(HashSet()) { it in targets || successors.getValue(it).any(targets::contains) }
        }

        /**
         * The states of a script element, from the `<` of its start tag on: the states that a text without `<` takes
         * to a state of [OutputContext.SCRIPT], and those states.
         */
        public val scriptElementStates: Set<TokenizerState> by lazy {
            val successors = automaton.successors(excluded = '<')
            states.filterTo(HashSet()) { state ->
                reached(listOf(state), successors).any { context(it) == OutputContext.SCRIPT }
            }
        }

        /**
         * The states of a script block, the part of a script element after its start tag: they follow a state of
         * [OutputContext.SCRIPT], and every text that takes [start] to one of them passes such a state.
         */
        public val scriptBlockStates: Set<TokenizerState> by lazy {
            val successors = automaton.successors()
            val code = states.filter { context(it) == OutputContext.SCRIPT }
            val outside = reached(listOf(start), successors, stopAt = code.toSet())
            reached(code, successors, stopAt = outside)
        }

        /**
         * The output context [state] lies in, which is that of the embedded state when [state] embeds a language; null
         * when the declaration lists it in none.
         */
        public fun context(state: TokenizerState): OutputContext? = automaton.contexts[state]

        // [from] and the states [successors] lead to from there, without passing a state of [stopAt].
        private fun reached(
            from: List<TokenizerState>,
            successors: Map<TokenizerState, Set<TokenizerState>>,
            stopAt: Set<TokenizerState> = emptySet(),
        ): Set<TokenizerState> {
            val reached = from.toHashSet()
            val pending = ArrayDeque(from)
            while (pending.isNotEmpty()) {
                val next = successors.getValue(pending.removeFirst())
                next.filterTo(pending) { it !in stopAt && reached.add(it) }
            }
            return reached
        }

        /**
         * The state reached from [state] on the byte [byte].
         *
         * @throws IllegalArgumentException If [byte] lies outside 0..255 or [state] is not a state of this language.
         */
        public fun step(
            state: TokenizerState,
            byte: Int,
        ): TokenizerState = automaton.step(state, byte)

        /**
         * The state reached from [state] after reading [text], one byte per character.
         *
         * @throws IllegalArgumentException If a character lies above U+00FF or [state] is not a state of this language.
         */
        public fun run(
            state: TokenizerState,
            text: String,
        ): TokenizerState = automaton.run(state, text)

        override fun equals(other: Any?): Boolean = other is TokenizerLanguage && declaration == other.declaration

        override fun hashCode(): Int = declaration.hashCode()

        override fun toString(): String = "TokenizerLanguage($declaration)"
    }
