package edu.jhu.cobra.commons.phpmodels

// Design: docs/design-tokenizer.md#tokenizerdecl-statedecl-ruledecl

// A declared state, word-set and track name: lowercase words joined by hyphens. The colon is reserved
// for the state names of a tracked word prefix ("name:href"), so no declared name can collide with one.
private val NAME_PATTERN = Regex("[a-z][a-z0-9-]*")

/** One state rule; the first whose class and word condition ([ifWord]: a whole word is spelled) hold decides. */
internal data class RuleDecl(
    val chars: CharacterClass,
    val next: String,
    val ifWord: Boolean = false,
)

/** One declared state: ordered [rules], the [otherwise] state (null stays) and the [track] word set. */
internal data class StateDecl(
    val rules: List<RuleDecl> = emptyList(),
    val otherwise: String? = null,
    val track: String? = null,
)

/** A tokenizer language as a vocabulary entry writes it, validated at construction (model-tokenizer.md). */
internal data class TokenizerDecl(
    val start: String,
    val targets: Set<String>,
    val words: Map<String, List<String>> = emptyMap(),
    val states: Map<String, StateDecl>,
    val contexts: Map<OutputContext, Set<String>> = emptyMap(),
) {
    init {
        states.keys.forEach { requireName("state", it) }
        words.keys.forEach { requireName("word set", it) }
        words.forEach { (set, members) -> requireWords(set, members) }
        states.forEach { (name, state) -> requireState(name, state) }
        require(targets.isNotEmpty()) { "Tokenizer declares no target state" }
        (targets + start + contexts.values.flatten()).forEach { requireUntrackedState(it) }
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
        state.track?.let { require(it in words) { "Tokenizer state '$name' tracks undeclared word set '$it'" } }
        val destinations = state.rules.map { it.next } + listOfNotNull(state.otherwise)
        destinations.forEach { require(it in states) { "Tokenizer state '$name' moves to undeclared state '$it'" } }
        require(state.track != null || state.rules.none { it.ifWord }) {
            "Tokenizer state '$name' has an ifWord rule but tracks no word set"
        }
    }

    private fun requireUntrackedState(name: String) {
        val state = states[name]
        require(state != null) { "Tokenizer start, target or context state '$name' is not a declared state" }
        require(state.track == null) { "Tokenizer start, target or context state '$name' is a tracked state" }
    }
}
