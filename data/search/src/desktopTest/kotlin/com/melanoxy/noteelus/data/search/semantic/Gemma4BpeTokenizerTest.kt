package com.melanoxy.noteelus.data.search.semantic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Gemma4BpeTokenizerTest {

    private fun testTokenizer(): Gemma4BpeTokenizer {
        val json = """
            {
              "added_tokens": [
                {"id": 0, "content": "<pad>", "special": true},
                {"id": 1, "content": "<eos>", "special": true},
                {"id": 2, "content": "<bos>", "special": true},
                {"id": 3, "content": "<unk>", "special": true},
                {"id": 255999, "content": "<|image>", "special": true},
                {"id": 258880, "content": "<|image|>", "special": true}
              ],
              "model": {
                "vocab": {
                  "<pad>": 0,
                  "<eos>": 1,
                  "<bos>": 2,
                  "<unk>": 3,
                  "<0xC3>": 4,
                  "<0xA9>": 5,
                  "▁": 6,
                  "h": 7,
                  "e": 8,
                  "l": 9,
                  "o": 10,
                  "he": 11,
                  "ll": 12,
                  "llo": 13,
                  "hello": 14,
                  "▁hello": 15,
                  "w": 16,
                  "r": 17,
                  "d": 18,
                  "wo": 19,
                  "rl": 20,
                  "worl": 21,
                  "world": 22,
                  "▁world": 23
                },
                "merges": [
                  "h e",
                  "l l",
                  "ll o",
                  "he llo",
                  "▁ hello",
                  "w o",
                  "r l",
                  "wo rl",
                  "worl d",
                  "▁ world"
                ]
              }
            }
        """.trimIndent()
        return Gemma4BpeTokenizer.fromJsonString(json)
    }

    @Test
    fun bpeMergesByteFallbackAndSpecialTokensWork() {
        val tok = testTokenizer()
        val ids = tok.encode("hello world")
        assertEquals(listOf(2L, 14L, 23L, 1L), ids.toList())

        val byteFallback = tok.encode("é")
        assertEquals(listOf(2L, 4L, 5L, 1L), byteFallback.toList())

        val withSpecial = tok.encode("<|image|>hello", addBos = false, addEos = false)
        assertEquals(listOf(258880L, 14L), withSpecial.toList())
    }

    @Test
    fun enforcesStrictMaxLengthBudget() {
        val tok = testTokenizer()
        val longText = List(50) { "hello world" }.joinToString(" ")
        val ids = tok.encode(longText, addBos = true, addEos = true, maxLength = 6)
        assertEquals(6, ids.size)
        assertEquals(2L, ids.first())
        assertEquals(1L, ids.last())
    }

    @Test
    fun multimodalPlaceholderTokenSequencesMatchGemma4Spec() {
        val tok = testTokenizer()
        val img = tok.encodeImagePlaceholder(3)
        assertEquals(listOf(2L, 255999L, 258880L, 258880L, 258880L, 258882L, 1L), img.toList())

        val vid = tok.encodeVideoPlaceholders(frameCount = 2, softTokensPerFrame = 2)
        assertEquals(
            listOf(2L, 255999L, 258884L, 258884L, 258882L, 255999L, 258884L, 258884L, 258882L, 1L),
            vid.toList(),
        )

        val aud = tok.encodeAudioPlaceholder(2)
        assertEquals(listOf(2L, 256000L, 258881L, 258881L, 258883L, 1L), aud.toList())
        assertTrue(aud.size == 6)

        val imgDoc = tok.encodeImageDocument(3).toList()
        assertEquals(2L, imgDoc.first())
        val boiIdx = imgDoc.indexOf(255999L)
        assertTrue(boiIdx > 1, "Expected document prompt tokens before BOI")
        assertEquals(listOf(258880L, 258880L, 258880L, 258882L, 1L), imgDoc.subList(boiIdx + 1, imgDoc.size))
    }
}
