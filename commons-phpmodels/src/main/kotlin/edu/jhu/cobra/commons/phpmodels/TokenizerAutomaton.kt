package edu.jhu.cobra.commons.phpmodels

import java.util.BitSet
import java.util.concurrent.ConcurrentHashMap

// Design: docs/design-tokenizer.md#tokenizerautomaton

// A byte is a value in 0..255; a text is read one Latin-1 character per byte.
internal const val BYTE_VALUES = 256

internal fun byteOf(char: Char): Int =
    char.code.also { require(it < BYTE_VALUES) { "Text holds a character above U+00FF; not a byte string" } }

/**
 * The DFA of a [TokenizerLanguage]. A state is numbered by its place in [names], and a text begins in the first.
 *
 * @property table Per state number, the number of the next state on each byte.
 * @property targets The target states.
 * @property contexts The output context of each state that lies in one.
 */
internal class TokenizerAutomaton(
    val names: List<TokenizerState>,
    val table: Array<IntArray>,
    val targets: Set<TokenizerState>,
    val contexts: Map<TokenizerState, OutputContext>,
) {
    private val numbers: Map<TokenizerState, Int> =
        names.withIndex().associate { (number, name) -> name to number }

    // Per set of excluded characters, the distinct successors of each state number on the other bytes.
    private val successors = ConcurrentHashMap<Set<Char>, List<IntArray>>()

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
        var current = numberOf(state)
        for (char in text) current = table[current][byteOf(char)]
        return names[current]
    }

    /**
     * [from] and the states that a text without the characters of [without] leads to from there while it passes no
     * state of [stopAt].
     */
    fun reachable(
        from: Set<TokenizerState>,
        without: Set<Char> = emptySet(),
        stopAt: Set<TokenizerState> = emptySet(),
    ): Set<TokenizerState> {
        val next = successors.computeIfAbsent(without, ::successorsWithout)
        val stopped = numbersOf(stopAt)
        val reached = numbersOf(from)
        val pending = ArrayDeque(from.map(::numberOf))
        while (pending.isNotEmpty()) {
            for (number in next[pending.removeFirst()]) {
                if (stopped[number] || reached[number]) continue
                reached.set(number)
                pending.addLast(number)
            }
        }
        return statesOf(reached)
    }

    private fun successorsWithout(excluded: Set<Char>): List<IntArray> {
        val bytes = (0..<BYTE_VALUES).filter { it.toChar() !in excluded }
        return table.map { row -> bytes.mapTo(LinkedHashSet()) { row[it] }.toIntArray() }
    }

    fun numbersOf(states: Collection<TokenizerState>): BitSet =
        BitSet(names.size).also { numbers -> states.forEach { numbers.set(numberOf(it)) } }

    fun statesOf(numbers: BitSet): Set<TokenizerState> =
        numbers
            .stream()
            .iterator()
            .asSequence()
            .mapTo(LinkedHashSet()) { names[it] }

    private fun numberOf(state: TokenizerState): Int =
        requireNotNull(numbers[state]) { "Not a state of this tokenizer: '${state.name}'" }
}
