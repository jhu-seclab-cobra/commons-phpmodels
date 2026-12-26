package edu.jhu.cobra.commons.phpmodels

import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * End-to-end decode of model documents through [ModelLoader]: the entry forms
 * and the document strictness. Signature handling:
 * [ModelEntrySignatureTest]; subject-kind admissibility:
 * [ModelEntryAdmissibilityTest]; signature-fixed port semantics:
 * [ModelEntryArityTest], [ModelEntryWrittenPortTest].
 *
 * - `entry decodes subject sections and condition` — subject, returns,
 *   propagation, sinks, and when-condition of one callable entry.
 * - `unchanged propagation decodes` — `unchanged: true` marks the flow that
 *   returns its input's value itself, and only a flow into the result takes it.
 * - `entries of every subject kind decode` — the seven one-key subject
 *   spellings route to their subtypes.
 * - `sanitizers section decodes to its vulnerability type sets` — the fifth assertion
 *   section round-trips through the loader.
 * - `generator keys are rejected` — the retired name/find/where/model form
 *   fails as unknown keys.
 * - `mixed-case vulnerability type and source kind references intern lowercased` — the
 *   Jackson decode path folds identity tokens like the interning path does.
 * - `entry asserting nothing is rejected` — no signature and no section.
 * - `unknown subject kind is rejected` — closed wrapper-key set.
 * - `second document in one stream is rejected` — entries after a `---`
 *   separator never drop silently.
 * - `duplicate key in one mapping is rejected` — a doubled key never decodes
 *   last-wins, at the entry level and inside a propagation pair.
 */
internal class ModelLoaderTest {
    @Test
    fun `entry decodes subject sections and condition`() {
        val model =
            loadModel(
                """
                - subject:
                    function: Settype
                  when: [_, string]
                  returns: str
                  propagation:
                    - from: argument(0)
                      to: return
                  sinks:
                    - port: argument(0)
                      vulnType: sqli
                """.trimIndent(),
            )
        assertEquals(FunctionSubject("settype"), model.subject)
        assertEquals(ArgPattern(listOf(null, StrVal("string"))), model.condition)
        assertEquals(ReturnKind.STR, model.body.returns)
        assertEquals(listOf(Propagation(from = Port.Argument(0), to = Port.Return)), model.body.propagation)
        assertEquals(listOf(SinkDecl(Port.Argument(0), VulnTypeId("sqli"))), model.body.sinks)
    }

    @Test
    fun `duplicate entries compare scalar prefix and Bit mask together`() {
        fun entry(scalar: Int = 1, prefix: String = "a", mask: String = "1") =
            """
            - subject: {function: f}
              when: [$scalar, {caselessPrefix: '$prefix'}, {bitsSet: $mask}]
              returns: any
            """.trimIndent()
        val first = entry()
        val duplicate = assertFailsWith<IllegalArgumentException> { load("$first\n${entry(mask = "0x01")}") }
        assertContains(duplicate.message.orEmpty(), "Duplicate entry for function f under condition")
        for (other in listOf(entry(scalar = 2), entry(prefix = "b"), entry(mask = "3"))) {
            assertEquals(2, load("$first\n$other").size, other)
        }
    }

    @Test
    fun `unchanged propagation decodes`() {
        val model =
            loadModel(
                """
                - subject:
                    method: Clock::advance
                  returns: any
                  propagation:
                    - from: this
                      to: return
                      unchanged: true
                    - from: argument(0)
                      to: return
                """.trimIndent(),
            )
        assertEquals(
            listOf(
                Propagation(from = Port.Receiver, to = Port.Return, unchanged = true),
                Propagation(from = Port.Argument(0), to = Port.Return),
            ),
            model.body.propagation,
        )
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    function: pick
                  returns: any
                  propagation:
                    - from: argument(0)
                      to: argument(1)
                      unchanged: true
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `entries of every subject kind decode`() {
        val entries =
            load(
                """
                - subject:
                    function: strlen
                  returns: num
                - subject:
                    class: mysqli
                  signature:
                    classifier: class
                - subject:
                    method: mysqli::query
                  returns: any
                - subject:
                    class_constant: mysqli::MYSQLI_REPORT_ERROR
                  signature:
                    type: int
                - subject:
                    property: mysqli::${'$'}insert_id
                  signature:
                    type: string
                    visibility: public
                - subject:
                    constant: PHP_EOL
                  signature:
                    type: string
                - subject:
                    variable: ${'$'}_GET
                  sources:
                    - sourceKinds: [remote]
                """.trimIndent(),
            )
        val subjects = entries.map { assertIs<ModelEntry>(it).subject }
        assertEquals(
            listOf(
                FunctionSubject("strlen"),
                ClassSubject("mysqli"),
                MethodSubject("mysqli", "query"),
                ClassConstantSubject("mysqli", "MYSQLI_REPORT_ERROR"),
                PropertySubject("mysqli", "insert_id"),
                ConstantSubject("PHP_EOL"),
                VariableSubject("_GET"),
            ),
            subjects,
        )
    }

    @Test
    fun `sanitizers section decodes to its vulnerability type sets`() {
        val model =
            loadModel(
                """
                - subject:
                    function: mysqli_real_escape_string
                  sanitizers:
                    - vulnTypes: [sqli, xss]
                """.trimIndent(),
            )
        assertEquals(
            listOf(SanitizerDecl(setOf(VulnTypeId("sqli"), VulnTypeId("xss")))),
            model.body.sanitizers,
        )
    }

    @Test
    fun `generator keys are rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    function: strlen
                  name: string-length
                  find: function
                  where:
                    - constraint: name
                      pattern: strlen
                  model:
                    returns: num
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `mixed-case vulnerability type and source kind references intern lowercased`() {
        val entries =
            load(
                """
                - subject:
                    method: mysqli::query
                  sinks:
                    - port: argument(0)
                      vulnType: SQLI
                - subject:
                    variable: ${'$'}_GET
                  sources:
                    - sourceKinds: [Remote]
                """.trimIndent(),
            )
        assertEquals(
            listOf(SinkDecl(Port.Argument(0), VulnTypeId("sqli"))),
            assertIs<ModelEntry>(entries[0]).body.sinks,
        )
        assertEquals(
            listOf(SourceDecl(setOf(SourceKindId("remote")))),
            assertIs<ModelEntry>(entries[1]).body.sources,
        )
    }

    @Test
    fun `entry asserting nothing is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    function: strlen
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `unknown subject kind is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    trait: foo
                  returns: any
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `second document in one stream is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    function: strlen
                  returns: num
                ---
                - subject:
                    function: substr
                  returns: str
                """.trimIndent(),
            )
        }
    }

    @Test
    fun `duplicate key in one mapping is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    function: strlen
                  returns: str
                  returns: num
                """.trimIndent(),
            )
        }
        assertFailsWith<IllegalArgumentException> {
            load(
                """
                - subject:
                    function: substr
                  returns: str
                  propagation:
                    - from: argument(0)
                      from: argument(1)
                      to: return
                """.trimIndent(),
            )
        }
    }
}
