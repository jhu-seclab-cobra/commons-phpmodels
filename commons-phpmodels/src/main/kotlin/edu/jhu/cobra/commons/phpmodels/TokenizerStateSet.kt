package edu.jhu.cobra.commons.phpmodels

import java.util.BitSet

// Design: docs/design-tokenizer.md#tokenizerstatesets-tokenizerstateset

/**
 * The sets of states of one [TokenizerLanguage] that the texts of one caller reached. It grows with these texts and is
 * not safe for concurrent use.
 */
public class TokenizerStateSets internal constructor(
    private val automaton: TokenizerAutomaton,
) {
    private val sets = HashMap<BitSet, TokenizerStateSet>()

    /**
     * The set of [states]; equal members give the same object.
     *
     * @throws IllegalArgumentException If a member is not a state of the language.
     */
    public fun of(states: Collection<TokenizerState>): TokenizerStateSet = setOf(automaton.numbersOf(states))

    /** The set of the states [byte] leads to from the members of [set]. */
    internal fun successor(
        set: BitSet,
        byte: Int,
    ): TokenizerStateSet {
        val next = BitSet(automaton.names.size)
        var number = set.nextSetBit(0)
        while (number >= 0) {
            next.set(automaton.table[number][byte])
            number = set.nextSetBit(number + 1)
        }
        return setOf(next)
    }

    internal fun statesOf(set: BitSet): Set<TokenizerState> = automaton.statesOf(set)

    private fun setOf(members: BitSet): TokenizerStateSet =
        sets.getOrPut(members) { TokenizerStateSet(this, members) }
}

/**
 * A set of states of one language, read as one: a text is read once for all members, with one lookup per byte once
 * its sets are known. A set is equal to itself only, which [TokenizerStateSets.of] makes the equality of its members.
 */
public class TokenizerStateSet internal constructor(
    private val sets: TokenizerStateSets,
    private val members: BitSet,
) {
    private val successors = arrayOfNulls<TokenizerStateSet>(BYTE_VALUES)

    public val states: Set<TokenizerState> by lazy(LazyThreadSafetyMode.NONE) { sets.statesOf(members) }

    /**
     * The states [TokenizerLanguage.run] gives for [text] from each member.
     *
     * @throws IllegalArgumentException If a character lies above U+00FF.
     */
    public fun run(text: String): TokenizerStateSet {
        var current = this
        for (char in text) current = current.next(byteOf(char))
        return current
    }

    private fun next(byte: Int): TokenizerStateSet =
        successors[byte] ?: sets.successor(members, byte).also { successors[byte] = it }

    override fun toString(): String = "TokenizerStateSet(${states.map { it.name }})"
}
