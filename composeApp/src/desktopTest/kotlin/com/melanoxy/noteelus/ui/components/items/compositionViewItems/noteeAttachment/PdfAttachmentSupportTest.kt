package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.services.DesktopPdfDocumentRenderer
import com.melanoxy.noteelus.data.services.FakePdfDocumentRenderer
import com.melanoxy.noteelus.data.services.SealedPdfDocumentRenderer
import com.melanoxy.noteelus.data.vault.VaultFixture
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_pdf_next_page
import noteelus.composeapp.generated.resources.composition_pdf_open_external
import noteelus.composeapp.generated.resources.composition_pdf_pages
import noteelus.composeapp.generated.resources.composition_pdf_preview_unavailable
import noteelus.composeapp.generated.resources.composition_pdf_previous_page
import noteelus.composeapp.generated.resources.composition_pdf_zoom_in
import noteelus.composeapp.generated.resources.composition_pdf_zoom_reset
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PdfAttachmentSupportTest {

    private fun buildSamplePdfBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        PDDocument().use { doc ->
            val page1 = PDPage(PDRectangle.A4)
            doc.addPage(page1)
            PDPageContentStream(doc, page1).use { cs ->
                cs.setNonStrokingColor(java.awt.Color(0x1E, 0x88, 0xE5))
                cs.addRect(0f, 0f, page1.mediaBox.width, page1.mediaBox.height)
                cs.fill()
            }
            val page2 = PDPage(PDRectangle.A4)
            doc.addPage(page2)
            PDPageContentStream(doc, page2).use { cs ->
                cs.setNonStrokingColor(java.awt.Color(0x43, 0xA0, 0x47))
                cs.addRect(0f, 0f, page2.mediaBox.width, page2.mediaBox.height)
                cs.fill()
            }
            doc.save(out)
        }
        return out.toByteArray()
    }

    private fun hasText(expected: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == expected } == true
    }

    private fun hasDesc(expected: String): (SemanticsNode) -> Boolean = { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(expected) == true
    }

    private suspend fun waitUntil(what: String, condition: () -> Boolean) {
        withTimeoutOrNull(3_000) {
            while (!condition()) delay(10)
        }
        assertTrue(condition(), what)
    }

    @Test
    fun desktopPdfRendererReadsInfoRendersPagesAndSupportsEncryptedVaultInMemory() = runBlocking {
        val pdfBytes = buildSamplePdfBytes()
        val tempPdf = File.createTempFile("noteelus-pdf-test-", ".pdf")
        try {
            tempPdf.writeBytes(pdfBytes)
            val renderer = DesktopPdfDocumentRenderer()
            assertTrue(renderer.isSupported)
            assertTrue(renderer.supportsBytes)

            val fileInfo = assertNotNull(renderer.infoOf(tempPdf.absolutePath))
            assertEquals(2, fileInfo.pageCount)
            val ratio = assertNotNull(fileInfo.firstPageAspectRatio)
            assertTrue(ratio in 0.65f..0.78f, "unexpected A4 ratio $ratio")

            val p0 = assertNotNull(renderer.renderPage(tempPdf.absolutePath, 0, 320))
            val p1 = assertNotNull(renderer.renderPage(tempPdf.absolutePath, 1, 320))
            val p0Center = p0.picture.toPixelMap()[p0.width / 2, p0.height / 2]
            val p1Center = p1.picture.toPixelMap()[p1.width / 2, p1.height / 2]
            assertTrue(p0Center.blue > p0Center.green && p0Center.blue > p0Center.red, "expected blue page 0, got $p0Center")
            assertTrue(p1Center.green > p1Center.blue && p1Center.green > p1Center.red, "expected green page 1, got $p1Center")

            val bytesInfo = assertNotNull(renderer.infoOfBytes(pdfBytes))
            assertEquals(2, bytesInfo.pageCount)
            assertNotNull(renderer.renderPageBytes(pdfBytes, 0, 320))

            val vaultFixture = VaultFixture()
            try {
                val containerId = vaultFixture.container()
                val noteId = vaultFixture.note(NotePlace.Container(containerId), "Secret", "memo")
                vaultFixture.encrypt(containerId)
                val uuid = checkNotNull(vaultFixture.database.sealedDao().container(containerId)).uuid
                val sealedStoredName = assertNotNull(vaultFixture.vault.sealNewFile(noteId, "doc.pdf", pdfBytes))
                val shownPath = assertNotNull(vaultFixture.vault.shownPathOf(uuid, sealedStoredName))

                val sealedRenderer = SealedPdfDocumentRenderer(renderer) { vaultFixture.vault }
                val sealedInfo = assertNotNull(sealedRenderer.infoOf(shownPath))
                assertEquals(2, sealedInfo.pageCount)
                val sealedPage = assertNotNull(sealedRenderer.renderPage(shownPath, 1, 320))
                val sealedCenter = sealedPage.picture.toPixelMap()[sealedPage.width / 2, sealedPage.height / 2]
                assertTrue(sealedCenter.green > sealedCenter.blue, "expected green sealed page 1, got $sealedCenter")
                assertTrue(
                    vaultFixture.files.openContainers().isEmpty(),
                    "SealedPdfDocumentRenderer with DesktopPdfDocumentRenderer must not write plaintext to open/",
                )
            } finally {
                vaultFixture.close()
            }
        } finally {
            tempPdf.delete()
        }
    }

    @Test
    fun pdfCardDisplaysExtensionPageCountSizeAndOpensViewerOrExternalApp() = runBlocking {
        val fakeRenderer = FakePdfDocumentRenderer()
        val openedExternally = mutableListOf<NoteeAttachedFile>()
        val file = NoteeAttachedFile(
            alt = "facturePlombier15Decembre2026",
            name = "uuid-facture.pdf",
            path = "/tmp/uuid-facture.pdf",
            hasIgnoredAttributes = false,
            sizeBytes = 2048L,
        )
        val uiState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Pdf,
            files = listOf(file),
            onOpen = { openedExternally += it },
            pdfInfoOf = { fakeRenderer.infoOf(it.path) },
            pdfPageOf = { f, page, width -> fakeRenderer.renderPage(f.path, page, width) },
            viewsPdfItself = true,
        )
        val viewer = NoteeLargeViewer().apply {
            update(noteeLargeEntriesOf(listOf("pdf-1" to uiState)))
        }
        val expectedPages = getPluralString(Res.plurals.composition_pdf_pages, 3, 3)
        val externalDesc = getString(Res.string.composition_pdf_open_external)

        TestScene(640, 260) {
            NoteeTheme {
                CompositionLocalProvider(LocalNoteeLargeViewer provides viewer) {
                    NoteeAttachment(uiState = uiState, itemKey = "pdf-1")
                }
            }
        }.use { scene ->
            scene.renderFrame()
            waitUntil("PDF card renders extension and page count") {
                val texts = scene.texts.map { it.first }
                "facturePlombier15Decembre2026.pdf" in texts &&
                    "PDF" in texts &&
                    texts.any { expectedPages in it }
            }

            scene.clickOn(hasDesc(externalDesc))
            assertEquals(listOf(file), openedExternally)

            scene.clickOn(hasText("facturePlombier15Decembre2026.pdf"))
            assertTrue(viewer.isOpen, "clicking PDF card must open built-in viewer")
            assertEquals(NoteeLargeKind.Pdf, viewer.shownEntry?.kind)
        }
    }

    @Test
    fun largePdfViewerSupportsPaginationZoomExternalOpenAndUnavailableFallback() = runBlocking {
        val fakeRenderer = FakePdfDocumentRenderer()
        val openedExternally = mutableListOf<NoteeAttachedFile>()
        val file = NoteeAttachedFile(
            alt = "Rapport annuel",
            name = "rapport.pdf",
            path = "/tmp/rapport.pdf",
            hasIgnoredAttributes = false,
        )
        val uiState = NoteeAttachmentUiState(
            kind = NoteeAttachmentKind.Pdf,
            files = listOf(file),
            onOpen = { openedExternally += it },
            pdfInfoOf = { fakeRenderer.infoOf(it.path) },
            pdfPageOf = { f, page, width -> fakeRenderer.renderPage(f.path, page, width) },
            viewsPdfItself = true,
        )
        val viewer = NoteeLargeViewer().apply {
            update(noteeLargeEntriesOf(listOf("pdf-1" to uiState)))
            open("pdf-1", 0)
        }
        val nextDesc = getString(Res.string.composition_pdf_next_page)
        val prevDesc = getString(Res.string.composition_pdf_previous_page)
        val zoomInDesc = getString(Res.string.composition_pdf_zoom_in)
        val zoomResetDesc = getString(Res.string.composition_pdf_zoom_reset)
        val externalDesc = getString(Res.string.composition_pdf_open_external)

        TestScene(900, 720) {
            NoteeTheme { NoteeLargeView(viewer = viewer, isTouch = false) }
        }.use { scene ->
            scene.renderFrame()
            waitUntil("PDF viewer shows page 1 / 3 and caption with .pdf") {
                val texts = scene.texts.map { it.first }
                "1 / 3" in texts && "100%" in texts && "Rapport annuel.pdf" in texts
            }

            scene.clickOn(hasDesc(nextDesc))
            waitUntil("Next button advances to page 2 / 3") { scene.texts.any { it.first == "2 / 3" } }

            scene.clickOn(hasDesc(prevDesc))
            waitUntil("Previous button returns to page 1 / 3") { scene.texts.any { it.first == "1 / 3" } }

            scene.pressKey(Key.DirectionRight)
            waitUntil("Right arrow advances to page 2 / 3") { scene.texts.any { it.first == "2 / 3" } }

            scene.pressKey(Key.DirectionLeft)
            waitUntil("Left arrow returns to page 1 / 3") { scene.texts.any { it.first == "1 / 3" } }

            scene.clickOn(hasDesc(zoomInDesc))
            waitUntil("Zoom in updates zoom indicator") { scene.texts.any { it.first == "125%" } }

            scene.clickOn(hasDesc(zoomResetDesc))
            waitUntil("Zoom reset returns to 100%") { scene.texts.any { it.first == "100%" } }

            scene.clickOn(hasDesc(externalDesc))
            assertEquals(listOf(file), openedExternally)
        }

        // Unavailable PDF renders fallback card and still allows opening externally
        val failingRenderer = FakePdfDocumentRenderer().apply { failPaths += file.path }
        val brokenState = uiState.copy(
            pdfInfoOf = { failingRenderer.infoOf(it.path) },
            pdfPageOf = { f, page, width -> failingRenderer.renderPage(f.path, page, width) },
        )
        val brokenViewer = NoteeLargeViewer().apply {
            update(noteeLargeEntriesOf(listOf("pdf-broken" to brokenState)))
            open("pdf-broken", 0)
        }
        val unavailableText = getString(Res.string.composition_pdf_preview_unavailable)
        val externalLabel = getString(Res.string.composition_pdf_open_external)

        TestScene(900, 720) {
            NoteeTheme { NoteeLargeView(viewer = brokenViewer, isTouch = false) }
        }.use { scene ->
            scene.renderFrame()
            waitUntil("Broken PDF shows unavailable preview message") {
                scene.texts.any { it.first == unavailableText }
            }
            scene.clickOn(hasText(externalLabel))
            assertEquals(listOf(file, file), openedExternally)
        }
    }

    @Test
    fun pdfCardInlineRenameHandlesSpaceEnterAndCardClicksWithoutOpeningViewer() = runBlocking {
        val fakeRenderer = FakePdfDocumentRenderer()
        val renamedTo = mutableListOf<String>()
        var currentFile by mutableStateOf(
            NoteeAttachedFile(
                alt = "Justificatif",
                name = "doc.pdf",
                path = "/tmp/doc.pdf",
                hasIgnoredAttributes = false,
                sizeBytes = 2048L,
            )
        )
        val viewer = NoteeLargeViewer()
        val renameFieldMatcher: (SemanticsNode) -> Boolean = { node ->
            node.config.getOrNull(SemanticsProperties.TestTag) == ATTACHMENT_NAME_FIELD_TEST_TAG
        }

        TestScene(640, 260) {
            val state = NoteeAttachmentUiState(
                kind = NoteeAttachmentKind.Pdf,
                files = listOf(currentFile),
                onRenameCaption = { f, caption ->
                    renamedTo += caption
                    currentFile = f.copy(alt = caption)
                },
                pdfInfoOf = { fakeRenderer.infoOf(it.path) },
                pdfPageOf = { f, page, width -> fakeRenderer.renderPage(f.path, page, width) },
                viewsPdfItself = true,
            )
            viewer.update(noteeLargeEntriesOf(listOf("pdf-1" to state)))
            NoteeTheme {
                CompositionLocalProvider(LocalNoteeLargeViewer provides viewer) {
                    NoteeAttachment(uiState = state, itemKey = "pdf-1")
                }
            }
        }.use { scene ->
            scene.renderFrame()
            waitUntil("PDF card renders title and metadata") {
                scene.boundsOf(hasText("Justificatif.pdf")) != null &&
                    scene.texts.any { "PDF" in it.first }
            }

            val titleBounds = checkNotNull(scene.boundsOf(hasText("Justificatif.pdf")))
            scene.clickAt(titleBounds.center.x, titleBounds.center.y)
            Thread.sleep(80)
            scene.clickAt(titleBounds.center.x, titleBounds.center.y)

            waitUntil("inline rename field opens with full selection") {
                scene.boundsOf(renameFieldMatcher) != null &&
                    scene.focusedFieldSelection == TextRange(0, "Justificatif".length)
            }
            assertFalse(viewer.isOpen, "double-clicking PDF name must not open viewer")

            scene.typeText("Justificatif")
            scene.pressKey(Key.Spacebar)
            scene.typeText(" ")
            scene.typeText("domicile")
            waitUntil("draft contains space without closing or opening viewer") {
                scene.focusedFieldStyledText?.text == "Justificatif domicile" &&
                    scene.boundsOf(renameFieldMatcher) != null
            }
            assertFalse(viewer.isOpen, "pressing Spacebar while renaming PDF must not open viewer")

            val fieldBounds = checkNotNull(scene.boundsOf(renameFieldMatcher))
            scene.clickAt(fieldBounds.center.x, fieldBounds.center.y)
            scene.renderFrame()
            assertNotNull(scene.boundsOf(renameFieldMatcher), "clicking inside rename field must keep editing active")
            assertFalse(viewer.isOpen, "clicking inside rename field must not open viewer")

            scene.pressKey(Key.Enter)
            waitUntil("Enter commits rename and closes field without opening viewer") {
                renamedTo == listOf("Justificatif domicile") &&
                    scene.boundsOf(renameFieldMatcher) == null &&
                    scene.boundsOf(hasText("Justificatif domicile.pdf")) != null
            }
            assertFalse(viewer.isOpen, "pressing Enter to commit PDF rename must not open viewer")

            val updatedBounds = checkNotNull(scene.boundsOf(hasText("Justificatif domicile.pdf")))
            scene.clickAt(updatedBounds.center.x, updatedBounds.center.y)
            Thread.sleep(80)
            scene.clickAt(updatedBounds.center.x, updatedBounds.center.y)
            waitUntil("inline rename field re-opens") { scene.boundsOf(renameFieldMatcher) != null }
            scene.typeText("Autre")
            waitUntil("second draft updated") { scene.focusedFieldStyledText?.text == "Autre" }

            val metaBounds = checkNotNull(scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { "PDF" in it.text } == true
            })
            scene.clickAt(metaBounds.center.x, metaBounds.center.y)
            waitUntil("clicking card outside field commits rename and closes field") {
                renamedTo == listOf("Justificatif domicile", "Autre") &&
                    scene.boundsOf(renameFieldMatcher) == null
            }
            assertFalse(viewer.isOpen, "clicking PDF card while renaming must commit rather than open viewer")

            val metaBoundsAfter = checkNotNull(scene.boundsOf { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { "PDF" in it.text } == true
            })
            scene.clickAt(metaBoundsAfter.center.x, metaBoundsAfter.center.y)
            waitUntil("clicking PDF card after rename opens viewer") { viewer.isOpen }
        }
    }
}
