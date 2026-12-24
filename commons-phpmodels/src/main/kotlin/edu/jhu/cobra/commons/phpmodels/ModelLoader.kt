package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.module.kotlin.jacksonTypeRef
import java.io.InputStream

// Design: docs/design.md#vocabularyloader-policyloader-modelloader-internal

/** Decodes one model document's entries in file order; the set loader verifies their vocabulary references. */
internal object ModelLoader {
    /** Reads entries in file order, leaving [input] open; a bad or repeated one throws [IllegalArgumentException]. */
    fun load(input: InputStream): List<ModelEntry> {
        val entries = ModelYaml.decode(input, jacksonTypeRef<List<ModelEntry>>())
        val keys = HashSet<Pair<ModelSubject, ArgPattern?>>()
        for (entry in entries) {
            require(keys.add(entry.subject to entry.condition)) {
                "Duplicate entry for ${entry.subject} under condition ${entry.condition ?: "none"}"
            }
        }
        return entries
    }
}
