# Entries and Bodies

> Decoded model entries: one subject, an optional argument-pattern condition, an optional signature, and the sectioned assertion body.

## Quick Start

```kotlin
import edu.jhu.cobra.commons.phpmodels.ArgPattern
import edu.jhu.cobra.commons.value.BoolVal
val pattern = ArgPattern(listOf(BoolVal(true)))
val result = pattern.matchesAlternatives(listOf(setOf(BoolVal(true))))
result
```

## API

- **`ModelEntry(subject: ModelSubject, condition: ArgPattern? = null, signature: SignatureInfo? = null, body: ModelBody = ModelBody())`** — Requires a Signature or nonempty body. The subject and Condition pair is unique within one document.
- **`ArgPattern(expected: List<IPrimitiveVal?>, caselessPrefixes: Map<Int, String> = emptyMap(), bitMasksByPosition: Map<Int, Long> = emptyMap())`** — Each scalar requires equality. Each Caseless prefix or Bit mask requires its own `null` position in `expected`, counted from 0. All other `null` positions are wildcards. Invalid patterns raise `IllegalArgumentException`.
- **`ArgPattern.positions: List<Int>`** — Lists the constrained indexes in ascending order.
- **`ArgPattern.matches(actual: List<IPrimitiveVal?>): Boolean?`** — Returns false if the list is shorter than the entire pattern, including wildcards, or a known constrained argument fails its position. Otherwise an unknown constrained argument (null or `Unsure`) gives null and all known matches give true.
- **`ArgPattern.matchesAlternatives(actual: List<Set<IPrimitiveVal?>?>, defaults: List<IPrimitiveVal?> = emptyList(), knownPrefixes: List<Set<String>?> = emptyList()): Boolean?`** — Ignores wildcards, even beyond the list. A missing or null set at a constrained position uses its scalar default and fails without one. A nonempty set of known alternatives holds if all match and fails if none match. Only a Caseless prefix uses `knownPrefixes` to decide an unknown alternative. Each known start at least as long as the prefix decides the match. A shorter start of the prefix is undecidable and any other text fails. Empty, mixed or undecided alternatives give an undecidable position. Any failure gives false, all matches give true, and every other result is null.
- **`CallbackInvocation(callable: CallbackSelector, supply: CallbackSupply)`** — Declares an invoked operand and its input supply. Selectors use `argument`, `trailing` or `elements`; supplies use `array-elements`, `array-entries`, `joined-inputs`, `array-value` or `unpacked`. Positions and starts are non-negative; trailing distances and joined parameter counts are positive.
- **`ModelBody(returns: ReturnKind? = null, propagation: List<Propagation>? = null, characters: CharacterBound? = null, sources: List<SourceDecl>? = null, sinks: List<SinkDecl>? = null, sanitizers: List<SanitizerDecl>? = null, throws: Set<ClassSubject>? = null, callbacks: List<CallbackInvocation>? = null, effects: List<Nothing>? = null)`** — Holds the optional Sections. An empty `throws` set declares no exceptions. An empty `effects` list states the effects assertion. Omit either field to leave it unspecified.
- **`ModelBody.isEmpty: Boolean`** — Reports whether every Section is absent.
- **`ModelBody.declaresOnlySources: Boolean`** — Reports whether sources are the only Section.
- **`ModelBody.namesReceiverPort: Boolean`** — Reports whether either side of a Propagation names the receiver.
- **`ModelBody.declaresExplicitSourceSite: Boolean`** — Reports whether a source specifies `at`.
- **`ModelBody.valueUnit(): ValueUnit?`** — Returns null when `returns` is absent.
- **`ValueUnit(returns: Set<ReturnKind>, propagation: List<Propagation>, characters: CharacterBound? = null, callbacks: List<CallbackInvocation> = emptyList(), effects: List<Nothing>? = null)`** — Requires at least one Return Classification.
- **`ValueUnit(returns: ReturnKind, propagation: List<Propagation>, characters: CharacterBound? = null, callbacks: List<CallbackInvocation> = emptyList(), effects: List<Nothing>? = null)`** — Builds a Value unit with one Return Classification.
- **`ValueUnit.join(other: ValueUnit): ValueUnit`** — Combines two units according to the [join rules](../model-conditions.md#cross-structure-contracts).
- **`CharacterBound(of: Set<Port.Argument>? = null, within: CharacterClass? = null)`** — Limits result bytes to those from the listed arguments or to the specified character class. Supply at least one bound. A supplied `of` must be nonempty. Both bounds apply when present.
- **`CharacterClass(pattern: String)`** — Regex matched against one byte read as one Latin-1 character; `contains(byte: Int): Boolean` over 0..255. Decoded from a bare string scalar; equality over the pattern text.
- **`Propagation.invoke(from: Port.Input? = null, input: Port.Input? = null, to: Port? = null, output: Port? = null, unchanged: Boolean = false): Propagation`** — Supply one non-null value per side, either `from` or `input` and either `to` or `output`. Use named arguments such as `Propagation(from = Port.Argument(0), to = Port.Return)`. With `unchanged = true`, the destination must be `Port.Return` and the call returns the source value itself.
- **`Port`** — Sealed call locations: Argument, Callee, Receiver, Return, CallbackParameter and CallbackReturn; spellings are `argument(n)`, `callee`, `this`, `return`, `callback(argument(n)).parameter(m)` and `callback(argument(n)).return`.
- **`Port.parse(raw: String): Port`** — Reads a port spelling; raises `IllegalArgumentException` on an invalid spelling.
- **`Port.Input`** — Argument, Callee, Receiver or CallbackReturn.
- **`Port.Sink`** — Argument or Callee; Models admit callee only as a sink of the dynamic invocation operation.
- **`Port.Argument.parseArgument(raw: String): Port.Argument`** — Narrows a spelling to an argument port.
- **`Port.Input.parseInput(raw: String): Port.Input`** — Narrows a spelling to an input port.
- **`Port.Sink.parseSink(raw: String): Port.Sink`** — Accepts an argument or callee and raises `IllegalArgumentException` for other spellings.

- **`SourceDecl(sourceKinds: Set<SourceKindId>, at: Port.Argument? = null, keys: List<KeyPattern>? = null)`** — Requires at least one Source kind. Use `at` for an explicit argument site and `keys` for a nonempty list of key patterns.
- **`KeyPattern(pattern: String)`** — Regex over array keys, matched entire-key and case-sensitively; `matches(key: String): Boolean`. Decoded from a bare string scalar.
- **`SinkDecl(port: Port.Sink, vulnType: VulnTypeId)`** — One consumed argument or dynamic invocation selector under one Vulnerability type.
- **`SanitizerDecl(vulnTypes: Set<VulnTypeId> = emptySet(), check: ArgumentCheck? = null, contexts: Set<OutputContext>? = null)`** — Declares the Vulnerability type entries neutralized on a result or an accepted argument. Supply at least one unless the check states a byte or type bound. Only a result accepts `contexts`. Supply a nonempty set or omit it for all contexts.
- **`ArgumentCheck(argument: Port.Argument, accepts: IPrimitiveVal, within: CharacterClass? = null, types: DeclaredType? = null)`** — YAML `check: {argument: argument(0), accepts: true, within: "[0-9]"}`; on a call returning `accepts`, the argument is free of the element's Vulnerability type entries and its bytes lie in `within`; `types` holds exactly when the call returns `accepts`.
- **`ReturnKind`** — Enum `STR`, `NUM`, `BOOL`, `ANY`; `join(other: ReturnKind): ReturnKind` gives itself when equal, `ANY` otherwise.

## Configuration

- `when:` is a YAML sequence of elements, one per argument position: `when: [_, true]`. `_` is the wildcard; a boolean becomes `BoolVal`, an integer within `Long` becomes `IntVal`, an integer outside `Long` and a floating-point number both become `FloatVal`, `null`/`~` becomes `NullVal`, any other text becomes `StrVal`. Quoting text preserves its string form except that `"_"` still denotes a wildcard. The mapping `{caselessPrefix: 'Location:'}` requires a string starting with that text under ASCII case folding.
- `when: [_, {bitsSet: 15}]` requires an integer second argument with all four indicated bits set. Both `15` and `143` match. The Bit mask may be any non-zero signed 64-bit integer, including `-1` for all bits.
- A pattern must be nonempty and constrain at least one position. A nested sequence, a mapping other than `{caselessPrefix: text}` or `{bitsSet: integer}`, an empty Caseless prefix and a zero Bit mask fail the decode.
- `throws:` is a YAML sequence of bare class names, without the `class:` key: `throws: [ValueError, \JsonException]`. Each folds as a class subject (leading `\` stripped, lowercased); a member spelling fails. `throws: []` and `effects: []` are complete statements, unlike any other empty section.
- `effects: []` is the only admitted effects value: it asserts that after parameter reception the native operation terminates normally apart from separately declared raises, depends only on the declared inputs and has no observable interaction besides its declared port flows, immediate invocations and separately modeled raises. `effects: null`, a nonempty sequence, a scalar or a mapping fails the decode.
- `characters:` is a mapping with `of:` (a sequence of `argument(n)` ports) and `within:` (a quoted regex): `characters: {of: [argument(0)], within: "[^/]"}`. The bytes of an argument are those of the strings the call converts it to: a scalar's string form, an object's `__toString` result, each element's conversion for an array read element by element, and `Array` for a nested array. `of` names `argument(n)` ports only. `within` uses `java.util.regex` syntax and must match at least one byte: write `\p{Alpha}`, not the POSIX `[[:alpha:]]`.

## Gotchas

- Keep `expected`, `caselessPrefixes` and `bitMasksByPosition` read-only throughout the lifetime of the pattern, its shallow copies and any keys sharing them. Equality and hashing use all three fields.
- Recompile JVM callers of the `ArgPattern` constructor or `copy` built against `(List, Map)`, including calls that use default arguments. Kotlin callers can omit both maps. The third destructuring component, `component3()`, returns `bitMasksByPosition`.
- An entry asserting nothing — no signature, empty body — is rejected at load.
- `propagation`, `callbacks` and `characters` require `returns` after [signature completion](../model-declarations.md#invariants). Without a signature, supply `returns` explicitly.
- A callable `signature` forbids explicit `returns` and supplies it from `returnType` when either `propagation` or `callbacks` is present. With callbacks alone, `characters.within` is valid. Each `characters.of` port needs a declared flow from that port into `return`.
- `effects:` requires a `function` or `method` subject, explicit `returns:` and no `signature:`; any other entry carrying it is rejected.
- A callable `signature:` fixes the arity: an argument port (condition position, propagation side, sink, source `at:` site) outside the declared parameter list is rejected, unless the last parameter is variadic. An entry without a signature is not arity-checked.
- In a callable `signature:`, a parameter with `writes: int` and the target of a propagation or source site on an argument must each have `byRef: true`. A variadic position uses the last parameter's flag. A parameter's `writes` alone supplies no `returns`.
- With a callable `signature:` whose `returnType` is `void`, a propagation into `return` is rejected.
- A `when:` condition on a non-callable subject is rejected.
- The receiver port `this` anywhere in the body requires a `method` subject.
- A source `at:` site requires a callable subject.
- [Subject kind](../design-entries.md#modelentry) determines which sections are valid. An operation accepts only unconditional callee sinks.
- Two entries of one document sharing subject and condition are rejected; an unconditional entry beside conditional ones is the subject's default. Which alternative applies to a call is the consumer's decision over `matches`.
- Equality in `matches` is commons-value equality: `IntVal(1)` and `FloatVal(1.0)` are unequal, as are `BoolVal(true)` and `StrVal("true")`.
