package com.melanoxy.noteelus.app.selftest

import com.melanoxy.noteelus.core.common.isAStoredName
import com.melanoxy.noteelus.core.crypto.ByteArrayRandomAccessSource
import com.melanoxy.noteelus.data.lan.LanSharePageTexts
import com.melanoxy.noteelus.data.lan.LanSharedFile
import com.melanoxy.noteelus.data.lan.LanWebShareOffer
import com.melanoxy.noteelus.data.lan.LanWebShareServer
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import com.melanoxy.noteelus.core.platform.MacFileNoteeKeyStore
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.data.notes.demo.DEMO_FILES
import com.melanoxy.noteelus.data.notes.demo.DEMO_NOTES
import com.melanoxy.noteelus.data.notes.demo.DemoContent
import com.melanoxy.noteelus.core.database.databaseFile
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.filekit.AppConfiguration
import com.melanoxy.noteelus.core.database.model.AppLanguage
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.database.model.ThemeMode
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.platform.NoteeKeyStore
import com.melanoxy.noteelus.core.platform.SoundPlayer
import com.melanoxy.noteelus.core.platform.SystemTrust
import com.melanoxy.noteelus.core.platform.MacAvVideoPlayer
import com.melanoxy.noteelus.core.platform.VideoPlayer
import com.melanoxy.noteelus.core.platform.WindowsNoteeKeyStore
import com.melanoxy.noteelus.core.platform.canKeepKeys
import com.melanoxy.noteelus.core.platform.desktopNoteeKeyStore
import com.melanoxy.noteelus.core.platform.letGoOfVideos
import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.core.notee.NoteeTableAligner
import com.melanoxy.noteelus.core.filekit.core.platform.PlatformFilePicker
import com.melanoxy.noteelus.core.filekit.core.platform.mac.foundation.Foundation
import com.melanoxy.noteelus.core.filekit.core.platform.util.Platform
import com.melanoxy.noteelus.core.filekit.core.platform.util.PlatformUtil
import com.melanoxy.noteelus.core.filekit.core.platform.windows.jna.Shell32
import com.melanoxy.noteelus.core.common.formatLocalDate
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.feature.pane.CompositionItem
import com.melanoxy.noteelus.feature.pane.CompositionScreen
import com.melanoxy.noteelus.feature.pane.NoteSnapshotHost
import com.melanoxy.noteelus.feature.pane.NoteSnapshotter
import com.melanoxy.noteelus.core.designsystem.theme.AppLanguageEnvironment
import com.melanoxy.noteelus.core.designsystem.theme.AppearanceState
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.sun.jna.Native
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WinCrypt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.net.URI
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_icon_menu
import com.melanoxy.noteelus.core.resources.composition_error_cannot_show
import com.melanoxy.noteelus.core.resources.composition_keys_title
import com.melanoxy.noteelus.core.resources.import_lost_footnotes
import com.melanoxy.noteelus.core.resources.import_lost_line
import com.melanoxy.noteelus.core.resources.settings_close
import com.melanoxy.noteelus.core.resources.settings_title
import com.melanoxy.noteelus.core.resources.toolbar_bold
import com.melanoxy.noteelus.core.common.getString
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import java.util.jar.JarFile
import kotlin.io.encoding.Base64
import kotlin.io.path.createTempDirectory
import java.util.zip.ZipInputStream
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem

// One check of the self-test: its name, and what it does. It gives a few words of what it saw, or
// throws what went wrong
internal class Check(val name: String, val run: suspend () -> String?)

// The checks, in the order they run. Those that need the app get it from app(), which starts it
// the first time: when it cannot start, each of them says why, and the others still run
internal fun selfTestChecks(app: () -> SelfTestApp): List<Check> = listOf(
    Check("java runtime") { javaRuntime() },
    Check("bytecode verification") { bytecodeVerification() },
    Check("data folder and database") { app().dataFolderAndDatabase() },
    Check("Notee 1 note, undo and redo") { app().noteeReferenceNote() },
    Check("rendered pane in English") { app().renderedPane(AppLanguage.English, ThemeMode.Light) },
    Check("rendered pane in French") { app().renderedPane(AppLanguage.French, ThemeMode.Light) },
    Check("rendered pane in the dark theme") { app().renderedPane(AppLanguage.English, ThemeMode.Dark) },
    Check("whole app off screen") { app().wholeApp() },
    Check("export as JPG") { app().export(ActionBarAction.ExportCurrentNoteAsImage, "jpg", byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())) },
    Check("export as PDF") { app().export(ActionBarAction.ExportCurrentNoteAsPdf, "pdf", "%PDF-".encodeToByteArray()) },
    Check("download of a note") { app().downloadNote() },
    Check("zip of everything") { app().zipOfEverything() },
    Check("import of a .md file") { app().importMarkdown() },
    Check("import of a .docx file") { app().importDocx() },
    Check("import of a .pdf file") { app().importPdf() },
    Check("api box against a local server") { app().apiBox() },
    Check("share by link") { shareByLink() },
    Check("HTTPS without a network") { httpsWithoutNetwork() },
    Check("HTTPS trust") { httpsTrust() },
    Check("key store") { keyStore() },
    Check("Windows data protection") { windowsDataProtection() },
    Check("JNA and the file picker") { jna() },
    Check("sound") { app().sound() },
    Check("video") { app().video() },
    Check("French date") { frenchDate() },
    Check("charsets") { charsets() },
    Check("preferences") { app().preferences() },
    Check("Drive kept out") { app(); driveKeptOut() },
    Check("Drive sign-in parts") { driveSignInParts() },
    Check("key store kept out") { app(); keyStoreKeptOut() },
    Check("lock kept out, and its hash") { app(); lockKeptOut() },
    Check("container cipher") { containerCipher() },
    Check("delta patcher") { deltaPatcher() },
    Check("system unlock bridge") { systemUnlockBridge() },
    Check("phone app carried") { phoneAppCarried() },
    Check("encrypted container on disk") { app().encryptedContainer() },
    // Last: its containers and notes would change what the explorer and the zip checks see
    Check("demo content") { app().demoContent() },
    Check("files of the notes") { app().noteFiles() },
)

