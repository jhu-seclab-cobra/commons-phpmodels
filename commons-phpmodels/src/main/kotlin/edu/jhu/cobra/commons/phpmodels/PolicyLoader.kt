package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.module.kotlin.jacksonTypeRef
import java.io.InputStream

// Design: docs/design.md#vocabularyloader-policyloader-modelloader-internal

/** One policy row as written in the file, before its tags are interned. */
internal data class PolicyRowEntry(
    val sourceKind: String,
    val enables: List<String>,
)

/** Decodes the policy rows of a YAML document, validating every name against a [Vocabulary]. */
internal object PolicyLoader {
    /** Returns the policy rows in file order, [input] left open; an undeclared name throws [VocabularyException]. */
    fun load(
        input: InputStream,
        vocabulary: Vocabulary,
    ): List<PolicyRow> =
        ModelYaml.decode(input, jacksonTypeRef<List<PolicyRowEntry>>()).map { row ->
            PolicyRow(
                sourceKind = vocabulary.requireSourceKind(row.sourceKind),
                enables = row.enables.map(vocabulary::requireVulnType).toSet(),
            )
        }
}
