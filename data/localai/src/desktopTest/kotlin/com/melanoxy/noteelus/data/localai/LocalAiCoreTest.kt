package com.melanoxy.noteelus.data.localai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalAiCoreTest {

    @Test
    fun detectLanguageHeuristicIdentifiesMajorScriptsAndLatinLanguages() {
        assertEquals("ja", detectLanguageHeuristic("こんにちは、これは日本語のテストです。"))
        assertEquals("ko", detectLanguageHeuristic("안녕하세요 오늘 날씨가 정말 좋네요"))
        assertEquals("zh", detectLanguageHeuristic("这是一个本地人工智能翻译测试"))
        assertEquals("ru", detectLanguageHeuristic("Привет мир, как дела сегодня?"))
        assertEquals("ar", detectLanguageHeuristic("مرحبا بالعالم هذا اختبار للترجمة"))
        assertEquals("fr", detectLanguageHeuristic("Bonjour, nous allons tester la traduction locale avec cette note."))
        assertEquals("en", detectLanguageHeuristic("The quick summary that we have for this project is ready."))
        assertEquals("es", detectLanguageHeuristic("¿Cómo estás? Este es un resumen para la reunión de mañana."))
        assertEquals("de", detectLanguageHeuristic("Das ist eine Zusammenfassung für das nächste Treffen mit dem Team."))
        assertEquals("pt", detectLanguageHeuristic("Não podemos esquecer a reunião com a equipe amanhã."))
        assertEquals("en", detectLanguageHeuristic("   "))
        // Short CJK words & French curly apostrophes
        assertEquals("zh", detectLanguageHeuristic("你好"))
        assertEquals("ko", detectLanguageHeuristic("안녕"))
        assertEquals("ja", detectLanguageHeuristic("あ"))
        assertEquals("fr", detectLanguageHeuristic("L’équipe d’aujourd’hui"))
    }

    @Test
    fun stripThinkingTagsHandlesMultilineAndUnclosedBlocks() {
        assertEquals("Final answer", stripThinkingTags("<think>\nstep 1\nstep 2\n</think>\nFinal answer"))
        assertEquals("Prefix", stripThinkingTags("Prefix<think>unclosed reasoning"))
    }

    @Test
    fun noteeBlockTranslatorSanitizesEchoedPrefixesMultilineHeadingsAndContainerBrackets() {
        val source = "# Weekly Sync\r\n\r\n- [ ] Call Alice\r\n\r\n:::details[More info]\r\nBody text\r\n:::\r\n\r\nCaption line\r\n![img](pic.png)"
        val segments = extractTranslatableNoteeSegments(source)
        val headingSeg = segments.first { it.isHeading }
        val listSeg = segments.first { it.text == "Call Alice" }
        val labelSeg = segments.first { it.isContainerLabel }
        val captionSeg = segments.first { it.text == "Caption line" }

        val translated = mapOf(
            headingSeg.id to "# Sync hebdomadaire\navec saut",
            listSeg.id to "- [ ] Appeler Alice",
            labelSeg.id to "Plus [d'infos]\n2",
            captionSeg.id to "Ligne de légende",
        )
        val replaced = reassembleTranslatedNotee(source, segments, translated, bilingual = false)
        assertTrue(replaced.contains("# Sync hebdomadaire avec saut"), "Heading must not double '#' or break line: $replaced")
        assertFalse(replaced.contains("# #"), "Heading must not contain doubled '# #': $replaced")
        assertTrue(replaced.contains("- [ ] Appeler Alice"), "List item must not double '- [ ]': $replaced")
        assertFalse(replaced.contains("- [ ] - [ ]"), "List item must not double prefix: $replaced")
        assertTrue(replaced.contains(":::details[Plus (d'infos) 2]"), "Container label must sanitize brackets/newlines: $replaced")
        assertTrue(replaced.contains("Ligne de légende\r\n![img](pic.png)"), "CRLF mixed paragraph must preserve image line: $replaced")
    }

    @Test
    fun thinkingTagFilterStripsBlocksSplitAcrossChunks() {
        val filter = ThinkingTagFilter()
        val chunks = listOf("<thi", "nk>internal", " reasoning </th", "ink>\n\nHello ", "world!")
        val out = StringBuilder()
        for (c in chunks) out.append(filter.push(c))
        out.append(filter.finish())
        assertEquals("Hello world!", out.toString())
    }

    @Test
    fun thinkingTagFilterHandlesNormalTextWithoutTags() {
        val filter = ThinkingTagFilter()
        val out = filter.push("Bonjour ") + filter.push("tout le monde") + filter.finish()
        assertEquals("Bonjour tout le monde", out)
    }

    @Test
    fun parseExtractedAgendaTasksParsesFencedJsonAndDeduplicates() {
        val raw = """
            <think>extracting...</think>
            ```json
            [
              {"title": "Send Q4 report", "dueDate": "2027-01-15", "priority": true},
              {"title": "send q4 report", "dueDate": null, "priority": false},
              {"title": "Book dentist", "dueDate": "invalid-date", "priority": false}
            ]
            ```
        """.trimIndent()
        val tasks = parseExtractedAgendaTasks(raw)
        assertEquals(2, tasks.size)
        assertEquals("Send Q4 report", tasks[0].title)
        assertEquals("2027-01-15", tasks[0].dueDateIso)
        assertTrue(tasks[0].priority)
        assertEquals("Book dentist", tasks[1].title)
        assertEquals(null, tasks[1].dueDateIso)
        assertFalse(tasks[1].priority)
    }

    @Test
    fun parseExtractedAgendaTasksFallsBackToBulletList() {
        val raw = """
            - [ ] Call Alice about design
            - Review pull request
            1. Buy milk
        """.trimIndent()
        val tasks = parseExtractedAgendaTasks(raw)
        assertEquals(listOf("Call Alice about design", "Review pull request", "Buy milk"), tasks.map { it.title })
    }

    @Test
    fun parseAutoOrgSuggestionParsesJsonAndSanitizesTags() {
        val raw = """
            {"title": "Sprint Review Notes", "summary": "Key decisions and next steps.", "tags": ["#Product", "Sprint Review", "a", "q4_plan"]}
        """.trimIndent()
        val org = parseAutoOrgSuggestion(raw)
        assertEquals("Sprint Review Notes", org.title)
        assertEquals("Key decisions and next steps.", org.summary)
        assertEquals(listOf("product", "sprint-review", "q4_plan"), org.tags)
    }

    @Test
    fun extractRagCitedIndicesReturnsValidUniqueOrder() {
        val answer = "According to [2] and [1], the budget increased [2], see also [99] and [0]."
        assertEquals(listOf(2, 1), extractRagCitedIndices(answer, maxIndex = 5))
        assertEquals(emptyList(), extractRagCitedIndices("No citations here", maxIndex = 5))
    }

    @Test
    fun noteeBlockTranslatorPreservesCodeTablesDirectivesAttachmentsAndCheckboxes() {
        val source = """
            # Weekly Meeting

            This is a normal paragraph with **bold** text.

            - [ ] Prepare slides
            - [x] Send invites

            > Remember to check the metrics

            ```kotlin
            val unchanged = "Keep this code!"
            ```

            | Name | Score |
            | --- | --- |
            | Alice | 42 |

            ::var[Budget]{budget=100}

            ![photo](img_123.png)

            :::details[More info]
            Hidden explanation here.
            :::
        """.trimIndent()

        val segments = extractTranslatableNoteeSegments(source)
        // Must NOT include code, table, directive, or pure image line!
        assertTrue(segments.none { it.text.contains("val unchanged") })
        assertTrue(segments.none { it.text.contains("Alice") })
        assertTrue(segments.none { it.text.contains("budget=100") })
        assertTrue(segments.none { it.text.contains("img_123.png") })

        // Must include title, paragraph, list items, quote, container label, container paragraph.
        val texts = segments.map { it.text }
        assertTrue("Weekly Meeting" in texts)
        assertTrue("Prepare slides" in texts)
        assertTrue("Send invites" in texts)
        assertTrue("More info" in texts)
        assertTrue("Hidden explanation here." in texts)

        val translated = segments.associate { seg -> seg.id to "TR(${seg.text})" }
        val replaced = reassembleTranslatedNotee(source, segments, translated, bilingual = false)
        assertTrue(replaced.contains("# TR(Weekly Meeting)"))
        assertTrue(replaced.contains("- [ ] TR(Prepare slides)"))
        assertTrue(replaced.contains("- [x] TR(Send invites)"))
        assertTrue(replaced.contains("> TR(Remember to check the metrics)"))
        assertTrue(replaced.contains("val unchanged = \"Keep this code!\""))
        assertTrue(replaced.contains("| Alice | 42 |"))
        assertTrue(replaced.contains("::var[Budget]{budget=100}"))
        assertTrue(replaced.contains("![photo](img_123.png)"))
        assertTrue(replaced.contains(":::details[TR(More info)]"))
        assertTrue(replaced.contains("TR(Hidden explanation here.)"))

        val bilingual = reassembleTranslatedNotee(source, segments, translated, bilingual = true)
        assertTrue(bilingual.contains("# Weekly Meeting\n> *TR(Weekly Meeting)*"))
        assertTrue(bilingual.contains("- [ ] Prepare slides\n> TR(Prepare slides)"))
        assertTrue(bilingual.contains(":::details[More info / TR(More info)]"))
        assertTrue(bilingual.contains("val unchanged = \"Keep this code!\""))
    }

    @Test
    fun translateNoteeDocumentStreamsBlocksAndReportsProgress() = runTest {
        val fakeService = object : LocalAiService {
            override val statusFlow: StateFlow<LocalAiStatus> =
                MutableStateFlow(LocalAiStatus(isDesktopSupported = true, isLlmReady = true))

            override fun streamGenerate(
                systemPrompt: String,
                userPrompt: String,
                options: LocalAiRequestOptions,
            ): Flow<String> = flow {
                val body = userPrompt.substringAfter("\n\n")
                emit("<think>ok</think>FR:")
                emit(body)
            }
        }
        val progressEvents = mutableListOf<NoteeBlockTranslationProgress>()
        val res = fakeService.translateNoteeDocument(
            source = "# Hello\n\nWorld paragraph.",
            sourceLang = "en",
            targetLang = "fr",
            bilingual = false,
            onProgress = { progressEvents += it },
        )
        assertTrue(res.isSuccess)
        assertEquals("# FR:Hello\n\nFR:World paragraph.", res.getOrThrow())
        assertEquals(3, progressEvents.size)
        assertEquals(2, progressEvents.last().completedBlocks)
        assertEquals(2, progressEvents.last().totalBlocks)
    }
}
