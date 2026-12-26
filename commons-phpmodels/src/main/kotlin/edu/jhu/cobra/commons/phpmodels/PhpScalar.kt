package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.databind.JsonNode
import edu.jhu.cobra.commons.value.BoolVal
import edu.jhu.cobra.commons.value.FloatVal
import edu.jhu.cobra.commons.value.IPrimitiveVal
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.NullVal
import edu.jhu.cobra.commons.value.StrVal
import edu.jhu.cobra.commons.value.asciiFold

// Design: docs/design-bodies.md#argumentcheck

/** Reads one YAML scalar as the PHP scalar it spells; a mapping or sequence throws, naming [role] (impl.md). */
internal inline fun JsonNode.toPhpScalar(
    role: String,
    invalid: (String) -> IllegalArgumentException = ::IllegalArgumentException,
): IPrimitiveVal =
    when {
        isBoolean -> BoolVal(booleanValue())
        isIntegralNumber && canConvertToLong() -> IntVal(longValue())
        isNumber -> FloatVal(doubleValue())
        isNull -> NullVal
        isTextual -> StrVal(textValue())
        else -> throw invalid("$role must be a scalar, got: $this")
    }

/** The scalar a parameter default spells, or null for an unsupported spelling (design-declarations.md). */
internal fun parsePhpScalarLiteral(spelled: String): IPrimitiveVal? {
    val quoted = spelled.length >= 2 && spelled.first() in "'\"" && spelled.last() == spelled.first()
    val folded = spelled.asciiFold()
    return when {
        folded == "true" -> BoolVal(true)
        folded == "false" -> BoolVal(false)
        folded == "null" -> NullVal
        quoted && '\\' !in spelled -> StrVal(spelled.substring(1, spelled.length - 1))
        INTEGER.matches(spelled) -> spelled.toLongOrNull()?.let(::IntVal)
        DECIMAL.matches(spelled) -> FloatVal(spelled.toDouble())
        else -> null
    }
}

private val INTEGER = Regex("-?\\d+")
private val DECIMAL = Regex("-?\\d+\\.\\d+")
