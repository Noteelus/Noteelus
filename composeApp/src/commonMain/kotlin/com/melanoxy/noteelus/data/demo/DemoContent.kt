package com.melanoxy.noteelus.data.demo

import kotlin.coroutines.cancellation.CancellationException
import com.melanoxy.noteelus.data.local.domain.entities.folder.FolderEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.NoteFiles
import kotlinx.coroutines.flow.first
import org.koin.mp.KoinPlatform
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import noteelus.composeapp.generated.resources.Res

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
    ): Outcome = mutex.withLock {
        val there = noteRepository.getNotesByUuidsFlow(DEMO_NOTES.map { it.uuid }).first()
        if (there.isNotEmpty()) return@withLock Outcome.AlreadyThere(inTrash = there.all { it.deletedAt != null })

        // Everything is read before anything is written: a file missing from the build writes nothing
        val texts = DEMO_NOTES.associate { it.uuid to read("$DEMO_FOLDER/${it.file}").decodeToString() }
        val files = DEMO_FILES.map { it to read("$DEMO_FOLDER/${it.resource}") }

        // Written before the notes that name them: the launch's clean-up of the files no note names
        // must leave them (docs/design/note-files.md)
        KoinPlatform.getKoinOrNull()?.getOrNull<NoteFiles>()?.keep(files.map { it.first.storageName })
        files.forEach { (file, bytes) -> storage.saveFileNamed(file.storageName, bytes) }
        var welcomeNoteId = 0L
        suspend fun write(note: DemoNote, place: NotePlace) {
            val id = noteRepository.createNote(place, note.title, texts.getValue(note.uuid), note.uuid, note.isFavorite)
            if (note == DEMO_WELCOME) welcomeNoteId = id
        }
        DEMO_CONTAINERS.forEach { container ->
            val containerId = noteRepository.createContainer(container.name, container.color, demoPlaceUuid(container.name))
            container.folders.forEach { folder ->
                val folderId = noteRepository.createFolder(FolderEntity(name = folder.name, containerId = containerId, uuid = demoPlaceUuid(folder.name)))
                folder.notes.forEach { write(it, NotePlace.Folder(folderId)) }
            }
            container.notes.forEach { write(it, NotePlace.Container(containerId)) }
        }
        DEMO_ROOT_FOLDERS.forEach { folder ->
            val folderId = noteRepository.createFolder(FolderEntity(name = folder.name, uuid = demoPlaceUuid(folder.name)))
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
            create(noteRepository, storage, read)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false // a first launch without its demo is still a launch
        }
        if (outcome !is Outcome.Created) return false
        noteRepository.noteEditorSession.openNote(outcome.welcomeNoteId)
        return true
    }
}

// ---- THE TREE ----

internal const val DEMO_FOLDER = "files/demo"

// The containers and folders of the demo keep the same uuid on every device, as its notes do: two
// devices that each made their demo before meeting on Drive then hold one tree, not two
private val DEMO_PLACE_UUIDS = mapOf(
    "Maison" to "d0c801bb-af63-47cb-882f-543d75d62c4b",
    "Voyages" to "72d7c2ec-1dec-4003-9468-69bc66ee42ae",
    "Travail" to "12686d51-ec42-448b-8d67-50481187fd4a",
    "Cuisine" to "51ba4fd7-d8c5-4977-b178-8116e5df648d",
    "Lectures" to "ef9c22ec-0162-443d-a150-891beac550bf",
    "Comptes" to "0e59c628-aab8-46b9-92d0-db55071c8399",
    "Lisbonne, mars 2027" to "5b588db1-7805-40bf-8c5f-933f13fe723a",
    "Projet Atlas" to "9ee28266-b12b-497b-812e-031a806e7ddb",
    "Démarrer ici" to "58114bca-588b-4760-9ba4-238e3f1622f0",
)

internal fun demoPlaceUuid(name: String): String = DEMO_PLACE_UUIDS.getValue(name)

// file is the note's text in DEMO_FOLDER; uuid is the one other demo notes link to
internal data class DemoNote(val file: String, val title: String, val uuid: String, val isFavorite: Boolean = false)

internal data class DemoFolder(val name: String, val notes: List<DemoNote>)

internal data class DemoContainer(val name: String, val color: ContainerColor, val folders: List<DemoFolder>, val notes: List<DemoNote> = emptyList())

