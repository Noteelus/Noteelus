package com.melanoxy.noteelus.data.notes.demo

import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.platform.FileStorageManager
import com.melanoxy.noteelus.data.notes.services.NoteFiles
import kotlinx.coroutines.flow.first
import org.koin.mp.KoinPlatform
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.melanoxy.noteelus.core.resources.Res

// The notes that show what the app can do, in French: Réglages > Notes de démonstration, and
// Noteelus --demo on the desktop. Their texts and attachments are files of files/demo, written
// through the app's own repository. The notes keep the uuids written in their ::note lines, so that
// they find each other, and so that a second run, here or on a device Drive gave them to, sees them
// and adds nothing. Containers and folders get new uuids: a row of an earlier demo may still hold
// the old ones in the Corbeille
object DemoContent {

    sealed interface Outcome {
        data class Created(val containers: Int, val folders: Int, val notes: Int, val files: Int, val welcomeNoteId: Long) : Outcome

        // On this device already: nothing was added. inTrash when every one of them is in the Corbeille
        data class AlreadyThere(val inTrash: Boolean) : Outcome
    }

    // Two clicks on Créer must not both find the demo missing
    private val mutex = Mutex()

    suspend fun create(
        noteRepository: NoteRepository,
        storage: FileStorageManager,
        read: suspend (String) -> ByteArray = { Res.readBytes(it) },
        isFirstLaunchSeed: Boolean = false,
    ): Outcome = mutex.withLock {
        val uuids = DEMO_NOTES.map { it.uuid }
        val there = noteRepository.getNotesByUuidsFlow(uuids).first()
        val locked = noteRepository.getLockedUuidsFlow(uuids).first()
        if (there.isNotEmpty() || locked.isNotEmpty()) {
            return@withLock Outcome.AlreadyThere(inTrash = locked.isEmpty() && there.all { it.deletedAt != null })
        }

        // Everything is read before anything is written: a file missing from the build writes nothing
        val texts = DEMO_NOTES.associate { it.uuid to read("$DEMO_FOLDER/${it.file}").decodeToString() }
        val files = DEMO_FILES.map { it to read("$DEMO_FOLDER/${it.resource}") }

        // Written before the notes that name them: the launch's clean-up of the files no note names
        // must leave them (docs/design/note-files.md)
        KoinPlatform.getKoinOrNull()?.getOrNull<NoteFiles>()?.keep(files.map { it.first.storageName })
        files.forEach { (file, bytes) -> storage.saveFileNamed(file.storageName, bytes) }
        var welcomeNoteId = 0L
        val seededUpdatedAt = if (isFirstLaunchSeed) DEMO_SEED_UPDATED_INSTANT else Clock.System.now()
        suspend fun write(note: DemoNote, place: NotePlace) {
            val id = noteRepository.createNote(place, note.title, texts.getValue(note.uuid), note.uuid, note.isFavorite, seededUpdatedAt)
            if (note == DEMO_WELCOME) welcomeNoteId = id
        }
        DEMO_CONTAINERS.forEach { container ->
            val containerId = createDemoContainer(noteRepository, container)
            container.folders.forEach { folder ->
                val folderId = createDemoFolder(noteRepository, folder.name, containerId)
                folder.notes.forEach { write(it, NotePlace.Folder(folderId)) }
            }
            container.notes.forEach { write(it, NotePlace.Container(containerId)) }
        }
        DEMO_ROOT_FOLDERS.forEach { folder ->
            val folderId = createDemoFolder(noteRepository, folder.name, containerId = null)
            folder.notes.forEach { write(it, NotePlace.Folder(folderId)) }
        }
        Outcome.Created(
            containers = DEMO_CONTAINERS.size,
            folders = DEMO_CONTAINERS.sumOf { it.folders.size } + DEMO_ROOT_FOLDERS.size,
            notes = DEMO_NOTES.size,
            files = DEMO_FILES.size,
            welcomeNoteId = welcomeNoteId,
        )
    }

