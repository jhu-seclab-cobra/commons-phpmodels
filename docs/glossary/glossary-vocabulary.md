# Glossary — Vocabulary

The taint vocabulary: the named kinds of untrusted input, the named categories of vulnerability, and the policy that relates them.

---

## Taint Vocabulary

### Source kind
- **Definition:** A declared kind of untrusted input, identified by its lowercased name, that travels with a value along data flow.
- **Example:** `name: remote` → Source kind `remote`.
- **Source:** `Vocabulary.kt` `SourceKindId`, `SourceKindDecl`

### Vulnerability type
- **Definition:** A declared category of vulnerability a sink is sensitive to, identified by its lowercased name.
- **Example:** `name: sqli` → Vulnerability type `sqli`.
- **Source:** `Vocabulary.kt` `VulnTypeId`, `VulnTypeDecl`

### Vocabulary
- **Definition:** The two closed declared sets, of every Source kind and of every Vulnerability type, to which every name a model or policy row uses must belong.
- **Example:** a document declaring `remote` and `sqli` → a Vocabulary containing those two declarations.
- **Source:** `Vocabulary.kt` `Vocabulary`

### Policy
- **Definition:** The global relation from each Source kind to the Vulnerability type entries it can trigger, accumulated by union over the rows that share a Source kind.
- **Example:** `sourceKind: remote, enables: [sqli]` → a Policy relating remote input to SQL injection.
- **Source:** `TaintPolicy.kt` `TaintPolicy`, `PolicyRow`

## Tokenizer

### Tokenizer language
- **Definition:** The deterministic byte transition function declared by a Vulnerability type to recognize the position that its sinks attack in their output text, or the output context of a value there.
- **Example:** A language whose text state moves to a tag state on `<` → the state after reading `<` is the tag state.
- **Source:** `TokenizerLanguage.kt` `TokenizerLanguage`; `TokenizerDecl.kt` `TokenizerDecl`; `TokenizerCompiler.kt` `TokenizerCompiler`; `TokenizerAutomaton.kt` `TokenizerAutomaton`

### Tokenizer mode
- **Definition:** One of the named parts of a text between which a Tokenizer language moves and in which some of its rules differ.
- **Example:** `modes: [html, svg]` → the text after `<svg>` is read in `svg`, where a `<title>` tag starts no text without tags.
- **Source:** `TokenizerDecl.kt` `TokenizerDecl` field `modes`, `RuleDecl` fields `ifMode` and `mode`

### Tokenizer state
- **Definition:** One named position of a Tokenizer language: a declared state with the ASCII-case-folded word it keeps, the word prefix it has spelled, the Tokenizer mode it is read in and the state of the language it embeds.
- **Example:** A state `attribute-name` tracking `href` → `attribute-name:hre` after reading `hre` since entry; a state `script-data` embedding JavaScript → `script-data+double` inside a double-quoted string.
- **Source:** `TokenizerLanguage.kt` `TokenizerState`

### Embedded language
- **Definition:** A language declared inside a Tokenizer language and read beside it from the state that starts to embed it to the state that no longer does.
- **Example:** `embeds: javascript` on the states of a script block → each byte of the block moves the HTML state and the JavaScript state.
- **Source:** `TokenizerDecl.kt` `TokenizerDecl` field `embedded`, `StateDecl` field `embeds`

### Start State
- **Definition:** The untracked Tokenizer state in which reading begins.
- **Example:** `start: text` → reading begins in `text`.
- **Source:** `TokenizerDecl.kt` `TokenizerDecl` field `start`

### Target States
- **Definition:** The set of untracked Tokenizer states that identify the position a Tokenizer language recognizes; empty when a value attacks at any place of the text.
- **Example:** `targets: [text]` → the language recognizes the position when it reaches `text`.
- **Source:** `TokenizerDecl.kt` `TokenizerDecl` field `targets`

### Rule
- **Definition:** A transition that selects a destination for a byte class, may require the word of the state to be in a Word Set or a Tokenizer mode, and may set the mode.
- **Example:** `{chars: "<", next: tag}` → reading `<` selects `tag`.
- **Source:** `TokenizerDecl.kt` `RuleDecl`

### Word Set
- **Definition:** A named list of words that a tracked Tokenizer state recognizes after ASCII case folding.
- **Example:** `words: {attributes: [href]}` → the Word Set `attributes` includes `href`.
- **Source:** `TokenizerDecl.kt` `TokenizerDecl` field `words`, `StateDecl` fields `track` and `keep`, `RuleDecl` field `ifWord`

## HTML output

### Output context
- **Definition:** An HTML position in which a result sanitizer applies.
- **Example:** `contexts: {attribute-double: [value-double]}` → a value written at state `value-double` lies in a double-quoted attribute value; `contexts: [element]` on `strip_tags` → its result is neutralized for `xss` only in element content.
- **Source:** `OutputContext.kt` `OutputContext`; `TokenizerLanguage.kt` `context`; `SanitizerDecl.kt` `contexts`

| Member | Definition | Reference | Literature | Tools |
|--------|------------|-----------|------------|-------|
| `ELEMENT` | The value appears in element content. | none | none | none |
| `ATTRIBUTE_DOUBLE` | The value appears in a double-quoted attribute or script string literal. | none | none | none |
| `ATTRIBUTE_SINGLE` | The value appears in a single-quoted attribute or script string literal. | none | none | none |
| `ATTRIBUTE_UNQUOTED` | The value appears in an unquoted attribute. | none | none | none |
| `SCRIPT` | The value appears in a script block, the text between a `<script>` start tag and its end tag, outside a string literal in quotes. | none | none | none |
