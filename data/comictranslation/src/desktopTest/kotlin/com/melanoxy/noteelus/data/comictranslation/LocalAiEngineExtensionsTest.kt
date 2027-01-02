package com.melanoxy.noteelus.data.comictranslation

import com.melanoxy.noteelus.data.localai.InpaintBrushStroke
import com.melanoxy.noteelus.data.localai.InpaintStrokePoint
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalAiEngineExtensionsTest {

    @Test
    fun flushCompleteUtf8BuffersSplitMultiByteCharactersWithoutCorruption() {
        val buf = ByteArrayOutputStream()
        // "é" = C3 A9, "日" = E6 97 A5, "😀" = F0 9F 98 80
        val eAcute = "é".toByteArray(Charsets.UTF_8)
        val kanji = "日".toByteArray(Charsets.UTF_8)
        val emoji = "😀".toByteArray(Charsets.UTF_8)

        buf.write('A'.code)
        buf.write(eAcute[0].toInt() and 0xFF)
        assertEquals("A", flushCompleteUtf8(buf))
        assertEquals(1, buf.size())

        buf.write(eAcute[1].toInt() and 0xFF)
        buf.write(kanji[0].toInt() and 0xFF)
        buf.write(kanji[1].toInt() and 0xFF)
        assertEquals("é", flushCompleteUtf8(buf))
        assertEquals(2, buf.size())

        buf.write(kanji[2].toInt() and 0xFF)
        buf.write(emoji[0].toInt() and 0xFF)
        buf.write(emoji[1].toInt() and 0xFF)
        assertEquals("日", flushCompleteUtf8(buf))
        assertEquals(2, buf.size())

        buf.write(emoji[2].toInt() and 0xFF)
        buf.write(emoji[3].toInt() and 0xFF)
        assertEquals("😀", flushCompleteUtf8(buf))
        assertEquals(0, buf.size())
    }

    @Test
    fun rasterizeBrushMaskDrawsStrokeLineAndRespectsBounds() {
        val strokes = listOf(
            InpaintBrushStroke(
                points = listOf(
                    InpaintStrokePoint(0.25f, 0.5f),
                    InpaintStrokePoint(0.75f, 0.5f),
                ),
                radiusNorm = 0.05f,
            ),
        )
        val mask = rasterizeBrushMask(width = 100, height = 100, strokes = strokes)
        assertTrue(mask[50 * 100 + 50], "Center of stroke must be masked")
        assertTrue(mask[50 * 100 + 25], "Start of stroke must be masked")
        assertTrue(mask[50 * 100 + 75], "End of stroke must be masked")
        assertFalse(mask[0], "Top-left corner far from stroke must remain unmasked")
        assertFalse(mask[99 * 100 + 99], "Bottom-right corner far from stroke must remain unmasked")
    }

    @Test
    fun localLlmClientStreamsSseDeltasAndBlocksNonLoopback() = runTest {
        val ssePayload = """
            data: {"choices":[{"delta":{"content":"<think>hmm"}}]}

            data: {"choices":[{"delta":{"content":"</think>Bonjour "}}]}

            data: {"choices":[{"delta":{"content":"le monde"}}]}

            data: [DONE]
        """.trimIndent()
        val mockEngine = MockEngine {
            respond(
                content = ssePayload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "text/event-stream"),
            )
        }
        val client = LocalLlmTranslationClient(HttpClient(mockEngine))
        val chunks = client.chatCompletionStream(
            endpoint = "http://127.0.0.1:11434/v1",
            model = "qwen3",
            systemPrompt = "Translate",
            userPrompt = "Hello world",
            allowNonLoopback = false,
        ).toList()
        assertEquals("Bonjour le monde", chunks.joinToString(""))

        assertFailsWith<SecurityException> {
            client.chatCompletionStream(
                endpoint = "https://example.com/v1",
                model = "qwen3",
                systemPrompt = "Translate",
                userPrompt = "Hello",
                allowNonLoopback = false,
            ).toList()
        }
        client.close()
    }
}