    // On a new installation the demo is the best guide there is (the owner, 12 November 2026): it
    // is made once, at the launch that found no database, and « Bienvenue » opens. Never again:
    // notes thrown away must not come back. Returns whether it was made
    suspend fun createOnFirstLaunch(
        isFirstLaunch: Boolean,
        noteRepository: NoteRepository,
        storage: FileStorageManager,
        read: suspend (String) -> ByteArray = { Res.readBytes(it) },
    ): Boolean {
        if (!isFirstLaunch) return false
        val outcome = try {
            create(noteRepository, storage, read, isFirstLaunchSeed = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppDiagnostics.recordError(
                tag = "demo",
                event = "first_launch_failed",
                throwable = e,
                reportToTelemetry = true,
            )
            return false // a first launch without its demo is still a launch
        }
        if (outcome !is Outcome.Created) return false
        noteRepository.noteEditorSession.openNote(outcome.welcomeNoteId)
        return true
    }

    // Uses the deterministic demo UUID on a clean DB so two devices syncing via Drive merge into
    // one tree; falls back to a fresh random UUID when an older container/folder row (empty, in
    // another Space, or still sitting in the Trash with a user note) already holds that UUID.
    private suspend fun createDemoContainer(noteRepository: NoteRepository, container: DemoContainer): Long {
        val preferred = try {
            noteRepository.createContainer(container.name, container.color, demoPlaceUuid(container.name))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            -1L
        }
        if (preferred > 0L) return preferred
        return noteRepository.createContainer(container.name, container.color)
    }

    private suspend fun createDemoFolder(noteRepository: NoteRepository, name: String, containerId: Long?): Long {
        val preferred = try {
            noteRepository.createFolder(FolderEntity(name = name, containerId = containerId, uuid = demoPlaceUuid(name)))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            -1L
        }
        if (preferred > 0L) return preferred
        return noteRepository.createFolder(FolderEntity(name = name, containerId = containerId))
    }
}

// ---- THE TREE ----

// Sentinel timestamp for untouched demo notes seeded on a brand-new installation so first Drive sync
// never creates conflicts or resurrects deleted demo notes from an existing Drive account (never 0L,
// which is reserved for sealed rows).
internal val DEMO_SEED_UPDATED_INSTANT: Instant = Instant.parse("2020-01-01T00:00:00Z")
val DEMO_SEED_UPDATED_INSTANT_MS: Long = DEMO_SEED_UPDATED_INSTANT.toEpochMilliseconds()

internal const val DEMO_FOLDER = "files/demo"

// The containers and folders of the demo keep the same uuid on every device, as its notes do: two
// devices that each made their demo before meeting on Drive then hold one tree, not two
private val DEMO_PLACE_UUIDS = mapOf(
    "Exemples" to "52ae503c-f186-4b45-b2fe-c0c27aea87c6",
    "Démarrer ici" to "58114bca-588b-4760-9ba4-238e3f1622f0",
    "Maison" to "829041ee-8242-4f6e-a283-731702d23efa",
    "Voyages" to "94862a4b-edba-47bb-933c-3619f4147040",
    "Travail" to "103793bc-0b79-4494-9c00-b979877f3fdb",
)

val DEMO_PLACE_UUID_SET: Set<String> = DEMO_PLACE_UUIDS.values.toSet()

fun demoPlaceUuid(name: String): String = DEMO_PLACE_UUIDS.getValue(name)

// file is the note's text in DEMO_FOLDER; uuid is the one other demo notes link to
data class DemoNote(val file: String, val title: String, val uuid: String, val isFavorite: Boolean = false)

data class DemoFolder(val name: String, val notes: List<DemoNote>)

data class DemoContainer(val name: String, val color: ContainerColor, val folders: List<DemoFolder>, val notes: List<DemoNote> = emptyList())

// An attachment: its file in DEMO_FOLDER, and the name the notes give it in the app's storage
data class DemoFile(val resource: String, val storageName: String)

val DEMO_WELCOME = DemoNote("bienvenue.md", "Bienvenue", "9d589599-f801-4186-9c2a-660621359295", isFavorite = true)

val DEMO_CONTAINERS = listOf(
    DemoContainer(
        name = "Exemples", color = ContainerColor.Coral,
        folders = listOf(
            DemoFolder("Démarrer ici", listOf(
                DEMO_WELCOME,
                DemoNote("syntaxe.md", "Syntaxe en un coup d'œil", "4bd29b46-b411-4263-820b-efa55a1beced", isFavorite = true),
            )),
            DemoFolder("Maison", listOf(
                DemoNote("tarte-aux-pommes.md", "Tarte aux pommes", "3c0caee1-352f-49a4-9a84-602d3abd64f6"),
                DemoNote("menu-de-la-semaine.md", "Menu de la semaine", "287061e5-230e-4bff-bea2-07e61bf36cf5"),
                DemoNote("liste-de-lecture.md", "Liste de lecture", "02b3e3ac-0f09-4ac5-b438-3566fc663d9b"),
                DemoNote("monte-cristo.md", "Notes sur « Le Comte de Monte-Cristo »", "042ff068-4af2-4364-85aa-ef0882d400e4"),
                DemoNote("budget-du-mois.md", "Budget du mois", "c436986d-64b8-4c57-91d0-789b124f22ba"),
            )),
            DemoFolder("Voyages", listOf(
                DemoNote("lisbonne-programme.md", "Lisbonne : le programme", "5aa42d76-eed1-4a1a-b486-3589d8396fc1", isFavorite = true),
                DemoNote("carnet-japon.md", "Carnet de voyage : Japon & Corée", "7b6d2e84-3c91-4d5a-9e12-8a4f61b0c3e7"),
                DemoNote("lisbonne-valise.md", "La valise", "421f3be8-6db7-4ea1-8da1-b183f9f20180"),
                DemoNote("lisbonne-budget.md", "Budget du voyage", "86363948-8cea-48f0-9d0b-00a5369324cb"),
            )),
            DemoFolder("Travail", listOf(
                DemoNote("atlas-suivi.md", "Projet Atlas : suivi", "e7f2880a-6950-4820-8328-3d3663528768"),
                DemoNote("atlas-reunion.md", "Réunion du 10 novembre", "555d2965-36c6-4af9-bfca-b686df505346"),
                DemoNote("atlas-notes-techniques.md", "Notes techniques", "1c917f11-2fdf-4845-a1a0-c1f5bd83020d"),
            )),
        ),
        notes = listOf(DemoNote("idees-en-vrac.md", "Idées en vrac", "06726a0b-80de-4719-89f6-a7a0392305ca")),
    ),
)

// Every demo note lives in the single « Exemples » container so the root of the explorer stays uncluttered
val DEMO_ROOT_FOLDERS: List<DemoFolder> = emptyList()

val DEMO_NOTES: List<DemoNote> =
    DEMO_CONTAINERS.flatMap { container -> container.folders.flatMap { it.notes } + container.notes } +
        DEMO_ROOT_FOLDERS.flatMap { it.notes }

val DEMO_NOTE_UUIDS: Set<String> = DEMO_NOTES.mapTo(HashSet()) { it.uuid }

// Named as the Média button names a file, a uuid and the extension
val DEMO_FILES = listOf(
    DemoFile("lisbonne.png", "49920eb6-6357-4d78-baa9-cfd32945879a.png"),
    DemoFile("tarte.png", "93593688-7f1b-45eb-b03d-639ba4ec1cee.png"),
    DemoFile("tram.png", "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png"),
    DemoFile("tram.gif", "f288ffa1-e4a0-45a6-aa4d-5c4a7697478f.gif"),
    DemoFile("minuteur.wav", "b8f9dcfb-1f1a-46f7-b39c-866c07b572a4.wav"),
    DemoFile("chargement.mp4", "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"),
    DemoFile("reservation-hotel.pdf", "c14a2b08-3f47-4683-96b3-c897c396430f.pdf"),
    DemoFile("schema-atlas.noteeboard", "d4e5f601-7a8b-4c9d-9e0f-112233445566.noteeboard"),
)
