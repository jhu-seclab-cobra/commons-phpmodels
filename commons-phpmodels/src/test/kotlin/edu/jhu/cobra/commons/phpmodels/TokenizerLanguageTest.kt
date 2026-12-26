package edu.jhu.cobra.commons.phpmodels

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The tokenizer language a vulnerability type's vocabulary entry holds.
 *
 * - `a vocabulary entry without a tokenizer holds none` — the field is optional.
 * - `a source kind entry never holds a tokenizer` — the strict decode rejects the key.
 * - `a language runs from its start state over bytes` — `run` is the transition function over a string.
 * - `a language may declare no target state` — the key is optional.
 * - `the first matching rule decides, and an unmatched byte takes otherwise or stays` — rule order and the default.
 * - `a tracked state branches on the word spelled since entry` — `ifWord`, case folding, prefix and extension.
 * - `a state that keeps a word carries it past the state that spelled it` — `keep`, and `keep` with `track`: only the
 *   kept word is spelled.
 * - `an embedded language is read beside the states that embed it` — `embeds`: start, moves, end, context and target.
 * - `a malformed embedded language or kept word is rejected` — the checks of a language hold in an embedded one, and
 *   two states with one name.
 * - `a rule applies in its mode and can set another one` — `modes`, `ifMode`, `mode`: the first mode, the name of a
 *   state in another one, the word a mode change drops, and the context in every mode.
 * - `a malformed mode is rejected` — a bad name, an undeclared mode, a mode no text reaches.
 * - `states lists every state including the tracked prefixes` — the set an unknown text expands to.
 * - `step and run read each character as one Latin-1 byte` — a value above 255 is rejected.
 * - `an undeclared state is rejected even for empty text` — validates the initial state before reading
 * - `a malformed language is rejected` — unknown names, misplaced `ifWord`, tracked start or target, bad words, a state
 *   no text reaches.
 * - `a state names the output context that lists it` — `context`, an unlisted state, and a malformed context list.
 * - `target entries are the targets and the states one byte before one` — `targetEntries`, empty without a target.
 * - `the states of a script element start in its tag and those of its block after the tag` — `scriptElementStates` and
 *   `scriptBlockStates`, both empty in a language without script code.
 * - `a text without some characters reaches fewer states` — `reachable`, and an undeclared state.
 * - `a set of states reads a text as its members do` — `stateSets`: one object per member set, and a value above 255.
 * - `equal languages compare equal and a differing redeclaration conflicts` — merge compares the language.
 */
internal class TokenizerLanguageTest {
    private val linkLanguage =
        """
        vulnTypes:
          - name: link
            description: Link injection
            tokenizer:
              start: text
              targets: [value]
              words:
                link-attribute: [href, src]
              states:
                text:
                  rules:
                    - {chars: '[<]', next: tag}
                tag:
                  rules:
                    - {chars: '[ ]', next: name-start}
                    - {chars: '[>]', next: text}
                name-start:
                  rules:
                    - {chars: '[ ]', next: name-start}
                    - {chars: '[>]', next: text}
                  otherwise: name
                name:
                  track: link-attribute
                  rules:
                    - {chars: '[=]', next: value, ifWord: link-attribute}
                    - {chars: '[=]', next: other-value}
                    - {chars: '[>]', next: text}
                other-value:
                  rules:
                    - {chars: '[>]', next: text}
                value:
                  rules:
                    - {chars: '[>]', next: text}
        sourceKinds: []
        """.trimIndent()

    // The content of `style` and `title` ends only at the end tag of the same name, after attributes too.
    private val contentLanguage =
        """
        vulnTypes:
          - name: link
            description: Link injection
            tokenizer:
              start: text
              words:
                content-element: [style, title]
              states:
                text:
                  rules:
                    - {chars: '[<]', next: tag-open}
                tag-open:
                  rules:
                    - {chars: '[A-Za-z]', next: name}
                  otherwise: text
                name:
                  track: content-element
                  rules:
                    - {chars: '[ ]', next: tag}
                    - {chars: '[>]', next: content, ifWord: content-element}
                    - {chars: '[>]', next: text}
                tag:
                  keep: true
                  rules:
                    - {chars: '[>]', next: content, ifWord: content-element}
                    - {chars: '[>]', next: text}
                content:
                  keep: true
                  rules:
                    - {chars: '[/]', next: end}
                end:
                  keep: true
                  rules:
                    - {chars: '[A-Za-z]', next: end-name}
                  otherwise: content
                end-name:
                  keep: true
                  track: content-element
                  rules:
                    - {chars: '[>]', next: text, ifWord: content-element}
                    - {chars: '[>]', next: content}
        sourceKinds: []
        """.trimIndent()

