# PHP Models — Subject and Port Design

The declaration-identity types: subjects, ports, and the propagation pair.
Vocabulary, policy, and loaders: [design.md](design.md). Body types:
[design-bodies.md](design-bodies.md). The entry
form: [design-entries.md](design-entries.md).

## Design Overview

- **Sealed hierarchies:** `ModelSubject` (two sealed bases, `NamedSubject`
  and `MemberSubject`, carrying the shared identity mechanics; eight
  concrete subtypes: `FunctionSubject`, `ClassSubject`, `MethodSubject`,
  `ClassConstantSubject`, `PropertySubject`, `ConstantSubject`,
  `VariableSubject`, `OperationSubject`); `Port` (`Argument`, `Receiver`, `Return`, with the
  sealed sub-interface `Port.Input` marking the ports a call supplies
  values through: `Argument`, `Callee`, `Receiver` and `CallbackReturn`)
- **Classes:** `Propagation` (data class, private constructor, companion
  factory)
- **Relationships:** `Propagation` contains one `Port.Input` and one
  `Port`. All arrows one-way into the data types.
- **Exceptions:** `IllegalArgumentException` from `init` blocks and creators
  on every format violation ([design.md](design.md)).
- **Dependency roles:** Data holders: all types in this file.

Package `edu.jhu.cobra.commons.phpmodels`, same module and visibility rules
as [design.md](design.md).

## Class / Type Specifications

### ModelSubject (sealed)

**Responsibility:** The PHP declaration or library-defined operation a model identifies. One subtype per
kind, holding exactly that kind's identity fields, case-folded per the table
in [model-declarations.md](model-declarations.md). Equality over the folded
identity, so a subject is usable as a lookup key. The interface declares
`name: String` — every kind has an own name.

**Structure:** two sealed bases carry the identity mechanics once —
`NamedSubject(kind, name)` for the name-only kinds,
`MemberSubject(kind, owner, name)` for the `owner::name` kinds. Each base
owns blank-field validation, per-concrete-kind equality (same concrete
class, same identity fields), hash code, and the kind-prefixed spelling,
with an optional `$` prefix. `MemberSubject` folds `owner`; each subtype
passes `name` folded or as-spelled per its sensitivity.

**Decoding:** the YAML form is a one-key mapping — the key names the kind,
the value is the PHP-native spelling string (`function: strlen`,
`method: mysqli::query`). Each subtype's companion carries a creator taking
the raw spelling; the private splitters strip the leading namespace slash,
split at the first `::`, and require the `$` prefix where the kind's
spelling mandates it. The splitters are the single authority for member
spellings; no other code inspects subject strings. Violations throw
`IllegalArgumentException` inside the creator. The wrapper key appears only
where the kind is open, a position typed `ModelSubject`: both sealed bases
turn off the inherited wrapper, so a position typed by one concrete kind (a
`throws` element, typed `ClassSubject`) decodes the bare spelling through
that kind's creator under [Jackson subtype binding](impl.md#design-specific).

**Subtypes, YAML kind keys, and identity:**
- `FunctionSubject(name)` — `function:`, folded.
- `ClassSubject(name)` — `class:`, folded.
- `MethodSubject(owner, name)` — `method:`, both folded; spelled
  `class::name`.
- `ClassConstantSubject(owner, name)` — `class_constant:`, owner folded,
  name sensitive.
- `PropertySubject(owner, name)` — `property:`, owner folded, name
  sensitive; spelled `class::$name`, stored without the `$`.
- `ConstantSubject(name)` — `constant:`, sensitive, except that the root
  keywords `TRUE`, `FALSE`, `NULL` fold ASCII-case-insensitively and are
  stored upper-case. `ConstantSubject.isRootKeyword(raw)` is the one
  classification: it tells a consumer that a name, with or without a leading
  `\`, is such a keyword; the three names live only there.
- `VariableSubject(name)` — `variable:`, sensitive; spelled `$name`, stored
  without the `$`.

**Validation:** blank identity fields are rejected in `init`, and so is any
spelling-grammar character in an identity field (`::`, `$`, a leading `\`)
and any whitespace character — no PHP identifier contains whitespace, and a
block-scalar spelling would otherwise smuggle its trailing newline into the
identity.
The base-class invariant covers both construction paths, so a directly
constructed subject and a parsed spelling always agree on one identity.

**Folding:** In the [declaration kinds](model-declarations.md#subject-kinds), folded names and owners map ASCII A–Z to a–z and preserve other characters. Sensitive fields retain their case. Root keyword constants use the uppercase spelling listed above.

### OperationSubject

**State / construction:** a `NamedSubject` with private constructor and the library-defined
`DYNAMIC_INVOCATION` identity. `parse(raw)` accepts exactly `dynamic_invocation`;
unknown operation names throw `IllegalArgumentException`. YAML key: `operation`.
It has no declaration signature. Admissibility: [entry design](design-entries.md).

### Port (sealed)

**Responsibility:** One explicitly named location in a call, decoded from
the string spellings `argument(n)`, `callee`, `this`, `return`,
`callback(argument(n)).parameter(m)` and `callback(argument(n)).return`. No
bare integer and no sentinel value exists anywhere in the port vocabulary.

**Subtypes:** `Argument(position: Int)` — `position >= 0`; `Callee` (object, spelling `callee`); `Receiver`
(object, spelling `this`); `Return` (object);
`CallbackParameter(callable: Int, position: Int)` — both `>= 0`, a to-port
only; `CallbackReturn(callable: Int)` — `callable >= 0`. The sealed
sub-interface `Port.Input` marks the ports a call reads values from
(`Argument`, `Callee`, `Receiver`, `CallbackReturn`), so a from-side field is
input-typed instead of runtime-checked.
`Port.Argument.parseArgument(raw: String): Argument` and
`Port.Input.parseInput(raw: String): Input` are the narrowing creators (a
field typed as a subtype does not consult the supertype's creator,
[impl.md](impl.md)).

`Port.Sink` narrows input ports to `Argument` and `Callee`; its creator
`parseSink(raw)` rejects every other port at decode. `SinkDecl` uses this type.

**Methods:** companion `parse(raw: String): Port` — the decode entry point;
`IllegalArgumentException` on any other spelling.

The ports and the position a subject calls: [model.md](model.md) Port.

### Propagation

**Responsibility:** One declared flow between two ports — `from:
Port.Input`, `to: Port`: a `data class` over the resolved pair with a
private constructor. The companion `invoke` factory — the Jackson
creator — takes the synonym spellings `from`/`input` and `to`/`output` as
four nullable parameters and resolves each side; a Jackson alias would let
a pair naming both spellings decode silently ([impl.md](impl.md)).

`unchanged: Boolean` (default false, a third constructor and factory
parameter) states that the call returns the value at `from` itself; it is part
of the equality, so a joined unit holds the plain and the unchanged flow of
one port as two flows.

**Validation:** exactly one spelling per side (factory); `to != from`
(`init`); `unchanged` only with `to == Port.Return` (`init`).

## Exception / Error Types

- `IllegalArgumentException` — blank identity field, malformed `::` or port
  spelling, a propagation whose sides are equal or double-spelled. Raised
  in `init` blocks and creators at decode through the shared load-boundary
  contract ([design.md](design.md)).

Domain semantics: [model-declarations.md](model-declarations.md).
