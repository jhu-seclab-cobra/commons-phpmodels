# Subjects and Signatures

> The PHP declaration a model identifies, and the decoded signature section per declaration kind.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.phpmodels.MethodSubject
val subject = MethodSubject.parse("mysqli::query")
val name = subject.name
name
```

## API

- **`ModelSubject`** — Sealed. Equality uses the identity fields and case rules below. Each `parse` creator raises `IllegalArgumentException` for an invalid spelling.

| Subtype | YAML key | Spelling | Case |
|---------|----------|----------|------|
| `FunctionSubject(name: String)` | `function:` | `strlen` | folded |
| `ClassSubject(name: String)` | `class:` | `mysqli` | folded |
| `MethodSubject(owner: String, name: String)` | `method:` | `mysqli::query` | both folded |
| `ClassConstantSubject(owner: String, name: String)` | `class_constant:` | `Exception::SEVERITY_ERROR` | owner folded, name sensitive |
| `PropertySubject(owner: String, name: String)` | `property:` | `mysqli::$insert_id` | owner folded, name sensitive |
| `ConstantSubject(name: String)` | `constant:` | `PHP_EOL` | sensitive except root TRUE/FALSE/NULL |
| `VariableSubject(name: String)` | `variable:` | `$_GET` | sensitive |
| `OperationSubject.DYNAMIC_INVOCATION` | `operation:` | `dynamic_invocation` | exact library spelling |

- **`FunctionSubject.parse(raw: String): FunctionSubject`** — Reads the function name shown above.
- **`ClassSubject.parse(raw: String): ClassSubject`** — Reads the class name shown above.
- **`MethodSubject.parse(raw: String): MethodSubject`** — Reads the method spelling shown above.
- **`ClassConstantSubject.parse(raw: String): ClassConstantSubject`** — Reads the class constant spelling shown above.
- **`PropertySubject.parse(raw: String): PropertySubject`** — Reads the property spelling shown above.
- **`ConstantSubject.parse(raw: String): ConstantSubject`** — Reads the constant name shown above.
- **`VariableSubject.parse(raw: String): VariableSubject`** — Reads the variable spelling shown above.
- **`OperationSubject.parse(raw: String): OperationSubject`** — Reads the exact operation name shown above.
- **`ConstantSubject.isRootKeyword(raw: String): Boolean`** — Tests for a root keyword with an optional leading `\`.

- **`SignatureInfo`** — Sealed; the subtype is selected from the entry's subject kind, never from a discriminator key.
- **`SignatureInfo.CallableSignature(params: List<ParameterInfo>, returnType: DeclaredType, framelessArities: Set<Int> = emptySet(), specialArities: Set<Int> = emptySet(), ropeFormat: String? = null)`** — function, method; `framelessArities` are the argument counts (at most 3) at which php-src selects a frameless function, `specialArities` the counts (2 or more) at which it always compiles a call bound when compiled to one opcode, `ropeFormat` the parameter php-src compiles into a rope; counts lie within the required..declared parameter count (any above it with a variadic tail), and a method declares none of the three.
- **`SignatureInfo.ClassSignature(classifier: Classifier, parent: String? = null, interfaces: List<String> = emptyList(), isFinal: Boolean? = null, handlers: List<HandlerTable> = emptyList(), name: String? = null, aliases: List<String> = emptyList())`** — class; isFinal records registered FINAL status, handlers retain possible native tables, parent, interfaces and aliases ASCII-case-folded; name in the letter case the declaration spells, null when the source states none.
- **`SignatureInfo.TypedSignature(type: DeclaredType, value: String?)`** — constant, class constant; `value` is the spelled literal, null when the source states none.
- **`SignatureInfo.PropertySignature(type: DeclaredType, visibility: Visibility, static: Boolean)`** — property.
- **`ParameterInfo(name: String, type: DeclaredType, optional: Boolean, byRef: Boolean, variadic: Boolean, namedExtras: NamedExtras? = null, default: String? = null, writes: DeclaredType? = null)`** — List order gives position. `writes: int` requires `byRef: true` and declares an integer output independently of the input `type`. `default` spells the scalar literal the stub declares (`true`, `false`, `null`, a decimal number, a quoted string without an escape) and needs `optional` and not `variadic`; `defaultValue: IPrimitiveVal?` is the scalar it spells, null when absent.
- **`DeclaredType(raw: String)`** — Accepts a single type, `?T`, a union, a class intersection or a union with parenthesized intersections. Invalid spellings raise `IllegalArgumentException`.
- **`DeclaredType.alternatives: List<Set<String>>`** — Each union alternative contains normalized names without leading namespace separators. `?T` gives `[{t}, {null}]`.
- **`DeclaredType.toReturnKind(): ReturnKind`** — Joins the [classifications](../model-declarations.md#return-classification) of all alternatives. `int|float` gives `NUM` and `int|false` gives `ANY`.
- **`DeclaredType.isVoid: Boolean`** — Tests for the keyword `void`.
- **`Classifier`** — Enum `CLASS`, `INTERFACE`, `TRAIT`, `ENUM`.
- **`Visibility`** — Enum `PUBLIC`, `PROTECTED`, `PRIVATE`.

## Configuration

- Keyword type vocabulary: `string`, `int`, `float`, `bool`, `array`, `object`, `callable`, `resource`, `mixed`, `void`, `null`, `iterable`, `true`, `false`, `never`. Any other spelling must be a class name.
- Enum values decode case-insensitively from lowercase file vocabulary (`classifier: class`, `visibility: public`).

## Gotchas

- `::` grammar is closed: exactly one separator, both sides non-empty; `$` is mandatory for property names and forbidden elsewhere; leading namespace slashes are stripped.
- `PropertySubject` and `VariableSubject` store names without the `$`; `VariableSubject("_GET")` matches the spelling `$_GET` and not `$_get`.
- A signature subtype that does not match the entry's subject kind is rejected at load.
- `variable` entries never carry a signature — superglobals are hand-declared.
- A callable signature alone asserts existence. See [signature completion](entries.md#gotchas) for how propagation or callbacks supply `returns` and when a character bound requires a flow.
