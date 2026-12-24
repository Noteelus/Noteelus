package com.melanoxy.noteelus.data.search

import com.melanoxy.noteelus.core.notee.attachmentNamesOf
import com.melanoxy.noteelus.testing.core.inMemoryNoteeDatabase
import com.melanoxy.noteelus.core.database.entities.container.ContainerEntity
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.entities.space.SpaceEntity
import com.melanoxy.noteelus.core.database.model.NoteIcon
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.spacesTreeOf
import com.melanoxy.noteelus.data.search.DeepSearchEngine
import com.melanoxy.noteelus.data.search.buildDeepSearchCorpus
import com.melanoxy.noteelus.data.search.semantic.NotesMapEngine
import com.melanoxy.noteelus.testing.core.FolderFileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import com.melanoxy.noteelus.core.platform.NoteSnapshotReason
import com.melanoxy.noteelus.core.platform.NoteVersionHistoryStore
import com.melanoxy.noteelus.data.notes.services.WhiteboardStorageService
import com.melanoxy.noteelus.data.notes.services.rewriteNoteEmbedDestinations
import com.melanoxy.noteelus.core.notee.whiteboard.BoardElement
import com.melanoxy.noteelus.core.notee.whiteboard.WhiteboardDocument
import com.melanoxy.noteelus.core.notee.NoteeFoldWords
import com.melanoxy.noteelus.core.notee.NoteePictureAlign
import com.melanoxy.noteelus.core.notee.NoteeResultWay
import com.melanoxy.noteelus.core.notee.NoteeShownResult
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.core.notee.cleanNoteeBoardBodyLineForSearch
import com.melanoxy.noteelus.core.notee.formatNoteeBoardFence
import com.melanoxy.noteelus.core.notee.isStandaloneWhiteboardNote
import com.melanoxy.noteelus.core.notee.noteeBoardAlignWrite
import com.melanoxy.noteelus.core.notee.noteeBoardAttachmentNamesOf
import com.melanoxy.noteelus.core.notee.noteeBoardElementIdAtOffset
import com.melanoxy.noteelus.core.notee.noteeBoardHeightWrite
import com.melanoxy.noteelus.core.notee.noteeBoardNoteCardUuidsOf
import com.melanoxy.noteelus.core.notee.noteeBoardTitleWrite
import com.melanoxy.noteelus.core.notee.noteeBoardWidthWrite
import com.melanoxy.noteelus.core.notee.noteeFoldsOf
import com.melanoxy.noteelus.core.notee.parseNoteeBlocksUnprobed
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.parseNoteeBoardFence
import com.melanoxy.noteelus.core.notee.rewriteBoardFenceLineStoredNames
import com.melanoxy.noteelus.core.notee.withNoteeEdits
import kotlinx.coroutines.test.runTest
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteeBoardFenceAndIntegrationTest {

    @Test
    fun parseFormatWritersFoldsAttachmentsAndZipRewritesWorkCleanly() {
        val boardUuid = "11111111-1111-1111-1111-111111111111"
        val imgUuid = "22222222-2222-2222-2222-222222222222"
        val cardUuid = "33333333-3333-3333-3333-333333333333"
        val doc = WhiteboardDocument(
            elements = listOf(
                BoardElement.Shape(id = "el_shape1", x = 10f, y = 20f, width = 160f, height = 80f, text = "Sync architecture"),
                BoardElement.ImageElement(id = "el_img1", x = 200f, y = 20f, width = 120f, height = 90f, storedName = "$imgUuid.png", caption = "Diagram"),
                BoardElement.NoteCard(id = "el_card1", x = 40f, y = 140f, noteUuid = cardUuid, cachedTitle = "Release Plan"),
            ),
        )

        val inlineFence = formatNoteeBoardFence(
            isStandalone = false,
            title = "System Overview",
            storedFileName = "$boardUuid.noteeboard",
            linkedNoteUuid = null,
            heightDp = 440,
            widthFraction = 0.75f,
            align = NoteePictureAlign.Center,
            doc = doc,
        )
        assertFalse(isStandaloneWhiteboardNote(inlineFence))

        val block = parseNoteeBlocksUnprobed(inlineFence).single() as NoteeBlock.Code
        val spec = parseNoteeBoardFence(block)
        assertFalse(spec.isStandalone)
        assertEquals("System Overview", spec.title)
        assertEquals("$boardUuid.noteeboard", spec.storedFileName)
        assertEquals(440, spec.heightDp)
        assertEquals(0.75f, spec.widthFraction)
        assertEquals(NoteePictureAlign.Center, spec.align)
        assertEquals(listOf("$imgUuid.png" to "Diagram"), spec.imageEmbeds)
        assertEquals(listOf(cardUuid to "Release Plan"), spec.noteCardRefs)

        // Surgical writers preserve attributes & other lines
        val afterTitle = inlineFence.withNoteeEdits(noteeBoardTitleWrite(inlineFence, "Q4 Architecture")!!)
        assertTrue(afterTitle.startsWith("```board Q4 Architecture {"))
        val afterHeight = afterTitle.withNoteeEdits(noteeBoardHeightWrite(afterTitle, 560)!!)
        assertTrue("h=560" in afterHeight)
        val afterWidth = afterHeight.withNoteeEdits(noteeBoardWidthWrite(afterHeight, null)!!)
        assertFalse("w=" in afterWidth)
        val afterAlign = afterWidth.withNoteeEdits(noteeBoardAlignWrite(afterWidth, NoteePictureAlign.Right)!!)
        assertTrue("align=right" in afterAlign)

        // Standalone board detection & attachment discovery
        val standalone = formatNoteeBoardFence(
            isStandalone = true,
            title = "Standalone",
            storedFileName = "$boardUuid.noteeboard",
            linkedNoteUuid = null,
            doc = doc,
        )
        assertTrue(isStandaloneWhiteboardNote(standalone))
        assertEquals(setOf("$boardUuid.noteeboard", "$imgUuid.png"), noteeBoardAttachmentNamesOf(standalone))
        assertEquals(setOf("$boardUuid.noteeboard", "$imgUuid.png"), attachmentNamesOf(standalone))
        assertEquals(setOf(cardUuid), noteeBoardNoteCardUuidsOf(standalone))

        // ZIP rewrite rewrites both fence header .noteeboard and body image embeds
        val rewritten = rewriteNoteEmbedDestinations(
            inlineFence,
            mapOf("$boardUuid.noteeboard" to "files/board.noteeboard", "$imgUuid.png" to "files/diagram.png"),
        )
        assertTrue("file=files/board.noteeboard" in rewritten)
        assertTrue("![Diagram](files/diagram.png)" in rewritten)
        assertEquals("```board X {file=new.noteeboard}", rewriteBoardFenceLineStoredNames("```board X {file=$boardUuid.noteeboard}", mapOf("$boardUuid.noteeboard" to "new.noteeboard")))

        // Editor folds hide raw board UUIDs gracefully
        val words = NoteeFoldWords("image", "vidéo", "son", "fichier")
        val folds = noteeFoldsOf(inlineFence, { null }, words)
        assertTrue(folds.any { inlineFence.substring(it.start, it.end).contains(boardUuid) })
        val foldedText = NoteeTableAligner().viewOf(
            inlineFence,
            0,
            folds.map { NoteeShownResult(it.start, it.end, it.shown, isError = false, isBefore = true, way = NoteeResultWay.Fold) },
        ).shown?.text.orEmpty()
        assertFalse(boardUuid in foldedText)
        assertFalse(cardUuid in foldedText)
    }

    @Test
    fun deepSearchNotesMapAndWhiteboardStorageIntegrateCleanly() = runTest {
        val tempDir = Files.createTempDirectory("noteelus-wb-storage").toFile()
        try {
            val db = inMemoryNoteeDatabase()
            val storage = FolderFileStorageManager(File(tempDir, "files").apply { mkdirs() })
            val history = NoteVersionHistoryStore(storage)
            val noteFiles = NoteFiles(storage, db)
            val wbService = WhiteboardStorageService(storage, noteFiles, versionHistory = history)

            val doc = WhiteboardDocument(
                elements = listOf(
                    BoardElement.Shape(id = "el_target", x = 20f, y = 20f, width = 180f, height = 70f, text = "Quantum Mesh Sync"),
                    BoardElement.NoteCard(id = "el_ref", x = 220f, y = 20f, noteUuid = "44444444-4444-4444-4444-444444444444", cachedTitle = "Design Notes"),
                )
            )
            val savedFile = wbService.saveBoard(null, null, null, "Architecture", doc)
            assertTrue(savedFile.endsWith(".noteeboard"))
            val reloaded = assertNotNull(wbService.loadBoard(null, savedFile))
            assertEquals(doc, reloaded)

            // Store & decode 16x16 PNG image
            val imgBytes = Surface.makeRasterN32Premul(16, 16).makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
            val storedImg = assertNotNull(wbService.storeCanvasImage(null, null, null, "preview.png", imgBytes))
            assertEquals(16, storedImg.second)
            assertEquals(16, storedImg.third)
            val withImgDoc = reloaded.copy(elements = reloaded.elements + BoardElement.ImageElement(id = "el_i", x = 0f, y = 120f, width = 100f, height = 100f, storedName = storedImg.first))
            val decodedImgs = wbService.loadCanvasImages(null, withImgDoc)
            assertTrue(storedImg.first in decodedImgs)

            // Version snapshot history records WHITEBOARD_EDIT
            val standaloneContent = formatNoteeBoardFence(true, "Architecture", savedFile, null, doc = doc)
            wbService.recordVersionSnapshotIfNeeded("wb-uuid-1", "Architecture", standaloneContent, 1_000L, force = true)
            val snaps = history.snapshotsFor("wb-uuid-1")
            assertEquals(1, snaps.size)
            assertEquals(NoteSnapshotReason.WHITEBOARD_EDIT, snaps.single().reason)

            // Search cleaning hides [elemId] and element lookup recovers ID from offset
            val shapeLineIdx = standaloneContent.indexOf("Quantum Mesh Sync")
            assertTrue(shapeLineIdx > 0)
            assertEquals("el_target", noteeBoardElementIdAtOffset(standaloneContent, shapeLineIdx))
            val shapeRawLine = standaloneContent.lineSequence().first { "Quantum Mesh Sync" in it }
            assertEquals("Quantum Mesh Sync", cleanNoteeBoardBodyLineForSearch(shapeRawLine)?.first)

            // DeepSearch & NotesMap integration
            val targetUuid = "44444444-4444-4444-4444-444444444444"
            val space = SpaceEntity(id = 1L, name = "Work")
            val container = ContainerEntity(id = 10L, name = "Specs", spaceId = 1L)
            val folder = FolderEntity(id = 20L, name = "Boards", containerId = 10L, spaceId = 1L)
            val wbNote = NoteEntity(id = 100L, folderId = 20L, title = "Architecture", content = standaloneContent, uuid = "55555555-5555-5555-5555-555555555555", icon = NoteIcon.Whiteboard.wireValue)
            val targetNote = NoteEntity(id = 101L, folderId = 20L, title = "Design Notes", content = "# Design Notes\nDetails", uuid = targetUuid)

            val tree = spacesTreeOf(
                spaces = listOf(space),
                activeSpaceId = 1L,
                containers = listOf(container),
                folders = listOf(folder),
                notes = listOf(wbNote, targetNote),
            )
            val corpus = buildDeepSearchCorpus(tree)
            val searchRes = DeepSearchEngine.search(corpus, "Quantum Mesh")
            val hit = searchRes.groups.flatMap { it.occurrences }.firstOrNull { it.noteId == 100L }
            assertNotNull(hit)
            assertFalse("el_target" in hit.snippet, "Element ID must never leak in snippet: ${hit.snippet}")
            assertEquals("el_target", noteeBoardElementIdAtOffset(wbNote.content, hit.matchOffsetInNote!!))

            val graph = NotesMapEngine(db.semanticVectorDao(), null).buildGraph(spacesTree = tree, corpus = corpus)
            val wbNode = "note:${wbNote.uuid.lowercase()}"
            val targetNode = "note:${targetNote.uuid.lowercase()}"
            assertTrue(graph.edges.any { (it.sourceId == wbNode && it.targetId == targetNode) || (it.sourceId == targetNode && it.targetId == wbNode) })
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
