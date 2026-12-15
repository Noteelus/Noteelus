package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.darkNoteeColors
import com.melanoxy.noteelus.ui.theme.lightNoteeColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileAttachmentExtensionTest {

    @Test
    fun attachmentExtensionOfExtractsLeafExtensionAndRejectsInvalidForms() {
        assertEquals("pdf", attachmentExtensionOf("uuid.pdf"))
        assertEquals("PDF", attachmentExtensionOf("folder/uuid.PDF"))
        assertEquals("docx", attachmentExtensionOf("folder\\sub\\doc.docx"))
        assertEquals("", attachmentExtensionOf("uuid"))
        assertEquals("", attachmentExtensionOf(".hidden"))
        assertEquals("", attachmentExtensionOf("trailing."))
        assertEquals("", attachmentExtensionOf("bad.ex t"))
    }

    @Test
    fun attachmentLabelWithExtensionAppendsLowercaseExtensionWithoutDuplication() {
        assertEquals(
            "facturePlombier15Decembre2026.pdf",
            attachmentLabelWithExtension("facturePlombier15Decembre2026", "uuid.pdf"),
        )
        assertEquals(
            "facture.pdf",
            attachmentLabelWithExtension("facture.pdf", "uuid.pdf"),
        )
        assertEquals(
            "facture.PDF",
            attachmentLabelWithExtension("facture.PDF", "uuid.pdf"),
        )
        assertEquals(
            "uuid.pdf",
            attachmentLabelWithExtension("   ", "uuid.pdf"),
        )
        assertEquals(
            "facture.pdf",
            attachmentLabelWithExtension("facture", "uuid.PDF"),
        )
        assertEquals(
            "facture",
            attachmentLabelWithExtension("facture", "uuid"),
        )
        assertEquals(
            "facture",
            attachmentLabelWithExtension("facture", ".hidden"),
        )
        assertEquals(
            "facture",
            attachmentLabelWithExtension("facture", "trailing."),
        )
        assertEquals(
            "facture.csv",
            attachmentLabelWithExtension("facture", "uuid", fallbackExtension = ".CSV"),
        )
    }

    @Test
    fun fileChipShowsExtensionWithoutDuplicatingExistingExtension() {
        val plain = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.File,
            files = listOf(
                NoteeAttachedFile(
                    alt = "facturePlombier15Decembre2026",
                    name = "uuid-123.pdf",
                    path = "/tmp/uuid-123.pdf",
                    hasIgnoredAttributes = false,
                ),
            ),
        )
        val alreadySuffixed = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.File,
            files = listOf(
                NoteeAttachedFile(
                    alt = "facture.pdf",
                    name = "uuid-456.pdf",
                    path = "/tmp/uuid-456.pdf",
                    hasIgnoredAttributes = false,
                ),
            ),
        )

        assertTrue("facturePlombier15Decembre2026.pdf" in renderedTexts(plain))
        assertTrue("facture.pdf" in renderedTexts(alreadySuffixed))
    }

    @Test
    fun onlineOnlyNonMediaAttachmentShowsExtension() {
        val uiState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.OnlineOnly,
            files = listOf(
                NoteeAttachedFile(
                    alt = "Budget 2026",
                    name = "report.xlsx",
                    path = "",
                    hasIgnoredAttributes = false,
                    sizeBytes = 1024L,
                ),
            ),
        )

        assertTrue("Budget 2026.xlsx" in renderedTexts(uiState))
    }

    @Test
    fun missingAndImportingAttachmentsShowExtension() {
        val missingState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Missing,
            files = listOf(
                NoteeAttachedFile(
                    alt = "doc",
                    name = "doc.docx",
                    path = "",
                    hasIgnoredAttributes = false,
                ),
            ),
        )
        val importingState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Importing,
            files = listOf(
                NoteeAttachedFile(
                    alt = "doc",
                    name = "~pending-import-1.docx",
                    path = "",
                    hasIgnoredAttributes = false,
                ),
            ),
        )

        assertTrue("doc.docx" in renderedTexts(missingState))
        assertTrue("doc.docx" in renderedTexts(importingState))
    }

    @Test
    fun attachmentExtensionStyleRecognizesKnownFamiliesAndLeavesUnknownNeutral() {
        val pdf = attachmentExtensionStyleOf("facture.PDF")
        assertEquals(AttachmentExtensionFamily.Pdf, pdf.family)
        assertEquals("PDF", pdf.badgeLabel)
        assertTrue(pdf.isRecognized)
        assertNotNull(pdf.accent(isDark = false))
        assertNotNull(pdf.accent(isDark = true))

        val docx = attachmentExtensionStyleOf("contrat.docx")
        assertEquals(AttachmentExtensionFamily.Document, docx.family)
        assertEquals("DOCX", docx.badgeLabel)
        assertTrue(docx.isRecognized)

        val csv = attachmentExtensionStyleOf("export.csv")
        assertEquals(AttachmentExtensionFamily.Spreadsheet, csv.family)
        assertEquals("CSV", csv.badgeLabel)
        assertTrue(csv.isRecognized)

        val pptx = attachmentExtensionStyleOf("deck.pptx")
        assertEquals(AttachmentExtensionFamily.Presentation, pptx.family)
        assertEquals("PPTX", pptx.badgeLabel)
        assertTrue(pptx.isRecognized)

        val zip = attachmentExtensionStyleOf("archive.zip")
        assertEquals(AttachmentExtensionFamily.Archive, zip.family)
        assertEquals("ZIP", zip.badgeLabel)
        assertTrue(zip.isRecognized)

        val kt = attachmentExtensionStyleOf("Main.kt")
        assertEquals(AttachmentExtensionFamily.Code, kt.family)
        assertEquals("KT", kt.badgeLabel)
        assertTrue(kt.isRecognized)

        val md = attachmentExtensionStyleOf("notes.markdown")
        assertEquals(AttachmentExtensionFamily.Text, md.family)
        assertEquals("MD", md.badgeLabel)
        assertTrue(md.isRecognized)

        val svg = attachmentExtensionStyleOf("logo.svg")
        assertEquals(AttachmentExtensionFamily.Design, svg.family)
        assertEquals("SVG", svg.badgeLabel)
        assertTrue(svg.isRecognized)

        val ics = attachmentExtensionStyleOf("rdv.ics")
        assertEquals(AttachmentExtensionFamily.Calendar, ics.family)
        assertEquals("ICS", ics.badgeLabel)
        assertTrue(ics.isRecognized)

        val unknown = attachmentExtensionStyleOf("blob.dat")
        assertEquals(AttachmentExtensionFamily.Generic, unknown.family)
        assertEquals("DAT", unknown.badgeLabel)
        assertFalse(unknown.isRecognized)
        assertNull(unknown.accent(isDark = false))
        assertNull(unknown.accent(isDark = true))

        val noExt = attachmentExtensionStyleOf("README")
        assertEquals(AttachmentExtensionFamily.Generic, noExt.family)
        assertEquals("", noExt.badgeLabel)
        assertFalse(noExt.isRecognized)
    }

    @Test
    fun fileChipDisplaysExtensionBadgeAlongsideFilename() {
        val samples = listOf(
            "Contrat" to "uuid.docx" to "DOCX",
            "Budget 2026" to "uuid.xlsx" to "XLSX",
            "Archives" to "uuid.zip" to "ZIP",
            "Binaire" to "uuid.dat" to "DAT",
        )
        for ((names, expectedBadge) in samples) {
            val (alt, stored) = names
            val uiState = NoteeAttachmentUiState(
                kind = NoteeAttachmentKind.File,
                files = listOf(
                    NoteeAttachedFile(
                        alt = alt,
                        name = stored,
                        path = "/tmp/$stored",
                        hasIgnoredAttributes = false,
                        sizeBytes = 2048L,
                    ),
                ),
            )
            val texts = renderedTexts(uiState)
            assertTrue(attachmentLabelWithExtension(alt, stored) in texts)
            assertTrue(expectedBadge in texts, "Expected badge $expectedBadge in $texts")
        }
    }

    @Test
    fun attachmentCardChromeKeepsSurfaceNeutralAndExposesAccentOnlyForRecognizedExtensions() {
        val themes = listOf(
            lightNoteeColors(AccentColor.Coral),
            darkNoteeColors(DarkBackground.Graphite, AccentColor.Coral),
        )
        val recognizedFiles = listOf("facture.pdf", "budget.xlsx", "contrat.docx", "archive.zip")
        for (colors in themes) {
            val genericChrome = attachmentCardChrome(colors, attachmentExtensionStyleOf("blob.dat"))
            assertNull(genericChrome.accent)

            for (fileName in recognizedFiles) {
                val style = attachmentExtensionStyleOf(fileName)
                val chrome = attachmentCardChrome(colors, style)
                assertEquals(genericChrome.background, chrome.background)
                assertEquals(genericChrome.border, chrome.border)
                assertNotNull(chrome.accent)
                assertEquals(style.accent(colors.isDark), chrome.accent)

                val mutedChrome = attachmentCardChrome(colors, style, emphasized = false)
                assertEquals(genericChrome.background, mutedChrome.background)
                assertEquals(genericChrome.border, mutedChrome.border)
                assertNull(mutedChrome.accent)
            }
        }
    }

    private fun renderedTexts(uiState: NoteeAttachmentUiState): List<String> =
        TestScene(500, 200) {
            NoteeTheme { NoteeAttachment(uiState = uiState) }
        }.use { scene ->
            scene.renderFrame()
            scene.texts.map { it.first }
        }
}
