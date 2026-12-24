package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.annotation.JsonAnySetter
import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonUnwrapped
import com.fasterxml.jackson.databind.JsonNode
import edu.jhu.cobra.commons.phpmodels.SignatureInfo.CallableSignature
import edu.jhu.cobra.commons.phpmodels.SignatureInfo.ClassSignature
import edu.jhu.cobra.commons.phpmodels.SignatureInfo.PropertySignature
import edu.jhu.cobra.commons.phpmodels.SignatureInfo.TypedSignature
import kotlin.reflect.KClass

// Design: docs/design-entries.md#modelentry

/**
 * One model: the subject it identifies and the sectioned statement asserted
 * for it, under an optional condition. The subject is the entry's identity —
 * the form carries no name. The nine section fields decode flat beside
 * `subject`, with no wrapper key.
 *
 * An entry carrying a `when:` condition holds for the calls its pattern
 * matches; an unconditional entry is the subject's default statement, and
 * several entries for one subject are alternatives. An entry carrying a
 * `signature:` describes the declaration; the signature subtype is selected
 * by the subject kind at decode.
 *
 * @property subject The PHP declaration the model identifies.
 * @property condition The argument pattern, or null for the unconditional entry.
 * @property signature The declaration description, or null when undeclared.
 * @property body The sectioned statement this entry asserts.
 * @throws IllegalArgumentException If the entry asserts nothing, the subject
 *   admits neither the condition, the signature subtype, nor a declared
 *   section, or the body validation fails.
 */