    // The text between `{` and `</` holds strings of a language of its own.
    private val blockLanguage =
        """
        vulnTypes:
          - name: link
            description: Link injection
            tokenizer:
              start: text
              contexts:
                element: [text]
              embedded:
                code:
                  start: plain
                  targets: [string]
                  contexts:
                    script: [plain]
                    attribute-double: [string]
                  states:
                    plain: {rules: [{chars: '["]', next: string}]}
                    string: {rules: [{chars: '["]', next: plain}]}
              states:
                text: {rules: [{chars: '[{]', next: block}]}
                block: {embeds: code, rules: [{chars: '[<]', next: block-end}]}
                block-end: {embeds: code, rules: [{chars: '[/]', next: text}], otherwise: block}
        sourceKinds: []
        """.trimIndent()

    // A `style` tag opens content, but not between a `<svg ` tag and `<svg/`.
    private val modeLanguage =
        """
        vulnTypes:
          - name: link
            description: Link injection
            tokenizer:
              start: text
              contexts:
                element: [text]
              modes: [outer, inner]
              words:
                known-element: [style, svg]
                content-element: [style]
                inner-element: [svg]
              embedded:
                code: {start: plain, states: {plain: {rules: [{chars: '["]', next: string}]}, string: {}}}
              states:
                text: {rules: [{chars: '[<]', next: tag-open}, {chars: '[{]', next: block}]}
                block: {embeds: code, rules: [{chars: '[}]', next: text}]}
                tag-open: {rules: [{chars: '[A-Za-z]', next: name}], otherwise: text}
                name:
                  track: known-element
                  rules:
                    - {chars: '[ ]', next: tag, ifWord: inner-element, mode: inner}
                    - {chars: '[/]', next: tag, ifWord: inner-element, ifMode: inner, mode: outer}
                    - {chars: '[ /]', next: tag}
                tag:
                  keep: true
                  rules:
                    - {chars: '[>]', next: content, ifWord: content-element, ifMode: outer}
                    - {chars: '[>]', next: text}
                content: {}
        sourceKinds: []
        """.trimIndent()

    private fun load(yaml: String): Vocabulary = VocabularyLoader.load(yaml.byteInputStream())

    private fun linkType(yaml: String = linkLanguage): TokenizerLanguage =
        assertNotNull(load(yaml).vulnTypes.getValue(VulnTypeId("link")).tokenizer)

    private fun TokenizerLanguage.after(text: String): String = run(start, text).name

    @Test
    fun `a vocabulary entry without a tokenizer holds none`() {
        val vocabulary = load("vulnTypes:\n  - name: sqli\n    description: SQL injection\nsourceKinds: []\n")
        assertNull(vocabulary.vulnTypes.getValue(VulnTypeId("sqli")).tokenizer)
    }

    @Test
    fun `a source kind entry never holds a tokenizer`() {
        val yaml =
            """
            vulnTypes: []
            sourceKinds:
              - name: remote
                description: Remote input
                tokenizer: {start: text, targets: [text], states: {text: {}}}
            """.trimIndent()
        assertFailsWith<IllegalArgumentException> { load(yaml) }
    }

    @Test
    fun `a language runs from its start state over bytes`() {
        val language = linkType()
        assertEquals("text", language.start.name)
        assertEquals(setOf("value"), language.targets.map { it.name }.toSet())
        assertEquals("text", language.after("plain text"))
        assertEquals("tag", language.after("a <"))
        assertEquals("text", language.after("<>"))
        assertEquals("text", language.after(""))
    }

    @Test
    fun `a language may declare no target state`() {
        val language = linkType(linkLanguage.replace("targets: [value]\n", "\n"))
        assertEquals(emptySet(), language.targets)
        assertEquals("value", language.after("< href="))
    }

