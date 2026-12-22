# Document Set instances

> One stored source of models — manifest, optional vocabulary, policy, and provenance, listed documents — loaded as a unit under the consumer's accumulated vocabulary, optionally translated through a Vocabulary Mapping.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.phpmodels.DocumentSetLoader
import edu.jhu.cobra.commons.phpmodels.ResourceOpener
val yaml = "- subject: {function: example}\n  returns: str\n"
val files = mapOf("index.txt" to "models.yaml\n", "models.yaml" to yaml)
val set = DocumentSetLoader.load(ResourceOpener { files[it]?.byteInputStream() })
set.entries.single().body.returns
```

## API

- **`ResourceOpener.open(path: String): InputStream?`** — `fun interface`; the caller's storage. Path is relative to the set root; null when absent.
- **`DocumentSetLoader.load(open: ResourceOpener, context: Vocabulary = Vocabulary.EMPTY, mapping: VocabularyMapping? = null): DocumentSet`** — Loads the [set files](loaders.md#gotchas). Missing or invalid manifests and listed documents raise `DocumentSetException`. Vocabulary conflicts and unresolved names raise `VocabularyException`. Malformed provenance, vocabulary or policy raises `IllegalArgumentException`. Decode mappings separately with `VocabularyMappingLoader.load`.
- **`DocumentSetLoader.MANIFEST`**, **`VOCABULARY`**, **`POLICY`**, **`PROVENANCE`** — The four fixed file names, directly under the root.
- **`DocumentSet(vocabulary: Vocabulary, policy: List<PolicyRow>, documents: List<Document>, provenance: SetProvenance? = null)`** — `vocabulary` is what this set contributed (empty for a mapped set); `entries` flattens the documents in order; `provenance` is null when `provenance.yaml` is absent.
- `provenance.yaml` decodes `producer:` and `verification:` inside the set load. Raises `IllegalArgumentException` on a stray key, a missing field, a blank producer, or a kind other than `generated`/`manual`.
- **`SetProvenance(producer: String, verification: Verification)`** — One set's declared provenance; `producer` non-blank.
- **`Verification`** — `GENERATED`, `MANUAL`.
- **`Precedence(order: List<Verification>)`** — Orders all kinds from highest to lowest. `DEFAULT` ranks manual above generated. A missing or repeated kind raises `IllegalArgumentException`.
- **`Precedence.rank(kind: Verification): Int`** — Returns the zero-based position, with 0 highest.
- **`Precedence.compare(a: Verification, b: Verification): Int`** — Returns a positive number when `a` ranks higher, zero on ties and a negative number when `b` ranks higher.
- **`Document(path: String, entries: List<ModelEntry>)`** — One listed document.
- **`VocabularyMappingLoader.load(input: InputStream): VocabularyMapping`** — Decodes two maps, `vulnTypes:` and `sourceKinds:`, source name to target name or the literal `ignore` (`VocabularyMappingLoader.IGNORE`).
- **`VocabularyMapping(vulnTypes: Map<VulnTypeId, VulnTypeId?>, sourceKinds: Map<SourceKindId, SourceKindId?>)`** — Maps Vulnerability type and Source kind names. A null target in the constructed object discards a name.
- **`VocabularyMapping.vulnType(source: VulnTypeId): VulnTypeId?`** — Returns the target Vulnerability type or null for discard. An unlisted name raises `VocabularyException`.
- **`VocabularyMapping.sourceKind(source: SourceKindId): SourceKindId?`** — Returns the target Source kind or null for discard. An unlisted name raises `VocabularyException`.
- **`VocabularyMapping.apply(entry: ModelEntry): ModelEntry?`** — Translates sources, sinks, and sanitizers; null when an entry without a signature loses its last section.
- **`VocabularyMapping.apply(rows: List<PolicyRow>): List<PolicyRow>`** — Translates rows; a discarded Source kind or emptied row drops.
- **`DocumentSetException(path: String, detail: String, cause: Throwable? = null)`** — Extends `IllegalArgumentException`; `path` names the manifest or document; `cause` carries a malformed document's decode failure.

## Configuration

- Manifest `index.txt`: one document path per line, relative to the root; blank lines and lines starting with `#` are not entries; a path listed twice fails.
- Mapping document: `vulnTypes:` and `sourceKinds:` maps; both sections required (`{}` when empty); every target is declared in `context` at load; a null target or a source spelled `ignore` fails.
- Provenance document `provenance.yaml`: `producer: <identifier>` and `verification: generated|manual`; read for declared and mapped loads alike.

## Gotchas

- Without a mapping, [`Vocabulary.merge`](vocabulary.md#api) requires identical descriptions for repeated names and equal Tokenizer languages for repeated Vulnerability type entries, including absence on both sides.
- With a mapping, `vocabulary.yaml` is ignored, the mapping must list every name the set uses, and the returned `vocabulary` is empty — a mapped set contributes no names.
- Translation never touches subjects, ports, conditions, signatures, Value unit instances, or the Set Provenance.
- `SetProvenance` is where a set's statements come from; `SourceKindId` is the Source kind of a tainted value. Neither substitutes for the other.
- The library ranks verification kinds only; folding two sets' entries for one subject is the consumer's, with mount order as the tie-break.
- Every stream the opener yields is closed by the load, whether or not the decode succeeds.
