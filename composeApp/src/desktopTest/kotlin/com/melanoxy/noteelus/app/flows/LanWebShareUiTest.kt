package com.melanoxy.noteelus.app.flows

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.app.editor.EditorTestApp
import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.lan_web_share_code_blocked
import com.melanoxy.noteelus.core.resources.lan_web_share_expired
import com.melanoxy.noteelus.core.resources.lan_web_share_from_encrypted
import com.melanoxy.noteelus.core.resources.lan_web_share_new_code
import com.melanoxy.noteelus.core.resources.lan_web_share_new_link
import com.melanoxy.noteelus.core.resources.lan_web_share_no_network
import com.melanoxy.noteelus.core.resources.lan_web_share_page_code
import com.melanoxy.noteelus.core.resources.lan_web_share_protect
import com.melanoxy.noteelus.core.resources.lan_web_share_unreadable
import com.melanoxy.noteelus.core.resources.lock_title
import com.melanoxy.noteelus.data.lan.LAN_SHARE_CODE_TRIES
import com.melanoxy.noteelus.data.lan.LanSharedFile
import com.melanoxy.noteelus.data.lan.LanWebShare
import com.melanoxy.noteelus.data.lan.LanWebShareServer
import com.melanoxy.noteelus.data.lan.StoredFileSources
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.shell.space.LanWebShareContent
import com.melanoxy.noteelus.feature.shell.space.LanWebShareDialog
import com.melanoxy.noteelus.testing.core.TestScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

private const val WAIT = 15_000L

