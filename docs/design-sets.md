# PHP Models — Document Set Design

The types loading one Document Set and translating its names. Semantics: [model-sets.md](model-sets.md). Base loaders and vocabulary types: [design.md](design.md).

## Design Overview

- **Classes:** `DocumentSet`, `Document`, `DocumentSetLoader` (object), `VocabularyMapping`, `VocabularyMappingLoader` (object), `SetProvenance`, `Verification` (enum), `Precedence`, `ProvenanceLoader` (internal object)
- **Abstract:** `ResourceOpener` (`fun interface`; implemented by callers over classpath, file system, or archive)
- **Relationships:** `DocumentSet` contains one `Vocabulary`, a list of `PolicyRow`, a list of `Document`, and at most one `SetProvenance`; `Document` contains a path and a list of `ModelEntry`; `SetProvenance` contains a producer string and one `Verification`; `Precedence` orders `Verification`; `DocumentSetLoader` uses `ResourceOpener`, `VocabularyLoader`, `PolicyLoader`, `ProvenanceLoader`, `ModelLoader`, and `VocabularyMapping`; `VocabularyMappingLoader` and `ProvenanceLoader` decode through `ModelYaml`. All arrows one-way into the data types.
- **Exceptions:** `DocumentSetException` extends `IllegalArgumentException` (missing manifest or listed document, duplicate manifest line, malformed listed document with the decode failure as cause); `VocabularyException` (conflicting redeclaration, undeclared reference naming the document, unmapped name, mapping target undeclared); `IllegalArgumentException` from the vocabulary, policy, provenance, and mapping decodes through the shared decode boundary.
- **Dependency roles:** Data holders: `DocumentSet`, `Document`, `VocabularyMapping`, `SetProvenance`, `Precedence`. Orchestrator: `DocumentSetLoader`. Contract: `ResourceOpener`. Loaders: `VocabularyMappingLoader` (public: a consumer decodes its own mapping document), `ProvenanceLoader` (internal).

Package `edu.jhu.cobra.commons.phpmodels`. The two public loaders, `DocumentSetLoader` and `VocabularyMappingLoader`, are the whole decode surface; the single-document loaders they compose are internal ([design.md](design.md)).

Value placement: the four fixed file names are constants on `DocumentSetLoader` (`MANIFEST`, `VOCABULARY`, `POLICY`, `PROVENANCE`), tier constant — they are the format's convention, never configured. The default precedence order is the constant `Precedence.DEFAULT`; a consumer that ranks differently constructs its own `Precedence`.

## Class / Type Specifications

### ResourceOpener

**Responsibility:** The caller's storage. One method: given a path relative to the set root, return an `InputStream` or `null` when nothing is there. The library never touches the classpath or the file system itself.

### Document

**Responsibility:** One decoded model document of a set.

**State/Fields:** `val path: String` (manifest spelling, relative to the root); `val entries: List<ModelEntry>` (document order).

### DocumentSet

Code: `DocumentSet.kt`

**Responsibility:** One loaded set, ready for a consumer to mount.

**State/Fields:** `val vocabulary: Vocabulary` — the declarations this set contributed (empty for a mapped set); `val policy: List<PolicyRow>` — this set's rows, already in the consumer's names; `val documents: List<Document>` — manifest order; `val provenance: SetProvenance?` — the set's declared provenance, `null` when the root holds no `provenance.yaml`.

**Methods:** `val entries: List<ModelEntry>` — every document's entries in order, for consumers that do not need document boundaries.

### Verification

**Responsibility:** The closed kind of checking a set's entries received. `enum class Verification { GENERATED, MANUAL }`; decoded from the lowercase scalars `generated` and `manual`.

### SetProvenance

Code: `Provenance.kt`

**Responsibility:** One set's declared provenance, attached to the loaded set and read by the consumer's `Precedence`.

**State/Fields:** `val producer: String` — non-blank identifier of the emitting process or party; `val verification: Verification`.

**Validation (`init`):** `producer` non-blank (`IllegalArgumentException`).

### Precedence

**Responsibility:** The consumer's total order over `Verification`, highest first; a `Comparator<Verification>` so a consumer's fold compares two sets' kinds without knowing the order.

**State/Fields:** `val order: List<Verification>` — every kind exactly once, highest first. `companion val DEFAULT = Precedence(listOf(MANUAL, GENERATED))`.

**Methods:**
- `fun rank(kind: Verification): Int` — position in `order`; `0` is highest.
- `override fun compare(a: Verification, b: Verification): Int` — positive when `a` ranks higher than `b`, zero when equal.

**Validation (`init`):** `order` lists every `Verification` exactly once (`IllegalArgumentException`).

### ProvenanceLoader (internal)

Code: `ProvenanceLoader.kt`

**Responsibility:** Decode one provenance document.