private fun bytecodeVerification(): String {
    val loader = Check::class.java.classLoader
    val location = Check::class.java.protectionDomain?.codeSource?.location?.toURI()?.let(::File)
        ?: return "skipped (no code source)"
    val classNames = mutableListOf<String>()
    if (location.isFile && location.name.endsWith(".jar", ignoreCase = true)) {
        JarFile(location).use { jar ->
            val entries = jar.entries()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                if (name.startsWith("com/melanoxy/noteelus/") && name.endsWith(".class")) {
                    classNames += name.removeSuffix(".class").replace('/', '.')
                }
            }
        }
    } else if (location.isDirectory) {
        location.walkTopDown()
            .filter { it.isFile && it.extension == "class" }
            .forEach { file ->
                val rel = file.relativeTo(location).invariantSeparatorsPath
                if (rel.startsWith("com/melanoxy/noteelus/")) {
                    classNames += rel.removeSuffix(".class").replace('/', '.')
                }
            }
    }
    check(classNames.isNotEmpty()) { "no com.melanoxy.noteelus classes found in $location" }
    val failures = mutableListOf<String>()
    for (cls in classNames) {
        try {
            Class.forName(cls, false, loader).declaredMethods
        } catch (e: VerifyError) {
            failures += "$cls: VerifyError: ${e.message?.lineSequence()?.firstOrNull()}"
        } catch (e: ClassFormatError) {
            failures += "$cls: ClassFormatError: ${e.message?.lineSequence()?.firstOrNull()}"
        } catch (_: LinkageError) {
            // Optional platform-specific class not present on this OS
        }
    }
    check(failures.isEmpty()) {
        "${failures.size} class(es) failed JVM verification: " + failures.take(5).joinToString("; ")
    }
    return "${classNames.size} classes verified"
}

// The demonstration notes made in the self-test's data, as Réglages makes them: their files read
// from the shrunk build's resources, their attachments in the data folder, and the reference note
// drawn whole, with no part the pane cannot show
private suspend fun SelfTestApp.demoContent(): String {
    val outcome = DemoContent.create(noteRepository, koin.get())
    check(outcome is DemoContent.Outcome.Created) { "the demo was not made: $outcome" }
    val missing = DEMO_FILES.filterNot { File(dataFolder, it.storageName).isFile }
    check(missing.isEmpty()) { "not in the data folder: ${missing.joinToString { it.resource }}" }
    // The demo's video, as the note shows it before it plays: this system's player reads it
    val video = File(dataFolder, DEMO_FILES.single { it.resource.endsWith(".mp4") }.storageName)
    val poster = checkNotNull(koin.get<VideoPlayer>().posterOf(video.path, 320)) { "no first picture of the demo's video" }
    check(poster.picture != null && poster.durationMillis in 2_500..3_500) { "the demo's video gives ${poster.width} by ${poster.height}, ${poster.durationMillis} ms" }
    val reference = DEMO_NOTES.single { it.file == "syntaxe.md" }
    open(noteRepository.getNotesByUuidsFlow(listOf(reference.uuid)).first().single().id)
    val items = paneItems("the pane shows « ${reference.title} »") { items -> items.everyItem().any { it is CompositionItem.Graph } }
    val wrong = items.everyItem().filter { it is CompositionItem.Error || it is CompositionItem.Unknown }
    check(wrong.isEmpty()) { "the pane shows ${wrong.joinToString { it.kind() }}" }
    OffScreenScene(800, 9_000) {
        NoteeTheme { CompositionScreen(compositionUiState = compositionViewModel.compositionUiState) }
    }.use { scene ->
        // A graph's title is drawn as a text of its own, as the pane's titles are not
        val graph = items.everyItem().filterIsInstance<CompositionItem.Graph>().first().uiState.title
        waitUntil("the pane draws the graph « $graph »", { scene.texts }) { graph in scene.texts }
        val picture = scene.picture()
        check(picture.colourCount() > 32) { "the picture is blank" }
        return "${outcome.containers} containers, ${outcome.folders} folders, ${outcome.notes} notes, ${outcome.files} files, " +
            "a video of ${poster.width} by ${poster.height}; « ${reference.title} » in ${items.everyItem().size} parts of " +
            "${items.everyItem().map { it.kind() }.distinct().size} kinds"
    }
}

// Whether this build carries the Android app that Réglages > « Installer sur mon téléphone » hands
// to a phone, and its size. Said, not failed: a build made without the .apk has a guide that says
// so. No server is started, so that no firewall question is asked
private fun phoneAppCarried(): String {
    val size = com.melanoxy.noteelus.data.update.install.bundledApkSize() ?: return "NO .apk in this build: the guide says the Android app is missing"
    return "Noteelus.apk carried, signed, %.1f MB".format(java.util.Locale.ROOT, size / 1_000_000.0)
}

private fun deltaPatcher(): String {
    val root = createTempDirectory("noteelus-delta-selftest").toFile()
    try {
        val oldBytes = ByteArray(8_192) { i -> ((i * 31 + 17) and 0xFF).toByte() }
        val newBytes = oldBytes.copyOfRange(0, 4_096) +
            "NOTEELUS-DELTA-SELFTEST-PAYLOAD".repeat(16).encodeToByteArray() +
            oldBytes.copyOfRange(4_096, oldBytes.size)
        val sha256 = java.security.MessageDigest.getInstance("SHA-256")
        val oldSha = sha256.digest(oldBytes)
        sha256.reset()
        val newSha = sha256.digest(newBytes)
        val newShaHex = newSha.joinToString("") { "%02x".format(it) }
        val windowLog = 20
        val payload = com.github.luben.zstd.ZstdCompressCtx().use { ctx ->
            ctx.setLong(windowLog)
            ctx.loadDict(oldBytes)
            ctx.compress(newBytes)
        }
        val header = ByteArrayOutputStream(85).apply {
            java.io.DataOutputStream(this).use { dos ->
                dos.write("NBDZ".toByteArray(Charsets.US_ASCII))
                dos.writeLong(oldBytes.size.toLong())
                dos.write(oldSha)
                dos.writeLong(newBytes.size.toLong())
                dos.write(newSha)
                dos.writeByte(windowLog)
            }
        }.toByteArray()
        val patchBytes = header + payload
        val oldFile = File(root, "old.bin").apply { writeBytes(oldBytes) }
        val patchFile = File(root, "patch.nbdz").apply { writeBytes(patchBytes) }
        val outFile = File(root, "out.bin")
        var failure: String? = null
        val ok = com.melanoxy.noteelus.data.update.applyNbd1Patch(
            oldFile = oldFile,
            patchFile = patchFile,
            outFile = outFile,
            expectedOutputSha256 = newShaHex,
            onFailure = { failure = it },
        )
        check(ok) { "NBDZ round-trip failed: ${failure ?: "unknown"}" }
        check(outFile.readBytes().contentEquals(newBytes)) { "NBDZ output bytes mismatch" }
        return "NBDZ zstd --patch-from round-trip verified (${patchBytes.size} B)"
    } finally {
        root.deleteRecursively()
    }
}

