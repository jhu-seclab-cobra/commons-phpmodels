package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.module.kotlin.jacksonTypeRef
import java.io.InputStream

// Design: docs/design-sets.md#provenanceloader-internal

/** The provenance document as written in the file, before validation. */
internal data class ProvenanceFile(
    val producer: String,
    val verification: Verification,
)

/** Decodes one set's [SetProvenance]; where the document lives is the caller's choice. */
internal object ProvenanceLoader {
    /** Returns the provenance [input] declares, leaving it open; a bad document throws [IllegalArgumentException]. */
    fun load(input: InputStream): SetProvenance {
        val file = ModelYaml.decode(input, jacksonTypeRef<ProvenanceFile>())
        return SetProvenance(file.producer, file.verification)
    }
}
