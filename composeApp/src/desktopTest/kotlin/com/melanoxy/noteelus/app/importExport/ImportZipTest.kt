package com.melanoxy.noteelus.ui.components

import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.platform.ZipArchive
import com.melanoxy.noteelus.core.platform.ZipEntry
import com.melanoxy.noteelus.feature.explorer.zipBytesAtMost
import com.melanoxy.noteelus.testing.core.javaZip
import com.melanoxy.noteelus.testing.core.rawZip
import com.melanoxy.noteelus.testing.core.deflated
import com.melanoxy.noteelus.testing.core.RawEntry
import com.melanoxy.noteelus.testing.core.FROM_UNIX
import com.melanoxy.noteelus.testing.core.SYMLINK_ATTRIBUTES
import com.melanoxy.noteelus.testing.core.stored
import com.melanoxy.noteelus.core.platform.zipOf
import com.melanoxy.noteelus.testing.data.PASSWORD
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.testing.data.VaultFixture
import com.melanoxy.noteelus.testing.data.editedZip
import com.melanoxy.noteelus.testing.data.exportedFrom
import com.melanoxy.noteelus.testing.data.rowsBreakingTheRuleIn
import com.melanoxy.noteelus.core.filekit.core.PlatformFile
import com.melanoxy.noteelus.feature.shell.actionBar.ActionBarAction
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import com.melanoxy.noteelus.testing.core.FakeDriveAuth
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.lock.InMemoryLockStore
import java.util.Locale
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

// Importer given a zip, from the click to the container in the database (docs/design/encrypted-
// containers.md, lot K6): the encrypted containers in it come back locked, the plain notes in it
// become notes as picked files do, and a zip that is refused says so in one line that names it
class ImportZipTest {

    private val app = EditorTestApp(autosaveDebounceMillis = 60_000, withVault = true)
    private val source = VaultFixture()
    private val others = mutableListOf<VaultFixture>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val files = createTempDirectory().toFile()
    private val realLocale = Locale.getDefault()
    private val marker = "ZQX-zip-8802"

    @BeforeTest
    fun inFrench() {
        Locale.setDefault(Locale.FRANCE)
    }

    @AfterTest
    fun restore() = runBlocking<Unit> {
        try {
            assertEquals(emptyList(), rowsBreakingTheRuleIn(app.database))
        } finally {
            scope.cancel()
            app.close()
            source.close()
            others.forEach { it.close() }
            files.deleteRecursively()
            Locale.setDefault(realLocale)
        }
    }

    private fun zipFile(name: String, bytes: ByteArray): PlatformFile {
        val file = createTempDirectory(files.toPath()).toFile().resolve(name)
        file.writeBytes(bytes)
        return PlatformFile(file)
    }

    private fun textFile(name: String, text: String) = zipFile(name, text.encodeToByteArray())

    private fun pick(vararg picked: PlatformFile) {
        app.filePicker.answer = { picked.toList() }
    }

    private fun clickImport() = app.ui { app.sharedComponentViewModel.onActionClick(ActionBarAction.ImportNote) }

    private suspend fun snackbars() = app.noteeManager.snackbars.map { it.toTextString() }

    private suspend fun waitForSnackbar(text: String) {
        app.waitUntil("the snackbar says '$text', it says ${snackbars()}", 20_000) { snackbars() == listOf(text) }
    }

    private suspend fun openEmptyFolder(): FolderEntity {
        val (folder, _) = app.folder("Dossier")
        app.ui { app.clickFolder(folder) }
        app.waitUntil("the folder is open") { app.selectedFolderId == folder.id }
        return folder
    }

    private suspend fun containers() = app.database.sealedDao().encryptedContainers()

    private suspend fun theContainerOpensWithItsPassword(uuid: String) {
        val container = checkNotNull(app.database.sealedDao().containerByUuid(uuid))
        assertFalse(checkNotNull(app.vault).isOpen(uuid), "it comes back locked")
        assertEquals(VaultAnswer.Done, checkNotNull(app.vault).unlock(container.id, PASSWORD.toCharArray()))
        assertEquals(3, checkNotNull(app.vault.openedRowsOf(container.id)).second.size)
    }

    private val doneLine = "« Coffre » est de retour, verrouillé : son mot de passe l'ouvre"

    @Test
    fun aZipWithAContainerAndAPlainNoteBringsBothAndTheContainerComesBackLocked() = runBlocking<Unit> {
        val made = exportedFrom(source, marker)
        val folder = openEmptyFolder()
        pick(zipFile("Sauvegarde.zip", made.zip))

        clickImport()

        waitForSnackbar("Notes importées : 1. $doneLine")
        assertEquals(listOf("Claire" to "un texte clair"), app.liveNotes().filter { it.folderId == folder.id }.map { it.title to it.content })
        assertEquals(listOf("Coffre"), containers().map { it.name })
        theContainerOpensWithItsPassword(made.containerUuid)
    }