// The Mac's LocalAuthentication loads in the shrunk build and says whether this Mac can verify its
// user, without ever showing its prompt; Windows checks UserConsentVerifierAvailability without
// prompting. Elsewhere the lock keeps the password alone
private fun systemUnlockBridge(): String = when (PlatformUtil.current) {
    Platform.MacOS -> com.melanoxy.noteelus.data.notes.lock.MacSystemUnlock().selfCheck()
    Platform.Windows -> runCatching { com.melanoxy.noteelus.data.notes.lock.WindowsSystemUnlock().kind()?.name ?: "cannot verify" }
        .getOrElse { "unavailable (${it::class.simpleName})" }
    else -> "the password only on ${PlatformUtil.current}"
}

// A lock set on the owner's machine must never block the self-test, and the self-test's must never
// reach his keychain: the graph's lock keeps its password in memory and starts unlocked. The hash
// itself is made and checked once, as the shrunk build's Java runtime does it
private suspend fun lockKeptOut(): String {
    val appLock = org.koin.mp.KoinPlatform.getKoin().get<com.melanoxy.noteelus.data.notes.lock.AppLock>()
    check(appLock.keepsItsPasswordInMemoryOnly) { "the graph's lock reads the device's key store" }
    check(!appLock.state.value.isLocked) { "the app starts locked" }
    val trial = com.melanoxy.noteelus.data.notes.lock.AppLock(
        com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore(), driveAuth = null,
        scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default),
    )
    check(trial.setPassword("self-test", lockNow = true)) { "no password could be set" }
    check(trial.unlock("wrong") != com.melanoxy.noteelus.data.notes.lock.PasswordCheck.Right) { "a wrong password unlocks" }
    // A wrong password makes the next try wait
    kotlinx.coroutines.delay(trial.millisUntilRetry() + 50)
    check(trial.unlock("self-test") == com.melanoxy.noteelus.data.notes.lock.PasswordCheck.Right) { "the right password does not unlock" }
    return "in memory, unlocked; PBKDF2-HMAC-SHA-256 works"
}

// The self-test's notes must never reach the owner's Drive: with the sign-in his keychain may hold,
// the app's own graph would sync them. Drive must not exist in this process
private fun driveKeptOut(): String {
    val auth = org.koin.mp.KoinPlatform.getKoin().get<com.melanoxy.noteelus.core.drive.DriveAuth>()
    check(auth is com.melanoxy.noteelus.core.drive.UnavailableDriveAuth) { "the graph holds ${auth::class.simpleName}: it could reach Drive" }
    return "no sign-in is read and nothing is sent"
}

