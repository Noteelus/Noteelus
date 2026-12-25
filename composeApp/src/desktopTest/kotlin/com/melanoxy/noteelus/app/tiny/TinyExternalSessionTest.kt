package com.melanoxy.noteelus.app.tiny

import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.core.platform.ComicFormat
import com.melanoxy.noteelus.feature.tiny.TinyExternalSession
import com.melanoxy.noteelus.feature.tiny.TinyFileFormat
import com.melanoxy.noteelus.feature.tiny.TinyTabLoadState
import com.melanoxy.noteelus.app.editor.EditorTestApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TinyExternalSessionTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000, withVault = true)
    private val tempDir = TemporaryFolder().apply { create() }
    private val realLocale = Locale.getDefault()

    @BeforeTest
    fun setup() {
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun tearDown() {
        app.close()
        tempDir.delete()
        Locale.setDefault(realLocale)
    }

    private fun tempFile(name: String, content: String): PlatformFile =
        PlatformFile(File(tempDir.root, name).apply {
            parentFile?.mkdirs()
            writeText(content)
        })

    private suspend fun waitReady(session: TinyExternalSession, tabId: Long) {
        app.waitUntil("tab $tabId finishes loading") {
            session.state.value.tabs.firstOrNull { it.id == tabId }?.loadState !is TinyTabLoadState.Loading
        }
    }

    @Test
    fun openingExternalFilesAccumulatesTabsDeduplicatesAndDoesNotImportIntoLibrary() = runBlocking {
        val (folder, _) = app.folder("Existing")
        val session = TinyExternalSession(fileStorageManager = app.fileStorageManager)

        val md = tempFile("readme.md", "# Hello\n\nBody")
        val json = tempFile("config.json", """{"env":"prod"}""")
        val txt = tempFile("todo.txt", "Buy milk")

        session.openFiles(listOf(md, json))
        session.openFiles(listOf(PlatformFile(md.file), txt))

        val tabs = session.state.value.tabs
        assertEquals(listOf("readme.md", "config.json", "todo.txt"), tabs.map { it.fileName })
        assertEquals("todo.txt", session.state.value.activeTab?.fileName)

        // Re-opening an already open path switches to its existing tab instead of duplicating
        session.openFiles(listOf(PlatformFile(md.file)))
        assertEquals(3, session.state.value.tabs.size)
        assertEquals("readme.md", session.state.value.activeTab?.fileName)

        tabs.forEach { waitReady(session, it.id) }

        // Nothing was inserted into Noteelus's database yet
        assertTrue(app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().isEmpty())
    }

    @Test
    fun markdownAndJsonCanBeEditedUndoneSavedToDiskAndJsonRendersFenced() = runBlocking {
        val session = TinyExternalSession(fileStorageManager = app.fileStorageManager)
        val md = tempFile("notes.md", "# Draft")
        val json = tempFile("settings.json", """{"count":1}""")

        session.openFiles(listOf(md, json))
        val mdTab = session.state.value.tabs[0]
        val jsonTab = session.state.value.tabs[1]
        waitReady(session, mdTab.id)
        waitReady(session, jsonTab.id)

        // Edit markdown, undo/redo, then save back to disk
        session.updateSourceText(mdTab.id, "# Draft\n\nUpdated line")
        assertTrue(session.state.value.tabs.first { it.id == mdTab.id }.isDirty)

        session.undo(mdTab.id)
        assertEquals("# Draft", session.state.value.tabs.first { it.id == mdTab.id }.ready?.sourceText)
        assertFalse(session.state.value.tabs.first { it.id == mdTab.id }.isDirty)

        session.redo(mdTab.id)
        assertEquals("# Draft\n\nUpdated line", session.state.value.tabs.first { it.id == mdTab.id }.ready?.sourceText)

        assertTrue(session.saveToDisk(mdTab.id))
        assertFalse(session.state.value.tabs.first { it.id == mdTab.id }.isDirty)
        assertEquals("# Draft\n\nUpdated line", md.file.readText())

        // JSON keeps valid raw JSON in sourceText (so disk save writes valid JSON), while rendered view fences it
        val loadedJson = session.state.value.tabs.first { it.id == jsonTab.id }
        assertFalse(loadedJson.ready!!.sourceText.startsWith("```"))
        assertTrue(loadedJson.renderedNoteeText().startsWith("```json\n"))

        session.updateSourceText(jsonTab.id, "{\n  \"count\": 2\n}")
        assertTrue(session.saveToDisk(jsonTab.id))
        assertEquals("{\n  \"count\": 2\n}", json.file.readText())
    }

    @Test
    fun unsupportedFileOpensErrorTabWithoutAffectingOtherTabs() = runBlocking {
        val session = TinyExternalSession(fileStorageManager = app.fileStorageManager)
        val ok = tempFile("ok.md", "# Valid")
        val bad = tempFile("archive.bin", "binary")

        session.openFiles(listOf(ok, bad))
        val okTab = session.state.value.tabs[0]
        val badTab = session.state.value.tabs[1]
        waitReady(session, okTab.id)
        waitReady(session, badTab.id)

        assertIs<TinyTabLoadState.Ready>(session.state.value.tabs.first { it.id == okTab.id }.loadState)
        assertIs<TinyTabLoadState.Error>(session.state.value.tabs.first { it.id == badTab.id }.loadState)
        assertEquals(listOf(okTab.id), session.state.value.integrableTabs.map { it.id })
    }

    @Test
    fun integrateTabsPersistsEditsIntoChosenFolderAndClosesOnlyIntegratedTabs() = runBlocking {
        val (folder, _) = app.folder("External Imports")
        val session = TinyExternalSession(fileStorageManager = app.fileStorageManager)
        val md = tempFile("plan.md", "# Plan")
        val json = tempFile("data.json", """{"ok":true}""")

        session.openFiles(listOf(md, json))
        val mdTab = session.state.value.tabs[0]
        val jsonTab = session.state.value.tabs[1]
        waitReady(session, mdTab.id)
        waitReady(session, jsonTab.id)

        // Edit in memory without saving to disk, then integrate only the markdown tab
        session.updateSourceText(mdTab.id, "# Plan\n\nAdded in Tiny Noteelus")
        val summary = session.integrateTabs(
            tabIds = listOf(mdTab.id),
            targetSpaceId = folder.spaceId,
            targetPlace = NotePlace.Folder(folder.id),
            noteRepository = app.noteRepository,
            noteFiles = app.noteFiles,
            noteeManager = null,
        )

        assertTrue(summary.isSuccess)
        assertEquals(1, summary.importedNotes)
        // Only the JSON tab remains open
        assertEquals(listOf("data.json"), session.state.value.tabs.map { it.fileName })
        // Original disk file was untouched because user integrated without saving to disk
        assertEquals("# Plan", md.file.readText())

        // Integrate remaining JSON tab
        val summary2 = session.integrateTabs(
            tabIds = listOf(jsonTab.id),
            targetSpaceId = folder.spaceId,
            targetPlace = NotePlace.Folder(folder.id),
            noteRepository = app.noteRepository,
            noteFiles = app.noteFiles,
            noteeManager = null,
        )
        assertTrue(summary2.isSuccess)
        assertFalse(session.hasOpenTabs)

        val notes = app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first()
            .associate { it.title to it.content }
        assertEquals("# Plan\n\nAdded in Tiny Noteelus", notes["plan"])
        assertEquals("```json\n{\n  \"ok\": true\n}\n```", notes["data"])
    }

    @Test
    fun openingExternalComicDiscoversSortedSiblingsNavigatesAndIntegratesIntoLibrary() = runBlocking {
        val (folder, _) = app.folder("Comics")
        val comicsDir = File(tempDir.root, "Series").apply { mkdirs() }
        fun writeDummyCbz(name: String): File = File(comicsDir, name).apply {
            ZipOutputStream(outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("page01.png"))
                zos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
                zos.closeEntry()
            }
        }
        val t10 = writeDummyCbz("Tome 10.cbz")
        val t2 = writeDummyCbz("Tome 2.cbz")
        val t1 = writeDummyCbz("Tome 1.cbz")
        File(comicsDir, "notes.txt").writeText("ignored")

        val session = TinyExternalSession(fileStorageManager = app.fileStorageManager)
        session.openFiles(listOf(PlatformFile(t2)))

        val tabId = session.state.value.tabs.single().id
        waitReady(session, tabId)

        val tab = session.state.value.tabs.single()
        assertEquals(TinyFileFormat.Comic, tab.format)
        assertTrue(tab.canIntegrate)
        val comic = assertIs<TinyTabLoadState.ComicReady>(tab.loadState)
        assertEquals(ComicFormat.CBZ, comic.format)
        assertEquals(listOf(t1.absolutePath, t2.absolutePath, t10.absolutePath), comic.folderSiblings)
        assertEquals(1, comic.siblingIndex)
        assertEquals("Tome 1.cbz", comic.previousSiblingName)
        assertEquals("Tome 10.cbz", comic.nextSiblingName)

        // Step forward to Tome 10 in the same folder
        session.navigateComicSibling(tabId, +1)
        val stepped = assertIs<TinyTabLoadState.ComicReady>(session.state.value.tabs.single().loadState)
        assertEquals(2, stepped.siblingIndex)
        assertEquals("Tome 10.cbz", stepped.activeFileName)
        assertFalse(stepped.hasNextSibling)
        assertTrue(stepped.hasPreviousSibling)

        // Integrate the comic into Noteelus -> creates a note referencing the stored .cbz attachment
        val summary = session.integrateTabs(
            tabIds = listOf(tabId),
            targetSpaceId = folder.spaceId,
            targetPlace = NotePlace.Folder(folder.id),
            noteRepository = app.noteRepository,
            noteFiles = app.noteFiles,
            noteeManager = null,
        )
        assertTrue(summary.isSuccess)
        assertEquals(1, summary.importedNotes)
        assertFalse(session.hasOpenTabs)

        val created = app.noteRepository.getNotesAssociatedWithAFolderFlow(folder.id).first().single()
        assertEquals("Tome 10", created.title)
        assertTrue(created.content.startsWith("![Tome 10](") && created.content.endsWith(".cbz)"))
    }
}
