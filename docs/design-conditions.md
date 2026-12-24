# PHP Models — Condition Design

The type carrying the optional `when:` condition and its two match
operations. Semantics: [model-conditions.md](model-conditions.md). The
entry that carries it: [design-entries.md](design-entries.md).

## Design Overview

- **Classes:** `ArgPattern` (data class)
- **External types (commons-value):** `IPrimitiveVal` and its scalar
  subtypes `StrVal`, `IntVal`, `FloatVal`, `BoolVal`, `NullVal`; `Unsure`
- **Relationships:** `ModelEntry` contains at most one `ArgPattern`;
  `ArgPattern` contains a list of nullable `IPrimitiveVal` and a map from
  position to Caseless prefix text. All arrows one-way into the pattern type.
- **Exceptions:** `IllegalArgumentException` from decode and `init` — an
  empty pattern, a pattern that constrains no position, a nested element
  that is no Caseless prefix, a misplaced or empty Caseless prefix.
- **Dependency roles:** Data holder: `ArgPattern`. Operation: `matches`.
  Consumers: the fact filter of the consuming analyzer.

Package `edu.jhu.cobra.commons.phpmodels`. Public — a condition is part of
the decoded entry a consumer reads beside every fact. commons-value is an
`api` dependency: the pattern's element type and the match operation's
parameter type are its primitives, so the format library owns no scalar
type of its own.

What a consumer does with each match outcome — over-approximate, drop, or
fall back to the unconditional entry — is consumer structure. This library
fixes what a condition *is* and what one match *answers*.

## Class / Type Specifications

### ArgPattern

Code: `ArgPattern.kt`

**Responsibility:** `ArgPattern` represents one decoded Condition. Equality and hashing include both `expected` and `caselessPrefixes`. A document may contain each Matching Subject and Condition pair at most once.

**State/Fields:**
- `val expected: List<IPrimitiveVal?>` — position `i` holds the scalar
  argument `i` must equal, or `null` for the wildcard `_` and for a
  Caseless prefix position.
- `val caselessPrefixes: Map<Int, String> = emptyMap()` — the
  [Caseless prefix](glossary/glossary-models.md#caseless-prefix) of each
  position that has one.

**Decoding:** the YAML form is a sequence of elements, `when: [_, 257]`.
The creator reads the [scalar shapes](impl.md#design-specific) of the sequence.
Text `_` denotes a wildcard even when quoted. Other text becomes `StrVal`,
a boolean becomes `BoolVal` and YAML null becomes `NullVal`.
An integer within `Long` becomes `IntVal`. An integer outside that range
and a floating-point number both become `FloatVal`. A mapping with the one
text field `caselessPrefix`, `when: [{caselessPrefix: 'Location:'}]`, becomes
a Caseless prefix at its position. Any other mapping and a nested sequence
fail decoding.

**Validation (`init`):** `expected` is non-empty; at least one position
holds a scalar or a Caseless prefix; no element is an `Unsure`; each
Caseless prefix is nonempty and sits at a position of `expected` that holds
`null`.

**Methods:**
- `fun matches(actual: List<IPrimitiveVal?>): Boolean?` — the match
  outcome of [model-conditions.md](model-conditions.md) over the call's
  arguments: `false` when `expected` is longer than `actual` or some
  constrained position holds a known argument that fails it;
  `true` when every constrained position holds a known argument that
  satisfies it; `null` (undecidable) otherwise. An argument is *known* when
  it is a non-null value other than `Unsure`; equality is commons-value
  equality, so `IntVal(1)` and `FloatVal(1.0)` are unequal. A Caseless
  prefix compares `StrVal.core` after ASCII folding (`asciiFold`, not
  Kotlin's `ignoreCase`, which also folds non-ASCII letters). A failing
  position decides the outcome even when another position is unknown.
- `fun matchesAlternatives(actual: List<Set<IPrimitiveVal?>?>, defaults: List<IPrimitiveVal?> = emptyList(), knownPrefixes: List<Set<String>?> = emptyList()): Boolean?` —
  applies the [position outcomes](model-conditions.md#state-model) only to constrained positions.
  A null set or a position beyond `actual` uses the [declared default](design-declarations.md#parameterinfo)
  in `defaults` and fails without one. `knownPrefixes` gives, by position,
  the constant text each unknown alternative is known to start with; only a
  Caseless prefix position reads it, and a position without entries reads
  its unknown alternatives as undecidable. Only a nonempty set of
  alternatives that each decide can give a unanimous match or mismatch.
  Empty sets, mixed results and undecided members leave that position
  undecidable. The [matching specification](spec-conditions.md) defines how
  the outcomes combine.
- `val positions: List<Int>` — the constrained positions in order, for the
  entry-level arity check ([design-entries.md](design-entries.md)).

## Exception / Error Types

- `IllegalArgumentException` — the decode and validation failures listed
  above, raised while Jackson instantiates, surfacing at the caller's load
  boundary with every other malformed-entry failure.

Domain semantics: [model-conditions.md](model-conditions.md).

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.phpmodels.ArgPattern
import edu.jhu.cobra.commons.value.BoolVal
val pattern = ArgPattern(listOf(BoolVal(true)))
val result = pattern.matchesAlternatives(listOf(setOf(BoolVal(true))))
result
```