public data class ModelEntry(
    public val subject: ModelSubject,
    public val condition: ArgPattern? = null,
    public val signature: SignatureInfo? = null,
    public val body: ModelBody = ModelBody(),
) {
    init {
        require(signature != null || !body.isEmpty) {
            "Entry for $subject asserts nothing: no signature and no section"
        }
        validateAdmissibility()
        validatePortBounds()
        validateClassNames()
    }

    // The subject admits only the sections its kind allows: assertion sections
    // and conditions belong to callable kinds; value-producing kinds declare
    // sources; a class declares nothing besides its signature. Port
    // admissibility follows the same kind: the receiver port requires a
    // method, an explicit source site requires a callable.
    private fun validateAdmissibility() {
        val expected = signatureTypeFor(subject)
        require(signature == null || (expected != null && expected.isInstance(signature))) {
            "Entry for $subject carries a signature its kind does not admit: $signature"
        }
        require(subject is MethodSubject || !body.namesReceiverPort) {
            "Entry for $subject names the receiver port; 'this' exists only in a call to a method"
        }
        require(body.effects == null || admitsEffects(subject, signature != null)) {
            "Entry for $subject states effects; the assertion belongs to a function or method entry without a signature"
        }
        if (subject is OperationSubject) {
            validateOperation()
            return
        }
        require(body.sinks.orEmpty().none { it.port == Port.Callee } &&
            body.propagation.orEmpty().none { it.from == Port.Callee || it.to == Port.Callee }) {
            "Entry for $subject names callee; the selector belongs to an invocation operation"
        }
        if (subject is FunctionSubject || subject is MethodSubject) return
        require(condition == null) {
            "Entry for $subject carries a when condition; conditions apply to callable subjects only"
        }
        require(!body.declaresExplicitSourceSite) {
            "Entry for $subject declares an explicit source site; sites apply to callable subjects only"
        }
        val admitted = if (subject is ClassSubject) body.isEmpty else body.isEmpty || body.declaresOnlySources
        require(admitted) { "Entry for $subject declares a section its kind does not admit" }
    }

    // Operations consume their selector; they declare no PHP signature or target-specific argument behavior.
    private fun validateOperation() {
        require(condition == null && signature == null) { "An operation admits no condition or signature: $subject" }
        require(body.sinks != null && body.sinks.all { it.port == Port.Callee } &&
            body.returns == null && body.propagation == null && body.characters == null && body.callbacks == null &&
            body.sources == null && body.sanitizers == null && body.throws == null) {
            "An operation admits only callee sinks: $subject"
        }
    }

    // A class signature's name states the entry's own class, and a class alias is a further name, never the subject.
    private fun validateClassNames() {
        val declared = signature as? SignatureInfo.ClassSignature ?: return
        val subject = subject as ClassSubject
        require(declared.name == null || ClassSubject(declared.name) == subject) {
            "Entry for $subject names a different class: ${declared.name}"
        }
        require(subject.name !in declared.aliases) { "Entry for $subject states itself as a class alias" }
    }

    // A declared callable signature fixes the port semantics: every argument
    // port lies inside the parameter list (a variadic last parameter admits
    // every position), a written-into port names a by-reference parameter,
    // and a void callable admits no flow into its result.
    private fun validatePortBounds() {
        val callable = signature as? CallableSignature ?: return
        require(subject !is MethodSubject || !callable.declaresOpcodeFacts) {
            "Entry for $subject declares a one-opcode fact; the facts describe a function only"
        }
        validateArity(callable)
        validateWrittenPorts(callable)
        require(!callable.returnType.isVoid || body.propagation.orEmpty().none { it.to == Port.Return }) {
            "Entry for $subject declares a flow into the result of a void callable"
        }
    }

    private fun validateArity(callable: CallableSignature) {
        val limit = callable.maxArguments
        val beyond = namedArgumentPorts().firstOrNull { it.position >= limit }
        require(beyond == null) {
            "Entry for $subject names $beyond beyond its $limit-parameter signature"
        }
        val trailing = body.callbacks.orEmpty().mapNotNull { it.callable as? CallbackSelector.Trailing }
            .firstOrNull { it.distance > limit }
        require(trailing == null) { "Entry for $subject selects a callable beyond its $limit inputs" }
        val beyondCallable = calledPositions().firstOrNull { it >= limit }
        require(beyondCallable == null) {
            "Entry for $subject calls argument($beyondCallable) beyond its $limit-parameter signature"
        }
    }

    // The argument position of the callable each callback port names.
    private fun calledPositions(): List<Int> =
        buildList {
            body.callbacks?.forEach { invocation ->
                when (val selector = invocation.callable) {
                    is CallbackSelector.Argument -> add(selector.position)
                    is CallbackSelector.Elements -> add(selector.position)
                    is CallbackSelector.Trailing -> Unit
                }
            }
            body.propagation?.forEach { pair ->
                (pair.from as? Port.CallbackReturn)?.let { add(it.callable) }
                (pair.to as? Port.CallbackParameter)?.let { add(it.callable) }
            }
        }

    // The entry stores into the caller's argument through these ports, so
    // each must name a by-reference parameter. Runs after the arity check:
    // a position beyond the list is only reachable through a variadic tail
    // and resolves to the variadic parameter.
    private fun validateWrittenPorts(callable: CallableSignature) {
        val byValue = writtenArgumentPorts().firstOrNull { !callable.parameterAt(it.position).byRef }
        require(byValue == null) {
            "Entry for $subject writes into $byValue, which is not declared by-reference"
        }
    }

    private fun CallableSignature.parameterAt(position: Int): ParameterInfo =
        params.getOrNull(position) ?: params.last()

    private fun writtenArgumentPorts(): List<Port.Argument> =
        buildList {
            body.propagation?.forEach { pair -> (pair.to as? Port.Argument)?.let(::add) }
            body.sources?.forEach { source -> source.at?.let(::add) }
        }

    private fun namedArgumentPorts(): List<Port.Argument> =
        buildList {
            condition?.positions?.forEach { add(Port.Argument(it)) }
            body.callbacks?.forEach { invocation ->
                when (val supply = invocation.supply) {
                    is CallbackSupply.ArrayElements -> add(Port.Argument(supply.start))
                    is CallbackSupply.ArrayEntries -> {
                        add(Port.Argument(supply.position))
                        supply.extra?.let { add(Port.Argument(it)) }
                    }
                    is CallbackSupply.ArrayValue -> add(Port.Argument(supply.position))
                    is CallbackSupply.Unpacked -> add(Port.Argument(supply.position))
                    is CallbackSupply.JoinedInputs -> Unit
                }
            }
            body.propagation?.forEach { pair ->
                (pair.from as? Port.Argument)?.let(::add)
                (pair.to as? Port.Argument)?.let(::add)
            }
            body.sinks?.forEach { (it.port as? Port.Argument)?.let(::add) }
            body.sanitizers?.forEach { sanitizer -> sanitizer.check?.argument?.let(::add) }
            body.sources?.forEach { source -> source.at?.let(::add) }
        }

    public companion object {
        // The signature mapping carries no discriminator: its subtype is
        // narrowed here from the subject kind (impl.md). A propagation section
        // beside a callable signature is completed into the value
        // unit with the derived classification before body construction, so
        // ModelBody's propagation-requires-returns rule holds unchanged.
        @JvmStatic
        @JsonCreator
        internal fun decode(
            @JsonProperty("subject") subject: ModelSubject,
            @JsonProperty("when") condition: ArgPattern?,
            @JsonProperty("signature") signature: JsonNode?,
            @JsonUnwrapped sections: SectionFields,
        ): ModelEntry {
            // The effects assertion is checked against the raw entry before any
            // returns derivation, so a derived classification never admits it.
            val admitted = admitsEffects(subject, signature != null) && sections.returns != null
            require(sections.effects == null || admitted) {
                "Entry for $subject states effects; the assertion belongs to a function or method entry " +
                    "with explicit returns and no signature"
            }
            val decoded = signature?.let { narrowSignature(subject, it) }
            val callable = decoded as? CallableSignature
            require(sections.returns == null || callable == null) {
                "Entry for $subject declares 'returns' beside a callable signature: one fact, one source"
            }
            val effectiveReturns =
                sections.returns
                    ?: callable?.returnType?.toReturnKind()
                        ?.takeIf { sections.propagation != null || sections.callbacks != null }
            return ModelEntry(subject, condition, decoded, sections.complete(effectiveReturns))
        }

        private fun narrowSignature(
            subject: ModelSubject,
            node: JsonNode,
        ): SignatureInfo {
            val expected =
                signatureTypeFor(subject)
                    ?: throw IllegalArgumentException(
                        "Entry for $subject carries a signature; superglobals are hand-declared",
                    )
            return ModelYaml.narrow(node, expected.java)
        }

        // The one authority for where an effects assertion stands: a hand-written
        // function or method entry, which declares no signature.
        private fun admitsEffects(
            subject: ModelSubject,
            signed: Boolean,
        ): Boolean = (subject is FunctionSubject || subject is MethodSubject) && !signed

        // The one authority for the subject-kind → signature-subtype mapping;
        // the admissibility check and the decode-time narrowing both read it.
        // Null marks the kind whose entries admit no signature.
        private fun signatureTypeFor(subject: ModelSubject): KClass<out SignatureInfo>? =
            when (subject) {
                is FunctionSubject, is MethodSubject -> CallableSignature::class
                is ClassSubject -> ClassSignature::class
                is ConstantSubject, is ClassConstantSubject -> TypedSignature::class
                is PropertySubject -> PropertySignature::class
                is VariableSubject, is OperationSubject -> null
            }
    }
}