// Partager par lien / QR code, from the menu's action to what the other person's browser gets, on
// this computer alone (127.0.0.1)
class LanWebShareUiTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun close() {
        scope.cancel()
        app.close()
    }

    private fun TestScene.shows(text: String) = texts.any { it.first == text }
    private fun TestScene.link(): String? = texts.map { it.first }.firstOrNull { it.startsWith("http://") }
    private fun get(url: String): ByteArray = URI(url).toURL().openConnection().apply { connectTimeout = 3_000; readTimeout = 5_000 }.getInputStream().use { it.readBytes() }

    @Test
    fun aNoteIsGivenAsAPdfWithItsFilesUntilTheLock() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), null, scope, iterations = 1_000)
        loadKoinModules(module {
            single { lock }
            single<LanWebShare> { LanWebShareServer(hostAddress = { "127.0.0.1" }) }
            single { StoredFileSources(app.fileStorageManager, vault = null) }
        })
        app.fileStorageManager.saveFileNamed("att-one.txt", "hello world".encodeToByteArray())
        val content = "Contenu\n![Annexe](att-one.txt)"
        val (folder, notes) = app.folder("Dossier", "Voyage" to content)
        app.ui { app.clickNote(folder, notes.single()) }
        app.waitForEditorText(content)
        assertTrue(lock.setPassword("bon", lockNow = false))
        TestScene { App(AppConfiguration(800.dp, 600.dp)) }.use { screen ->
            app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ShareCurrentNoteByLink) }
            app.waitUntil("the link shows", WAIT) { screen.link() != null }
            val link = screen.link()!!
            val page = get(link).decodeToString()
            assertContains(page, "<h1>Voyage</h1>")
            val hrefs = Regex("href=\"([^\"]+)\" download").findAll(page).map { it.groupValues[1] }.toList()
            assertEquals(2, hrefs.size, page)
            val files = hrefs.map { get(URI(link).resolve(it).toString()) }
            assertEquals("%PDF", files[0].decodeToString(0, 4))
            assertEquals("hello world", files[1].decodeToString())
            assertContains(hrefs[1], "Annexe.txt")

            lock.lock()
            app.waitUntil("the lock screen", WAIT) { screen.shows(getString(Res.string.lock_title)) }
            app.waitUntil("the link is dead", WAIT) { runCatching { get(link) }.isFailure }
        }
    }

    @Test
    fun theWindowSaysWhatStopsTheLinkAndMakesANewOne() = runBlocking {
        val file = LanSharedFile("a.txt", 3) { ByteArrayRandomAccessSource("abc".encodeToByteArray()) }
        var host: String? = null
        var isShown by mutableStateOf(true)
        val server = LanWebShareServer(hostAddress = { host }, lifetime = 1_500.milliseconds)
        TestScene(width = 480, height = 800, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                if (isShown) LanWebShareDialog(server, load = { LanWebShareContent(null, listOf(file), isFromEncrypted = true) }, onClose = {})
            }
        }.use { screen ->
            val newLink = getString(Res.string.lan_web_share_new_link)
            app.waitUntil("no network is said", WAIT) { screen.shows(getString(Res.string.lan_web_share_no_network)) }
            host = "127.0.0.1"
            screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == newLink } == true }
            app.waitUntil("a link", WAIT) { screen.link() != null }
            val first = screen.link()!!
            assertTrue(screen.shows(getString(Res.string.lan_web_share_from_encrypted)))
            app.waitUntil("the link is over", WAIT) { screen.shows(getString(Res.string.lan_web_share_expired)) }
            assertFails { get(first) }
            screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { text -> text.text == newLink } == true }
            app.waitUntil("another link", WAIT) { screen.link()?.let { it != first } == true }
            val second = screen.link()!!
            assertContains(get(second).decodeToString(), "a.txt")
            // The window goes: so does the link
            app.ui { isShown = false }
            app.waitUntil("the link goes with the window", WAIT) { runCatching { get(second) }.isFailure }
        }
    }

    @Test
    fun theWindowShowsTheCodeThePageAsksFor() = runBlocking {
        val file = LanSharedFile("a.txt", 3) { ByteArrayRandomAccessSource("abc".encodeToByteArray()) }
        TestScene(width = 480, height = 800, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                LanWebShareDialog(LanWebShareServer(hostAddress = { "127.0.0.1" }), load = { LanWebShareContent(null, listOf(file), isFromEncrypted = false) }, onClose = {})
            }
        }.use { screen ->
            val fourFigures = Regex("[0-9]{4}")
            fun code() = screen.texts.map { it.first }.firstOrNull { fourFigures.matches(it) }
            fun clickOn(text: String) = screen.clickOn { it.config.getOrNull(SemanticsProperties.Text)?.any { shown -> shown.text == text } == true }
            app.waitUntil("a link", WAIT) { screen.link() != null }
            val link = screen.link()!!
            assertEquals(null, code())
            assertContains(get(link).decodeToString(), "a.txt")

            clickOn(getString(Res.string.lan_web_share_protect))
            app.waitUntil("the code", WAIT) { code() != null }
            assertContains(get(link).decodeToString(), getString(Res.string.lan_web_share_page_code).htmlApostrophes())
            fun enter(code: String) = (URI(link).toURL().openConnection() as HttpURLConnection).run {
                requestMethod = "POST"
                doOutput = true
                outputStream.use { it.write("code=$code".encodeToByteArray()) }
                responseCode
            }
            val first = code()!!
            repeat(LAN_SHARE_CODE_TRIES) { assertEquals(403, enter(if (first == "0000") "0001" else "0000")) }
            app.waitUntil("the window says it is blocked", WAIT) { screen.shows(getString(Res.string.lan_web_share_code_blocked)) }
            clickOn(getString(Res.string.lan_web_share_new_code))
            app.waitUntil("a new code", WAIT) { code() != null }
            assertEquals(200, enter(code()!!))
        }
    }

    private fun String.htmlApostrophes() = replace("'", "&#39;")

    @Test
    fun aFileThatCannotBeReadIsSaid() = runBlocking {
        TestScene(width = 480, height = 800, density = 1f) {
            NoteeTheme(themeMode = ThemeMode.Light) {
                LanWebShareDialog(LanWebShareServer(hostAddress = { "127.0.0.1" }), load = { error("gone") }, onClose = {})
            }
        }.use { screen ->
            app.waitUntil("it is said", WAIT) { screen.shows(getString(Res.string.lan_web_share_unreadable)) }
        }
    }
}