    @Test
    fun aZipMadeByAnotherProgramDeflatedComesBackTheSame() = runBlocking<Unit> {
        val made = exportedFrom(source, marker)
        val recompressed = javaZip(ZipArchive.of(made.zip).entries.filter { !it.isDirectory }.map { it.path to it.bytes() })
        pick(zipFile("Sauvegarde.zip", recompressed))
        val folder = openEmptyFolder()

        clickImport()

        waitForSnackbar("Notes importées : 1. $doneLine")
        assertEquals(1, app.liveNotes().count { it.folderId == folder.id })
        theContainerOpensWithItsPassword(made.containerUuid)
    }

    @Test
    fun withNothingOpenAContainerComesBackAndNoFolderIsAsked() = runBlocking<Unit> {
        val made = exportedFrom(source, marker)
        val onlyTheContainer = editedZip(made.zip) { }.let { zip ->
            zipOf(ZipArchive.of(zip).entries.filter { !it.isDirectory && !it.path.startsWith("Travail/") }.map { ZipEntry(it.path, it.bytes(), Instant.fromEpochSeconds(0)) })
        }
        pick(zipFile("Sauvegarde.zip", onlyTheContainer))

        clickImport()

        waitForSnackbar(doneLine)
        theContainerOpensWithItsPassword(made.containerUuid)
    }

    @Test
    fun aContainerAlreadyHereIsLeftAloneAndTheRestOfTheZipStillComesIn() = runBlocking<Unit> {
        val made = exportedFrom(source, marker)
        val folder = openEmptyFolder()
        pick(zipFile("Sauvegarde.zip", made.zip))
        clickImport()
        waitForSnackbar("Notes importées : 1. $doneLine")
        app.noteeManager.snackbars.clear()
        val before = containers().map { it.id }

        pick(zipFile("Sauvegarde 2.zip", made.zip))
        clickImport()

        waitForSnackbar("Notes importées : 1. « Coffre » est déjà ici : rien n'en a été importé")
        assertEquals(before, containers().map { it.id })
        assertEquals(2, app.liveNotes().count { it.folderId == folder.id })
    }

    @Test
    fun aContainerRefusedSaysWhyAndNamesItAndTheOthersComeIn() = runBlocking<Unit> {
        val made = exportedFrom(source, marker)
        val other = exportedFrom(VaultFixture().also { others += it }, marker, "Autre")
        val damaged = editedZip(made.zip) { files.remove(keyName) }
        val both = zipOf(
            ZipArchive.of(damaged).entries.filter { !it.isDirectory }.map { ZipEntry(it.path, it.bytes(), Instant.fromEpochSeconds(0)) } +
                ZipArchive.of(other.zip).entries.filter { !it.isDirectory && !it.path.startsWith("Travail/") }.map { ZipEntry(it.path, it.bytes(), Instant.fromEpochSeconds(0)) },
        )
        pick(zipFile("Sauvegarde.zip", both))

        clickImport()

        // The zip's folders in their order: « Autre » first, which comes back, then « Coffre », refused. The
        // zip's plain note has no folder to go to, which is said first
        waitForSnackbar("Veuillez sélectionner un dossier. « Autre » est de retour, verrouillé : son mot de passe l'ouvre. Le fichier de clé de « Coffre » manque : rien n'en a été importé")
        assertEquals(listOf("Autre"), containers().map { it.name })
    }

    // ---- THE WHOLE ZIP REFUSED ----

    @Test
    fun aZipWithAPathThatClimbsOutIsRefusedWholeAndNothingOfItComesIn() = runBlocking<Unit> {
        val made = exportedFrom(source, marker)
        val hostile = zipOf(
            ZipArchive.of(made.zip).entries.filter { !it.isDirectory }.map { ZipEntry(it.path, it.bytes(), Instant.fromEpochSeconds(0)) } +
                ZipEntry("../evil.md", "mal".encodeToByteArray(), Instant.fromEpochSeconds(0)),
        )
        val folder = openEmptyFolder()
        pick(zipFile("Piégé.zip", hostile), textFile("Plan.md", "un plan"))

        clickImport()

        waitForSnackbar("Notes importées : 1. « Piégé.zip » contient un chemin ou un lien qui sort de son dossier : rien n'en a été importé")
        assertEquals(listOf("Plan"), app.liveNotes().filter { it.folderId == folder.id }.map { it.title })
        assertEquals(emptyList(), containers())
    }

    @Test
    fun aSymbolicLinkABombAndAFileThatIsNoZipAreRefusedWholeEachWithItsLine() = runBlocking<Unit> {
        openEmptyFolder()
        val link = rawZip(listOf(stored("a.md", "x".encodeToByteArray()), RawEntry("lien", "../../x".encodeToByteArray(), madeBy = FROM_UNIX, attributes = SYMLINK_ATTRIBUTES)))
        val bomb = rawZip((1..3).map { RawEntry("$it.md", deflated(ByteArray(1_000_000)), method = 8, size = 1L shl 30, crc = 0) })
        pick(zipFile("Lien.zip", link), zipFile("Bombe.zip", bomb), zipFile("Rien.zip", "ceci n'est pas un zip du tout, mais il est assez long".encodeToByteArray()))

        clickImport()

        waitForSnackbar(
            "« Lien.zip » contient un chemin ou un lien qui sort de son dossier : rien n'en a été importé. " +
                "« Bombe.zip » dépasse ce qu'un import accepte, en fichiers ou en octets : rien n'en a été importé. " +
                "« Rien.zip » n'est pas un zip lisible : rien n'en a été importé",
        )
        assertEquals(emptyList(), app.liveNotes())
        assertEquals(emptyList(), containers())
    }

