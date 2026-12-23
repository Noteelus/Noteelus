package com.melanoxy.noteelus.data.demo

import com.melanoxy.noteelus.data.notes.demo.DEMO_CONTAINERS
import com.melanoxy.noteelus.data.notes.demo.DEMO_FILES
import com.melanoxy.noteelus.data.notes.demo.DEMO_NOTES
import com.melanoxy.noteelus.data.notes.demo.DEMO_WELCOME
import com.melanoxy.noteelus.data.notes.demo.DemoContent
import com.melanoxy.noteelus.data.notes.demo.demoPlaceUuid
import kotlin.test.assertFalse
import androidx.compose.ui.text.AnnotatedString
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.notee.NoteeBlock
import com.melanoxy.noteelus.core.notee.NoteeFormulaProblem
import com.melanoxy.noteelus.core.notee.NoteeNoteLink
import com.melanoxy.noteelus.core.notee.isNoteeNoteLink
import com.melanoxy.noteelus.core.notee.parseNoteeBlocks
import com.melanoxy.noteelus.core.notee.readNoteeNoteLink
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachmentKind
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeNoteLink.NoteeNoteLinkState
import com.melanoxy.noteelus.ui.screens.composition.CompositionItem
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The demonstration notes, made by DemoContent through the app's repository in an empty database,
// as Réglages and Noteelus --demo make them, then shown one by one in the rendered pane
class DemoContentTest {

    private val app = EditorTestApp()

    @AfterTest
    fun closeApp() = app.close()

    private suspend fun create() = DemoContent.create(app.noteRepository, app.fileStorageManager)

    // Open-Meteo's answer, as it gives one for the boxes of the demo
    private val meteo = """{"latitude":38.72,"longitude":-9.14,"current":{"time":"2026-11-11T21:00","interval":900,"temperature_2m":16.4,"wind_speed_10m":12.6}}"""

    @Test
    fun theTreeIsMadeInAnEmptyDatabase() = runBlocking {
        val outcome = create()
        assertTrue(outcome is DemoContent.Outcome.Created, "$outcome")

        val tree = app.noteRepository.getNotesTreeFlow().first()
        assertEquals(
            listOf("Exemples" to ContainerColor.Coral),
            tree.containers.map { it.container.name to it.container.color },
        )
        assertEquals(
            DEMO_CONTAINERS.map { container -> container.folders.map { folder -> folder.name to folder.notes.map { it.title } } },
            tree.containers.map { branch -> branch.folders.map { folder -> folder.folder.name to folder.notes.map { it.title } } },
        )
        assertEquals(listOf(listOf("Idées en vrac")), tree.containers.map { branch -> branch.notes.map { it.title } })
        assertEquals(emptyList(), tree.folders)

        // Each note holds its file's text and keeps its uuid, and the favourites are favourites
        tree.allNotes.forEach { note ->
            val demo = DEMO_NOTES.single { it.title == note.title }
            assertEquals(demo.uuid, note.uuid)
            assertEquals(demo.isFavorite, note.isFavorite, note.title)
            assertTrue(note.content.startsWith("::notee{v=1}\n# ") || note.content.startsWith("# "), "${note.title} starts with « ${note.content.take(30)} »")
        }
        assertEquals(DEMO_NOTES.size, tree.allNotes.size)
        assertEquals(listOf("Bienvenue", "Syntaxe en un coup d'œil", "Lisbonne : le programme"), app.noteRepository.getFavoriteNotesFlow().first().map { it.title })

        // The attachments are in the storage, under the names the notes give them
        DEMO_FILES.forEach { file ->
            val bytes = app.fileStorageManager.files["${app.fileStorageManager.getStoragePath()}/${file.storageName}"]
            assertTrue(bytes != null && bytes.size > 500, "${file.storageName} is not stored")
        }
        assertEquals(DEMO_NOTES.size, (outcome as DemoContent.Outcome.Created).notes)
        assertEquals("Bienvenue", app.noteRepository.getNoteById(outcome.welcomeNoteId).first()?.title)
    }