// What the Google sign-in needs of this build and this system, with nothing sent to Google and no
// key read: whether the build holds the client's secret (never shown), the small web server the
// browser comes back to answering on 127.0.0.1 alone, and whether the system can open a browser.
// A build without the secret is said, not failed: the Windows agent reads it in the report
private fun driveSignInParts(): String {
    val setUp = if (com.melanoxy.noteelus.data.drive.GOOGLE_DESKTOP_CLIENT_SECRET.isNotEmpty()) "set up in this build" else "NOT set up in this build (no client secret)"
    val status = com.melanoxy.noteelus.data.drive.LoopbackReceiver("self-test-state").use { receiver ->
        check(receiver.boundAddress.isLoopbackAddress) { "the sign-in's server listens on ${receiver.boundAddress}" }
        val client = java.net.http.HttpClient.newHttpClient()
        val request = java.net.http.HttpRequest.newBuilder(java.net.URI("${receiver.redirectUri}/?state=another&code=x")).GET().build()
        client.send(request, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode()
    }
    check(status == 400) { "the sign-in's server answered $status to a wrong state" }
    val browser = if (com.melanoxy.noteelus.data.drive.canOpenABrowser()) "a browser can be opened" else "NO browser can be opened"
    return "$setUp; the loopback server answers on 127.0.0.1; $browser"
}

// The self-test must never read the owner's keychain: a process that is not the app he installed
// makes macOS ask him for each item. The graph keeps the api keys, the Drive sign-in and the lock in
// memory
private fun keyStoreKeptOut(): String {
    val koin = org.koin.mp.KoinPlatform.getKoin()
    val keys = koin.get<NoteeKeyStore>()
    check(keys is com.melanoxy.noteelus.core.platform.MemoryNoteeKeyStore) { "the graph's api keys are in ${keys::class.simpleName}" }
    check(koin.get<com.melanoxy.noteelus.data.notes.lock.AppLock>().keepsItsPasswordInMemoryOnly) { "the graph's lock reads the device's key store" }
    return "the api keys and the lock in memory: the graph reads no keychain item"
}

private val isWindows = System.getProperty("os.name").lowercase().contains("win")

// ---- THE JAVA RUNTIME ----

// Every module of the list the installers read is in the runtime. The list is the one built into
// the app, so this only catches a runtime that lost a module on the way; a module the list lacks
// fails in the check of the feature that needs it
private fun javaRuntime(): String {
    val present = ModuleLayer.boot().modules().map { it.name }.toSortedSet()
    val listed = resourceBytes("runtime-modules.txt").decodeToString().lines()
        .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    // The Windows build adds the module of the certificates Windows trusts, which only exists there
    val expected = if (isWindows) listed + "jdk.crypto.mscapi" else listed
    val missing = expected.filter { it !in present }
    check(missing.isEmpty()) { "not in this Java runtime: ${missing.joinToString(", ")}" }
    if (isWindows) {
        val providers = java.util.ServiceLoader.load(javax.accessibility.AccessibilityProvider::class.java).map { it.name }
        check("com.sun.java.accessibility.AccessBridge" in providers) {
            "AccessBridge provider missing from runtime: ${providers.joinToString()}"
        }
    }
    return "${present.size} modules: ${present.joinToString(" ")}"
}

// ---- THE DATA ----

private suspend fun SelfTestApp.dataFolderAndDatabase(): String {
    val database = databaseFile()
    check(database.canonicalFile.startsWith(dataFolder.canonicalFile)) { "the database would be $database, outside of $dataFolder" }
    val text = "Une note, été comme hiver"
    // First, so that the note left open is the one of « Base », as before the containers
    val containerId = noteRepository.createContainer("Boîte", ContainerColor.Green)
    val inBox = noteRepository.createFolder(FolderEntity(name = "Dans la boîte", containerId = containerId))
    check(noteRepository.importNotes(NotePlace.Container(containerId), listOf("Note de la boîte" to text))) { "the container took no note" }
    val box = noteRepository.getNotesTreeFlow().first().containers.singleOrNull { it.container.id == containerId }
    check(
        box?.container?.name == "Boîte" && box.container.color == ContainerColor.Green &&
            box.folders.map { it.folder.id } == listOf(inBox) && box.notes.map { it.title to it.content } == listOf("Note de la boîte" to text)
    ) { "the container read back is $box" }

    val folderId = noteRepository.createFolder(FolderEntity(name = "Base"))
    check(noteRepository.getFolderById(folderId).first()?.name == "Base") { "the folder was not read back" }
    check(noteRepository.importNotes(folderId, listOf("Note de la base" to text))) { "the folder took no note" }
    val note = noteRepository.getNotesAssociatedWithAFolderFlow(folderId).first().singleOrNull()
    check(note?.title == "Note de la base" && note.content == text) { "the note read back is $note" }

    noteRepository.deleteNote(note.id)
    check(noteRepository.getTrashFlow().first().any { it.noteId == note.id }) { "the deleted note is not in the Corbeille" }
    check(noteRepository.getNotesAssociatedWithAFolderFlow(folderId).first().isEmpty()) { "the deleted note is still in its folder" }
    check(noteRepository.restoreNote(note.id)) { "the note was not restored" }
    check(noteRepository.getNotesAssociatedWithAFolderFlow(folderId).first().map { it.id } == listOf(note.id)) { "the restored note is not back in its folder" }
    check(database.isFile) { "$database was never written" }
    return "${database.name}: a container with a folder and a note, a folder, a note, the Corbeille and back"
}

// The reference note, typed in at once through the session the editor writes through, saved, then
// taken back by Annuler and given again by Rétablir, byte for byte
private suspend fun SelfTestApp.noteeReferenceNote(): String {
    val reference = resourceBytes("final-reference-note.md")
    val text = reference.decodeToString()
    val noteId = session.createNewNote(folderId())
    val bufferId = session.editorStateFlow.value.bufferId
    check(session.editorStateFlow.value.noteId == noteId) { "the new note did not open" }

    session.edit(bufferId) { TextFieldValue(text, TextRange(text.length)) }
    session.flush()
    check(databaseBytes(noteId).contentEquals(reference)) { "the database does not hold the bytes of the note" }

    session.undo(bufferId)
    check(session.editorStateFlow.value.textFieldValue.text.isEmpty()) { "Annuler did not take the text back" }
    session.redo(bufferId)
    check(session.editorStateFlow.value.textFieldValue.text.encodeToByteArray().contentEquals(reference)) { "Rétablir did not give back the same bytes" }
    session.flush()
    check(databaseBytes(noteId).contentEquals(reference)) { "the database does not hold the bytes given back" }
    referenceNoteId = noteId
    return "${reference.size} bytes"
}

// ---- THE SCREENS ----

// What the reference note makes in the pane: one of each kind
private val referenceNoteKinds = listOf(
    "Title", "Text", "Variable", "Table", "ItemList", "Quote", "Divider", "Graph", "Attachment", "Api", "Code", "Callout", "Details",
)

private fun CompositionItem.kind() = this::class.simpleName!!

private fun List<CompositionItem>.everyItem(): List<CompositionItem> = flatMap { item ->
    listOf(item) + when (item) {
        is CompositionItem.Details -> item.items.everyItem()
        is CompositionItem.Frame -> item.items.everyItem()
        is CompositionItem.WebClip -> item.items.everyItem()
        else -> emptyList()
    }
}

// A word the pane shows in each language: the title of the tip of the reference note
private val tipTitle = mapOf(AppLanguage.English to "Tip", AppLanguage.French to "Astuce")

// The rendered pane of the reference note, drawn whole, as App draws it: in the language and the
// theme of Réglages, its colours published for the parts that are coloured outside of composition
private suspend fun SelfTestApp.renderedPane(language: AppLanguage, themeMode: ThemeMode): String {
    open(referenceNote())
    val appearanceState = koin.get<AppearanceState>()
    val items = paneItems("the pane shows a part of each kind of the reference note") { items ->
        items.everyItem().map { it.kind() }.containsAll(referenceNoteKinds)
    }
    val cannotShow = items.everyItem().filter { it is CompositionItem.Error && it.reason.key == Res.string.composition_error_cannot_show.key }
    check(cannotShow.isEmpty()) { "the pane could not show: ${cannotShow.joinToString { (it as CompositionItem.Error).raw.take(40) }}" }

    OffScreenScene(800, 5_000) {
        AppLanguageEnvironment(language) {
            NoteeTheme(themeMode = themeMode) {
                val colors = Notee.colors
                LaunchedEffect(colors) { appearanceState.publish(colors) }
                CompositionScreen(compositionUiState = compositionViewModel.compositionUiState)
            }
        }
    }.use { scene ->
        val tip = tipTitle.getValue(language)
        waitUntil("the pane says « $tip »", { scene.texts }) { tip in scene.texts }
        val picture = scene.picture()
        val inked = picture.inkedShare()
        check(inked > 0.02 && picture.colourCount() > 32) { "the picture is blank: ${"%.1f".format(Locale.ROOT, inked * 100)} % drawn, ${picture.colourCount()} colours" }
        val brightness = picture.brightness()
        if (themeMode == ThemeMode.Dark) check(brightness < 0.4) { "the dark pane is light: brightness ${"%.2f".format(Locale.ROOT, brightness)}" }
        else check(brightness > 0.6) { "the light pane is dark: brightness ${"%.2f".format(Locale.ROOT, brightness)}" }
        return "${items.everyItem().size} parts of ${items.everyItem().map { it.kind() }.distinct().size} kinds, « $tip », " +
            "${"%.1f".format(Locale.ROOT, inked * 100)} % drawn, ${picture.colourCount()} colours"
    }
}

// A note with an api box at its top, whose box shows the key button where the device keeps keys.
// Nothing is asked: the port is one nothing listens on
private suspend fun SelfTestApp.apiNote(port: Int): Long =
    newNote("Api", "```api local\nGET https://127.0.0.1:$port/valeur\n```\n\nLe serveur dit \$local.valeur.")

// The description of the menu button is the name of its animation, not a text of the app

// The whole app, as the window shows it at its first size: the explorer, the toolbar, Réglages
// opened as the Mac's menu opens them, and the dialog of the keys opened by its button
private suspend fun SelfTestApp.wholeApp(): String {
    open(apiNote(port = 9))
    val canKeepKeys = koin.get<NoteeKeyStore>().canKeepKeys
    OffScreenScene(800, 600) { App(AppConfiguration(800.dp, 600.dp)) }.use { scene ->
        val shown = { scene.texts + scene.descriptions }
        waitUntil("the toolbar is drawn", shown) { getString(Res.string.toolbar_bold) in scene.descriptions }
        // The left panel opens on the explorer by the menu button, an animation of its own
        // Named by its string since 14 November (the labels are in the phone's language)
        val menuButton = getString(Res.string.a11y_icon_menu)
        waitUntil("the menu button is drawn", shown) { menuButton in scene.descriptions }
        scene.clickOn(menuButton)
        waitUntil("the explorer shows the folder « $SELF_TEST_FOLDER »", shown) { SELF_TEST_FOLDER in scene.texts }

        noteeManager.requestSettings()
        waitUntil("Réglages open", shown) { getString(Res.string.settings_title) in scene.texts }
        scene.clickOn(getString(Res.string.settings_close))
        waitUntil("Réglages close", shown) { getString(Res.string.settings_title) !in scene.texts }

        if (!canKeepKeys) return "explorer, toolbar, Réglages; no keys dialog: no key store on this system"
        val keys = getString(Res.string.composition_keys_title)
        waitUntil("the api box shows its key button", shown) { keys in scene.descriptions }
        scene.clickOn(keys)
        waitUntil("the keys dialog opens", shown) { keys in scene.texts }
        return "explorer, toolbar, Réglages, keys dialog"
    }
}

// Exporter en image or en PDF, from the click to the file, the note drawn by the host the main
// screen composes
private suspend fun SelfTestApp.export(action: ActionBarAction, extension: String, start: ByteArray): String {
    open(referenceNote())
    val snapshotter = koin.get<NoteSnapshotter>()
    OffScreenScene(800, 600) {
        NoteSnapshotHost(snapshotter, compositionViewModel::lightItemsOf, compositionViewModel::exportItemsOf)
    }.use {
        waitUntil("the host of the pictures is composed") { snapshotter.hosts.value > 0 }
        val actions = newSharedComponentViewModel()
        ui { actions.onActionClick(action) }
        waitUntil("the export preview is ready") { actions.exportPreviewStateFlow.value?.raster != null }
        val file = savedAfter { actions.confirmNoteExport() }
        check(file.extension == extension) { "the file is ${file.name}" }
        val bytes = file.readBytes()
        check(bytes.size > start.size && bytes.copyOf(start.size).contentEquals(start)) { "${file.name} does not start as a .$extension does" }
        return "${file.name}, ${bytes.size / 1024} KB"
    }
}

private suspend fun SelfTestApp.downloadNote(): String {
    val noteId = referenceNote()
    open(noteId)
    val file = savedAfter { newSharedComponentViewModel().onActionClick(ActionBarAction.DownloadCurrentNote) }
    check(file.extension == "md") { "the file is ${file.name}" }
    check(file.readBytes().contentEquals(databaseBytes(noteId))) { "${file.name} is not the text of the note" }
    return file.name
}

// Tout exporter: a zip that holds the reference note as a .md
private suspend fun SelfTestApp.zipOfEverything(): String {
    val reference = databaseBytes(referenceNote())
    val file = savedAfter { newSharedComponentViewModel().exportAllNotes() }
    check(file.extension == "zip") { "the file is ${file.name}" }
    val entries = mutableMapOf<String, ByteArray>()
    ZipInputStream(file.inputStream()).use { zip ->
        generateSequence { zip.nextEntry }.forEach { entry -> if (!entry.isDirectory) entries[entry.name] = zip.readBytes() }
    }
    check(entries.any { (name, bytes) -> name.endsWith(".md") && bytes.contentEquals(reference) }) {
        "the reference note is not in the zip, which holds ${entries.keys.joinToString()}"
    }
    return "${file.name}, ${entries.size} notes"
}

private suspend fun SelfTestApp.importMarkdown(): String {
    val text = "# Importée\n\nUne note venue d'un fichier, été comme hiver"
    val markdown = File(folder, "import/Importée.md").apply { parentFile.mkdirs(); writeText(text) }
    filePicker.files = listOf(markdown)
    open(referenceNote()) // Importer puts the notes into the open folder
    val actions = newSharedComponentViewModel()
    ui { actions.onActionClick(ActionBarAction.ImportNote) }
    waitUntil("the file is a note of the folder") {
        noteRepository.getNotesAssociatedWithAFolderFlow(folderId()).first().any { it.title == "Importée" && it.content == text }
    }
    check(filePicker.requests.lastOrNull() == listOf("md", "markdown", "txt", "json", "docx", "odt", "rtf", "html", "htm", "pdf", "zip")) {
        "the open dialog was asked for ${filePicker.requests}"
    }
    return "Importée.md"
}

private suspend fun SelfTestApp.importDocx(): String {
    val png = ByteArrayOutputStream().apply {
        val image = BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB).apply {
            setRGB(0, 0, 0xFF0000FF.toInt())
        }
        ImageIO.write(image, "png", this)
    }.toByteArray()
    val docxFile = File(folder, "import/Document.docx").apply {
        parentFile.mkdirs()
        ZipOutputStream(outputStream()).use { zip ->
            fun entry(path: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
            entry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                |<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                |  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                |  <Default Extension="xml" ContentType="application/xml"/>
                |  <Default Extension="png" ContentType="image/png"/>
                |  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                |  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
                |</Types>""".trimMargin().encodeToByteArray(),
            )
            entry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
                |<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                |  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
                |</Relationships>""".trimMargin().encodeToByteArray(),
            )
            entry(
                "word/_rels/document.xml.rels",
                """<?xml version="1.0" encoding="UTF-8"?>
                |<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                |  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/pixel.png"/>
                |</Relationships>""".trimMargin().encodeToByteArray(),
            )
            entry(
                "word/styles.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                |<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                |  <w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/></w:style>
                |</w:styles>""".trimMargin().encodeToByteArray(),
            )
            entry(
                "word/document.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                |<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                |  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                |  xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                |  xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                |  xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
                |  <w:body>
                |    <w:p><w:pPr><w:pStyle w:val="Title"/><w:outlineLvl w:val="0"/></w:pPr><w:r><w:t>Document du self-test</w:t></w:r></w:p>
                |    <w:p><w:r><w:t xml:space="preserve">Un mot </w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>gras</w:t></w:r><w:r><w:footnoteReference w:id="1"/></w:r></w:p>
                |    <w:p><w:r><w:drawing><wp:inline><wp:docPr id="1" name="Image" descr="Petit plan"/><a:graphic><a:graphicData><pic:pic><pic:blipFill><a:blip r:embed="rId1"/></pic:blipFill></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>
                |  </w:body>
                |</w:document>""".trimMargin().encodeToByteArray(),
            )
            entry("word/media/pixel.png", png)
        }
    }
    filePicker.files = listOf(docxFile)
    open(referenceNote())
    val actions = newSharedComponentViewModel()
    ui { actions.onActionClick(ActionBarAction.ImportNote) }
    val lostSentence = getString(Res.string.import_lost_line, getString(Res.string.import_lost_footnotes))
    val expectedLostSuffix = ")\n\n*$lostSentence*"
    val expectedPrefix = "# Document du self-test\n\nUn mot **gras**\n\n![Petit plan]("
    waitUntil("the docx became a note of the folder") {
        noteRepository.getNotesAssociatedWithAFolderFlow(folderId()).first().any { note ->
            note.title == "Document du self-test" &&
                note.content.startsWith(expectedPrefix) &&
                note.content.endsWith(expectedLostSuffix)
        }
    }
    val imported = noteRepository.getNotesAssociatedWithAFolderFlow(folderId()).first().first { it.title == "Document du self-test" }
    val storedName = imported.content.removePrefix(expectedPrefix).removeSuffix(expectedLostSuffix)
    check(isAStoredName(storedName)) { "unexpected stored name: $storedName" }
    check(File(dataFolder, storedName).exists()) { "stored picture $storedName missing in ${dataFolder.path}" }
    return "Document.docx"
}

