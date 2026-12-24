package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.annotation.JsonCreator

// Design: docs/design-bodies.md#sinkdecl-sanitizerdecl

/**
 * The place in an HTML document a value is written into, as far as an encoding sanitizer depends on it: element
 * content, or an attribute value by its delimiter. A tokenizer state names at most one; a sanitizer element that lists
 * some covers its vulnerability types only there.
 *
 * @property id The name the YAML files write.
 */
public enum class OutputContext(
    public val id: String,
) {
    /** Text between tags, where `<` opens markup. */
    ELEMENT("element"),

    /** An attribute value inside double quotes, which `"` ends. */
    ATTRIBUTE_DOUBLE("attribute-double"),

    /** An attribute value inside single quotes, which `'` ends. */
    ATTRIBUTE_SINGLE("attribute-single"),

    /** An attribute value without quotes, which white space or `>` ends. */
    ATTRIBUTE_UNQUOTED("attribute-unquoted"),
    ;

    public companion object {
        /**
         * The context the YAML name [id] names.
         *
         * @throws IllegalArgumentException If [id] names no context.
         */
        @JvmStatic
        @JsonCreator
        public fun of(id: String): OutputContext =
            entries.firstOrNull { it.id == id }
                ?: throw IllegalArgumentException("Unknown output context '$id' (declared: ${entries.map { it.id }})")
    }
}