    // A new installation starts with the demo and « Bienvenue » open; any later launch adds nothing
    @Test
    fun theFirstLaunchMakesTheDemoAndOpensBienvenue() = runBlocking {
        assertTrue(DemoContent.createOnFirstLaunch(isFirstLaunch = true, app.noteRepository, app.fileStorageManager))
        val tree = app.noteRepository.getNotesTreeFlow().first()
        assertEquals(DEMO_NOTES.size, tree.allNotes.size)
        val welcome = tree.allNotes.single { it.uuid == DEMO_WELCOME.uuid }
        assertEquals(welcome.id, app.noteRepository.noteEditorSession.editorStateFlow.first { it.noteId == welcome.id }.noteId)
    }

    @Test
    fun aLaterLaunchMakesNothing() = runBlocking {
        assertFalse(DemoContent.createOnFirstLaunch(isFirstLaunch = false, app.noteRepository, app.fileStorageManager))
        assertEquals(0, app.noteRepository.getNotesTreeFlow().first().allNotes.size)
        // A first launch whose files cannot be read is still a launch: nothing is made, nothing thrown
        assertFalse(DemoContent.createOnFirstLaunch(true, app.noteRepository, app.fileStorageManager) { throw IllegalStateException("no file") })
        assertEquals(0, app.noteRepository.getNotesTreeFlow().first().allNotes.size)
    }

    // The demo's containers and folders have the same uuid on every device, so that two demos
    // made apart are one tree once Drive has joined them
    @Test
    fun theDemosContainersAndFoldersKeepTheirUuids() = runBlocking {
        create()
        val tree = app.noteRepository.getNotesTreeFlow().first()
        val containers = tree.containers.associate { it.container.name to it.container.uuid }
        val folders = (tree.containers.flatMap { it.folders } + tree.folders).associate { it.folder.name to it.folder.uuid }
        assertEquals("52ae503c-f186-4b45-b2fe-c0c27aea87c6", containers["Exemples"])
        assertEquals("58114bca-588b-4760-9ba4-238e3f1622f0", folders["Démarrer ici"])
        assertEquals((containers + folders).values.toSet().size, containers.size + folders.size, "no uuid twice")
        (containers + folders).forEach { (name, uuid) -> assertEquals(demoPlaceUuid(name), uuid) }
    }

    @Test
    fun aSecondRunAddsNothingAndSaysWhere() = runBlocking {
        create()
        val before = app.noteRepository.getNotesTreeFlow().first()
        assertEquals(DemoContent.Outcome.AlreadyThere(inTrash = false), create())
        assertEquals(before, app.noteRepository.getNotesTreeFlow().first())

        // Once all of it is in the Corbeille, it says so, and still adds nothing
        before.containers.forEach { app.noteRepository.deleteContainer(it.container.id) }
        before.folders.forEach { app.noteRepository.deleteFolder(it.folder.id) }
        assertTrue(app.noteRepository.getNotesTreeFlow().first().allNotes.isEmpty())
        assertEquals(DemoContent.Outcome.AlreadyThere(inTrash = true), create())

        // Emptied, it can be made again
        app.noteRepository.emptyTrash()
        assertTrue(create() is DemoContent.Outcome.Created)
        assertEquals(DEMO_NOTES.size, app.noteRepository.getNotesTreeFlow().first().allNotes.size)
    }

    // Even when an earlier Exemples container or one of its folders survived (e.g. left empty after
    // deleting the demo notes, or kept in the Trash by a user note), recreating the demo succeeds by
    // falling back to fresh UUIDs instead of colliding on container/folder unique UUID constraints.
    @Test
    fun recreatingSucceedsWhenAnEarlierDemoContainerOrFolderRowSurvives() = runBlocking {
        val oldContainerId = app.noteRepository.createContainer("Exemples", ContainerColor.Coral, demoPlaceUuid("Exemples"))
        app.noteRepository.createFolder(
            com.melanoxy.noteelus.core.database.entities.folder.FolderEntity(
                name = "Voyages",
                containerId = oldContainerId,
                uuid = demoPlaceUuid("Voyages"),
            ),
        )
        val outcome = create()
        assertTrue(outcome is DemoContent.Outcome.Created, "Expected Created despite surviving place UUIDs, got $outcome")
        assertEquals(DEMO_NOTES.size, app.noteRepository.getNotesTreeFlow().first().allNotes.size)
    }

