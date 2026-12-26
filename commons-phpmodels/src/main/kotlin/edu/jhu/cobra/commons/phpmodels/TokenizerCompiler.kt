package edu.jhu.cobra.commons.phpmodels

// Design: docs/design-tokenizer.md#tokenizercompiler

// ASCII letters fold to lowercase; every other byte is its own spelling.
private fun foldCase(char: Char): Char = if (char in 'A'..'Z') char.lowercaseChar() else char

// The number of the start state.
private const val START = 0

/**
 * A [declared] state with the [mode] it is read in, the word it [kept], the prefix it [spelled] and the number of the
 * [embedded] state.
 */
private data class Position(
    val declared: String,
    val mode: String?,
    val kept: String? = null,
    val spelled: String? = null,
    val embedded: Int? = null,
)

/** Compiles a [TokenizerDecl] to the [TokenizerAutomaton] over the states some text reaches from the start state. */
internal class TokenizerCompiler(
    private val declaration: TokenizerDecl,
) {
    private val embedded: Map<String, TokenizerAutomaton> =
        declaration.embedded.mapValues { (_, language) -> TokenizerCompiler(language).compile() }

    private val words: Map<String, Set<String>> =
        declaration.words.mapValues { (_, set) -> set.map { it.map(::foldCase).joinToString("") }.toSet() }

    private val firstMode: String? = declaration.modes.firstOrNull()

    fun compile(): TokenizerAutomaton {
        val start = Position(declaration.start, firstMode, embedded = languageOf(declaration.start)?.let { START })
        val numbers = linkedMapOf(start to START)
        val unread = ArrayDeque(numbers.keys)
        val table =
            buildList {
                while (unread.isNotEmpty()) {
                    val from = unread.removeFirst()
                    val row =
                        IntArray(BYTE_VALUES) { byte ->
                            val to = next(from, byte)
                            numbers.getOrPut(to) { numbers.size.also { unread.addLast(to) } }
                        }
                    add(row)
                }
            }
        val positions = numbers.keys
        val unreached = declaration.states.keys - positions.map { it.declared }.toSet()
        require(unreached.isEmpty()) { "No text reaches the tokenizer states $unreached" }
        val unreachedModes = declaration.modes - positions.mapNotNull { it.mode }.toSet()
        require(unreachedModes.isEmpty()) { "No text reaches the tokenizer modes $unreachedModes" }
        return TokenizerAutomaton(
            names = positions.map(::nameOf),
            table = table.toTypedArray(),
            targets =
                positions
                    .filter { at -> embeddedState(at) { it in targets } ?: (at.declared in declaration.targets) }
                    .mapTo(LinkedHashSet(), ::nameOf),
            contexts = positions.mapNotNull { at -> contextOf(at)?.let { nameOf(at) to it } }.toMap(),
        )
    }

    private fun nameOf(at: Position): TokenizerState {
        val mode = if (at.mode == firstMode) "" else "@${at.mode}"
        val outer = listOfNotNull(at.declared, at.kept, at.spelled).joinToString(":") + mode
        return TokenizerState(embeddedState(at) { "$outer+${it.name}" } ?: outer)
    }

    private fun contextOf(at: Position): OutputContext? =
        if (at.embedded != null) {
            embeddedState(at) { contexts[it] }
        } else {
            declaration.contexts.entries.firstOrNull { (_, states) -> at.declared in states }?.key
        }

    // What [read] gives for the embedded state at [at] in the automaton of its language; null without one.
    private fun <T> embeddedState(
        at: Position,
        read: TokenizerAutomaton.(TokenizerState) -> T,
    ): T? = languageOf(at.declared)?.let { language -> at.embedded?.let { language.read(language.names[it]) } }

    private fun languageOf(declared: String): TokenizerAutomaton? =
        declaration.states.getValue(declared).embeds?.let(embedded::getValue)

    private fun next(
        from: Position,
        byte: Int,
    ): Position {
        val state = declaration.states.getValue(from.declared)
        val word = if (state.track == null) from.kept else from.spelled?.takeIf { it in spellable(state, from.kept) }
        val rule =
            state.rules
                .filter { it.ifMode == null || it.ifMode == from.mode }
                .firstOrNull { it.chars.contains(byte) && (it.ifWord == null || word in words.getValue(it.ifWord)) }
        val destination = rule?.next ?: state.otherwise ?: from.declared
        // A rule that sets the mode drops the word that selected it.
        val kept = if (rule?.mode == null) from.kept ?: word else null
        return enter(destination, from.copy(kept = kept, mode = rule?.mode ?: from.mode), byte)
    }

    // The position after [byte]; [from] holds the word and the mode that [destination] takes over. Entering a tracked
    // state starts a new spelling with the entering byte; staying in it extends the old one. The embedded language goes
    // on between two states that embed it and starts anew from any other state.
    private fun enter(
        destination: String,
        from: Position,
        byte: Int,
    ): Position {
        val state = declaration.states.getValue(destination)
        val kept = from.kept.takeIf { state.keep }
        val folded = foldCase(byte.toChar())
        val spelled = if (destination == from.declared) from.spelled?.plus(folded) else folded.toString()
        val language = languageOf(destination)
        val read = if (language === languageOf(from.declared)) from.embedded else null
        return Position(
            declared = destination,
            mode = from.mode,
            kept = kept,
            spelled = spelled?.takeIf { prefix -> spellable(state, kept).any { it.startsWith(prefix) } },
            embedded = language?.run { read?.let { table[it][byte] } ?: START },
        )
    }

    // The words [state] spells: none when it tracks no set, only the word it [kept] when it keeps one, else the set.
    private fun spellable(
        state: StateDecl,
        kept: String?,
    ): Set<String> =
        when {
            state.track == null -> emptySet()
            state.keep -> setOfNotNull(kept)
            else -> words.getValue(state.track)
        }
}
