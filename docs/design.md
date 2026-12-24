# PHP Models — Type Model Design

The assertion-axis types: vocabulary, policy, the decoder, and the
single-document loaders. The sectioned model body:
[design-bodies.md](design-bodies.md). Subjects, ports, and propagations:
[design-subjects.md](design-subjects.md).
The entry form: [design-entries.md](design-entries.md). Conditions:
[design-conditions.md](design-conditions.md). Signatures:
[design-declarations.md](design-declarations.md). Tokenizer language:
[design-tokenizer.md](design-tokenizer.md). Document Set instances and
Vocabulary Mapping: [design-sets.md](design-sets.md).

## Design Overview

- **Classes:** `VulnTypeId`, `SourceKindId` (value classes), `VulnTypeDecl`,
  `SourceKindDecl`, `Vocabulary`, `PolicyRow`, `TaintPolicy`, `ModelYaml`,
  `VocabularyLoader`, `PolicyLoader`, `ModelLoader` (the last four internal
  objects); the body types: [design-bodies.md](design-bodies.md)
- **Sealed hierarchies:** `ModelSubject` and `Port` — specified in
  [design-subjects.md](design-subjects.md)
- **Relationships:** `Vocabulary` contains the declarations;
  `TaintPolicy` is built from `PolicyRow`s; the three loaders decode
  through `ModelYaml`. All arrows one-way into the data types.
- **Exceptions:** Duplicate names within a Vocabulary section raise `VocabularyException`. `ModelLoader` rejects duplicate entry keys and `DocumentSetLoader` reports the failure as `DocumentSetException`. See [load errors](#exception--error-types).
- **Dependency roles:** Data holders: all model types. Decoder: `ModelYaml`.
  Single-document loaders: `VocabularyLoader`, `PolicyLoader`,
  `ModelLoader`, composed by `DocumentSetLoader`
  ([design-sets.md](design-sets.md)). Consumers live outside this library.

Package `edu.jhu.cobra.commons.phpmodels`, single module, `explicitApi()`.
Every model type is public — exposing them is the library's purpose.
`ModelYaml` and the single-document loaders are internal: no Jackson type
crosses the public API, so Jackson stays an `implementation` dependency,
and the set is the only unit a consumer loads. Dependencies: Jackson
(`jackson-dataformat-yaml`, `jackson-module-kotlin`) as `implementation`;
commons-value as `api`, for the scalars a condition compares
([design-conditions.md](design-conditions.md)). No dependency on any
analyzer.

## Class / Type Specifications

### VulnTypeId, SourceKindId

**Responsibility:** Lowercased value-class identifiers for Vulnerability type and Source kind. Equality compares the normalized name; the token constructor does not establish Vocabulary membership. Decode from the bare scalar.

### VulnTypeDecl, SourceKindDecl

**Responsibility:** One declared vocabulary entry: normalized identity plus a
human description that self-documents the file and enriches the
undeclared-reference error message. `VulnTypeDecl` holds an optional
`tokenizer: TokenizerLanguage?` ([design-tokenizer.md](design-tokenizer.md));
`SourceKindDecl` carries no Tokenizer language.

### Vocabulary

Code: `Vocabulary.kt`

**Responsibility:** The two closed declared sets. Sole authority for what
Vulnerability type and Source kind names exist.

**State/Fields:** `vulnTypes: Map<VulnTypeId, VulnTypeDecl>`,
`sourceKinds: Map<SourceKindId, SourceKindDecl>`.

**Methods:**
- `fun requireVulnType(raw: String): VulnTypeId` — normalizes and validates;
  `VocabularyException` when undeclared.
- `fun requireSourceKind(raw: String): SourceKindId` — same for Source kind entries.

### PolicyRow, TaintPolicy

Code: `TaintPolicy.kt`

**Responsibility:** `PolicyRow` — one statement: a Source kind and the
Vulnerability type entries it enables. `TaintPolicy` — the folded Source kind →
Vulnerability type entries matrix; rows sharing a Source kind accumulate by union.

**Validation (`init`):** Each `PolicyRow` requires a nonempty `enables` set.

**Methods:** `TaintPolicy.isDangerous(sourceKind, vulnType): Boolean`.

### ModelYaml (internal)

Code: `ModelYaml.kt`

**Responsibility:** The one YAML decoder every document of the format passes
through, so the strictness is declared once: `FAIL_ON_UNKNOWN_PROPERTIES`,
`ACCEPT_CASE_INSENSITIVE_ENUMS`, and `STRICT_DUPLICATE_DETECTION` (a doubled
key never decodes last-wins) on a Kotlin-module mapper
([impl.md](impl.md)). Decodes one document per stream: after the root value
binds, the parser must be exhausted, so a second `---` document is a load
failure, never a silent drop. Reads the stream as UTF-8 and rejects any
YAML alias before decoding — Jackson substitutes a scalar alias with its
anchor's name, not the anchored value ([impl.md](impl.md)), so an alias
would corrupt silently. Wraps every `JsonProcessingException` in
`IllegalArgumentException` with the underlying reason. Internal, so no
Jackson type crosses the API.

### VocabularyLoader, PolicyLoader, ModelLoader (internal)

Code: `VocabularyLoader.kt`, `PolicyLoader.kt`, `ModelLoader.kt`

**Responsibility:** One decoder per document kind, each reading an
`InputStream` the set loader opens. Internal: a consumer loads a set, never
a single document, so the set loader is the only place these run.

**Methods:**
- `VocabularyLoader.load(input): Vocabulary` — normalizes names and retains a Vulnerability type's Tokenizer language; a repeated
  name within a section is a `VocabularyException` (one of the two
  declarations would be lost).
- `PolicyLoader.load(input, vocabulary): List<PolicyRow>` — validates every
  row tag against the supplied vocabulary.
- `ModelLoader.load(input): List<ModelEntry>` — decodes one model document's
  entries ([design-entries.md](design-entries.md)); construction-time
  validation runs during the decode; two entries sharing subject and
  condition are rejected (`IllegalArgumentException` naming the subject).
  Vocabulary verification of the entries' Source kind and Vulnerability type references runs in the set loader, which owns the cross-document load order.

## Exception / Error Types

- A load can raise `VocabularyException` for duplicate declarations, conflicting
  redeclarations, undeclared references or invalid mapping references.
  Direct calls to [Vocabulary operations](llms/vocabulary.md#api) can raise
  the same exception when a lookup or verification finds an undeclared
  name or a merge finds conflicting declarations.
- `VocabularyException` and `DocumentSetException` extend `IllegalArgumentException`,
  so callers can catch format failures at the [load boundary](impl.md#design-specific).

Domain semantics: [model.md](model.md). The entry form:
[design-entries.md](design-entries.md).