    @Test
    fun `the first matching rule decides, and an unmatched byte takes otherwise or stays`() {
        val language = linkType()
        assertEquals("tag", language.after("<x"))
        assertEquals("name-start", language.after("< "))
        assertEquals("name-start", language.after("<  "))
        assertEquals("name", language.after("< z"))
        assertEquals("name", language.after("< zz"))
        assertEquals("text", language.after("< z>"))
    }

    @Test
    fun `a tracked state branches on the word spelled since entry`() {
        val language = linkType()
        assertEquals("value", language.after("< href="))
        assertEquals("value", language.after("< SRC="))
        assertEquals("value", language.after("< HrEf="))
        assertEquals("other-value", language.after("< hre="))
        assertEquals("other-value", language.after("< hrefx="))
        assertEquals("other-value", language.after("< xhref="))
        assertEquals("other-value", language.after("< srcs="))
        assertEquals("other-value", language.after("< a="))
        assertEquals("value", language.after("< a> < src="))
        assertEquals("name:hre", language.after("< hre"))
    }

    @Test
    fun `a state that keeps a word carries it past the state that spelled it`() {
        val language = linkType(contentLanguage)
        assertEquals("content:style", language.after("<style>"))
        assertEquals("content:style", language.after("<STYLE a b>"))
        assertEquals("content:title", language.after("<title a>"))
        assertEquals("text", language.after("<b a>"))
        assertEquals("text", language.after("<styles a>"))
        assertEquals("end-name:title:ti", language.after("<title>/ti"))
        assertEquals("text", language.after("<title a>x/Title>"))
        assertEquals("content:title", language.after("<title a>x/style>"))
        assertEquals("content:title", language.after("<title a>x/titles>"))
        assertEquals("tag", language.after("<title a>x/title><b "))
    }

    @Test
    fun `an embedded language is read beside the states that embed it`() {
        val language = linkType(blockLanguage)
        assertEquals("block+plain", language.after("{"))
        assertEquals("block+string", language.after("{\""))
        assertEquals("block-end+string", language.after("{\"<"))
        assertEquals("block+plain", language.after("{\"<\""))
        assertEquals("text", language.after("{\"</"))
        assertEquals("block+plain", language.after("{\"</{"))
        assertEquals(OutputContext.SCRIPT, language.context(language.run(language.start, "{x")))
        assertEquals(OutputContext.ATTRIBUTE_DOUBLE, language.context(language.run(language.start, "{\"<")))
        assertEquals(OutputContext.ELEMENT, language.context(language.start))
        assertEquals(setOf("block+string", "block-end+string"), language.targets.map { it.name }.toSet())
        val embedding = setOf("block", "block-end").flatMap { listOf("$it+plain", "$it+string") }
        assertEquals(setOf("text") + embedding, language.states.map { it.name }.toSet())
    }

    @Test
    fun `a malformed embedded language or kept word is rejected`() {
        fun broken(
            yaml: String,
            expected: String,
        ) {
            val failure = assertFailsWith<IllegalArgumentException> { load(yaml) }
            assertTrue(expected in failure.message.orEmpty(), failure.message)
        }
        broken(blockLanguage.replace("next: string}", "next: nowhere}"), "nowhere")
        broken(blockLanguage.replace("code:\n", "Code:\n"), "Code")
        broken(blockLanguage.replace("element: [text]", "element: [text, block]"), "block")
        broken(contentLanguage.replace("tag:\n          keep: true", "tag:\n          keep: false"), "ifWord")
        broken(contentLanguage.replace("[style, title]", "['a', 'a:a']"), "end-name:a:a")
    }

    @Test
    fun `a rule applies in its mode and can set another one`() {
        val language = linkType(modeLanguage)
        assertEquals("content", language.after("<style >"))
        assertEquals("text", language.after("<b ><svg/>"))
        assertEquals("tag:svg", language.after("<svg/"))
        assertEquals("tag@inner", language.after("<svg "))
        assertEquals("name:st@inner", language.after("<svg ><st"))
        assertEquals("tag:style@inner", language.after("<svg ><style "))
        assertEquals("text@inner", language.after("<svg ><style >"))
        assertEquals("block@inner+string", language.after("<svg >{\""))
        assertEquals("tag", language.after("<svg ><style ><svg/"))
        assertEquals("content", language.after("<svg ><svg/><style >"))
        assertEquals(OutputContext.ELEMENT, language.context(language.run(language.start, "<svg >")))
    }

