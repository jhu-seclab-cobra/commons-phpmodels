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
- **[Tokenizer state](glossary/glossary-vocabulary.md#tokenizer-state)** — One state of the language. A *tracked* state also
  carries the lowercased prefix of a word spelled since the state was
  entered; each prefix is its own state, written `name:prefix`. Identity is
  the state name.
- **[Start State](glossary/glossary-vocabulary.md#start-state)** — The state a text begins in.
- **[Target States](glossary/glossary-vocabulary.md#target-states)** — The states at which a value written into the text lands
  in the position the vulnerability type attacks. A language whose attacked
  position is reached through several quoting forms has one target state per
  form; a language declares none when a value attacks at any place of the text.
- **[Rule](glossary/glossary-vocabulary.md#rule)** — A byte class and a next state, optionally conditioned on a
  complete word. A state holds an ordered list of rules and an optional
  *otherwise* state for a byte no rule matches; absent *otherwise*, an
  unmatched byte keeps the state.
- **[Word Set](glossary/glossary-vocabulary.md#word-set)** — A named list of words a tracked state matches, ignoring
  ASCII case. A rule marked *if-word* applies only while the spelling since
  entry is a whole word of the set.
- **[Output context](glossary/glossary-vocabulary.md#output-context)** — The
  place in an HTML document a value is written into, as far as an encoding
  sanitizer depends on it: element content, an attribute value or a script
  string literal in double or in single quotes, an unquoted attribute value, or
  script code. A language lists the untracked states each context holds; a state
  it lists in no context names no context.

## Relations

| From | To | Relation | Cardinality | Meaning |
|------|----|----------|-------------|---------|
| Vulnerability type | Tokenizer language | declares | 1:0..1 | The language of the text a value of the type is written into |
| Source kind | Tokenizer language | never declares | 1:0 | A source kind has no written-into text |
| Tokenizer language | Tokenizer state | has | 1:N | Every declared state, with a tracked state expanded to one state per word prefix |
| Tokenizer state | Tokenizer state | moves to, on a byte | N:1 | Total: every state has exactly one next state for each of the 256 byte values |
| Tokenizer language | Target States | marks | 1:0..N | A subset of the untracked states, empty when a value attacks at any place |
| Tokenizer state | Output context | lies in | N:0..1 | The context a value written at the state is read in |
| Sanitizers element | Output context | lists | M:N | The contexts where the result element neutralizes its types; none listed leaves the contexts to the reader of the element |

## State Model

### Reading One Byte

| Step | Condition | Result |
|------|-----------|--------|
| 1 | a rule of the state matches the byte and, for an *if-word* rule, the spelling is a whole word | the rule's next state, in rule order |
| 2 | no rule applies and the state declares *otherwise* | the *otherwise* state |
| 3 | no rule applies and no *otherwise* | the same state |

- Entering a tracked state from another state starts the spelling with the
  entering byte. Staying in a tracked state extends the spelling by the byte.
  A spelling that is no prefix of any word of the set drops to the plain
  state name and stays there until the state is entered again.
- A text is read as a string of bytes, one per Latin-1 character.

## Invariants

- A state, word set and track name is lowercase words joined by hyphens. The
  colon is reserved for tracked prefixes, so no declared name collides with one.
- Every rule destination, *otherwise* state, track name, start and target
  names a declared item.
- The start state, every target state and every state an output context
  lists are untracked. Two output contexts list no common state.
- A rule marked *if-word* sits in a tracked state.
- A word set is non-empty, and each of its words is non-empty and a Latin-1
  string.
- Two declarations of one vulnerability type across document sets are one
  declaration only when their languages are equal; a differing or missing
  language is a conflicting redeclaration.

## Boundaries

- What a consumer does with the language — which states a tainted value may
  land in, how a text with an unknown part is expanded — is the consumer's
  algorithm, not the format's. The format fixes only the transition function.
- The format has no nesting. Content with its own lexical rules, such as a
  script block inside a document, is read only as far as the declaration gives
  it states of its own; any other content reads as the surrounding language
  reads it.