// An attachment: its file in DEMO_FOLDER, and the name the notes give it in the app's storage
internal data class DemoFile(val resource: String, val storageName: String)

internal val DEMO_WELCOME = DemoNote("bienvenue.md", "Bienvenue", "9d589599-f801-4186-9c2a-660621359295", isFavorite = true)

internal val DEMO_CONTAINERS = listOf(
    DemoContainer(
        name = "Maison", color = ContainerColor.Coral,
        folders = listOf(
            DemoFolder("Cuisine", listOf(
                DemoNote("tarte-aux-pommes.md", "Tarte aux pommes", "3c0caee1-352f-49a4-9a84-602d3abd64f6"),
                DemoNote("menu-de-la-semaine.md", "Menu de la semaine", "287061e5-230e-4bff-bea2-07e61bf36cf5"),
            )),
            DemoFolder("Lectures", listOf(
                DemoNote("liste-de-lecture.md", "Liste de lecture", "02b3e3ac-0f09-4ac5-b438-3566fc663d9b"),
                DemoNote("monte-cristo.md", "Notes sur « Le Comte de Monte-Cristo »", "042ff068-4af2-4364-85aa-ef0882d400e4"),
            )),
            DemoFolder("Comptes", listOf(
                DemoNote("budget-du-mois.md", "Budget du mois", "c436986d-64b8-4c57-91d0-789b124f22ba"),
            )),
        ),
        notes = listOf(DemoNote("idees-en-vrac.md", "Idées en vrac", "06726a0b-80de-4719-89f6-a7a0392305ca")),
    ),
    DemoContainer(
        name = "Voyages", color = ContainerColor.Blue,
        folders = listOf(
            DemoFolder("Lisbonne, mars 2027", listOf(
                DemoNote("lisbonne-programme.md", "Lisbonne : le programme", "5aa42d76-eed1-4a1a-b486-3589d8396fc1", isFavorite = true),
                DemoNote("lisbonne-valise.md", "La valise", "421f3be8-6db7-4ea1-8da1-b183f9f20180"),
                DemoNote("lisbonne-budget.md", "Budget du voyage", "86363948-8cea-48f0-9d0b-00a5369324cb"),
            )),
        ),
    ),
    DemoContainer(
        name = "Travail", color = ContainerColor.Violet,
        folders = listOf(
            DemoFolder("Projet Atlas", listOf(
                DemoNote("atlas-suivi.md", "Projet Atlas : suivi", "e7f2880a-6950-4820-8328-3d3663528768"),
                DemoNote("atlas-reunion.md", "Réunion du 10 novembre", "555d2965-36c6-4af9-bfca-b686df505346"),
                DemoNote("atlas-notes-techniques.md", "Notes techniques", "1c917f11-2fdf-4845-a1a0-c1f5bd83020d"),
            )),
        ),
    ),
)

// Outside every container: a note is never at the root, so the first notes to read are in a folder
// of their own
internal val DEMO_ROOT_FOLDERS = listOf(
    DemoFolder("Démarrer ici", listOf(
        DEMO_WELCOME,
        DemoNote("syntaxe.md", "Syntaxe en un coup d'œil", "4bd29b46-b411-4263-820b-efa55a1beced", isFavorite = true),
    )),
)

internal val DEMO_NOTES: List<DemoNote> =
    DEMO_CONTAINERS.flatMap { container -> container.folders.flatMap { it.notes } + container.notes } +
        DEMO_ROOT_FOLDERS.flatMap { it.notes }

// Named as the Média button names a file, a uuid and the extension
internal val DEMO_FILES = listOf(
    DemoFile("lisbonne.png", "49920eb6-6357-4d78-baa9-cfd32945879a.png"),
    DemoFile("tarte.png", "93593688-7f1b-45eb-b03d-639ba4ec1cee.png"),
    DemoFile("tram.png", "60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png"),
    DemoFile("tram.gif", "f288ffa1-e4a0-45a6-aa4d-5c4a7697478f.gif"),
    DemoFile("minuteur.wav", "b8f9dcfb-1f1a-46f7-b39c-866c07b572a4.wav"),
    DemoFile("chargement.mp4", "81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4"),
    DemoFile("reservation-hotel.pdf", "c14a2b08-3f47-4683-96b3-c897c396430f.pdf"),
)
