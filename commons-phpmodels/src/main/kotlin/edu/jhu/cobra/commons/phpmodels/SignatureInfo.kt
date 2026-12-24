package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import edu.jhu.cobra.commons.value.IPrimitiveVal
import edu.jhu.cobra.commons.value.asciiFold

// Design: docs/design-declarations.md#signatureinfo-sealed

/**
 * The decoded signature section of a declaration entry: what the declaration
 * looks like, never what an analysis believes about it. One subtype per
 * describable subject kind; the subtype is selected at the entry level from
 * the entry's subject kind — the signature mapping carries no discriminator
 * of its own.
 */
public sealed interface SignatureInfo {
    /**
     * A callable declaration: parameter list and declared return type
     * (function and method subjects).
     *
     * @property params Declared parameters; position is list order.
     * @property returnType Declared return type; the returns classification is
     *   derived from it at load and never stored beside it.
     * @property framelessArities The argument counts at which php-src selects
     *   a frameless function for a call of this callable; each count is at
     *   most [MAX_FRAMELESS_ARITY]. Empty when none.
     * @property specialArities The argument counts, each 2 or more, at which
     *   php-src compiles every call it binds at compile time to one opcode
     *   reading its arguments. Empty when none.
     * @property ropeFormat The parameter whose constant value php-src compiles
     *   into a rope with the arguments after it; null when none.
     * @throws IllegalArgumentException If a count lies below the number of
     *   required parameters, or above the parameter count of a signature
     *   without a variadic parameter; a frameless count exceeds
     *   [MAX_FRAMELESS_ARITY]; a special count is below 2; or the rope format
     *   names no declared parameter, or one passed by reference or variadic.
     */
    public data class CallableSignature(
        val params: List<ParameterInfo> = emptyList(),
        val returnType: DeclaredType,
        val framelessArities: Set<Int> = emptySet(),
        val specialArities: Set<Int> = emptySet(),
        val ropeFormat: String? = null,
    ) : SignatureInfo {
        /** The most arguments a call may pass: the parameter count, unbounded with a variadic last parameter. */
        val maxArguments: Int
            get() = if (params.lastOrNull()?.variadic == true) Int.MAX_VALUE else params.size

        /** True when the signature states any one-opcode fact. */
        val declaresOpcodeFacts: Boolean
            get() = framelessArities.isNotEmpty() || specialArities.isNotEmpty() || ropeFormat != null

        init {
            val required = params.count { !it.optional }
            val outside = (framelessArities + specialArities).firstOrNull { it !in required..maxArguments }
            require(outside == null) {
                "Arity $outside lies outside the $required..$maxArguments arguments the signature admits"
            }
            val tooMany = framelessArities.firstOrNull { it > MAX_FRAMELESS_ARITY }
            require(tooMany == null) { "Frameless arity $tooMany exceeds $MAX_FRAMELESS_ARITY" }
            val tooFew = specialArities.firstOrNull { it < MIN_SPECIAL_ARITY }
            require(tooFew == null) { "Special arity $tooFew is below $MIN_SPECIAL_ARITY" }
            if (ropeFormat != null) {
                val format = params.firstOrNull { it.name == ropeFormat }
                require(format != null && !format.byRef && !format.variadic) {
                    "Rope format $ropeFormat names no plain declared parameter"
                }
            }
        }

        private companion object {
            /** php-src `find_frameless_function_info` rejects a call of more arguments. */
            const val MAX_FRAMELESS_ARITY = 3

            /** A one-operand compile has no operand order. */
            const val MIN_SPECIAL_ARITY = 2
        }
    }

    /**
     * A class-like declaration: its classifier, inheritance edges (class
     * subjects), the name its declaration spells, and the further names the
     * engine registers for it.
     *
     * @property classifier The declaration kind.
     * @property parent Case-folded parent class name, or null when none.
     * @property interfaces Case-folded implemented interface names.
     * @property isFinal The registered declaration's FINAL flag, local to this
     *   declaration, independent of the classifier and never inherited; null
     *   when unestablished, which proves neither value.
     * @property handlers The effective object-handler table alternatives of a
     *   builtin class; empty when none is established.
     * @property name The class name in the letter case its declaration spells,
     *   or null when the declaring source states none.
     * @property aliases The case-folded class aliases the engine registers for
     *   the class, each without a leading namespace separator.
     * @throws IllegalArgumentException If the parent or an interface name is
     *   blank, a table is null, or two tables share an id, the name is not a
     *   plain class name, two aliases fold to one key, or aliases are stated
     *   without a name.
     */
    @ConsistentCopyVisibility
    public data class ClassSignature private constructor(
        val classifier: Classifier,
        val parent: String?,
        val interfaces: List<String>,
        val isFinal: Boolean?,
        val handlers: List<HandlerTable>,
        val name: String?,
        val aliases: List<String>,
    ) : SignatureInfo {
        init {
            require(parent == null || parent.isNotBlank()) { "Class signature declares a blank parent" }
            require(interfaces.none { it.isBlank() }) { "Class signature declares a blank interface" }
            require(handlers.none { (it as HandlerTable?) == null }) { "Class signature holds a null handler table" }
            val repeated =
                handlers
                    .groupingBy { it.id }
                    .eachCount()
                    .entries
                    .firstOrNull { it.value > 1 }
            require(repeated == null) { "Class signature repeats handler table id ${repeated?.key}" }
            name?.let(::ClassSubject)
            require(aliases.toSet().size == aliases.size) { "Class signature repeats a class alias: $aliases" }
            require(name != null || aliases.isEmpty()) { "Class signature states class aliases without a name" }
        }

        public companion object {
            /** Folds the inheritance edges and the class aliases into the stored, compared form. */
            @JvmStatic
            @JsonCreator
            @Suppress("LongParameterList") // one parameter per stored field: the decoded key set
            public operator fun invoke(
                classifier: Classifier,
                parent: String? = null,
                interfaces: List<String> = emptyList(),
                isFinal: Boolean? = null,
                handlers: List<HandlerTable> = emptyList(),
                name: String? = null,
                aliases: List<String> = emptyList(),
            ): ClassSignature =
                ClassSignature(
                    classifier,
                    parent?.asciiFold(),
                    interfaces.map(String::asciiFold),
                    isFinal,
                    handlers,
                    name,
                    aliases.map { ClassSubject.parse(it).name },
                )
        }
    }

