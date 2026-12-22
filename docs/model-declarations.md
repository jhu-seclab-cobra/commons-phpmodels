# PHP Models — Declaration Entries

The declaration axis of the model format: entries that describe what a PHP
declaration looks like, alongside the assertion axis defined in
[model.md](model.md). One entry per PHP declaration; subject kind ⟺ PHP
declaration kind, with no nesting of one declaration inside another.

## Entities

- **Model with a Signature** — An entry whose subject names one PHP declaration
  and whose signature section describes it. Existence condition: a subject
  plus at least one section; a signature section alone is a complete entry —
  it states "this declaration exists", which is the existence statement a
  consumer consults for unresolved names.
- **[Signature](glossary/glossary-models.md#signature)** — Supplies declaration information for consumer lookup. Content per subject kind:
  - *function*, *method* — parameter list, declared return type. A
    function may state how php-src compiles a call of it to one opcode:
    the argument counts that select a frameless function, the argument
    counts that always compile to one opcode reading two or more arguments,
    and the parameter whose constant value php-src compiles into a rope. A
    method declaration states none of them.
  - *class* — classifier (class, interface, trait, enum), parent, interfaces,
    final-class status, effective handler facts ([handlers](model-declarations-handlers.md)),
    class name and aliases ([names](model-declarations-class-names.md)).
    Final-class status is the registered declaration's FINAL status, independent
    of classifier and local to that declaration. True states the flag is set;
    false states it is clear; unestablished status proves neither. Registration
    and compatible declaration modifiers establish the status. Enum restrictions
    apply independently even when an internal enum has no FINAL flag. An
    unregistered pseudo class or unavailable external declaration establishes
    no registered status. Final-class status is never inherited and establishes
    neither instantiability nor object content.
  - *constant*, *class constant* — declared type, literal value. The value
    is the constant's spelled literal, stored losslessly; absent when the
    declaring source does not state one (hand-written entries). Consumers
    that materialize built-in constants read it; it never influences the
    Return Classification.
  - *property* — declared type, visibility, static.
  - *predefined variable* — no signature; superglobals are hand-declared.
- **Parameter** — A parameter has a name, input [Declared Type](glossary/glossary-declarations.md#declared-type) and optional, by-reference and variadic flags. List order gives position, starting at zero. A scalar default belongs to an optional nonvariadic parameter. A by-reference parameter may state an integer output independently of its input and the call result.

A variadic parameter may state that extra named arguments are rejected at a reception position, forwarded to another callable, or unestablished; the producer reads that policy from builtin argument parsing.

The reception position is the zero-based start of the parsing group that
refuses extra names, which may precede the declared variadic tail. An
unrecognized builtin has no extracted policy; forwarding, accept-and-ignore
and unextracted behavior never assert rejection.

- **[Declared Type](glossary/glossary-declarations.md#declared-type)** — A PHP type declaration in the grammar of the PHP
  manual: a single type, a nullable type (`?T`), a union (`A|B`), an
  intersection of class names (`A&B`), or a union whose members are single
  types or parenthesized intersections (`(A&B)|null`). A single type is a
  keyword type (string, int, float, bool, true, false, array, object,
  callable, iterable, resource, mixed, void, never, null) or a class name.
  Read as a union of alternatives, each an intersection of single types: `?T`
  is `T|null`, a single type is a union of one alternative. Spelled without
  whitespace, as PHP reflection prints it. Stored losslessly; the four-kind Return Classification is derived from it at
  load and never stored beside it.
- **[Generated Layer](glossary/glossary-sets.md#generated-layer)** — The lowest configuration layer contains extraction output. Published sets in this layer declare `generated` Verification in [Set Provenance](model-sets.md#entities). Producers may record further details in headers. Corrections override individual units in higher layers.

### Subject Kinds

| Kind | Spelling | Identity | Case |
|------|----------|----------|------|
| function | `strlen` | name | folded |
| class | `mysqli` | name | folded |
| method | `mysqli::query` | (class, name) | both folded |
| class constant | `mysqli::MYSQLI_REPORT_ERROR` | (class, name) | class folded, name sensitive |
| property | `mysqli::$insert_id` | (class, name) | class folded, name sensitive |
| constant | `PHP_EOL` | name | sensitive; root keywords fold |
| predefined variable | `$_GET` | name | sensitive |

The root constants `TRUE`, `FALSE` and `NULL` each identify one subject across
ASCII case variants, with or without a leading `\`. Every other global
constant and every class constant keeps its exact case.

The member spelling is PHP's own static-reference grammar: exactly one `::`,
both sides non-empty; a property name carries the `$` prefix after `::`; a
predefined variable carries the `$` prefix. The entry key names the kind —
the spelling encodes identity only, never kind. Leading namespace slashes
are stripped before folding. Any other shape is a load failure.

### Return Classification

A callable entry with a Signature omits explicit `returns`. Other entries in the same document may declare `returns`.
[Signature completion](#invariants) uses the common classification of all alternatives, or any if they differ.
For example, `int|float` is num, while `int|false` and `?string` are any.

| Alternative | Classification |
|-------------|----------------|
| string | str |
| int, float | num |
| bool, true, false | bool |
| every other single type, every intersection | any |

## Relations

| From | To | Relation | Cardinality | Meaning |
|------|----|----------|-------------|---------|
| Model with a Signature | PHP declaration | describes | 1:1 | One entry per declaration; a member references its class by identity, and a class entry never holds its member entries |
| Signature | assertion sections | completes | 1:0..1 | The [Value unit rules](#invariants) determine when the declared return type supplies the Return Classification |
| Generated Layer | Configuration Source | is lowest | 1:1 | Every hand-written layer overrides it per (subject, condition, unit) |

## Invariants

- Subject kind ⟺ PHP declaration kind. No declaration nests inside another
  entry; a member's class is half of its identity, spelled with `::`.
- The `::` grammar is closed: exactly one separator, both sides non-empty,
  `$` mandatory for property names and forbidden elsewhere. Violation is a
  load failure, never a guess.
- Case folding is fixed per kind by the table above, applied once at the
  load boundary; PHP's own case rules are the authority.
- The signature section is one override unit: a higher layer replacing a
  subject's signature replaces it whole.
- A signature never produces a taint statement. Sources, sinks, and
  sanitizers are hand-declared assertions in every layer.
- The declared-type grammar is closed; a spelling outside it is a load
  failure, never read as `mixed`. The PHP composition rules hold: `mixed`,
  `void`, and `never` stand alone; `?` applies to one single type other
  than `null` and `mixed`; an intersection joins class names only. A file
  states the upstream declaration as declared, never a simplified form.
- Assertions attach uniformly: every subject kind admits the sections its
  callability allows — returns/propagation only for function and method;
  sources for any kind that produces a value.
- Completeness boundary: the format stores exactly the fields the six stub
  record kinds of the upstream extraction carry. Additional upstream
  information (attributes, deprecations, conditional types) enters by
  extending the extraction and regenerating — never as a hand-maintained
  addition to generated files.
- Generated files are regenerable at any time from upstream sources; no
  information exists only in a generated file.
- Value-unit coupling — the unit stays one exhaustive statement
  ([model.md](model.md)); the signature changes only where its returns half
  comes from:
  - Signature present, propagation or callbacks declared → the unit is asserted: returns derived from the declared return type,
    flows, characters and callback declarations exactly as declared.
  - Signature present, neither propagation nor callbacks → **no Value unit**. Existence is asserted; value flow stays at the
    consumer's conservative default in which every argument influences the result. Absence of a flow annotation in the upstream
    data is not purity, so a characters section here is a load failure: it has no returns to complete.
  - A callable Signature excludes explicit `returns` in the same entry. Without a Signature, `returns` alone asserts no flow. This makes no [effects assertion](model.md#entities).
  - Only a function or method entry with explicit `returns` and no Signature may declare `effects: []`. Omission leaves effects unspecified. See the [effects invariant](model.md#invariants) and [entry validation](design-entries.md#modelentry).


## Cross-Structure Contracts

- **Existence ≡ signature entry.** A consumer's "does this builtin exist"
  question is answered by the presence of a declaration entry, the same
  lookup that serves assertions. No separate declaration store exists.
- **Truth and view.** Files store declared PHP types; consumers see derived
  classifications. Files store the full declaration; a consumer may retain
  only the projection it consumes.

Concept and rationale: [concept.md](concept.md). Assertion axis:
[model.md](model.md). Software structure:
[design-declarations.md](design-declarations.md).

## Edge Cases

An enum's inheritance restriction is independent of its registered FINAL flag:

```php
<?php
enum UserEnum { case A; }
foreach (['RoundingMode', 'UserEnum'] as $name) {
    $reflection = new ReflectionClass($name);
    echo $name, "\n";
    var_dump($reflection->isFinal(), $reflection->isEnum());
}
```

```text
RoundingMode
bool(false)
bool(true)
UserEnum
bool(true)
bool(true)
```