    @Test
    fun theLinksBetweenDemoNotesFindTheirNotes() = runBlocking {
        create()
        val uuids = DEMO_NOTES.map { it.uuid }.toSet()
        val notes = app.noteRepository.getNotesTreeFlow().first().allNotes
        var links = 0
        notes.forEach { note ->
            parseNoteeBlocks(note.content).filterIsInstance<NoteeBlock.Directive>().filter(::isNoteeNoteLink).forEach { line ->
                val link = readNoteeNoteLink(line) as NoteeNoteLink
                assertTrue(link.uuid in uuids && link.uuid != note.uuid, "${note.title} links to ${link.uuid}")
                links++
            }
        }
        assertTrue(links >= DEMO_NOTES.size, "only $links links")
        // Every demo note but the first is linked to from another, so that each can be reached
        val linked = notes.flatMap { note ->
            parseNoteeBlocks(note.content).filterIsInstance<NoteeBlock.Directive>().filter(::isNoteeNoteLink).map { (readNoteeNoteLink(it) as NoteeNoteLink).uuid }
        }.toSet()
        assertEquals(uuids - DEMO_WELCOME.uuid, linked - DEMO_WELCOME.uuid)
    }

    // No note shows a red card, a grey line, a chip, a warning, a file it lacks or a link that
    // finds nothing; the apis answer, as the network would
    @Test
    fun everyDemoNoteShowsCleanlyInThePane() = runBlocking {
        app.apiFetcher.answers["api.open-meteo.com"] = meteo
        create()
        val problems = app.noteRepository.getNotesTreeFlow().first().allNotes.flatMap { note ->
            val items = shownCleanly(note.id) { items -> items.refreshApis() }
            problemsOf(items).map { "${note.title}: $it" }
        }
        assertEquals(emptyList(), problems)
    }

    // The check above sees what a mistake in a demo note would show: it cannot pass for nothing
    @Test
    fun theCheckSeesABrokenLine() = runBlocking {
        create()
        val note = app.noteRepository.getNotesTreeFlow().first().allNotes.first { it.title == "Budget du mois" }
        val broken = note.content + "\n::var[Nb]{nb-personnes=3}\n\nIl manque \$inconnu.\n\n```graph-bar Vide\n```\n\n![absente](absente.png)\n"
        app.noteDao.updateContentNote(note.id, broken, note.updatedInstant.toEpochMilliseconds() + 1)
        val problems = problemsOf(shownCleanly(note.id))
        assertTrue(problems.any { it.startsWith("red card") }, "$problems")
        assertTrue(problems.any { it.startsWith("chip #NOM?") }, "$problems")
        assertTrue(problems.any { it.startsWith("graph « Vide »: chip") }, "$problems")
        assertTrue(problems.any { it.startsWith("missing file") }, "$problems")
    }

    // Without a network the api boxes say so, and nothing else of their notes changes
    @Test
    fun withoutANetworkTheApiNotesStayClean() = runBlocking {
        app.apiFetcher.offline += "api.open-meteo.com"
        create()
        val withApis = app.noteRepository.getNotesTreeFlow().first().allNotes.filter { "```api" in it.content }
        assertEquals(listOf("Syntaxe en un coup d'œil", "Lisbonne : le programme"), withApis.map { it.title })
        withApis.forEach { note ->
            val items = shownCleanly(note.id) { items -> items.refreshApis() }
            val apis = items.everyItem().filterIsInstance<CompositionItem.Api>()
            app.waitUntil("${note.title}'s box says it failed") {
                app.renderedItems.everyItem().filterIsInstance<CompositionItem.Api>().all { it.uiState.status is NoteeApiStatus.Failed }
            }
            assertTrue(apis.isNotEmpty())
            assertEquals(emptyList(), problemsOf(app.renderedItems))
        }
    }

    // ---- THE PANE ----

    private fun List<CompositionItem>.everyItem(): List<CompositionItem> = flatMap { item ->
        listOf(item) + when (item) {
            is CompositionItem.Details -> item.items.everyItem()
            is CompositionItem.Frame -> item.items.everyItem()
            is CompositionItem.WebClip -> item.items.everyItem()
            else -> emptyList()
        }
    }

    private fun List<CompositionItem>.refreshApis() {
        everyItem().filterIsInstance<CompositionItem.Api>().filter { it.uiState.status == NoteeApiStatus.Waiting }.forEach { app.ui { it.uiState.onRefresh() } }
    }

