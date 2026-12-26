# PHP Models — Conditional Models

## Entities

- **[Condition](glossary/glossary-models.md#condition)** constrains argument positions of one Model; `_` leaves a position unconstrained.
- A constrained position states one expected scalar the argument equals, one [Caseless prefix](glossary/glossary-models.md#caseless-prefix) a string argument starts with, or one [Bit mask](glossary/glossary-models.md#bit-mask) whose bits an integer argument has set.
- A Model with a Condition is a complete alternative for that pattern; its Sections are not deltas over another entry.
- A Model without a Condition supplies the consumer's unconditional alternative.
- The consumer supplies its knowledge of call arguments; the library compares that knowledge with the Condition. For an unknown argument that knowledge may include the constant text the argument is known to start with.

## Relations

| From | To | Cardinality | Meaning |
|------|----|-------------|---------|
| Matching Subject | Model with a Condition | 1:N | Alternatives describing one subject |
| Condition | Constrained argument position | 1:N | Equality to one expected Primitive Value, a start with one Caseless prefix, or every bit of one Bit mask set |
| Model | Condition | 1:0..1 | The entry's optional argument constraint |

## State Model

A known argument satisfies an expected scalar when it equals it. A Caseless prefix requires a string that starts with the prefix after ASCII folding. A known argument satisfies a Bit mask when it is an integer that has every bit of the mask set. Extra set bits are allowed. A known argument of another type fails a Bit mask.

An unknown argument is undecidable at a scalar or Bit mask position. At a Caseless prefix position the consumer may supply the constant text the argument starts with. Once that text is at least as long as the prefix it decides as a known string does. A shorter folded start of the prefix is undecidable and any other text fails.

| Outcome | Condition |
|---------|-----------|
| holds | A nonempty set contains only arguments that satisfy the position, or an omitted position has a default that does |
| fails | A nonempty set contains only arguments that fail the position, or an omitted position has no scalar default or a default that fails it |
| undecidable | Supplied alternatives are mixed, empty, or contain an unknown value that is not decided by its known start |

A constrained position has one of the three outcomes above.

Any failing constrained position makes the whole Condition fail; otherwise an undecidable position makes it undecidable; otherwise it holds.
Wildcard positions do not participate in this reduction.
A scalar-list match has the additional precondition that the supplied list covers the entire pattern; it fails when the list is shorter, including an omitted trailing wildcard.
An alternatives match reads omitted constrained positions from the supplied scalar defaults and ignores omitted wildcard positions.
[Condition matching](spec-conditions.md) owns the procedure.

## Invariants

- Only function and method Models admit a Condition.
- A Condition has at least one position and at least one constrained position.
- A position states at most one of an expected scalar, a Caseless prefix and a Bit mask.
- An expected scalar is a Primitive Value other than Uncertain Value.
- A Caseless prefix is nonempty text. A Bit mask is a non-zero integer within the signed 64-bit range. Bit 63 participates like every other bit.
- Only a Caseless prefix or a Bit mask may be a mapping. Nested lists are invalid.
- A Caseless prefix folds only the ASCII letters, as PHP folds names byte-wise; a byte at or above `0x80` compares as it is.
- Scalar equality preserves the concrete Value form: integer one and floating-point one are unequal.
- Each Model satisfies its section invariants independently.
- Two entries in one document with equal Matching Subject and Condition, including two unconditional entries, are invalid.
- The consumer determines the number and alternatives of supplied arguments; argument unpacking may leave that knowledge incomplete.
- A missing scalar default differs from the declared null scalar.

## Cross-Structure Contracts

- The library defines matching and [Value unit](glossary/glossary-models.md#value-unit) join; the consumer selects the participating entries and decides how to use an undecidable outcome.
- Joining two Value unit instances unions their Return Classification values, Propagation values and callback declarations, retaining the characters bound only when both operands state equal bounds and the effects assertion only if every operand states it.
- The join operation selects no Model and assigns no priority to a Condition.
- Combining Document Set entries uses the consumer's rule for Matching Subject, Condition and Override Unit, ranked by Set Provenance where that consumer requires it.

A declared scalar default participates in matching after PHP parameter reception:

```php
<?php
function flag($value, $binary = false) { return $binary; }
var_dump(flag('x'));
var_dump(strlen(md5('x')), strlen(md5('x', true)));
```

```text
bool(false)
int(32)
int(16)
```

For a Condition requiring a false second argument, alternatives matching uses the declared default `false` for both `flag('x')` and `md5('x')`. A supplied unknown second argument remains undecidable. Scalar matching fails when the argument list is shorter than the pattern.
See the [Condition design](design-conditions.md) for the matching interface.