/**
 * The nine section fields as they decode flat beside `subject`, gathered into
 * the creator through one `@JsonUnwrapped` parameter — before the
 * signature-derived returns completion, so [ModelBody]'s
 * propagation-requires-returns rule stays out of the raw decode. Each
 * `throws` element is a bare class-name scalar decoded by the [ClassSubject]
 * creator (impl.md). `effects` stays the raw node: an omitted key leaves it
 * null, while an explicit null arrives as a null node and is rejected with
 * every value other than the empty sequence (impl.md).
 */
internal data class SectionFields(
    val returns: ReturnKind? = null,
    val propagation: List<Propagation>? = null,
    val characters: CharacterBound? = null,
    val sources: List<SourceDecl>? = null,
    val sinks: List<SinkDecl>? = null,
    val sanitizers: List<SanitizerDecl>? = null,
    val throws: Set<ClassSubject>? = null,
    val callbacks: List<CallbackInvocation>? = null,
    val effects: JsonNode? = null,
) {
    /** The entry's body, with [returns] completed by the enclosing creator. */
    fun complete(returns: ReturnKind?): ModelBody =
        ModelBody(returns, propagation, characters, sources, sinks, sanitizers, throws, callbacks, effectsAssertion())

    // Omission is no assertion; the empty sequence is the assertion; any other
    // node, the null node included, is invalid.
    private fun effectsAssertion(): List<Nothing>? =
        effects?.let { node ->
            require(node.isArray && node.isEmpty) {
                "The effects section is the empty sequence 'effects: []', not $node"
            }
            emptyList()
        }

    // The unwrapped path funnels every key the creator does not name into this
    // holder and would ignore the unknown ones; this rejector restores the
    // strict unknown-key failure the format states (impl.md).
    @JsonAnySetter
    fun rejectUnknown(
        key: String,
        @Suppress("UNUSED_PARAMETER") value: JsonNode?,
    ): Unit = throw IllegalArgumentException("Unknown key '$key' in a model entry")
}
