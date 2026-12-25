package com.melanoxy.noteelus.testing.data

import androidx.room3.Room
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import com.melanoxy.noteelus.core.crypto.ContainerCipher
import com.melanoxy.noteelus.core.crypto.platformCipherSuite
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.entities.folder.FolderEntity
import com.melanoxy.noteelus.core.database.entities.note.NoteEntity
import com.melanoxy.noteelus.core.database.model.NotePlace
import com.melanoxy.noteelus.core.platform.SystemClipboard
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import com.melanoxy.noteelus.core.database.buildNoteeDatabase
import com.melanoxy.noteelus.data.notes.vault.ContainerVault
import com.melanoxy.noteelus.data.notes.vault.Encryption
import com.melanoxy.noteelus.data.notes.vault.ExitPass
import com.melanoxy.noteelus.data.notes.vault.SealedFiles
import com.melanoxy.noteelus.data.notes.vault.VaultAnswer
import com.melanoxy.noteelus.data.notes.vault.bytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.assertEquals
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

// Small, so that the tests do not each wait half a second, as the cipher's own tests do
const val VAULT_TEST_ITERATIONS = 1_000

const val PASSWORD = "pain-et-lait"

// The clipboard of a test: what was copied, and whether the lock emptied it
class FakeClipboard : SystemClipboard {
    @Volatile var copied: String? = null
    @Volatile var copiedHtml: String? = null
    override fun text(): String? = copied
    override fun html(): String? = copiedHtml
    override fun clear() {
        copied = null
        copiedHtml = null
    }
    override fun copy(text: String) {
        copied = text
        copiedHtml = null
    }
    override fun copyRich(text: String, html: String): Boolean {
        copied = text
        copiedHtml = html
        return false
    }
}

// A data folder on the disk, its database as the app opens it (a file, its journal beside it), the
// vault with a cipher of a small count, and the repository and session over them. Never a real
// service, never the keychain
// fileSystem: a test's own, to watch or to hold what the files' job writes. iterations: a larger
// count for a test that needs a key to take a while to make
class VaultFixture(
    val folder: File = createTempDirectory("vault").toFile(),
    fileSystem: okio.FileSystem = okio.FileSystem.SYSTEM,
    iterations: Int = VAULT_TEST_ITERATIONS,
) : AutoCloseable {

    val databaseFile = File(folder, "database/notee.db").apply { parentFile.mkdirs() }
    val database: NoteeDatabase = Room.databaseBuilder<NoteeDatabase>(name = databaseFile.path).buildNoteeDatabase()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val cipher = ContainerCipher(checkNotNull(platformCipherSuite()), iterations)
    val files = SealedFiles(folder.path, fileSystem)
    val clipboard = FakeClipboard()
    var nowMillis: Long? = null
    val settings = InMemoryDeviceSettings()
    val vault = ContainerVault(cipher, database, scope, files, settings, clipboard, now = { nowMillis ?: System.currentTimeMillis() })
    val repository = NoteRepositoryImp(
        database.folderDao(), database.noteDao(), database.explorerOrderDao(), database.trashDao(), database.containerDao(), scope,
        autosaveDebounceMillis = 60_000, vault = vault,
    )
    val session = repository.noteEditorSession
    val noteDao = database.noteDao()

    override fun close() {
        // A query still running when the database closes crashes the test JVM in SQLite
        runBlocking { withTimeoutOrNull(5_000) { scope.coroutineContext[Job]?.cancelAndJoin() } }
        scope.cancel()
        database.close()
        folder.deleteRecursively()
    }

    suspend fun container(name: String = "Coffre"): Long = repository.createContainer(name)

    suspend fun folder(name: String, containerId: Long?): Long = repository.createFolder(FolderEntity(name = name, containerId = containerId))

    suspend fun note(place: NotePlace, title: String, content: String, isFavorite: Boolean = false): Long =
        repository.createNote(place, title, content, kotlin.uuid.Uuid.random().toString(), isFavorite)

    suspend fun row(noteId: Long): NoteEntity? = database.sealedDao().note(noteId)

    suspend fun encrypt(containerId: Long): Encryption.Encrypted =
        vault.encrypt(containerId, PASSWORD.toCharArray()) as Encryption.Encrypted

    suspend fun unlock(containerId: Long) = assertEquals(VaultAnswer.Done, vault.unlock(containerId, PASSWORD.toCharArray()))

    suspend fun editorText() = session.editorStateFlow.value.textFieldValue.text

    suspend fun rowsBreakingTheRule(): List<String> = rowsBreakingTheRuleIn(database)

    // The database's own files written out, so that what they hold is on the disk to be read
    suspend fun checkpoint() {
        database.useWriterConnection { it.usePrepared("PRAGMA wal_checkpoint(PASSIVE)") { statement -> statement.step() } }
    }

    // Every file of the data folder that holds these bytes, the database, its journal and the
    // attachments included
    fun filesHolding(marker: String): List<String> {
        val needles = listOf(marker.encodeToByteArray(), marker.toByteArray(Charsets.UTF_16LE), marker.toByteArray(Charsets.UTF_16BE))
        return folder.walkTopDown().filter { it.isFile }.filter { file ->
            val bytes = file.readBytes()
            needles.any { needle -> indexOf(bytes, needle) >= 0 }
        }.map { it.relativeTo(folder).path }.toList()
    }

    suspend fun liveTree() = repository.getNotesTreeFlow().first()
}