    // Opens the note, and gives its items once they show no problem, or after 5 s as they are
    private suspend fun shownCleanly(noteId: Long, onShown: (List<CompositionItem>) -> Unit = {}): List<CompositionItem> {
        app.noteRepository.noteEditorSession.openNote(noteId)
        app.waitUntil("note $noteId is in the pane") {
            app.openNoteId == noteId && app.renderedItems.isNotEmpty() && app.renderedItems.all { it.key.startsWith("${app.bufferId}:") }
        }
        onShown(app.renderedItems)
        withTimeoutOrNull(5_000) {
            while (problemsOf(app.renderedItems).isNotEmpty() || app.renderedItems.everyItem().any { it is CompositionItem.Api && it.uiState.status == NoteeApiStatus.Waiting }) delay(20)
        }
        return app.renderedItems
    }

    // The error codes a chip starts with
    private val chipCodes = NoteeFormulaProblem.entries.map { it.code }

    private fun AnnotatedString.chips(): List<String> = chipCodes.filter { it in text }.map { "chip $it in « ${text.take(80)} »" }

    private fun problemsOf(items: List<CompositionItem>): List<String> = items.everyItem().flatMap { item ->
        when (item) {
            is CompositionItem.Error -> listOf("red card ${item.reason.key} « ${item.raw.take(60)} »")
            is CompositionItem.Unknown -> listOf("grey line « ${item.raw.take(60)} »")
            is CompositionItem.Frame -> listOf("frame ${item.name}")
            is CompositionItem.Banner -> listOf("banner ${item.text.key}")
            is CompositionItem.Code -> listOfNotNull(item.hint?.let { "code with the hint ${it.key}" })
            is CompositionItem.Title -> item.uiState.title.chips()
            is CompositionItem.Text -> item.text.chips()
            is CompositionItem.Quote -> item.quote.chips()
            is CompositionItem.Callout -> item.text.chips() + (item.title?.chips() ?: emptyList())
            is CompositionItem.ItemList -> item.uiState.items.flatMap { it.text.chips() }
            is CompositionItem.Details -> item.title?.chips() ?: emptyList()
            is CompositionItem.Table -> item.uiState.warnings.map { "table warning ${it.text.key}" } +
                (item.uiState.columns.map { it.header } + item.uiState.rows.flatten()).flatMap { it.chips() }
            is CompositionItem.Variable -> item.uiState.warnings.map { "field ${item.uiState.name}: warning ${it.text.key}" } +
                chipCodes.filter { it in item.uiState.value }.map { "field ${item.uiState.name} shows $it" }
            is CompositionItem.Graph -> item.uiState.chips.map { "graph « ${item.uiState.title} »: chip ${it.text.key}" } +
                listOfNotNull("graph « ${item.uiState.title} » draws nothing".takeIf { item.uiState.graphItems.isEmpty() })
            is CompositionItem.Map -> item.uiState.unresolvedNames.map { "map « ${item.uiState.title} »: unresolved $it" }
            is CompositionItem.Whiteboard -> listOfNotNull(
                "empty whiteboard « ${item.uiState.title} »".takeIf {
                    item.uiState.document.elements.isEmpty() || item.uiState.sourceMissing || item.uiState.sourceLocked
                },
            )
            is CompositionItem.Attachment -> listOfNotNull("missing file ${item.uiState.files.map { it.name }}".takeIf { item.uiState.kind == NoteeAttachmentKind.Missing }) +
                item.uiState.files.filter { it.hasIgnoredAttributes }.map { "warning dot on ${it.name}" }
            is CompositionItem.NoteLink -> listOfNotNull("link « ${item.uiState.title} » is ${item.uiState.state}".takeIf { item.uiState.state != NoteeNoteLinkState.Found }) +
                item.uiState.warnings.map { "link « ${item.uiState.title} »: warning ${it.text.key}" }
            is CompositionItem.Api -> listOfNotNull((item.uiState.status as? NoteeApiStatus.Failed)?.let { "api ${item.uiState.name} failed: ${it.text.key}" }.takeIf { "api.open-meteo.com" !in app.apiFetcher.offline })
            is CompositionItem.Divider -> emptyList()
            is CompositionItem.WebClip -> emptyList()
        }
    }
}
