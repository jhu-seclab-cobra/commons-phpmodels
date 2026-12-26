package edu.jhu.cobra.commons.phpmodels

// Design: docs/design-tokenizer.md#tokenizerautomaton

// A byte is a value in 0..255; a text is read one Latin-1 character per byte.
internal const val BYTE_VALUES = 256

/**
 * The DFA of a [TokenizerLanguage]. A state is numbered by its place in [names], and a text begins in the first.
 *
 * @property table Per state number, the number of the next state on each byte.
 * @property targets The target states.
 * @property contexts The output context of each state that lies in one.
 */
internal class TokenizerAutomaton(
    val names: List<TokenizerState>,
    val table: List<IntArray>,
    val targets: Set<TokenizerState>,
    val contexts: Map<TokenizerState, OutputContext>,
) {
    private val numbers: Map<TokenizerState, Int> =
        names.withIndex().associate { (number, name) -> name to number }

    /** Every state some text reaches. */
    val states: Set<TokenizerState> get() = numbers.keys

    init {
        val repeated = names.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
        require(repeated.isEmpty()) { "Tokenizer states share a name: $repeated" }
    }

    /** The state reached from [state] on [byte], a value in 0..255. */
    fun step(
        state: TokenizerState,
        byte: Int,
    ): TokenizerState {
        require(byte in 0..<BYTE_VALUES) { "Not a byte value: $byte" }
        return names[table[numberOf(state)][byte]]
    }

    /** The state reached from [state] after the characters of [text], each below U+0100. */
    fun run(
        state: TokenizerState,
        text: String,
    ): TokenizerState {
        val from = numberOf(state)
        require(text.all { it.code < BYTE_VALUES }) { "Text holds a character above U+00FF; not a byte string" }
        return names[text.fold(from) { current, char -> table[current][char.code] }]
    }

    /** The states one byte leads to from each state, without the byte of [excluded]. */
    fun successors(excluded: Char? = null): Map<TokenizerState, Set<TokenizerState>> =
        numbers.mapValues { (_, number) ->
            val row = table[number].filterIndexed { byte, _ -> byte != excluded?.code }
            row.distinct().mapTo(HashSet()) { names[it] }
        }

    private fun numberOf(state: TokenizerState): Int =
        requireNotNull(numbers[state]) { "Not a state of this tokenizer: '${state.name}'" }
}