// The owner typing the password of each open encrypted container at its exit, as he does for an
// action that takes rows out of one (the owner's decision of 14 November): a pass for each, which
// the border spends. A container locked stays locked: its rows wait for its unlock, as before
suspend fun ContainerVault.passesOut(password: String = PASSWORD): List<ExitPass> =
    state.value.open.mapNotNull { uuid ->
        dao.containerByUuid(uuid)?.let { container -> checkNotNull(passToLeave(container.id, password.toCharArray()).pass) { "the password did not open ${container.name}" } }
    }

// Every row of an encrypted container that breaks the rule of §3: a title, a name, a text or a
// date in clear, or a plain row there that Drive did not set aside
suspend fun rowsBreakingTheRuleIn(database: NoteeDatabase): List<String> = database.useReaderConnection { connection ->
        val sql = listOf(
            "SELECT 'note ' || note.id FROM note LEFT JOIN folder ON folder.id = note.folderId " +
                "JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) WHERE container.isEncrypted = 1 AND " +
                "(note.title != '' OR note.content != '' OR note.creationInstant != 0 OR note.updatedInstant != 0 " +
                "OR (note.sealedHead IS NULL AND note.waitsForSeal = 0) OR note.sealedBody IS NULL)",
            "SELECT 'folder ' || folder.id FROM folder JOIN container ON container.id = folder.containerId WHERE container.isEncrypted = 1 AND " +
                "folder.waitsForSeal = 0 AND (folder.name != '' OR folder.creationInstant != 0 OR folder.updatedInstant != 0 OR folder.sealedHead IS NULL)",
            "SELECT 'sealed note ' || note.id FROM note LEFT JOIN folder ON folder.id = note.folderId " +
                "LEFT JOIN container ON container.id = COALESCE(folder.containerId, note.containerId) " +
                "WHERE note.sealedHead IS NOT NULL AND (container.isEncrypted IS NULL OR container.isEncrypted = 0)",
        )
        sql.flatMap { query ->
            connection.usePrepared(query) { statement -> buildList { while (statement.step()) add(statement.getText(0)) } }
        }
    }

fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
    outer@ for (i in 0..haystack.size - needle.size) {
        for (j in needle.indices) if (haystack[i + j] != needle[j]) continue@outer
        return i
    }
    return -1
}
