# PHP Models — Tokenizer language Design

The type a vulnerability type's vocabulary entry holds. Semantics:
[model-tokenizer.md](model-tokenizer.md). The entry types and the loader:
[design.md](design.md).

## Design Overview

- **Classes:** `TokenizerLanguage`, `TokenizerState` (value class),
  `TokenizerStateSets`, `TokenizerStateSet` — public; `TokenizerDecl`,
  `StateDecl`, `RuleDecl` (declaration data classes), `TokenizerCompiler` and
  `TokenizerAutomaton` — internal.
- **Relationships:** `VulnTypeDecl` holds an optional `TokenizerLanguage`;
  `TokenizerLanguage` wraps one validated `TokenizerDecl` and the
  `TokenizerAutomaton` that a `TokenizerCompiler` builds from it. The compiler
  holds the automaton of each embedded language. A `TokenizerStateSets` reads the
  automaton of the language that made it and holds each `TokenizerStateSet` it
  gave. Arrows one-way, except that a set refers to the `TokenizerStateSets`
  that finds its successors.
- **Dependency roles:** Data holder: `TokenizerDecl` and its parts,
  `TokenizerAutomaton`. Compiler: `TokenizerCompiler`. Value type:
  `TokenizerLanguage`, built only by the decoder. Cache:
  `TokenizerStateSets`.

## Class / Type Specifications

### TokenizerLanguage

Code: `TokenizerLanguage.kt`

**Responsibility:** The language as a consumer sees it: a start state, target
states, every state, and the transition function over bytes and strings.

**State/Fields:** `start: TokenizerState`, `targets: Set<TokenizerState>`,
`states: Set<TokenizerState>` (every state some text reaches).
Three further state sets follow from the transitions and the output contexts.
Each is computed at its first read and kept, so its readers share it.
- `targetEntries` — the targets and the states one byte before one.
- `scriptElementStates` — the states from which a text without `<` reaches script code, from the `<` of the start tag on.
- `scriptBlockStates` — the states that follow script code and that no text reaches from the start state without passing script code.

**Methods:**
- `fun step(state: TokenizerState, byte: Int): TokenizerState` — returns the next state for one byte.
- `fun run(state: TokenizerState, text: String): TokenizerState` — reads one byte per Latin-1 character from the supplied state.
- `fun context(state: TokenizerState): OutputContext?` — the output context whose list holds the state, or null.
- `fun reachable(from: Set<TokenizerState>, without: Set<Char>): Set<TokenizerState>` — `from` and the states that a text without the characters of `without` leads to from there.
- `fun stateSets(): TokenizerStateSets` — a new reader of sets of states, for one caller.

**Equality:** by declaration, so the merge of two vocabularies compares the
languages as written.

**Creation:** the decoder builds it from the `tokenizer` mapping of a
vulnerability type entry; no other public constructor exists.

### TokenizerState

**Responsibility:** `TokenizerState` wraps a state name in a value class. Its constructor is internal. Public callers obtain states from a Tokenizer language.

### TokenizerStateSets, TokenizerStateSet

Code: `TokenizerStateSet.kt`

