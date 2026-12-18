package edu.jhu.cobra.commons.phpmodels

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * The output contexts a sanitizers result element lists (design-bodies.md).
 *
 * - `listed contexts decode by their YAML names` — the four names read as [OutputContext] members.
 * - `an element without contexts covers every context` — the absent list decodes as null.
 * - `a malformed context list is rejected` — an empty list, an unknown name, and a list on a check.
 */
internal class SanitizerContextsTest {
    private fun sanitizer(element: String): SanitizerDecl =
        loadModel("- subject:\n    function: f\n  sanitizers:\n" + element.trimIndent().prependIndent("    ") + "\n")
            .body
            .sanitizers
            .orEmpty()
            .single()

    @Test
    fun `listed contexts decode by their YAML names`() {
        val decl =
            sanitizer(
                "- vulnTypes: [xss]\n  contexts: [element, attribute-double, attribute-single, attribute-unquoted]",
            )
        assertEquals(OutputContext.entries.toSet(), decl.contexts)
        assertEquals(setOf(VulnTypeId("xss")), decl.vulnTypes)
    }

    @Test
    fun `an element without contexts covers every context`() {
        assertNull(sanitizer("- vulnTypes: [xss]").contexts)
    }

    @Test
    fun `a malformed context list is rejected`() {
        assertFailsWith<IllegalArgumentException> { sanitizer("- vulnTypes: [xss]\n  contexts: []") }
        assertFailsWith<IllegalArgumentException> { sanitizer("- vulnTypes: [xss]\n  contexts: [script]") }
        assertFailsWith<IllegalArgumentException> {
            sanitizer("- vulnTypes: [xss]\n  contexts: [element]\n  check: {argument: argument(0), accepts: true}")
        }
    }
}