    @Test
    fun `a malformed mode is rejected`() {
        fun broken(
            modes: String,
            expected: String,
        ) {
            val yaml = modeLanguage.replace("modes: [outer, inner]", modes)
            val failure = assertFailsWith<IllegalArgumentException> { load(yaml) }
            assertTrue(expected in failure.message.orEmpty(), failure.message)
        }
        broken("modes: [outer, inner, Third]", "Third")
        broken("modes: [outer, inner, third]", "third")
        broken("modes: [inner]", "outer")
        broken("modes: [outer]", "inner")
    }

    @Test
    fun `states lists every state including the tracked prefixes`() {
        val language = linkType()
        val names = language.states.map { it.name }.toSet()
        val untracked = setOf("text", "tag", "name-start", "other-value", "value")
        val prefixes = setOf("name:h", "name:hr", "name:hre", "name:href", "name:s", "name:sr", "name:src")
        assertEquals(untracked + "name" + prefixes, names)
        assertTrue(language.start in language.states)
        assertTrue(language.targets.all { it in language.states })
    }

    @Test
    fun `step and run read each character as one Latin-1 byte`() {
        val language = linkType()
        assertEquals("text", language.after("éÿ"))
        assertFailsWith<IllegalArgumentException> { language.run(language.start, "Ā") }
        assertFailsWith<IllegalArgumentException> { language.step(language.start, 256) }
        assertFailsWith<IllegalArgumentException> { language.step(language.start, -1) }
    }

    @Test
    fun `an undeclared state is rejected even for empty text`() {
        val language = linkType()
        val unknown = TokenizerState("unknown")
        assertFailsWith<IllegalArgumentException> { language.step(unknown, 0) }
        assertFailsWith<IllegalArgumentException> { language.run(unknown, "") }
        assertFailsWith<IllegalArgumentException> { language.run(unknown, "x") }
    }

    @Test
    fun `a malformed language is rejected`() {
        fun broken(
            from: String,
            to: String,
            expected: String,
        ) {
            val failure = assertFailsWith<IllegalArgumentException> { load(linkLanguage.replace(from, to)) }
            assertTrue(expected in failure.message.orEmpty(), failure.message)
        }
        broken("start: text", "start: nowhere", "nowhere")
        broken("targets: [value]", "targets: [nowhere]", "nowhere")
        broken("targets: [value]", "targets: [name]", "name")
        broken("start: text", "start: name", "name")
        broken("{chars: '[<]', next: tag}", "{chars: '[<]', next: nowhere}", "nowhere")
        broken("otherwise: name", "otherwise: nowhere", "nowhere")
        broken("{chars: '[<]', next: tag}", "{chars: '[<]', next: tag, ifWord: link-attribute}", "ifWord")
        broken("ifWord: link-attribute", "ifWord: missing", "missing")
        broken("track: link-attribute", "track: missing", "missing")
        broken("value:\n          rules:", "value:\n          embeds: missing\n          rules:", "missing")
        broken("      states:\n        text:", "      states:\n        island: {}\n        text:", "island")
        broken("[href, src]", "[]", "link-attribute")
        broken("[href, src]", "[href, '']", "link-attribute")
        broken("[href, src]", "['hĀ']", "link-attribute")
        broken("name-start:\n", "Name_Start:\n", "Name_Start")
    }

    @Test
    fun `a state names the output context that lists it`() {
        val contexts = "      contexts:\n        element: [text]\n        attribute-unquoted: [value, other-value]\n"
        val yaml = linkLanguage.replace("sourceKinds: []", contexts + "sourceKinds: []")
        val language = linkType(yaml)
        assertEquals(OutputContext.ELEMENT, language.context(language.run(language.start, "a")))
        assertEquals(OutputContext.ATTRIBUTE_UNQUOTED, language.context(language.run(language.start, "< href=")))
        assertEquals(OutputContext.ATTRIBUTE_UNQUOTED, language.context(language.run(language.start, "< a=")))
        assertNull(language.context(language.run(language.start, "<")))
        assertNull(linkType().context(linkType().start))
        fun broken(
            to: String,
            expected: String,
        ) {
            val failure = assertFailsWith<IllegalArgumentException> { load(yaml.replace("element: [text]", to)) }
            assertTrue(expected in failure.message.orEmpty(), failure.message)
        }
        broken("element: [name]", "name")
        broken("element: [nowhere]", "nowhere")
        broken("element: [value]", "value")
        broken("comment: [text]", "comment")
    }

