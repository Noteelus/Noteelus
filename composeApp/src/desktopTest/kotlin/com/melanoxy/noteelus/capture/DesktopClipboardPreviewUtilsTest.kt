package com.melanoxy.noteelus.capture

import com.melanoxy.noteelus.data.capture.clipboard.ClipboardEntry
import com.melanoxy.noteelus.data.capture.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.ui.capture.computeExpandedPreviewSizeDp
import com.melanoxy.noteelus.ui.capture.countSearchMatches
import com.melanoxy.noteelus.ui.capture.extractUrlHost
import com.melanoxy.noteelus.ui.capture.extractUrlSpans
import com.melanoxy.noteelus.ui.capture.normalizePreviewUrl
import com.melanoxy.noteelus.ui.capture.shouldOfferExpandInHover
import java.awt.Rectangle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopClipboardPreviewUtilsTest {

    @Test
    fun extractUrlSpansHandlesProsePunctuationWwwAndBalancedParens() {
        val sample = "Voir https://noteelus.github.io/guide/, www.example.com/docs?q=1; " +
            "et https://fr.wikipedia.org/wiki/Markdown_(langage), (ou http://localhost:8080/test). " +
            "Ignorer javascript:alert(1) et file:///tmp/test.txt."

        val spans = extractUrlSpans(sample)
        assertEquals(
            listOf(
                "https://noteelus.github.io/guide/",
                "https://www.example.com/docs?q=1",
                "https://fr.wikipedia.org/wiki/Markdown_(langage)",
                "http://localhost:8080/test",
            ),
            spans.map { it.url },
        )
        assertEquals("https://noteelus.github.io/guide/", sample.substring(spans[0].start, spans[0].end))
        assertEquals("www.example.com/docs?q=1", sample.substring(spans[1].start, spans[1].end))
        assertEquals("https://fr.wikipedia.org/wiki/Markdown_(langage)", sample.substring(spans[2].start, spans[2].end))
        assertEquals("http://localhost:8080/test", sample.substring(spans[3].start, spans[3].end))

        assertNull(normalizePreviewUrl("javascript:alert(1)"))
        assertNull(normalizePreviewUrl("file:///tmp/test.txt"))
        assertEquals("noteelus.github.io", extractUrlHost("https://www.noteelus.github.io/download/"))
    }

    @Test
    fun shouldOfferExpandRespectsContentKindAndLength() {
        val image = ClipboardEntry(
            id = "img1",
            kind = ClipboardItemKind.IMAGE,
            imageFileName = "img1.png",
            imageWidth = 100,
            imageHeight = 100,
            createdAtMs = 1L,
            contentHash = "h1",
        )
        assertTrue(shouldOfferExpandInHover(image, hasScrollableOverflow = false))

        val shortText = ClipboardEntry(
            id = "txt-short",
            kind = ClipboardItemKind.TEXT,
            text = "Un texte court sur une ligne.",
            createdAtMs = 1L,
            contentHash = "h2",
        )
        assertFalse(shouldOfferExpandInHover(shortText, hasScrollableOverflow = false))
        assertTrue(shouldOfferExpandInHover(shortText, hasScrollableOverflow = true))

        val longText = shortText.copy(text = "a".repeat(220))
        assertTrue(shouldOfferExpandInHover(longText, hasScrollableOverflow = false))

        val multilineText = shortText.copy(text = "l1\nl2\nl3\nl4\nl5\nl6")
        assertTrue(shouldOfferExpandInHover(multilineText, hasScrollableOverflow = false))

        val shortUrl = ClipboardEntry(
            id = "url1",
            kind = ClipboardItemKind.URL,
            text = "https://noteelus.github.io",
            createdAtMs = 1L,
            contentHash = "h3",
        )
        assertFalse(shouldOfferExpandInHover(shortUrl, hasScrollableOverflow = false))
        assertTrue(shouldOfferExpandInHover(shortUrl.copy(text = "https://example.com/" + "x".repeat(130)), hasScrollableOverflow = false))

        val fewFiles = ClipboardEntry(
            id = "files1",
            kind = ClipboardItemKind.FILES,
            filePaths = listOf("/a", "/b"),
            createdAtMs = 1L,
            contentHash = "h4",
        )
        assertFalse(shouldOfferExpandInHover(fewFiles, hasScrollableOverflow = false))
        assertTrue(shouldOfferExpandInHover(fewFiles.copy(filePaths = listOf("/a", "/b", "/c", "/d")), hasScrollableOverflow = false))
    }

    @Test
    fun computeExpandedPreviewSizeClampsImagesAndContentKinds() {
        val screen = Rectangle(0, 0, 1440, 900)
        val wideImage = ClipboardEntry(
            id = "w",
            kind = ClipboardItemKind.IMAGE,
            imageWidth = 3840,
            imageHeight = 2160,
            createdAtMs = 1L,
            contentHash = "hw",
        )
        val (w1, h1) = computeExpandedPreviewSizeDp(wideImage, screen)
        assertTrue(w1 in 540..1180)
        assertTrue(h1 in 420..738)

        val tallImage = wideImage.copy(id = "t", imageWidth = 400, imageHeight = 2400)
        val (w2, h2) = computeExpandedPreviewSizeDp(tallImage, screen)
        assertTrue(w2 >= 540)
        assertTrue(h2 in 420..738)

        val unknownImage = wideImage.copy(id = "u", imageWidth = 0, imageHeight = 0)
        assertEquals(820 to 620, computeExpandedPreviewSizeDp(unknownImage, screen))

        val text = wideImage.copy(id = "tx", kind = ClipboardItemKind.TEXT, text = "abc")
        assertEquals(760 to 640, computeExpandedPreviewSizeDp(text, screen))
        assertEquals(680 to 360, computeExpandedPreviewSizeDp(text.copy(kind = ClipboardItemKind.URL), screen))
        assertEquals(660 to 540, computeExpandedPreviewSizeDp(text.copy(kind = ClipboardItemKind.FILES), screen))

        assertEquals(2, countSearchMatches("Alpha beta ALPHA", "alpha"))
        assertEquals(0, countSearchMatches("Alpha beta", " "))
    }
}
