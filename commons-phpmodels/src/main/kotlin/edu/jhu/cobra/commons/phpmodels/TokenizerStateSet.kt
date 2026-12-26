package edu.jhu.cobra.commons.phpmodels

import java.util.BitSet

// Design: docs/design-tokenizer.md#tokenizerstatesets-tokenizerstateset

// The cell of a successor no text needed yet.
private const val UNKNOWN = -1

/**
 * The sets of states of one [TokenizerLanguage] that the texts of one caller reached. It grows with these texts and is
 * not safe for concurrent use.
 */
public class TokenizerStateSets internal constructor(
    private val automaton: TokenizerAutomaton,
) {
    private val byMembers = HashMap<BitSet, TokenizerStateSet>()
    private val sets = ArrayList<TokenizerStateSet>()

    // One row per set in [sets], with the number of the set each byte leads to. All rows lie in one array, so a byte of
    // a known set costs one array read.
    private var successors = IntArray(BYTE_VALUES) { UNKNOWN }

    /**
     * The set of [states]; equal members give the same object.
     *
     * @throws IllegalArgumentException If a member is not a state of the language.
     */
    public fun of(states: Collection<TokenizerState>): TokenizerStateSet = setOf(automaton.numbersOf(states))

    /** The set of the states [text] leads to from the members of the set [from]. */
    internal fun run(
        from: TokenizerStateSet,
        text: String,
    ): TokenizerStateSet {
        var current = from.number
        for (char in text) {
            val byte = byteOf(char)
            val next = successors[current * BYTE_VALUES + byte]
            current = if (next == UNKNOWN) successor(current, byte) else next
        }
        return sets[current]
    }

    private fun successor(
        number: Int,
        byte: Int,
    ): Int {
        val members = sets[number].members
        val reached = BitSet(automaton.names.size)
        var member = members.nextSetBit(0)
        while (member >= 0) {
            reached.set(automaton.table[member][byte])
            member = members.nextSetBit(member + 1)
        }
        val next = setOf(reached).number
        successors[number * BYTE_VALUES + byte] = next
        return next
    }

    internal fun statesOf(members: BitSet): Set<TokenizerState> = automaton.statesOf(members)

    private fun setOf(members: BitSet): TokenizerStateSet = byMembers.getOrPut(members) { added(members) }

    private fun added(members: BitSet): TokenizerStateSet {
        val set = TokenizerStateSet(this, number = sets.size, members)
        sets += set
        val filled = successors.size
        if (sets.size * BYTE_VALUES > filled) {
            successors = successors.copyOf(2 * filled).also { it.fill(UNKNOWN, fromIndex = filled) }
        }
        return set
    }
}

/**
 * A set of states of one language, read as one: a text is read once for all members, with one lookup per byte once
 * its sets are known. A set is equal to itself only, which [TokenizerStateSets.of] makes the equality of its members.
 *
 * @property number The place of the set in [sets].
 * @property members The numbers of the states.
 */
public class TokenizerStateSet internal constructor(
    private val sets: TokenizerStateSets,
    internal val number: Int,
    internal val members: BitSet,
) {
    public val states: Set<TokenizerState> by lazy(LazyThreadSafetyMode.NONE) { sets.statesOf(members) }

    /**
     * The states [TokenizerLanguage.run] gives for [text] from each member.
     *
     * @throws IllegalArgumentException If a character lies above U+00FF.
     */
    public fun run(text: String): TokenizerStateSet = sets.run(from = this, text)

    override fun toString(): String = "TokenizerStateSet(${states.map { it.name }})"
}
