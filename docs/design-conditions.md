# PHP Models — Condition Design

The type carrying the optional `when:` condition and its two match
operations. Semantics: [model-conditions.md](model-conditions.md). The
entry that carries it: [design-entries.md](design-entries.md).

## Design Overview

- **Classes:** `ArgPattern` (data class)
- **External types (commons-value):** `IPrimitiveVal` and its scalar
  subtypes `StrVal`, `IntVal`, `FloatVal`, `BoolVal`, `NullVal`; `Unsure`
- **Relationships:** `ModelEntry` contains at most one `ArgPattern`;
  `ArgPattern` contains a list of nullable `IPrimitiveVal` and two maps
  keyed by argument position, one for Caseless prefixes and one for Bit masks.
- **Exceptions:** `IllegalArgumentException` from decode and `init` — an
  empty pattern, a pattern that constrains no position, a nested element
  that is neither a Caseless prefix nor a Bit mask, a misplaced or empty
  Caseless prefix, or a misplaced or zero Bit mask.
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

**Responsibility:** `ArgPattern` represents one decoded Condition. Equality and hashing include `expected`, `caselessPrefixes` and `bitMasksByPosition`. A document may contain each Matching Subject and Condition pair at most once.

**State/Fields:**
- `val expected: List<IPrimitiveVal?>` — position `i` holds the scalar
  argument `i` must equal, or `null` for the wildcard `_`, a Caseless prefix
  position or a Bit mask position.
- `val caselessPrefixes: Map<Int, String> = emptyMap()` — the
  [Caseless prefix](glossary/glossary-models.md#caseless-prefix) of each
  position that has one.
- `val bitMasksByPosition: Map<Int, Long> = emptyMap()` — the
  [Bit mask](glossary/glossary-models.md#bit-mask) of each argument position
  that has one, counted from 0.

The decoder builds a fresh list and two fresh maps. The constructor retains
the supplied collections and `copy()` is shallow. Keep all three collections
read-only for the lifetime of the pattern, every copy and every key sharing
them so that hash lookups remain stable.

The trailing default preserves Kotlin source calls. Recompile JVM callers
that construct or copy an `ArgPattern` because the constructor and `copy`
both take `(List, Map, Map)` instead of `(List, Map)`. The third destructuring
component, `component3()`, returns `bitMasksByPosition`.

**Decoding:** the YAML form is a sequence of elements, `when: [_, 257]`.
The creator reads the [scalar shapes](impl.md#design-specific) of the sequence.
Text `_` denotes a wildcard even when quoted. Other text becomes `StrVal`,
a boolean becomes `BoolVal` and YAML null becomes `NullVal`.
An integer within `Long` becomes `IntVal`. An integer outside that range
and a floating-point number both become `FloatVal`. A mapping with exactly
one field is one of two forms. The text field `caselessPrefix`,
`when: [{caselessPrefix: 'Location:'}]`, becomes a Caseless prefix at its
position. The integer field `bitsSet`, `when: [_, {bitsSet: 15}]`, becomes
a Bit mask at its position. Its value must fit in a signed `Long`.
Any other mapping and a nested sequence fail decoding.

**Validation (`init`):** `expected` is non-empty and contains no `Unsure`.
At least one position holds a scalar, a Caseless prefix or a Bit mask.
Each Caseless prefix is nonempty and each Bit mask is non-zero. Each
occupies a `null` position in `expected` that the other map leaves unused.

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
  Kotlin's `ignoreCase`, which also folds non-ASCII letters). A Bit mask
  holds for an `IntVal` whose `core and mask` equals the mask and fails
  for every other known value. A failing position decides the outcome
  even when another position is unknown. This method uses no defaults.
- `fun matchesAlternatives(actual: List<Set<IPrimitiveVal?>?>, defaults: List<IPrimitiveVal?> = emptyList(), knownPrefixes: List<Set<String>?> = emptyList()): Boolean?` —
  applies the [position outcomes](model-conditions.md#state-model) only to constrained positions.
  A null set or a position beyond `actual` uses the [declared default](design-declarations.md#parameterinfo)
  in `defaults` and fails without one. For each supplied constrained
  position the method looks up `knownPrefixes`. Only a Caseless prefix
  uses that text to decide an unknown alternative. With no known text
  the alternative remains undecidable. Only a nonempty set of
  alternatives that each decide can give a unanimous match or mismatch.
  Empty sets, mixed results and undecided members leave that position
  undecidable. The [matching specification](spec-conditions.md) defines how
  the outcomes combine.
- `val positions: List<Int>` — the constrained positions in ascending order.
  [ModelEntry](design-entries.md#modelentry) checks each against `maxArguments`
  only with a `CallableSignature`. A variadic last parameter gives `Int.MAX_VALUE`.

## Exception / Error Types

- `IllegalArgumentException` from `decode` distinguishes a nested sequence
  (`Condition element must be a scalar, got: …`) from an invalid mapping
  (`Condition element must be a scalar, {caselessPrefix: text} or {bitsSet: integer}, got: …`).
- `init` reports the position of a misplaced or zero Bit mask.
- `ModelYaml` wraps Jackson failures in `IllegalArgumentException` with
  `Malformed model document:` and the Jackson cause. A repeated `bitsSet`
  fails during parsing, before the element decoder runs.

Domain semantics: [model-conditions.md](model-conditions.md).

## Caller Examples

```kotlin
import edu.jhu.cobra.commons.phpmodels.ArgPattern
import edu.jhu.cobra.commons.value.IntVal
val pattern = ArgPattern(expected = listOf(null, null), bitMasksByPosition = mapOf(1 to 15L))
check(pattern.matches(listOf(null, IntVal(143))) == true)
check(pattern.matches(listOf(null, IntVal(1))) == false)
check(pattern.matches(listOf(null, null)) == null)
check(pattern.matchesAlternatives(emptyList(), defaults = listOf(null, IntVal(0))) == false)
```

For a [Document Set](design-sets.md#documentsetloader) whose `index.txt` lists
`json.yaml`, declare `xss` in `vocabulary.yaml` if the caller supplies an empty
Vocabulary.

```yaml
vulnTypes: [{name: xss, description: Cross-site scripting}]
sourceKinds: []
```

In `json.yaml`, the Condition requires all four low bits of the second
argument. The first argument is unconstrained.

```yaml
- subject:
    function: json_encode
  when: [_, {bitsSet: 15}]
  sanitizers:
    - vulnTypes: [xss]
```
