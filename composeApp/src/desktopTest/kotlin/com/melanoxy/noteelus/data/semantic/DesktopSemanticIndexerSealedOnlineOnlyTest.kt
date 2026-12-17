package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.cipher.RandomAccessByteSource
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.services.AppDiagnostics
import com.melanoxy.noteelus.data.services.CRASH_LOG_FILE_NAME
import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.data.services.FolderFileStorageManager
import com.melanoxy.noteelus.data.services.readCrashLog
import com.melanoxy.noteelus.data.vault.VaultFixture
import com.melanoxy.noteelus.data.vault.uuidPartOf
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSemanticIndexerSealedOnlineOnlyTest {

    private class CrashRecordingStorage(
        private val folder: File,
        private val delegate: FolderFileStorageManager = FolderFileStorageManager(folder),
    ) : FileStorageManager by delegate {
        private val lock = Any()

        override fun appendToCrashLog(entry: String) {
            synchronized(lock) {
                folder.mkdirs()
                File(folder, CRASH_LOG_FILE_NAME).appendText(entry)
            }
        }
    }

    private fun createIndexer(
        fixture: VaultFixture,
        storage: FileStorageManager,
    ): DesktopSemanticIndexer {
        val settingsStore = SemanticSettingsStore(InMemoryDeviceSettings())
        val modelManager = SemanticModelManager(File(fixture.folder, "models"), settingsStore)
        val engine = OnnxEmbeddingGemmaEngine({ null }, { false }, { false }, fixture.scope)
        return DesktopSemanticIndexer(
            noteRepository = fixture.repository,
            vectorDao = fixture.database.semanticVectorDao(),
            documentFileDao = fixture.database.documentFileDao(),
            storage = storage,
            vault = fixture.vault,
            appLock = null,
            mediaEditorEngine = null,
            settingsStore = settingsStore,
            modelManager = modelManager,
            engine = engine,
            driveSyncService = null,
            scope = fixture.scope,
        )
    }

    @Test
    fun onlineOnlySealedVideoSkipsWithoutLoggingOpenReaderMissing() = runBlocking {
        VaultFixture().use { fixture ->
            val storage = CrashRecordingStorage(fixture.folder)
            AppDiagnostics.install(storage) { false }
            try {
                val containerId = fixture.container("Coffre")
                fixture.note(NotePlace.Container(containerId), "Vidéo", "Contenu")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid

                val fakeUuid = "11111111-1111-4111-8111-111111111111"
                val storedName = "$fakeUuid.mp4"
                fixture.files.markOnlineOnly(containerUuid, listOf(fakeUuid))

                val indexer = createIndexer(fixture, storage)
                val bytes = indexer.readAttachmentBytes(storedName, containerUuid)
                assertNull(bytes)

                val crashLog = storage.readCrashLog().orEmpty()
                assertFalse(
                    "open_reader_missing" in crashLog,
                    "Online-only sealed attachment must not trigger open_reader_missing, got:\n$crashLog",
                )
            } finally {
                AppDiagnostics.reset()
            }
        }
    }

    @Test
    fun localSealedAttachmentReadsDecryptedBytesWithoutOpenReaderMissing() = runBlocking {
        VaultFixture().use { fixture ->
            val storage = CrashRecordingStorage(fixture.folder)
            AppDiagnostics.install(storage) { false }
            try {
                val containerId = fixture.container("Coffre")
                val noteId = fixture.note(NotePlace.Container(containerId), "Document", "Contenu")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid

                val expected = "Données secrètes de la pièce jointe".encodeToByteArray()
                val storedName = assertNotNull(fixture.vault.sealNewFile(noteId, "note.txt", expected))
                assertNotNull(uuidPartOf(storedName))

                val indexer = createIndexer(fixture, storage)
                val actual = assertNotNull(indexer.readAttachmentBytes(storedName, containerUuid))
                assertContentEquals(expected, actual)

                val crashLog = storage.readCrashLog().orEmpty()
                assertFalse(
                    "open_reader_missing" in crashLog,
                    "Unexpected open_reader_missing in crash log:\n$crashLog",
                )
            } finally {
                AppDiagnostics.reset()
            }
        }
    }

    @Test
    fun lockedContainerSealedAttachmentReturnsNullWithoutOpenReaderMissing() = runBlocking {
        VaultFixture().use { fixture ->
            val storage = CrashRecordingStorage(fixture.folder)
            AppDiagnostics.install(storage) { false }
            try {
                val containerId = fixture.container("Coffre")
                val noteId = fixture.note(NotePlace.Container(containerId), "Document", "Contenu")
                fixture.encrypt(containerId)
                val containerUuid = checkNotNull(fixture.database.sealedDao().container(containerId)).uuid

                val storedName = assertNotNull(fixture.vault.sealNewFile(noteId, "clip.mp4", ByteArray(512) { 7 }))
                assertTrue(fixture.vault.lock(containerId))

                val indexer = createIndexer(fixture, storage)
                val bytes = indexer.readAttachmentBytes(storedName, containerUuid)
                assertNull(bytes)

                val crashLog = storage.readCrashLog().orEmpty()
                assertFalse(
                    "open_reader_missing" in crashLog,
                    "Locked sealed attachment must not trigger open_reader_missing, got:\n$crashLog",
                )
            } finally {
                AppDiagnostics.reset()
            }
        }
    }

    @Test
    fun fastReaderFingerprintReadsOnlyHeadAndTailOnHugeVirtualReader() = runBlocking<Unit> {
        VaultFixture().use { fixture ->
            val storage = CrashRecordingStorage(fixture.folder)
            val indexer = createIndexer(fixture, storage)
            val virtualSize = 80L * 1024 * 1024 // 80 MiB without allocating 80 MiB in RAM
            var totalBytesRead = 0L
            val reader = object : RandomAccessByteSource {
                override val size: Long = virtualSize
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                    if (position < 0L || position >= size || length <= 0) return 0
                    val take = minOf(length.toLong(), size - position).toInt()
                    for (i in 0 until take) {
                        buffer[offset + i] = ((position + i) % 251).toByte()
                    }
                    totalBytesRead += take
                    return take
                }
                override fun close() = Unit
            }
            val fp = indexer.fastReaderFingerprint(reader)
            assertTrue(fp.startsWith("$virtualSize:"))
            assertEquals(131_072L, totalBytesRead)
        }
    }
}