private suspend fun SelfTestApp.importPdf(): String {
    val heading = "Mémo PDF d'été"
    val paragraph = "Une note importée sans accroc à partir d'un vrai document, été comme hiver."
    val contentStream = "BT\n/F1 24 Tf 50 750 Td ($heading) Tj\n/F2 12 Tf 0 -40 Td ($paragraph) Tj\nET"
    val contentBytes = contentStream.toByteArray(Charsets.ISO_8859_1)
    val objects = listOf(
        "<< /Type /Catalog /Pages 2 0 R >>",
        "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>",
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>",
        "<< /Length ${contentBytes.size} >>\nstream\n$contentStream\nendstream",
    )
    val out = ByteArrayOutputStream()
    fun writeLatin1(text: String) = out.write(text.toByteArray(Charsets.ISO_8859_1))
    writeLatin1("%PDF-1.4\n")
    val offsets = objects.mapIndexed { index, body ->
        out.size().also {
            writeLatin1("${index + 1} 0 obj\n$body\nendobj\n")
        }
    }
    val xrefOffset = out.size()
    writeLatin1("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
    offsets.forEach { offset -> writeLatin1("${offset.toString().padStart(10, '0')} 00000 n \n") }
    writeLatin1("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")

    val pdfFile = File(folder, "import/Document.pdf").apply {
        parentFile.mkdirs()
        writeBytes(out.toByteArray())
    }
    filePicker.files = listOf(pdfFile)
    open(referenceNote())
    val actions = newSharedComponentViewModel()
    ui { actions.onActionClick(ActionBarAction.ImportNote) }
    val expectedContent = "# $heading\n\n$paragraph"
    waitUntil("the pdf became a note of the folder") {
        noteRepository.getNotesAssociatedWithAFolderFlow(folderId()).first().any { note ->
            note.title == heading && note.content == expectedContent
        }
    }
    return pdfFile.name
}

// ---- THE NETWORK ----

// An api box of a note asked by its ↻ button, through the fetcher of the graph (Ktor's Java engine,
// java.net.http) and HTTPS, of a server on this machine: its value shows in the note. Meanwhile the
// default TLS context trusts that server only, so that nothing else can be reached
private suspend fun SelfTestApp.apiBox(): String {
    LocalHttpsServer("""{"valeur": 4217}""").use { server ->
        val previous = SSLContext.getDefault()
        SSLContext.setDefault(server.clientContext)
        try {
            return server.unlessAnsweredInItsPlace {
                open(apiNote(server.port))
                val api = paneItems("the pane shows the api box") { items -> items.any { it is CompositionItem.Api } }
                    .filterIsInstance<CompositionItem.Api>().single()
                ui { api.uiState.onRefresh() }
                paneItems("the value of the api shows in the note") { items ->
                    items.any { it is CompositionItem.Text && "4217" in it.text.text }
                }
                check(server.requests.get() == 1) { "the server was asked ${server.requests.get()} times" }
                "https://127.0.0.1:${server.port} answered 4217"
            }
        } finally {
            SSLContext.setDefault(previous)
        }
    }
}

// What a line says when its check through the local server could not be made on this system
internal const val ANSWERED_IN_ITS_PLACE =
    "not checked here: something on this system answers HTTPS in the local server's place (an antivirus that scans it)"

// A check that goes through the self-test's own HTTPS server. Where it fails and a client is handed
// another certificate than the one the app carries, the check could never pass, the app at no
// fault: the line says so and is not a failure. With the app's own certificate handed, a failure
// is the app's, and stays one. `port` is the server's own, unless a test names another
internal suspend fun LocalHttpsServer.unlessAnsweredInItsPlace(port: Int = this.port, check: suspend () -> String): String =
    try {
        check()
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        if (isAnsweredInItsPlace(port)) ANSWERED_IN_ITS_PLACE else throw failure
    }

// What a real api needs before the network: the default TLS context with the authorities Java
// trusts, a TLS greeting made, and an elliptic-curve key pair (jdk.crypto.ec)
private fun httpsWithoutNetwork(): String {
    val context = SSLContext.getDefault()
    val authorities = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }
        .trustManagers.filterIsInstance<X509TrustManager>().sumOf { it.acceptedIssuers.size }
    check(authorities > 0) { "Java trusts no authority" }
    val engine = context.createSSLEngine("example.com", 443).apply { useClientMode = true }
    val greeting = ByteBuffer.allocate(engine.session.packetBufferSize)
    engine.wrap(ByteBuffer.allocate(0), greeting)
    check(greeting.position() > 0) { "no TLS greeting was made" }
    val pair = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    check(pair.public.algorithm == "EC") { "the key pair is ${pair.public.algorithm}" }
    return "$authorities authorities trusted, a TLS greeting of ${greeting.position()} bytes, an EC key pair"
}

