package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.services.InMemoryFileStorageManager
import com.melanoxy.noteelus.notee.NoteeKey
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi.NoteeApiStatus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.time.Clock
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The last good answer of each api of a note stays on the device across restarts, without asking
// the network or the key store again until ↻ is tapped.
class ApiCacheTest {

    // A long debounce keeps the initial draft a draft while a test types in it
    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val extraScopes = mutableListOf<CoroutineScope>()

    @AfterTest
    fun closeApp() {
        extraScopes.forEach { it.cancel() }
        app.close()
    }

    private fun List<CompositionItem>.shown(): List<String> = mapNotNull { item ->
        when (item) {
            is CompositionItem.Api -> "api ${item.uiState.name} ${item.uiState.host} " + when (val status = item.uiState.status) {
                NoteeApiStatus.Waiting -> "…"
                NoteeApiStatus.Answered -> "ok"
                is NoteeApiStatus.Failed -> status.text.key
            }
            is CompositionItem.Text -> item.text.text.takeIf { it.isNotBlank() }?.let { "text '$it'" }
            else -> item.toString()
        }
    }

    private suspend fun assertPaneShows(
        viewModel: CompositionViewModel = app.compositionViewModel,
        vararg expected: String,
    ) {
        val itemsFlow = viewModel.compositionUiState.compositionItemListStateFlow
        withTimeoutOrNull(3_000) {
            while (itemsFlow.value.shown() != expected.toList()) delay(10)
        }
        assertEquals(expected.toList(), itemsFlow.value.shown(), "In the rendered pane of '${app.editorText}'")
    }

    private suspend fun openNote(text: String): Long {
        val (folder, notes) = app.folder("Folder", "Note" to text)
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        return notes[0].id
    }

    // The pane is parsed off the main thread: ↻ is tapped once the box is there
    private suspend fun ask(name: String, viewModel: CompositionViewModel = app.compositionViewModel) {
        withTimeoutOrNull(3_000) {
            while (viewModel.compositionUiState.compositionItemListStateFlow.value.none { it is CompositionItem.Api && it.uiState.name == name }) delay(10)
        }
        tap(name, viewModel)
    }

    private fun tap(name: String, viewModel: CompositionViewModel) = app.ui {
        viewModel.compositionUiState.compositionItemListStateFlow.value
            .filterIsInstance<CompositionItem.Api>()
            .single { it.uiState.name == name }
            .uiState.onRefresh()
    }

    // A new CompositionViewModel stands for the app started again over the same storage and session
    private fun newViewModel(): CompositionViewModel {
        val viewModel = CompositionViewModel(apiFetcher = app.apiFetcher, keys = app.keyStore)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        extraScopes += scope
        app.ui {
            scope.launch { viewModel.compositionUiState.compositionItemListStateFlow.collect {} }
        }
        return viewModel
    }

    @Test
    fun anAnswerSurvivesANewCompositionViewModel() = runBlocking {
        openNote("```api m\nGET https://a.com/\n```\n```api n\nGET https://b.com/\n```\n\nm = \${m.v}, n = \${n.w}")
        assertPaneShows(expected = arrayOf("api m a.com …", "api n b.com …", "text 'm = …, n = …'"))

        app.apiFetcher.answers["a.com"] = "{\"v\": 42}"
        ask("m")
        assertPaneShows(expected = arrayOf("api m a.com ok", "api n b.com …", "text 'm = 42, n = …'"))
        val requestsBefore = app.apiFetcher.requests.size

        val restarted = newViewModel()

        assertPaneShows(restarted, "api m a.com ok", "api n b.com …", "text 'm = 42, n = …'")
        assertEquals(requestsBefore, app.apiFetcher.requests.size)

        // Saving a second api of the note keeps the first one in the file
        app.apiFetcher.answers["b.com"] = "{\"w\": 7}"
        ask("n", restarted)
        assertPaneShows(restarted, "api m a.com ok", "api n b.com ok", "text 'm = 42, n = 7'")

        val third = newViewModel()
        assertPaneShows(third, "api m a.com ok", "api n b.com ok", "text 'm = 42, n = 7'")
    }

    @Test
    fun aFailedRefreshKeepsTheSavedAnswer() = runBlocking {
        openNote("```api m\nGET https://a.com/\n```\n\nv = \${m.v}")
        app.apiFetcher.answers["a.com"] = "{\"v\": 42}"
        ask("m")
        assertPaneShows(expected = arrayOf("api m a.com ok", "text 'v = 42'"))

        app.apiFetcher.offline += "a.com"
        ask("m")
        assertPaneShows(expected = arrayOf("api m a.com composition_api_no_network", "text 'v = 42'"))

        val restarted = newViewModel()

        assertPaneShows(restarted, "api m a.com ok", "text 'v = 42'")

        // A failed write is swallowed and the answer still shows
        app.apiFetcher.offline.clear()
        app.fileStorageManager.writeFailure = IllegalStateException("disk full")
        app.apiFetcher.answers["a.com"] = "{\"v\": 50}"
        ask("m", restarted)
        assertPaneShows(restarted, "api m a.com ok", "text 'v = 50'")
    }

    @Test
    fun anUnreadableFileIsIgnoredAndReplacedAtTheNextGoodAnswer() = runBlocking {
        val text = "```api m\nGET https://a.com/\n```\n\nv = \${m.v}"
        val (folder, notes) = app.folder("Folder", "Note" to text)
        val path = "${app.fileStorageManager.getStoragePath()}/api-answers-${notes[0].id}.json"
        app.fileStorageManager.files[path] = "not valid json {{{".encodeToByteArray()

        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        val second = newViewModel()
        assertPaneShows(second, "api m a.com …", "text 'v = …'")

        app.apiFetcher.answers["a.com"] = "{\"v\": 99}"
        ask("m", second)
        assertPaneShows(second, "api m a.com ok", "text 'v = 99'")

        val third = newViewModel()
        assertPaneShows(third, "api m a.com ok", "text 'v = 99'")
    }

