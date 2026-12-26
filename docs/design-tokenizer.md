# PHP Models — Tokenizer language Design

The type a vulnerability type's vocabulary entry holds. Semantics:
[model-tokenizer.md](model-tokenizer.md). The entry types and the loader:
[design.md](design.md).

## Design Overview

- **Classes:** `TokenizerLanguage`, `TokenizerState` (value class) — public;
  `TokenizerDecl`, `StateDecl`, `RuleDecl` (declaration data classes) and
  `TokenizerAutomaton` — internal.
- **Relationships:** `VulnTypeDecl` holds an optional `TokenizerLanguage`;
  `TokenizerLanguage` wraps one validated `TokenizerDecl` and the
  `TokenizerAutomaton` compiled from it. Arrows one-way.
- **Dependency roles:** Data holder: `TokenizerDecl` and its parts. Compiler:
  `TokenizerAutomaton`. Value type: `TokenizerLanguage`, built only by the
  decoder.

## Class / Type Specifications

### TokenizerLanguage

Code: `TokenizerLanguage.kt`

**Responsibility:** The language as a consumer sees it: a start state, target
states, every state, and the transition function over bytes and strings.

**State/Fields:** `start: TokenizerState`, `targets: Set<TokenizerState>`,
`states: Set<TokenizerState>` (every plain state and every tracked prefix).
Three further state sets follow from the transitions and the output contexts.
Each is computed at its first read and kept, so its readers share it.
- `targetEntries` — the targets and the states one byte before one.
- `scriptElementStates` — the states from which a text without `<` reaches script code, from the `<` of the start tag on.
- `scriptBlockStates` — the states that follow script code and that no text reaches from the start state without passing script code.

**Methods:**
- `fun step(state: TokenizerState, byte: Int): TokenizerState` — returns the next state for one byte.
- `fun run(state: TokenizerState, text: String): TokenizerState` — reads one byte per Latin-1 character from the supplied state.
- `fun context(state: TokenizerState): OutputContext?` — the output context whose list holds the state, or null.

**Equality:** by declaration, so the merge of two vocabularies compares the
languages as written.

**Creation:** the decoder builds it from the `tokenizer` mapping of a
vulnerability type entry; no other public constructor exists.

### TokenizerState

**Responsibility:** `TokenizerState` wraps a state name in a value class. Its constructor is internal. Public callers obtain states from a Tokenizer language.

### TokenizerDecl, StateDecl, RuleDecl

Code: `TokenizerDecl.kt`

**Responsibility:** The declaration as written: `start`, `targets`, `words`
(word set name to words), `states` (name to `StateDecl`) and `contexts`
(`OutputContext` to the state names it holds, empty by default); a `StateDecl`
holds ordered `rules`, an `otherwise` name and a `track` word set name; a
`RuleDecl` holds the `chars` class, the `next` state name and `ifWord`.

**Validation (`init` of `TokenizerDecl`):** every invariant of
[model-tokenizer.md](model-tokenizer.md) Invariants; the message names the
offending state, word set or word.

### TokenizerAutomaton

Code: `TokenizerAutomaton.kt`

**Responsibility:** Compile a `TokenizerDecl` into a total transition table.
A tracked state expands into one position per prefix of its words, so the
table is a plain deterministic automaton with no word buffer.

[Transition table construction](spec-tokenizer.md) specifies rule selection and construction cost.

## Vocabulary Entry Wire Shape

This excerpt omits the remaining state declarations and rules.

```yaml
vulnTypes:
  - name: schemei
    description: ...
    tokenizer:
      start: text
      targets: [url-before-value, url-bare-scheme, url-double-start]
      words:
        url-attribute: [href, src]
      states:
        text:
          rules:
            - {chars: '[<]', next: tag-open}
        attribute-name:
          track: url-attribute
          rules:
            - {chars: '[=]', next: url-before-value, ifWord: true}
            - {chars: '[=]', next: before-value}
```

`sourceKinds` entries carry no `tokenizer` key; the strict decoder rejects it.

## Exception / Error Types

- `TokenizerDecl` raises `IllegalArgumentException` for a violation of the [state and word constraints](model-tokenizer.md#invariants).
- Both `step` and `run` raise `IllegalArgumentException` for a state outside `states`. The same error applies to a byte outside 0..255 in `step` or a character above U+00FF in `run`.
- `Vocabulary.merge` raises `VocabularyException` for conflicting declarations of the same Vulnerability type, including unequal Tokenizer languages.

## Caller Examples

```kotlin
val language = requireNotNull(set.vocabulary.vulnTypes.getValue(type).tokenizer)
val destination = language.run(language.start, "<a href=\"")
val isTarget = destination in language.targets
```

`set` is the result of `DocumentSetLoader.load`; `type` is a declared `VulnTypeId`.

## Open Gaps

- **Declared names.** The model says “A state, word set and track name is lowercase words joined by hyphens.” `TokenizerDecl.kt:7,32-33` checks state and word set keys against `[a-z][a-z0-9-]*`, which admits `a1`. Which spellings should the declaration accept?