    @Test
    fun `target entries are the targets and the states one byte before one`() {
        assertEquals(setOf("value", "name:href", "name:src"), linkType().targetEntries.map { it.name }.toSet())
        val language = linkType(linkLanguage.replace("targets: [value]\n", "\n"))
        assertEquals(emptySet(), language.targetEntries)
    }

    @Test
    fun `the states of a script element start in its tag and those of its block after the tag`() {
        val states =
            """
                text:
                  rules:
                    - {chars: '[<]', next: tag}
                tag:
                  rules:
                    - {chars: '[s]', next: script-tag}
                    - {chars: '[>]', next: text}
                script-tag:
                  rules:
                    - {chars: '[>]', next: code}
                    - {chars: '["]', next: value}
                value:
                  rules:
                    - {chars: '["]', next: script-tag}
                code:
                  rules:
                    - {chars: '["]', next: string}
                    - {chars: '[<]', next: text}
                string:
                  rules:
                    - {chars: '["]', next: code}
                    - {chars: '[<]', next: text}
              contexts:
                script: [code]
                attribute-double: [value, string]
            """.trimIndent().prependIndent("      ")
        val yaml = "vulnTypes:\n  - name: link\n    description: Link injection\n    tokenizer:\n      start: text\n" +
            "      states:\n$states\nsourceKinds: []\n"
        val language = linkType(yaml)
        val element = setOf("tag", "script-tag", "value", "code", "string")
        assertEquals(element, language.scriptElementStates.map { it.name }.toSet())
        assertEquals(setOf("code", "string"), language.scriptBlockStates.map { it.name }.toSet())
        assertEquals(emptySet(), linkType().scriptElementStates + linkType().scriptBlockStates)
    }

    @Test
    fun `a text without some characters reaches fewer states`() {
        val language = linkType()
        val value = setOf(language.run(language.start, "< href="))
        assertEquals(value, language.reachable(value, without = setOf('>')))
        assertEquals(language.states, language.reachable(value, without = emptySet()))
        val valueOrText = value + language.start
        assertEquals(valueOrText, language.reachable(value, without = setOf('<')))
        assertEquals(emptySet(), language.reachable(emptySet(), without = emptySet()))
        val foreign = linkType(contentLanguage).states.first { it.name == "tag-open" }
        assertFailsWith<IllegalArgumentException> { language.reachable(setOf(foreign), without = emptySet()) }
    }

    @Test
    fun `a set of states reads a text as its members do`() {
        for (language in listOf(linkLanguage, contentLanguage, blockLanguage, modeLanguage).map(::linkType)) {
            val sets = language.stateSets()
            for (text in listOf("", "< href=", "a>< src=b", "<svg ><style ></style>", "{\"a</\"b\"", "\u00e4>")) {
                val read = sets.of(language.states).run(text)
                assertEquals(language.states.map { language.run(it, text) }.toSet(), read.states, "after '$text'")
                assertSame(sets.of(read.states), read)
            }
            assertEquals(emptySet(), sets.of(emptySet()).run("< href=").states)
            assertFailsWith<IllegalArgumentException> { sets.of(language.states).run("\u0100") }
        }
        val foreign = linkType(contentLanguage).states.first { it.name == "tag-open" }
        assertFailsWith<IllegalArgumentException> { linkType().stateSets().of(listOf(foreign)) }
    }

    @Test
    fun `equal languages compare equal and a differing redeclaration conflicts`() {
        val one = load(linkLanguage)
        val same = load(linkLanguage)
        assertEquals(one.vulnTypes.getValue(VulnTypeId("link")), same.vulnTypes.getValue(VulnTypeId("link")))
        assertEquals(one, one.merge(same))
        val other = load(linkLanguage.replace("[href, src]", "[href]"))
        assertNotEquals(one.vulnTypes, other.vulnTypes)
        val failure = assertFailsWith<VocabularyException> { one.merge(other) }
        assertTrue("link" in failure.message.orEmpty(), failure.message)
        val bare = load("vulnTypes:\n  - name: link\n    description: Link injection\nsourceKinds: []\n")
        assertFailsWith<VocabularyException> { one.merge(bare) }
    }
}