    /**
     * A typed value declaration: declared type and, when the declaring source
     * states one, the spelled literal value (constant and class-constant
     * subjects).
     */
    public data class TypedSignature(
        val type: DeclaredType,
        val value: String? = null,
    ) : SignatureInfo

    /**
     * A property declaration: declared type, visibility, and staticness
     * (property subjects).
     */
    public data class PropertySignature(
        val type: DeclaredType,
        val visibility: Visibility,
        val static: Boolean = false,
    ) : SignatureInfo
}

/**
 * One declared parameter of a callable. A pure data holder; position is list
 * order.
 *
 * @property name Declared parameter name, without the leading `$`.
 * @property type Declared parameter type.
 * @property optional True when the parameter has a default value.
 * @property byRef True when the parameter is taken by reference.
 * @property variadic True when the parameter collects the variadic tail.
 * @property namedExtras The extracted builtin policy for extra named arguments;
 *   null when unextracted. Only a variadic parameter may state a policy.
 * @property default The default the declaration spells when it is a PHP scalar
 *   literal (`false`, `null`, `0`, `'x'`); null when the parameter declares no
 *   default or one that is not such a literal (a constant, an expression, an
 *   array).
 * @property writes The type written whenever this argument is supplied, or null for an unspecified output.
 * @throws IllegalArgumentException If [writes] is present without [byRef] or names a type other than `int`,
 *   the name is blank, a nonvariadic
 *   parameter states a named-extra policy, or the default is stated on a
 *   parameter that is not optional, is variadic, or is not a scalar literal.
 */
public data class ParameterInfo(
    val name: String,
    val type: DeclaredType,
    val optional: Boolean = false,
    val byRef: Boolean = false,
    val variadic: Boolean = false,
    val namedExtras: NamedExtras? = null,
    val default: String? = null,
    val writes: DeclaredType? = null,
) {
    init {
        require(name.isNotBlank()) { "Parameter declares a blank name" }
        require(writes == null || byRef) { "Only a by-reference parameter declares writes" }
        require(writes == null || writes.raw == "int") { "Unsupported output type $writes for parameter $name" }
        require(variadic || namedExtras == null) { "Only a variadic parameter declares namedExtras" }
        require(
            default == null || (optional && !variadic),
        ) { "Only an optional nonvariadic parameter declares a default" }
        require(
            default == null || parsePhpScalarLiteral(default) != null,
        ) { "Default $default is not a scalar literal" }
    }

    /** The scalar [default] spells, or null when the parameter declares none. */
    @get:JsonIgnore
    val defaultValue: IPrimitiveVal?
        get() = default?.let(::parsePhpScalarLiteral)
}

/** An extracted builtin variadic policy; absence of extraction is null on [ParameterInfo]. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes(
    JsonSubTypes.Type(value = NamedExtras.Reject::class, name = "reject"),
    JsonSubTypes.Type(value = NamedExtras.Forward::class, name = "forward"),
)
public sealed interface NamedExtras {
    /**
     * Extra named arguments are refused at the zero-based start of a parsing group.
     *
     * @property position The reception position, which may precede the declared variadic tail.
     * @throws IllegalArgumentException If the position is negative.
     */
    @ConsistentCopyVisibility
    public data class Reject private constructor(
        val position: Int,
    ) : NamedExtras {
        init {
            require(position >= 0) { "Named-extra reception position must be non-negative: $position" }
        }

        public companion object {
            /** Rejects a missing reception position at the decoding boundary. */
            @JvmStatic
            @JsonCreator
            @Suppress("LongParameterList") // one parameter per stored field: the decoded key set
            public operator fun invoke(position: Int?): Reject =
                Reject(requireNotNull(position) { "Named-extra rejection requires a reception position" })
        }
    }

    /** Extra named arguments reach a target callable. */
    public data object Forward : NamedExtras
}

/** The closed set of class-like declaration kinds. */
public enum class Classifier { CLASS, INTERFACE, TRAIT, ENUM }

/** The closed set of member visibilities. */
public enum class Visibility { PUBLIC, PROTECTED, PRIVATE }