// Which authorities HTTPS trusts (data/services/SystemTrust.kt). On Windows, Java's own and the
// roots of Windows's store, as the default context: behind an antivirus that signs HTTPS again, its
// root is among those Java does not have. Everywhere, this build's two-store manager trusts the
// local server through its second store alone, its host name checked as HTTPS checks it
private suspend fun httpsTrust(): String {
    val javas = SystemTrust.trustManagerOf(null).acceptedIssuers
    // A store named on the command line (JAVA_TOOL_OPTIONS, Noteelus.cfg) is what Java's own then is
    val named = listOf("javax.net.ssl.trustStoreType", "javax.net.ssl.trustStore").mapNotNull { key -> System.getProperty(key)?.let { "$key=$it" } }
    val javasOwn = if (named.isEmpty()) "Java's own" else "Java's own (${named.joinToString()})"
    val proof = LocalHttpsServer("""{"confiance": 1}""").use { server ->
        server.unlessAnsweredInItsPlace {
            val context = SystemTrust.eitherContext(SystemTrust.trustManagerOf(null), SystemTrust.trustManagerOf(server.trusted))
            val client = java.net.http.HttpClient.newBuilder().sslContext(context).version(java.net.http.HttpClient.Version.HTTP_1_1).build()
            val request = java.net.http.HttpRequest.newBuilder(java.net.URI("https://127.0.0.1:${server.port}/")).GET().build()
            val status = client.send(request, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode()
            check(status == 200) { "the local server answered $status" }
            "the two-store manager trusts https://127.0.0.1 through its second store"
        }
    }
    return when (val outcome = SystemTrust.outcome) {
        is SystemTrust.Outcome.Both -> {
            check(SSLContext.getDefault() === outcome.context) { "the default TLS context is not the one installed at start" }
            val notJavas = outcome.systemRoots.filter { it !in javas }
            val names = notJavas.take(3).joinToString { commonName(it) } + if (notJavas.size > 3) ", …" else ""
            "$javasOwn ${javas.size} roots and ${outcome.systemRoots.size} read from Windows's store in ${outcome.millis} ms, " +
                "${notJavas.size} of them not Java's ($names): both trusted by the default TLS context; $proof"
        }
        is SystemTrust.Outcome.Unread -> error("Windows's store was not read, $javasOwn ${javas.size} roots only: ${outcome.reason}")
        SystemTrust.Outcome.JavasOwn -> {
            check(!isWindows) { "nothing was installed on Windows" }
            "$javasOwn ${javas.size} roots on ${PlatformUtil.current}, no system store read; $proof"
        }
    }
}

// The CN of a certificate's subject, as Windows's certificate manager shows it
private fun commonName(certificate: java.security.cert.X509Certificate): String {
    val name = certificate.subjectX500Principal.name
    return Regex("""(?:^|,)CN=((?:\\.|[^,\\])*)""").find(name)?.groupValues?.get(1) ?: name
}

// ---- THE SYSTEM ----

// The store of this platform, asked for a key no one has, under a service of the self-test's own:
// never the app's, whose items the owner's keychain holds. Nothing is ever written to it
private fun keyStore(): String {
    val store = desktopNoteeKeyStore(service = "com.melanoxy.noteelus.self-test")
    if (!store.canKeepKeys) return "none on this system"
    val name = "noteelus-self-test-${UUID.randomUUID()}"
    check(store.keyOf(name) == null) { "the store has a key named $name" }
    if (PlatformUtil.current == Platform.Linux) {
        val folder = Files.createTempDirectory("noteelus-self-test-keys").toFile()
        try {
            val secret = UUID.randomUUID().toString()
            val kept = com.melanoxy.noteelus.core.platform.LinuxFileNoteeKeyStore("com.melanoxy.noteelus.self-test") { folder }
            val saved = kept.save(name, NoteeKey("example.org", secret))
            if (!saved) {
                return "${store::class.simpleName} has no key named $name (no machine-id for file fallback in this environment)"
            }
            check(com.melanoxy.noteelus.core.platform.LinuxFileNoteeKeyStore("com.melanoxy.noteelus.self-test") { folder }.keyOf(name)?.secret == secret) {
                "the Linux file key was not read back"
            }
            check(secret !in kept.file.readBytes().toString(Charsets.ISO_8859_1)) { "the Linux key file holds the secret" }
            return "${store::class.simpleName} ok; LinuxFileNoteeKeyStore kept a key in ${kept.file.length()} bytes and read it back"
        } finally {
            folder.deleteRecursively()
        }
    }
    if (store !is MacFileNoteeKeyStore) return "${store::class.simpleName} has no key named $name"
    // On a Mac, a random key kept through the real hardware id and the runtime's AES-GCM, in a file
    // of its own in a temporary folder that is removed after
    val folder = Files.createTempDirectory("noteelus-self-test-keys").toFile()
    try {
        val secret = UUID.randomUUID().toString()
        val kept = MacFileNoteeKeyStore("com.melanoxy.noteelus.self-test") { folder }
        check(kept.save(name, NoteeKey("example.org", secret))) { "the key was not kept: no hardware id, or no AES-GCM in this runtime" }
        check(MacFileNoteeKeyStore("com.melanoxy.noteelus.self-test") { folder }.keyOf(name)?.secret == secret) { "the key was not read back" }
        check(secret !in kept.file.readBytes().toString(Charsets.ISO_8859_1)) { "the file holds the secret" }
        return "MacFileNoteeKeyStore kept a key in a private file of ${kept.file.length()} bytes and read it back"
    } finally {
        folder.deleteRecursively()
    }
}

// On Windows, a random key kept through the real CryptProtectData and read back through
// CryptUnprotectData, in a file of its own in a temporary folder that is removed after. The file
// must hold neither the secret nor its Base64. Elsewhere, only the DATA_BLOB the calls take is
// built, as JNA builds it from the field order the shrunk jar must keep
private fun windowsDataProtection(): String {
    if (PlatformUtil.current != Platform.Windows) {
        val bytes = UUID.randomUUID().toString().encodeToByteArray()
        check(WinCrypt.DATA_BLOB(bytes).data.contentEquals(bytes)) { "a DATA_BLOB does not hold its bytes" }
        return "not this system's store, its DATA_BLOB built"
    }
    val folder = createTempDirectory("noteelus-dpapi").toFile()
    try {
        val store = WindowsNoteeKeyStore("noteelus-self-test") { folder }
        val secret = UUID.randomUUID().toString()
        check(store.save("self-test", NoteeKey("self-test.example", secret))) { "the key was not kept" }
        val text = store.file.readBytes().decodeToString()
        check(secret !in text && Base64.encode(secret.encodeToByteArray()).trimEnd('=') !in text) { "the file holds the secret readable" }
        check(store.keyOf("self-test")?.secret == secret) { "the key read back is not the one kept" }
        store.delete("self-test")
        check(!store.file.exists()) { "the file is still there once its last key is deleted" }
        return "a key of ${secret.length} characters kept and read back, its file removed"
    } finally {
        folder.deleteRecursively()
    }
}

// JNA's native library, and the platform's file picker with the native parts it calls, loaded
// without opening a dialog
private fun jna(): String {
    val pointerSize = Native.POINTER_SIZE
    val picker = PlatformFilePicker.current
    when (PlatformUtil.current) {
        Platform.MacOS -> check(Foundation.getObjcClass("NSOpenPanel") != null) { "Foundation knows no NSOpenPanel" }
        Platform.Windows -> {
            Shell32.INSTANCE
            Ole32.INSTANCE
        }
        Platform.Linux -> Unit
    }
    return "${picker::class.simpleName}, pointers of $pointerSize bytes"
}

// A second of silence, opened by the app's player and released at once, never played
private suspend fun SelfTestApp.sound(): String {
    val format = AudioFormat(8_000f, 16, 1, true, false)
    val wav = ByteArrayOutputStream().also { out ->
        AudioSystem.write(AudioInputStream(ByteArrayInputStream(ByteArray(16_000)), format, 8_000), AudioFileFormat.Type.WAVE, out)
    }.toByteArray()
    val file = File(folder, "silence.wav").apply { writeBytes(wav) }
    val player = koin.get<SoundPlayer>()
    check(player.playsItself(file.name)) { "the player does not play a .wav" }
    val sound = player.load(file.path)
    try {
        check(sound.durationMillis in 900..1_100) { "the second lasts ${sound.durationMillis} ms" }
        check(!sound.isPlaying) { "the sound plays by itself" }
        return "${sound.durationMillis} ms, never played"
    } finally {
        sound.release()
    }
}

// A second of a small blue video, opened by the app's player, which reads its size, its length and
// its first picture without sound, then let go, never shown: JavaFX, its natives and the system's
// decoders all in the shrunk app
private suspend fun SelfTestApp.video(): String {
    if (PlatformUtil.current == Platform.MacOS) {
        check(MacAvVideoPlayer.isAvailable) { "AVFoundation video player did not load on macOS" }
    }
    val file = File(folder, "video.mp4").apply { writeBytes(resourceBytes("video.mp4")) }
    val player = koin.get<VideoPlayer>()
    check(player.playsItself(file.name)) { "the player does not play an .mp4" }
    val poster = checkNotNull(player.posterOf(file.path, 64)) { "no first picture" }
    check(poster.width == 64 && poster.height == 36) { "the video is ${poster.width} by ${poster.height}" }
    check(poster.durationMillis in 900..1_100) { "the second lasts ${poster.durationMillis} ms" }
    val picture = checkNotNull(poster.picture) { "no first picture" }.toPixelMap()
    val middle = picture[picture.width / 2, picture.height / 2]
    check(middle.blue > 0.6f && middle.red < 0.4f) { "the first picture is not blue: $middle" }
    val video = player.load(file.path)
    try {
        check(!video.isPlaying) { "the video plays by itself" }
        val backend = if (PlatformUtil.current == Platform.MacOS) "AVFoundation" else "JavaFX"
        return "$backend: ${poster.width} by ${poster.height}, ${poster.durationMillis} ms, its first picture blue, never shown"
    } finally {
        video.release()
        // Its file is in the folder the self-test removes at its end
        letGoOfVideos(file.path)
    }
}

// The French names of the months, which the explorer's dates use (jdk.localedata)
private fun frenchDate(): String {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.FRANCE)
    try {
        val millis = LocalDate.of(2026, 11, 11).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val text = formatLocalDate(millis, "EEEE d MMMM yyyy")
        check("novembre" in text) { "« $text »: the French names of the months are missing" }
        return "« $text »"
    } finally {
        Locale.setDefault(previous)
    }
}

