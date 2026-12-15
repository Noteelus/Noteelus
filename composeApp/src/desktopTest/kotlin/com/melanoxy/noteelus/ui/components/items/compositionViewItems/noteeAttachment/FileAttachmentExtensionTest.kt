package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlin.test.Test
import kotlin.test.assertEquals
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

    private fun renderedTexts(uiState: NoteeAttachmentUiState): List<String> =
        TestScene(500, 200) {
            NoteeTheme { NoteeAttachment(uiState = uiState) }
        }.use { scene ->
            scene.renderFrame()
            scene.texts.map { it.first }
        }
}