    @Test
    fun showingASavedAnswerReadsNoSecret() = runBlocking {
        app.keys["github"] = NoteeKey("api.github.com", "ghp_s3cret")
        app.compositionViewModel.refreshKeys()
        openNote("```api gh\nGET https://api.github.com/user\nAuthorization: Bearer {{github}}\n```\n\nlogin = \${gh.login}")
        app.apiFetcher.answers["api.github.com"] = "{\"login\": \"ada\"}"
        ask("gh")
        assertPaneShows(expected = arrayOf("api gh api.github.com ok", "text 'login = ada'"))
        val savedText = app.fileStorageManager.files.values.single().decodeToString()
        assertFalse("ghp_s3cret" in savedText)
        assertFalse("Authorization" in savedText)
        app.keyStore.secretsRead.set(0)

        val restarted = newViewModel()

        assertPaneShows(restarted, "api gh api.github.com ok", "text 'login = ada'")
        assertEquals(0, app.keyStore.secretsRead.get())
    }

    // The time is not shown yet, so only the file can tell that it is kept, even through a rewrite
    @Test
    fun theFileKeepsTheTextAndTheTimeOfEachAnswer() = runBlocking {
        val id = openNote("```api m\nGET https://a.com/\n```\n```api n\nGET https://b.com/\n```\n\n\${m.v} \${n.w}")
        val path = "${app.fileStorageManager.getStoragePath()}/api-answers-$id.json"
        fun saved(name: String) = Json.parseToJsonElement(app.fileStorageManager.files.getValue(path).decodeToString())
            .jsonObject.getValue(name).jsonObject

        app.apiFetcher.answers["a.com"] = "{\"v\": 42}"
        val before = Clock.System.now().toEpochMilliseconds()
        ask("m")
        assertPaneShows(expected = arrayOf("api m a.com ok", "api n b.com …", "text '42 …'"))
        val after = Clock.System.now().toEpochMilliseconds()
        val at = saved("m").getValue("at").jsonPrimitive.long
        assertTrue(at in before..after, "$at not in $before..$after")
        assertEquals("{\"v\": 42}", saved("m").getValue("json").jsonPrimitive.content)

        // A new run that saves another api writes the first one back with its own time
        val restarted = newViewModel()
        assertPaneShows(restarted, "api m a.com ok", "api n b.com …", "text '42 …'")
        app.apiFetcher.answers["b.com"] = "{\"w\": 7}"
        ask("n", restarted)
        assertPaneShows(restarted, "api m a.com ok", "api n b.com ok", "text '42 7'")
        assertEquals(at, saved("m").getValue("at").jsonPrimitive.long)
    }

    // Opening a note again must not put back an older answer from the file over one of this run
    @Test
    fun openingANoteAgainKeepsTheAnswerOfThisRun() = runBlocking {
        val text = "```api m\nGET https://a.com/\n```\n\nv = \${m.v}"
        val (folder, notes) = app.folder("Folder", "A" to text, "B" to "other")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        app.apiFetcher.answers["a.com"] = "{\"v\": 42}"
        ask("m")
        assertPaneShows(expected = arrayOf("api m a.com ok", "text 'v = 42'"))

        // The file keeps 42 while the pane shows 50
        app.fileStorageManager.writeFailure = IllegalStateException("disk full")
        app.apiFetcher.answers["a.com"] = "{\"v\": 50}"
        ask("m")
        assertPaneShows(expected = arrayOf("api m a.com ok", "text 'v = 50'"))
        app.fileStorageManager.writeFailure = null

        app.ui { app.clickNote(folder, notes[1]) }
        app.waitForEditorText("other")
        app.ui { app.clickNote(folder, notes[0]) }
        app.waitForEditorText(text)
        // The file is read off the main thread: the pane must still say 50 a second later
        assertPaneShows(expected = arrayOf("api m a.com ok", "text 'v = 50'"))
        repeat(50) {
            delay(20)
            assertEquals(listOf("api m a.com ok", "text 'v = 50'"), app.compositionViewModel.compositionUiState.compositionItemListStateFlow.value.shown())
        }
    }

    @Test
    fun aDraftIsNeverSaved() = runBlocking {
        assertNull(app.openNoteId)
        app.type("```api m\nGET https://a.com/\n```\n\nv = \${m.v}")
        assertPaneShows(expected = arrayOf("api m a.com …", "text 'v = …'"))

        app.apiFetcher.answers["a.com"] = "{\"v\": 1}"
        ask("m")
        assertPaneShows(expected = arrayOf("api m a.com ok", "text 'v = 1'"))

        assertNull(app.openNoteId)
        assertTrue(app.fileStorageManager.files.isEmpty())
    }

    @Test
    fun saveFileNamedReplacesTheFileAndRefusesUnsafeNames() = runBlocking {
        val storage = InMemoryFileStorageManager()

        listOf("../x", "..", ".", "", "sub/file.json", "a..b.json", "a b.json").forEach { badName ->
            assertFailsWith<IllegalArgumentException>("For '$badName'") {
                storage.saveFileNamed(badName, byteArrayOf(1))
            }
        }
        assertTrue(storage.files.isEmpty())

        val first = storage.saveFileNamed("api-answers-1.json", byteArrayOf(1, 2))
        val second = storage.saveFileNamed("api-answers-1.json", byteArrayOf(3))

        assertEquals("/memory/api-answers-1.json", first)
        assertEquals(first, second)
        assertContentEquals(byteArrayOf(3), storage.readFile(first))
    }
}