// The encodings of jdk.charsets and of java.base, each writing and reading back its own letters
private fun charsets(): String {
    val samples = mapOf("windows-1252" to "Été œ €", "ISO-8859-15" to "Été œ €", "Shift_JIS" to "日本語のメモ")
    samples.forEach { (name, text) ->
        check(Charset.isSupported(name)) { "$name is missing" }
        val charset = Charset.forName(name)
        check(String(text.toByteArray(charset), charset) == text) { "$name does not give back « $text »" }
    }
    return samples.keys.joinToString(", ")
}

// A setting of Réglages written, then read back from the database
private suspend fun SelfTestApp.preferences(): String {
    val preferences = koin.get<UserPreferencesRepository>()
    val aligned = preferences.userPreferencesFlow.first().alignEditorTables
    preferences.setAlignEditorTables(!aligned)
    check(preferences.userPreferencesFlow.first().alignEditorTables == !aligned) { "the tables' setting was not written" }
    preferences.setAlignEditorTables(aligned)
    // The editor's tables lined up by the shrunk build's code, the note's text kept
    val table = "| a | b |\n|---|---:|\n| long | 1 |"
    val shown = checkNotNull(NoteeTableAligner().shownOf(table, 80)) { "the editor does not line up the table" }
    check(shown.text == "| a    |  b |\n|------|---:|\n| long |  1 |") { "the editor shows the table as « ${shown.text} »" }
    check((0..table.length).all { shown.toNote(shown.toShown(it)) == it }) { "the way between the note and the table shown is lost" }
    return "the tables' setting, written and read back; a table lined up"
}