**Responsibility:** Read a text that can start in several states once for all of
them, with one lookup per byte
([Reading From a Set of States](spec-tokenizer.md#algorithm-reading-from-a-set-of-states)).
A `TokenizerStateSets` numbers the sets its texts reached and keeps the numbers
of their successors in one array for all sets, so that a byte of a known set
costs one array read. It grows with the texts and is not safe for concurrent
use, so a caller takes a new one per unit of work instead of sharing one per
language.

**Methods:**
- `TokenizerStateSets.of(states: Collection<TokenizerState>): TokenizerStateSet` — the set with these members; equal members give the same object.
- `TokenizerStateSet.states: Set<TokenizerState>` — the members.
- `TokenizerStateSet.run(text: String): TokenizerStateSet` — the states `TokenizerLanguage.run` gives for the text from each member.

### TokenizerDecl, StateDecl, RuleDecl

Code: `TokenizerDecl.kt`

**Responsibility:** The declaration as written: `start`, `targets`, `words`
(word set name to words), `states` (name to `StateDecl`), `contexts`
(`OutputContext` to the state names it holds, empty by default), `embedded`
(name to the `TokenizerDecl` of an [Embedded language](glossary/glossary-vocabulary.md#embedded-language),
empty by default) and `modes` (the names of the [Tokenizer modes](glossary/glossary-vocabulary.md#tokenizer-mode)
in order, empty by default); a `StateDecl` holds ordered `rules`, an `otherwise`
name, a `track` word set name, the flag `keep` and an `embeds` language name; a
`RuleDecl` holds the `chars` class, the `next` state name, the `ifWord` word set
name, the `ifMode` it applies in and the `mode` it sets.

**Validation (`init` of `TokenizerDecl`):** the invariants of
[model-tokenizer.md](model-tokenizer.md) Invariants that the declaration alone
decides; the message names the offending state, word set, word or mode.
`TokenizerCompiler` checks that some text reaches each declared state and each
mode, and `TokenizerAutomaton` that each state has its own name.

### TokenizerCompiler

Code: `TokenizerCompiler.kt`

**Responsibility:** Compile a `TokenizerDecl` into the `TokenizerAutomaton` over
the states some text reaches. A declared state with each word it keeps, each
prefix it has spelled, each mode and each state of the language it embeds is a
state of its own, so the automaton needs no word buffer and no mode beside the
state. The automaton of an embedded language
supplies the moves of the embedded state.

[Transition Table Construction](spec-tokenizer.md#algorithm-transition-table-construction) specifies rule selection and construction cost.

### TokenizerAutomaton

Code: `TokenizerAutomaton.kt`

**Responsibility:** Hold the states by number, the total transition table over
them, the target states and the output context of each state, read a byte or a
text from a state, and find the states a text without given characters reaches.
The distinct successors of each state without those characters are computed once
per automaton and character set.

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
            - {chars: '[=]', next: url-before-value, ifWord: url-attribute}
            - {chars: '[=]', next: before-value}
```

An excerpt of `xss`, where `tag` still knows the element after the attributes, a
script block is read with the states of JavaScript, and an `<svg>` tag sets the
mode in which `tag-open` leads to a state that opens no script block:

```yaml
      words:
        script-element: [script]
        svg-element: [svg]
        known-element: [script, svg]
      modes: [html, svg]
      embedded:
        javascript:
          start: code
          contexts:
            script: [code]
          states:
            code: {rules: [...]}
      states:
        tag-open:
          rules:
            - {chars: '[A-Za-z]', next: svg-tag-name, ifMode: svg}
            - {chars: '[A-Za-z]', next: tag-name}
        tag-name:
          track: known-element
          rules:
            - {chars: '[>]', next: text, ifWord: svg-element, mode: svg}
        tag:
          keep: true
          rules:
            - {chars: '[>]', next: script-data, ifWord: script-element}
            - {chars: '[>]', next: text}
        script-data:
          embeds: javascript
```

`sourceKinds` entries carry no `tokenizer` key; the strict decoder rejects it.

## Exception / Error Types

- `TokenizerDecl`, `TokenizerCompiler` and `TokenizerAutomaton` raise `IllegalArgumentException` for a violation of the [state and word constraints](model-tokenizer.md#invariants).
- `step`, `run`, `reachable` and `TokenizerStateSets.of` raise `IllegalArgumentException` for a state outside `states`. The same error applies to a byte outside 0..255 in `step` or a character above U+00FF in `run` of a state or a set.
- `Vocabulary.merge` raises `VocabularyException` for conflicting declarations of the same Vulnerability type, including unequal Tokenizer languages.

## Caller Examples

```kotlin
val language = requireNotNull(set.vocabulary.vulnTypes.getValue(type).tokenizer)
val destination = language.run(language.start, "<a href=\"")
val isTarget = destination in language.targets
```

`set` is the result of `DocumentSetLoader.load`; `type` is a declared `VulnTypeId`.

## Open Gaps

- **Declared names.** The model says “A state, word set, track and embedded language name is lowercase words joined by hyphens.” `NAME_PATTERN` in `TokenizerDecl.kt` checks state and word set keys against `[a-z][a-z0-9-]*`, which admits `a1`. Which spellings should the declaration accept?