**Methods:** `fun load(input: InputStream): SetProvenance`. Document shape: two scalars, `producer:` and `verification:`. Unknown keys, a missing field, a blank producer, and a verification spelling outside the enum fail the decode with `IllegalArgumentException`.

### VocabularyMapping

Code: `VocabularyMapping.kt`

**Responsibility:** One translation table, both axes.

**State/Fields:** `val vulnTypes: Map<VulnTypeId, VulnTypeId?>`, `val sourceKinds: Map<SourceKindId, SourceKindId?>` — a `null` target marks a discarded name.

**Methods:**
- `fun vulnType(source: VulnTypeId): VulnTypeId?` — the target, or `null` when discarded. **Errors:** `VocabularyException` when `source` is unlisted.
- `fun sourceKind(source: SourceKindId): SourceKindId?` — likewise.
- `fun apply(entry: ModelEntry): ModelEntry?` — the entry translated per [model-sets.md](model-sets.md); `null` when translation empties it.
- `fun apply(rows: List<PolicyRow>): List<PolicyRow>` — rows translated, emptied rows dropped.
- `init`: no structural rule; whether each target is declared is checked at load against the accumulated vocabulary, because the mapping alone does not know the consumer's vocabulary.

### VocabularyMappingLoader

Code: `VocabularyMappingLoader.kt`

**Responsibility:** Decode one mapping document.

**Methods:** `fun load(input: InputStream): VocabularyMapping` requires both maps, `vulnTypes` and `sourceKinds`. Unknown fields and null targets fail decoding. The discard target `ignore` (`VocabularyMappingLoader.IGNORE`) is case-insensitive and cannot be a source name.

### DocumentSetLoader

Code: `DocumentSetLoader.kt`

**Responsibility:** Load one set under the caller's accumulated vocabulary, optionally through a mapping, in the order Behavior states.

**Methods:**
- `fun load(open: ResourceOpener, context: Vocabulary = Vocabulary.EMPTY, mapping: VocabularyMapping? = null): DocumentSet`
  - **Behavior:** read `index.txt` (fail when absent); read `provenance.yaml` when present, mapped or not; when `mapping` is null: load `vocabulary.yaml` if present and merge into `context` (identical redeclaration admitted, conflicting fails); load `policy.yaml` if present against the merged vocabulary; decode each listed document; verify every entry's references against the merged vocabulary. When `mapping` is non-null: `vocabulary.yaml` is ignored, every mapping target is verified declared in `context`, policy rows and entries are translated, references verified against `context`, emptied entries dropped, and the returned set's `vocabulary` is empty.
  - **Input:** `open` resolves paths relative to the root; `context` is the accumulated vocabulary; `mapping` translates this set.
  - **Output:** the `DocumentSet` with its provenance; the caller unions `set.vocabulary` into its accumulator, appends `set.policy` and `set.entries` in order, and keeps `set.provenance` beside the entries for its fold.
  - **Errors:** `DocumentSetException`, `VocabularyException`, `IllegalArgumentException` as listed above; a malformed `provenance.yaml` is an `IllegalArgumentException` like a malformed vocabulary.
- `const val MANIFEST = "index.txt"`, `VOCABULARY = "vocabulary.yaml"`, `POLICY = "policy.yaml"`, `PROVENANCE = "provenance.yaml"`.

### Vocabulary (extension)

**Methods:** `fun merge(other: Vocabulary): Vocabulary` — union; `VocabularyException` on a name declared in both with a different description or Tokenizer language. `companion val EMPTY`. `fun verify(entry: ModelEntry)` — every Vulnerability type and Source kind the entry references is declared; it validates references against this Vocabulary.

## Exception / Error Types

- `DocumentSetException(path, detail, cause?)` extends `IllegalArgumentException` — manifest absent, listed document absent, duplicate manifest line, listed document malformed (the format failure is the cause); message and `path` name the document.
- `VocabularyException` identifies conflicting declarations, an undeclared entry reference with its document path, an unmapped name or an undeclared mapping target. The caller identifies the set.

Domain semantics: [model-sets.md](model-sets.md). The entry form: [design-entries.md](design-entries.md).

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.phpmodels.DocumentSetLoader
import edu.jhu.cobra.commons.phpmodels.ResourceOpener
val yaml = "- subject: {function: example}\n  returns: str\n"
val files = mapOf("index.txt" to "models.yaml\n", "models.yaml" to yaml)
val set = DocumentSetLoader.load(ResourceOpener { files[it]?.byteInputStream() })
val entry = set.entries.single()
entry.body.returns
```

```kotlin
import edu.jhu.cobra.commons.phpmodels.VocabularyMappingLoader
import edu.jhu.cobra.commons.phpmodels.VulnTypeId

val names = "vulnTypes: {html: xss}\nsourceKinds: {}\n"
val mapping = names.byteInputStream().use { VocabularyMappingLoader.load(it) }
check(mapping.vulnType(VulnTypeId("html")) == VulnTypeId("xss"))
```