// The web server of « Partager par lien / QR code », on 127.0.0.1: its sockets are Ktor's, whose
// fields ProGuard must not rename
private suspend fun shareByLink(): String {
    val bytes = ByteArray(300_000) { (it * 31).toByte() }
    val texts = LanSharePageTexts("en", title = null, download = "Download", keepOpen = "", askCode = "", enterCode = "", wrongCode = "", blockedCode = "", sizeOf = { "$it" })
    val session = LanWebShareServer(hostAddress = { "127.0.0.1" })
        .open(listOf(LanSharedFile("self test.bin", bytes.size.toLong()) { ByteArrayRandomAccessSource(bytes) }), texts)
    try {
        val offer = session.offer
        check(offer is LanWebShareOffer.Serving) { "no server: $offer" }
        fun read(address: URI): ByteArray = address.toURL().openStream().use { it.readBytes() }
        return withContext(Dispatchers.IO) {
            val page = read(URI(offer.url)).decodeToString()
            val link = checkNotNull(Regex("href=\"([^\"]+)\" download").find(page)) { "no file on the page" }.groupValues[1]
            check(read(URI(offer.url).resolve(link)).contentEquals(bytes)) { "the file came changed" }
            "${bytes.size} bytes downloaded from the page"
        }
    } finally {
        session.close()
    }
}
