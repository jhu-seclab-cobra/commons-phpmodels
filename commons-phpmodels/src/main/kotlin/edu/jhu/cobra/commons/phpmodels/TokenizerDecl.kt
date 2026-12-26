package edu.jhu.cobra.commons.phpmodels

// Design: docs/design-tokenizer.md#tokenizerdecl-statedecl-ruledecl

// A declared state, word set, track, mode and embedded language name: lowercase words joined by hyphens. The colon, the
// at sign and the plus sign are reserved for the names of states that carry a word ("name:href"), another mode than the
// first ("name@svg") or an embedded state ("block+code").
private val NAME_PATTERN = Regex("[a-z][a-z0-9-]*")

/**
 * One state rule; the first whose class holds the byte, whose set [ifWord] holds the word of the state and whose
 * [ifMode] is the mode of the state decides. The next state is read in [mode], or in the same mode without one.
 */
internal data class RuleDecl(
    val chars: CharacterClass,
    val next: String,
    val ifWord: String? = null,
    val ifMode: String? = null,
    val mode: String? = null,
)

/**
 * One declared state: ordered [rules], the [otherwise] state (null stays), the word set it [track]s, whether it
 * [keep]s the word an earlier state spelled, and the embedded language it [embeds].
 */
internal data class StateDecl(
    val rules: List<RuleDecl> = emptyList(),
    val otherwise: String? = null,
    val track: String? = null,
    val keep: Boolean = false,
    val embeds: String? = null,
)

/**
 * A tokenizer language as a vocabulary entry writes it, validated at construction (model-tokenizer.md). The languages
 * its states embed are declared in the same form under [embedded]. A text begins in the first of the [modes].
 */
internal data class TokenizerDecl(
    val start: String,
    val targets: Set<String> = emptySet(),
    val words: Map<String, List<String>> = emptyMap(),
    val states: Map<String, StateDecl>,
    val contexts: Map<OutputContext, Set<String>> = emptyMap(),
    val embedded: Map<String, TokenizerDecl> = emptyMap(),
    val modes: List<String> = emptyList(),
) {
    init {
        states.keys.forEach { requireName("state", it) }
        words.keys.forEach { requireName("word set", it) }
        embedded.keys.forEach { requireName("embedded language", it) }
        modes.forEach { requireName("mode", it) }
        words.forEach { (set, members) -> requireWords(set, members) }
        states.forEach { (name, state) -> requireState(name, state) }
        (targets + start + contexts.values.flatten()).forEach { requireUntrackedState(it) }
        requirePlainStates(targets + contexts.values.flatten())
        contexts.values.flatten().groupingBy { it }.eachCount().forEach { (state, count) ->
            require(count == 1) { "Tokenizer state '$state' is listed by more than one output context" }
        }
    }

    private fun requireName(
        kind: String,
        name: String,
    ) = require(NAME_PATTERN.matches(name)) { "Tokenizer $kind name '$name' is not lowercase words joined by hyphens" }

    private fun requireWords(
        set: String,
        members: List<String>,
    ) {
        require(members.isNotEmpty()) { "Tokenizer word set '$set' is empty" }
        for (word in members) {
            require(word.isNotEmpty() && word.all { it.code < BYTE_VALUES }) {
                "Tokenizer word set '$set' holds '$word', which is empty or not a Latin-1 string"
            }
        }
    }

    private fun requireState(
        name: String,
        state: StateDecl,
    ) {
        val sets = state.rules.mapNotNull { it.ifWord }
        (sets + listOfNotNull(state.track)).forEach {
            require(it in words) { "Tokenizer state '$name' names undeclared word set '$it'" }
        }
        state.rules.flatMap { listOfNotNull(it.ifMode, it.mode) }.forEach {
            require(it in modes) { "Tokenizer state '$name' names undeclared mode '$it'" }
        }
        state.embeds?.let { require(it in embedded) { "Tokenizer state '$name' embeds undeclared language '$it'" } }
        val destinations = state.rules.map { it.next } + listOfNotNull(state.otherwise)
        destinations.forEach { require(it in states) { "Tokenizer state '$name' moves to undeclared state '$it'" } }
        require(state.track != null || state.keep || sets.isEmpty()) {
            "Tokenizer state '$name' has an ifWord rule but neither tracks a word set nor keeps a word"
        }
    }

    private fun requireUntrackedState(name: String) {
        val state = states[name]
        require(state != null) { "Tokenizer start, target or context state '$name' is not a declared state" }
        require(state.track == null) { "Tokenizer start, target or context state '$name' is a tracked state" }
    }

    // A state that embeds a language is a target or in a context as its embedded state is.
    private fun requirePlainStates(names: Set<String>) =
        names.forEach {
            require(states.getValue(it).embeds == null) { "Tokenizer target or context state '$it' embeds a language" }
        }
}
