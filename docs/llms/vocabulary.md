# Vocabulary and Policy

> The two closed declared sets — Vulnerability type entries and Source kind entries — and the Source kind → Vulnerability type entries taint policy.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.phpmodels.SourceKindDecl
import edu.jhu.cobra.commons.phpmodels.SourceKindId
import edu.jhu.cobra.commons.phpmodels.Vocabulary
import edu.jhu.cobra.commons.phpmodels.VulnTypeDecl
import edu.jhu.cobra.commons.phpmodels.VulnTypeId
val source = SourceKindDecl(SourceKindId("remote"), "Remote input")
val vuln = VulnTypeDecl(VulnTypeId("sqli"), "SQL injection")
val vocabulary = Vocabulary(mapOf(vuln.id to vuln), mapOf(source.id to source))
vocabulary.requireSourceKind("remote")
```

## API

- **`Vocabulary(vulnTypes: Map<VulnTypeId, VulnTypeDecl>, sourceKinds: Map<SourceKindId, SourceKindDecl>)`** — Sole authority for what Vulnerability type and Source kind names exist.
- **`Vocabulary.requireVulnType(raw: String): VulnTypeId`** — Normalizes and validates a Vulnerability type name. Raises `VocabularyException` when undeclared.
- **`Vocabulary.requireSourceKind(raw: String): SourceKindId`** — Normalizes and validates a Source kind name. Raises `VocabularyException` when undeclared.
- **`Vocabulary.merge(other: Vocabulary): Vocabulary`** — Union in declaration order; an identical redeclaration is one declaration. Raises `VocabularyException` when a name is declared in both with different descriptions or Tokenizer languages.
- **`Vocabulary.verify(entry: ModelEntry): Unit`** — Checks every Vulnerability type and Source kind the entry's sources, sinks, and sanitizers name is declared. Raises `VocabularyException` otherwise.
- **`Vocabulary.EMPTY`** — The vocabulary declaring nothing; the starting accumulator of a load.
- **`VulnTypeId(raw: String)`** — Creates a lowercase Vulnerability type identifier.
- **`SourceKindId(raw: String)`** — Creates a lowercase Source kind identifier.
- **`VulnTypeDecl(id: VulnTypeId, description: String, tokenizer: TokenizerLanguage? = null)`** — Declares a Vulnerability type with an optional Tokenizer language.
- **`SourceKindDecl(id: SourceKindId, description: String)`** — Declares a Source kind.
- **`TokenizerLanguage`** — Exposes `start: TokenizerState`, `targets: Set<TokenizerState>`, `states: Set<TokenizerState>` and three sets derived from the transitions: `targetEntries`, the targets and the states one byte before one; `scriptElementStates`, the states from which a text without `<` reaches script code; `scriptBlockStates`, those after script code that no text reaches from `start` without passing it. Equality compares declarations.
- **`TokenizerLanguage.step(state: TokenizerState, byte: Int): TokenizerState`** — Reads one byte. A byte outside 0..255 or a state outside `states` raises `IllegalArgumentException`.
- **`TokenizerLanguage.run(state: TokenizerState, text: String): TokenizerState`** — Reads one byte per Latin-1 character. A character above U+00FF or a state outside `states` raises `IllegalArgumentException`.
- **`TokenizerLanguage.context(state: TokenizerState): OutputContext?`** — Returns the Output context that lists the state, or for a state that embeds a language the one that lists the embedded state, or null.
- **`TokenizerLanguage.reachable(from: Set<TokenizerState>, without: Set<Char>): Set<TokenizerState>`** — Returns `from` and the states that a text without the characters of `without` leads to from there. A state outside `states` raises `IllegalArgumentException`.
- **`TokenizerLanguage.stateSets(): TokenizerStateSets`** — Creates a reader that reads a text once for a set of start states. It grows with the texts and is not safe for concurrent use.
- **`TokenizerStateSets.of(states: Collection<TokenizerState>): TokenizerStateSet`** — Returns the set with these members; equal members give the same object. A state outside `states` raises `IllegalArgumentException`.
- **`TokenizerStateSet.run(text: String): TokenizerStateSet`** — Returns the set of the states `TokenizerLanguage.run` gives for the text from each member; its `states: Set<TokenizerState>` lists them. A character above U+00FF raises `IllegalArgumentException`.
- **`OutputContext.of(id: String): OutputContext`** — Accepts `element`, `attribute-double`, `attribute-single`, `attribute-unquoted` and `script`. Other names raise `IllegalArgumentException`.
- **`TokenizerState`** — A state obtained from a language, with `name: String`; consumers cannot construct it.
- **`PolicyRow(sourceKind: SourceKindId, enables: Set<VulnTypeId>)`** — One policy statement.
- **`TaintPolicy(rows: List<PolicyRow>)`** — The folded Source kind → Vulnerability type entries matrix; rows sharing a Source kind accumulate by union.
- **`TaintPolicy.isDangerous(sourceKind: SourceKindId, vulnType: VulnTypeId): Boolean`** — Whether the Source kind enables the Vulnerability type.

## Configuration

- Declare `vulnTypes` and `sourceKinds` as lists of entries with `name` and `description`. A Vulnerability type may add `tokenizer` with required `start` and `states`, optional `targets` (none when a value attacks at any place), optional `words`, optional `contexts` mapping Output context names to untracked states and optional `embedded` mapping names to languages declared with the same keys. Each state belongs to at most one context, and some text must reach it from `start`.
- A state may specify ordered `rules` with `chars`, `next` and optional `ifWord`, a fallback `otherwise`, a Word Set to `track`, `keep: true` to carry the word an earlier state spelled, and the embedded language it `embeds`. A rule with `ifWord: <Word Set>` applies only while the spelled or kept word is in that set.
- Policy document: a list of `{sourceKind, enables}` rows.

## Gotchas

- Identifiers are lowercased at construction; declare and reference names in lowercase.
- A repeated name within a vocabulary section raises `VocabularyException` at load.
- `VocabularyException` extends `IllegalArgumentException`.
- `DocumentSetLoader` verifies every entry it returns; `verify(entry)` serves a consumer that builds entries by hand.
