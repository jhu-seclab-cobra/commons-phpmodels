package edu.jhu.cobra.commons.phpmodels

import com.fasterxml.jackson.module.kotlin.jacksonTypeRef
import java.io.InputStream

// Design: docs/design.md#vocabularyloader-policyloader-modelloader-internal

/** The two declared sections of a vocabulary document, as written in the file. */
internal data class VocabularyFile(
    val vulnTypes: List<VulnTypeEntry>,
    val sourceKinds: List<SourceKindEntry>,
)

/** One declared vulnerability type, before its name is interned. */
internal data class VulnTypeEntry(
    override val name: String,
    val description: String,
    val tokenizer: TokenizerLanguage? = null,
) : NamedEntry

/** One declared source kind, before its name is interned. */
internal data class SourceKindEntry(
    override val name: String,
    val description: String,
) : NamedEntry

/** The name every entry of a section is keyed by. */
internal sealed interface NamedEntry {
    val name: String
}

/** Decodes a [Vocabulary] document; where the document lives is the caller's choice. */
internal object VocabularyLoader {
    /** Returns the declarations of [input], leaving it open; a repeated name throws [VocabularyException]. */
    fun load(input: InputStream): Vocabulary {
        val file = ModelYaml.decode(input, jacksonTypeRef<VocabularyFile>())
        val vulnTypes = file.vulnTypes.declaredBy("vulnTypes") { VulnTypeId(it.name) }
        val sourceKinds = file.sourceKinds.declaredBy("sourceKinds") { SourceKindId(it.name) }
        return Vocabulary(
            vulnTypes = vulnTypes.mapValues { (id, entry) -> VulnTypeDecl(id, entry.description, entry.tokenizer) },
            sourceKinds = sourceKinds.mapValues { (id, entry) -> SourceKindDecl(id, entry.description) },
        )
    }

    // Keys the section's entries by interned identity, in file order. A repeated
    // name is a configuration mistake: one of the two declarations would be lost.
    private fun <K, E : NamedEntry> List<E>.declaredBy(
        section: String,
        identify: (E) -> K,
    ): Map<K, E> {
        val declared = LinkedHashMap<K, E>()
        for (entry in this) {
            if (declared.put(identify(entry), entry) != null) {
                throw VocabularyException("Duplicate $section entry '${entry.name}'")
            }
        }
        return declared
    }
}
