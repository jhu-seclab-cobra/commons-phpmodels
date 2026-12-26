# PHP Models — Tokenizer language

Domain semantics of the lexical language a vulnerability type may declare.
Base entities — Vulnerability type, Vocabulary: [model.md](model.md).

## Entities

- **[Tokenizer language](glossary/glossary-vocabulary.md#tokenizer-language)** — The deterministic lexical language of the text a
  value of one vulnerability type is written into: for cross-site scripting,
  an HTML document; for link injection, the same document seen at the
  position of a URL. Existence condition: declared on the vocabulary entry of
  a vulnerability type. Identity is the declaration. A vulnerability type
  declares at most one, so every sink of the type reads the same language.
- **[Tokenizer state](glossary/glossary-vocabulary.md#tokenizer-state)** — One declared state with what it has read. A
  *tracked* state carries the lowercased prefix of a word spelled since the
  state was entered, a state that *keeps* a word carries the word an earlier
  state spelled, and a state that *embeds* a language carries the state of that
  language. Every state carries the mode it is read in. Each combination that
  some text reaches is its own state, written `name:kept:prefix@mode+embedded`
  without the parts it does not carry and without the mode a text begins in.
  Identity is the state name.
- **[Tokenizer mode](glossary/glossary-vocabulary.md#tokenizer-mode)** — A part of the text in which the same declared states
  have partly other rules, such as the content of an `<svg>` element, where the
  text of a `<title>` element holds tags. A language lists its modes, and a text
  begins in the first one; a language that lists none has no mode. The mode
  changes only by a rule that sets it.
- **[Embedded language](glossary/glossary-vocabulary.md#embedded-language)** — A language declared inside another
  one for content with its own lexical rules, such as JavaScript in a script
  block. It is declared like a Tokenizer language and has a name in the language
  that holds it.
- **[Start State](glossary/glossary-vocabulary.md#start-state)** — The state a text begins in.
- **[Target States](glossary/glossary-vocabulary.md#target-states)** — The states at which a value written into the text lands
  in the position the vulnerability type attacks. A language whose attacked
  position is reached through several quoting forms has one target state per
  form; a language declares none when a value attacks at any place of the text.
- **[Rule](glossary/glossary-vocabulary.md#rule)** — A byte class and a next state, optionally conditioned on the
  word of the state and on the mode. A rule can also set the mode. A state holds
  an ordered list of rules and an optional *otherwise* state for a byte no rule
  matches; absent *otherwise*, an unmatched byte keeps the state.
- **[Word Set](glossary/glossary-vocabulary.md#word-set)** — A named list of words a tracked state matches, ignoring
  ASCII case. The word of a tracked state is the spelling since entry once it is
  a whole word of the set; the word of another state is the one it keeps. A rule
  with an *if-word* set applies only while the word of the state is in that set,
  and a rule with an *if-mode* applies only in that mode.
- **[Output context](glossary/glossary-vocabulary.md#output-context)** — The
  place in an HTML document a value is written into, as far as an encoding
  sanitizer depends on it: element content, an attribute value or a script
  string literal in double or in single quotes, an unquoted attribute value, or
  script code. A language lists the untracked states each context holds; a state
  it lists in no context names no context. A state that embeds a language lies in
  the context of the embedded state, and is a target when that state is one.

## Relations

| From | To | Relation | Cardinality | Meaning |
|------|----|----------|-------------|---------|
| Vulnerability type | Tokenizer language | declares | 1:0..1 | The language of the text a value of the type is written into |
| Source kind | Tokenizer language | never declares | 1:0 | A source kind has no written-into text |
| Tokenizer language | Tokenizer state | has | 1:N | Every state that some text reaches from the Start State |
| Tokenizer language | Embedded language | declares | 1:0..N | The languages its states can embed |
| Tokenizer state | Tokenizer state | moves to, on a byte | N:1 | Total: every state has exactly one next state for each of the 256 byte values |
| Tokenizer language | Target States | marks | 1:0..N | A subset of the untracked states, empty when a value attacks at any place |
| Tokenizer state | Output context | lies in | N:0..1 | The context a value written at the state is read in |
| Sanitizers element | Output context | lists | M:N | The contexts where the result element neutralizes its types; none listed leaves the contexts to the reader of the element |

## State Model

### Reading One Byte

| Step | Condition | Result |
|------|-----------|--------|
| 1 | a rule of the state matches the byte; with an *if-word* set, the word of the state is in that set; with an *if-mode*, the state is read in that mode | the rule's next state, in rule order |
| 2 | no rule applies and the state declares *otherwise* | the *otherwise* state |
| 3 | no rule applies and no *otherwise* | the same state |

- Entering a tracked state from another state starts the spelling with the
  entering byte. Staying in a tracked state extends the spelling by the byte.
  A spelling that is no prefix of any word of the set is dropped, and the state
  spells nothing until it is entered again.
- A state that keeps a word takes over the word the state before it keeps, or
  else the word of that state. A state that keeps a word and tracks a word set
  spells the kept word only.
- The next state is read in the mode the rule sets, or else in the mode of the
  state before it. A rule that sets the mode drops the word, so the next state
  keeps none: the word selected the mode.
- A move into a state that embeds a language from one that does not starts the
  embedded language at its Start State. A move between two states that embed the
  same language also reads the byte in it. A move to another state ends it.
- A text is read as a string of bytes, one per Latin-1 character.

## Invariants

- A state, word set, track, mode and embedded language name is lowercase words
  joined by hyphens. The colon, the at sign and the plus sign are reserved for
  the names of states that carry a word, another mode than the first or an
  embedded state, and no two states have one name.
- Every rule destination, *otherwise* state, track name, *if-word* set, mode of a
  rule, embedded language, start and target names a declared item.
- Some text reaches each declared state and each mode from the Start State.
- The start state, every target state and every state an output context
  lists are untracked. Two output contexts list no common state. No target
  state and no state an output context lists embeds a language. A target state
  and an output context hold in every mode.
- A rule with an *if-word* set sits in a state that is tracked or keeps a word.
- A word set is non-empty, and each of its words is non-empty and a Latin-1
  string.
- Two declarations of one vulnerability type across document sets are one
  declaration only when their languages are equal; a differing or missing
  language is a conflicting redeclaration.

## Boundaries

- What a consumer does with the language — which states a tainted value may
  land in, how a text with an unknown part is expanded — is the consumer's
  algorithm, not the format's. The format fixes only the transition function.
- Content with its own lexical rules, such as a script block inside a document,
  is read only as far as the declaration gives it states of its own or embeds a
  language for it; any other content reads as the surrounding language reads it.
- The surrounding language alone decides where an embedded one starts and ends.
  An embedded state changes no move of the surrounding language.
