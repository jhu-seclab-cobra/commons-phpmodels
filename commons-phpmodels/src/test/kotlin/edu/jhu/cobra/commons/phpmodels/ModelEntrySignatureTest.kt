package edu.jhu.cobra.commons.phpmodels

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Signature handling of decoded entries: subtype narrowing per subject kind
 * and the completion of the value unit from a declared return type.
 *
 * - `integer output retains the input type` checks an optional write and a parameter without one.
 * - `invalid output declarations fail loading` rejects writes by value and unsupported types.
 * - `signature narrows per subject kind` — callable, class, typed (with its
 *   literal value), and property signatures selected by the entry's subject.
 * - `signature-only entry asserts existence` — an empty body beside a
 *   signature loads.
 * - `propagation beside a callable signature derives returns` — the
 *   value unit completes from the declared return type.
 * - `signature without propagation derives no returns` — absence of a flow
 *   annotation is not purity.
 * - `explicit returns beside a callable signature is rejected` — one fact,
 *   one source.
 * - `propagation without returns is rejected` — the unit is asserted whole.
 * - `variable signature is rejected` — superglobals are hand-declared.
 * - `stray key inside a signature is rejected` — strictness survives the
 *   narrowing.
 * - `classifier and visibility decode case-insensitively` — the lowercase
 *   file vocabulary maps onto the closed sets.
 * - `unknown classifier or visibility is rejected` — the sets are closed.
 * - `kind-mismatched signature shape is rejected` — a class signature's
 *   keys under a function subject.
 * - `class name and aliases decode` — the optional keys of a class signature.
 * - `class name that folds to another subject is rejected` — the name states
 *   the entry's own class.
 * - `class alias equal to the subject is rejected` — an alias is a further
 *   name.
 */
internal class ModelEntrySignatureTest {
    @Test
    fun `integer output retains the input type`() {
        val entry =
            loadModel(
                """
                - subject: {function: replace}
                  signature:
                    params:
                      - {name: subject, type: string}
                      - {name: count, type: mixed, byRef: true, optional: true, writes: int}
                    returnType: string
                """.trimIndent(),
            )
        val params = assertIs<SignatureInfo.CallableSignature>(entry.signature).params
        assertNull(params.first().writes)
        assertEquals(DeclaredType("mixed"), params.last().type)
        assertEquals(DeclaredType("int"), params.last().writes)
        assertNull(entry.body.returns)
    }

    @Test
    fun `invalid output declarations fail loading`() {
        for (fields in listOf("writes: int", "byRef: true, writes: string", "byRef: true, writes: 0")) {
            assertFailsWith<IllegalArgumentException>(fields) {
                loadModel(
                    """
                    - subject: {function: replace}
                      signature:
                        params: [{name: count, type: mixed, $fields}]
                        returnType: string
                    """.trimIndent(),
                )
            }
        }
    }

    @Test
    fun `signature narrows per subject kind`() {
        val entries =
            load(
                """
                - subject:
                    function: substr
                  signature:
                    params:
                      - name: string
                        type: string
                      - name: offset
                        type: int
                    returnType: string
                - subject:
                    class: mysqli
                  signature:
                    classifier: class
                    parent: Base
                    interfaces: [Traversable]
                - subject:
                    constant: PHP_EOL
                  signature:
                    type: string
                    value: "\n"
                - subject:
                    property: mysqli::${'$'}insert_id
                  signature:
                    type: string
                    visibility: public
                    static: false
                """.trimIndent(),
            )
        val callable = assertIs<SignatureInfo.CallableSignature>(assertIs<ModelEntry>(entries[0]).signature)
        assertEquals(2, callable.params.size)
        assertEquals(DeclaredType("string"), callable.returnType)
        val classSig = assertIs<SignatureInfo.ClassSignature>(assertIs<ModelEntry>(entries[1]).signature)
        assertEquals(Classifier.CLASS, classSig.classifier)
        assertEquals("base", classSig.parent)
        assertEquals(listOf("traversable"), classSig.interfaces)
        val typed = assertIs<SignatureInfo.TypedSignature>(assertIs<ModelEntry>(entries[2]).signature)
        assertEquals("\n", typed.value)
        val property = assertIs<SignatureInfo.PropertySignature>(assertIs<ModelEntry>(entries[3]).signature)
        assertEquals(Visibility.PUBLIC, property.visibility)
    }

    @Test
    fun `signature-only entry asserts existence`() {
        val model =
            loadModel(
                """
                - subject:
                    function: strlen
                  signature:
                    returnType: int
                """.trimIndent(),
            )
        assertEquals(true, model.body.isEmpty)
        assertNull(model.body.valueUnit())
    }

    @Test
    fun `propagation beside a callable signature derives returns`() {
        val model =
            loadModel(
                """
                - subject:
                    function: substr
                  signature:
                    params:
                      - name: string
                        type: string
                    returnType: string
                  propagation:
                    - from: argument(0)
                      to: return
                """.trimIndent(),
            )
        assertEquals(ReturnKind.STR, model.body.returns)
    }

    @Test
    fun `signature without propagation derives no returns`() {
        val model =
            loadModel(
                """
                - subject:
                    function: substr
                  signature:
                    returnType: string
                """.trimIndent(),
            )
        assertNull(model.body.returns)
    }

    @Test
    fun `explicit returns beside a callable signature is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    function: substr
                  signature:
                    returnType: string
                  returns: str
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `propagation without returns is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    function: strlen
                  propagation:
                    - from: argument(0)
                      to: return
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `variable signature is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    variable: ${'$'}_GET
                  signature:
                    type: array
                  sources:
                    - sourceKinds: [remote]
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `stray key inside a signature is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    constant: PHP_EOL
                  signature:
                    type: string
                    stray: 1
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `classifier and visibility decode case-insensitively`() {
        val entries =
            load(
                """
                - subject:
                    class: mysqli
                  signature:
                    classifier: Interface
                - subject:
                    property: mysqli::${'$'}insert_id
                  signature:
                    type: string
                    visibility: PROTECTED
                    static: true
                """.trimIndent(),
            )
        assertEquals(Classifier.INTERFACE, assertIs<SignatureInfo.ClassSignature>(entries[0].signature).classifier)
        val property = assertIs<SignatureInfo.PropertySignature>(entries[1].signature)
        assertEquals(Visibility.PROTECTED, property.visibility)
        assertEquals(true, property.static)
    }

    @Test
    fun `unknown classifier or visibility is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load("- subject:\n    class: mysqli\n  signature:\n    classifier: struct\n")
        }
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    property: mysqli::${'$'}p
                  signature:
                    type: string
                    visibility: internal
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `kind-mismatched signature shape is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load("- subject:\n    function: strlen\n  signature:\n    classifier: class\n")
        }
    }

    @Test
    fun `class name and aliases decode`() {
        val entries =
            load(
                """
                - subject:
                    class: domexception
                  signature:
                    classifier: class
                    parent: exception
                    name: DOMException
                    aliases: [Dom\DOMException]
                """.trimIndent(),
            )
        val signature = assertIs<SignatureInfo.ClassSignature>(entries[0].signature)
        assertEquals("DOMException", signature.name)
        assertEquals(listOf("dom\\domexception"), signature.aliases)
    }

    @Test
    fun `class name that folds to another subject is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load("- subject:\n    class: mysqli\n  signature:\n    classifier: class\n    name: Other\n")
        }
    }

    @Test
    fun `class alias equal to the subject is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                "- subject:\n    class: mysqli\n  signature:\n    classifier: class\n    name: MySQLi\n" +
                    "    aliases: [\\MYSQLI]\n",
            )
        }
    }
}