    @Test
    fun aZipWithNothingToTakeIsNamed() = runBlocking<Unit> {
        openEmptyFolder()
        pick(zipFile("Vide.zip", zipOf(listOf(ZipEntry("image.png", ByteArray(3), Instant.fromEpochSeconds(0))))))

        clickImport()

        waitForSnackbar("Fichiers non importés : Vide.zip")
    }

    @Test
    fun theLinesAreEnglishInEnglish() = runBlocking<Unit> {
        Locale.setDefault(Locale.ENGLISH)
        val made = exportedFrom(source, marker)
        openEmptyFolder()
        pick(zipFile("Backup.zip", made.zip))
        clickImport()
        waitForSnackbar("Notes imported: 1. “Coffre” is back, locked: its password opens it")
        app.noteeManager.snackbars.clear()

        pick(zipFile("Backup 2.zip", made.zip))
        clickImport()
        waitForSnackbar("Notes imported: 1. “Coffre” is here already: nothing of it was imported")
    }

    @Test
    fun aZipChosenWhileTheAppLocksMakesNothing() = runBlocking<Unit> {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val made = exportedFrom(source, marker)
        val dialogClosed = CompletableDeferred<Unit>()
        app.filePicker.answer = { dialogClosed.await(); listOf(zipFile("Sauvegarde.zip", made.zip)) }
        clickImport()
        app.waitUntil("the dialog is opened", 20_000) { app.filePicker.requests.isNotEmpty() }
        assertTrue(lock.setPassword("bon", lockNow = true))
        dialogClosed.complete(Unit)
        delay(1_000)
        assertEquals(emptyList(), containers(), "a container was imported under the lock")
        assertEquals(emptyList(), snackbars())
    }

    // The check of K6: a zip is read whole only within the bound the device's memory gives, and a
    // file beyond it is not read at all (its size is asked first)
    @Test
    fun aZipBeyondTheMemoryBoundIsNotReadAndOneWithinItIsReadWhole() = runBlocking<Unit> {
        val file = java.io.File.createTempFile("bound", ".zip").apply { deleteOnExit(); writeBytes(ByteArray(300_000) { (it % 251).toByte() }) }
        kotlin.test.assertNull(zipBytesAtMost(PlatformFile(file), 299_999))
        kotlin.test.assertContentEquals(file.readBytes(), zipBytesAtMost(PlatformFile(file), 300_000))
        kotlin.test.assertTrue(com.melanoxy.noteelus.core.platform.memoryForAnImport() > 0)
    }

    @Test
    fun aMultiSpaceBackupZipRestoresAllSpacesEvenWithNoFolderSelected() = runBlocking<Unit> {
        val manifest = com.melanoxy.noteelus.data.notes.services.SpacesZipManifest(
            spaces = listOf(
                com.melanoxy.noteelus.data.notes.services.SpaceZipEntryMeta(
                    folder = "Personnel",
                    uuid = "sp-1",
                    name = "Personnel",
                    position = 0,
                ),
                com.melanoxy.noteelus.data.notes.services.SpaceZipEntryMeta(
                    folder = "Travail",
                    uuid = "sp-2",
                    name = "Travail",
                    accentColor = "Blue",
                    position = 1,
                    containers = listOf(com.melanoxy.noteelus.data.notes.services.SpaceContainerZipMeta("Projets", "Projets", "Blue")),
                ),
            )
        )
        val manifestBytes = kotlinx.serialization.json.Json.encodeToString(
            com.melanoxy.noteelus.data.notes.services.SpacesZipManifest.serializer(),
            manifest,
        ).encodeToByteArray()
        val multiZip = zipOf(
            listOf(
                ZipEntry(com.melanoxy.noteelus.data.notes.services.SPACES_MANIFEST_FILE, manifestBytes, Instant.fromEpochSeconds(0)),
                ZipEntry("Personnel/Inbox/PersoNote.md", "contenu perso".encodeToByteArray(), Instant.fromEpochSeconds(0)),
                ZipEntry("Travail/Projets/WorkNote.md", "contenu pro".encodeToByteArray(), Instant.fromEpochSeconds(0)),
            )
        )
        pick(zipFile("Noteelus-multi.zip", multiZip))

        clickImport()

        waitForSnackbar("Notes importées : 2")
        val tree = app.noteRepository.getSpacesTreeFlow().first()
        // Beside the Space that was here already
        assertEquals(listOf("Personal", "Personnel", "Travail"), tree.spaces.map { it.space.name })
        assertEquals(listOf("PersoNote"), tree.spaces[1].tree.folders.single { it.folder.name == "Inbox" }.notes.map { it.title })
        assertEquals(listOf("WorkNote"), tree.spaces[2].tree.containers.single { it.container.name == "Projets" }.notes.map { it.title })
    }
}
