package com.melanoxy.noteelus.feature.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardEntry
import com.melanoxy.noteelus.core.platform.clipboard.ClipboardItemKind
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.DarkBackground
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.feature.capture.ui.ClipboardHoverPreviewCard
import com.melanoxy.noteelus.feature.capture.ui.computeExpandedPreviewSizeDp
import com.melanoxy.noteelus.feature.capture.ui.countSearchMatches
import com.melanoxy.noteelus.feature.capture.ui.extractUrlHost
import com.melanoxy.noteelus.feature.capture.ui.extractUrlSpans
import com.melanoxy.noteelus.feature.capture.ui.normalizePreviewUrl
import com.melanoxy.noteelus.feature.capture.ui.shouldOfferExpandInHover
import com.melanoxy.noteelus.testing.core.TestScene
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.awt.Rectangle
import java.io.File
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

    @Test
    fun renderHoverPreviewCardLightAndDark() {
        val now = System.currentTimeMillis()
        val sampleBitmap = Surface.makeRasterN32Premul(614, 340).use { surf ->
            val canvas = surf.canvas
            canvas.clear(0xFFF3F4F6.toInt())
            val cardPaint = Paint().apply { color = 0xFFFFFFFF.toInt() }
            canvas.drawRect(Rect.makeXYWH(28f, 24f, 558f, 292f), cardPaint)
            val barPaint = Paint().apply { color = 0xFFE5E7EB.toInt() }
            canvas.drawRect(Rect.makeXYWH(56f, 58f, 360f, 28f), barPaint)
            canvas.drawRect(Rect.makeXYWH(56f, 108f, 440f, 28f), barPaint)
            canvas.drawRect(Rect.makeXYWH(56f, 158f, 310f, 28f), barPaint)
            val accentPaint = Paint().apply { color = 0xFFFF876F.toInt() }
            canvas.drawRect(Rect.makeXYWH(56f, 224f, 120f, 32f), accentPaint)
            surf.makeImageSnapshot().toComposeImageBitmap()
        }
        val imageEntry = ClipboardEntry(
            id = "img-sample",
            kind = ClipboardItemKind.IMAGE,
            imageFileName = "sample.png",
            imageWidth = 614,
            imageHeight = 340,
            sourceApp = "Noteelus",
            createdAtMs = now - 14 * 60_000L,
            contentHash = "h-img",
        )
        val textEntry = ClipboardEntry(
            id = "txt-sample",
            kind = ClipboardItemKind.TEXT,
            text = "Résumé de la réunion produit :\n- Valider le mode sombre\n- Simplifier l'aperçu du presse-papiers\n- Préparer la mise à jour desktop\n- Vérifier la synchro Google Drive\n- Publier les notes de version sur https://noteelus.github.io/guide/",
            sourceApp = "Safari",
            isPinned = true,
            createdAtMs = now - 60 * 60_000L,
            contentHash = "h-txt",
        )
        val urlEntry = ClipboardEntry(
            id = "url-sample",
            kind = ClipboardItemKind.URL,
            text = "https://noteelus.github.io/guide/fr/quick-capture-and-clipboard/?utm_source=desktop&ref=clipboard-preview-long-link-demo",
            sourceApp = "Antigravity",
            createdAtMs = now - 2 * 60 * 60_000L,
            contentHash = "h-url",
        )
        val filesEntry = ClipboardEntry(
            id = "files-sample",
            kind = ClipboardItemKind.FILES,
            filePaths = listOf(
                "/Users/demo/Documents/Rapport-Q4.pdf",
                "/Users/demo/Documents/Budget-2026.xlsx",
                "/Users/demo/Documents/Maquette-v2.png",
                "/Users/demo/Documents/Notes-reunion.md",
            ),
            sourceApp = "Finder",
            createdAtMs = now - 5 * 60_000L,
            contentHash = "h-files",
        )

        val outPath = System.getenv("NOTEELUS_CAPTURE_CLIPBOARD_PREVIEW")
        TestScene(width = 1520, height = 1720, density = 2f) {
            Row(modifier = Modifier.fillMaxSize()) {
                listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite, accent = AccentColor.Coral) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(Notee.colors.windowBg)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ClipboardHoverPreviewCard(
                                entry = imageEntry,
                                previewBitmap = sampleBitmap,
                                imageSizeBytes = 33_792L,
                                modifier = Modifier.width(340.dp).height(250.dp),
                            )
                            ClipboardHoverPreviewCard(
                                entry = textEntry,
                                previewBitmap = null,
                                imageSizeBytes = 0L,
                                modifier = Modifier.width(340.dp).height(185.dp),
                            )
                            ClipboardHoverPreviewCard(
                                entry = urlEntry,
                                previewBitmap = null,
                                imageSizeBytes = 0L,
                                modifier = Modifier.width(340.dp).height(140.dp),
                            )
                            ClipboardHoverPreviewCard(
                                entry = filesEntry,
                                previewBitmap = null,
                                imageSizeBytes = 0L,
                                modifier = Modifier.width(340.dp).height(195.dp),
                            )
                        }
                    }
                }
            }
        }.use { scene ->
            val bytes = scene.png()
            assertTrue(bytes.isNotEmpty())
            if (!outPath.isNullOrBlank()) {
                File(outPath).apply { parentFile?.mkdirs() }.writeBytes(bytes)
            }
        }
    }
}
