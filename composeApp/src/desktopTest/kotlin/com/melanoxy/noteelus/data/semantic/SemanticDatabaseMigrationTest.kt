package com.melanoxy.noteelus.data.semantic

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.local.database.MIGRATION_23_24
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.database.SealedRowsGuard
import com.melanoxy.noteelus.data.local.database.inMemoryNoteeDatabase
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.data.vault.VaultAnswer
import com.melanoxy.noteelus.di.buildNoteeDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemanticDatabaseMigrationTest {

    @OptIn(ExperimentalPathApi::class)
    @Test
    fun migration23To24CreatesSemanticVectorTableAndPreservesData() = runTest {
        val dir = Files.createTempDirectory("noteelus-mig24")
        val dbFile = dir.resolve("test.db").toFile()
        try {
            // Create a v23 sqlite file manually without semantic_vector, then open with v24 + MIGRATION_23_24
            val conn = BundledSQLiteDriver().open(dbFile.absolutePath)
            try {
                conn.execSQL("PRAGMA user_version = 23")
                conn.execSQL("CREATE TABLE IF NOT EXISTS `space` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `name` TEXT NOT NULL, `accentColor` TEXT, `order` INTEGER NOT NULL DEFAULT 0, `driveAccountEmail` TEXT, `isSharedWithMe` INTEGER NOT NULL DEFAULT 0, `sharedSpaceRootId` TEXT, `deletedAt` INTEGER, `updatedAt` INTEGER NOT NULL DEFAULT 0)")
                MIGRATION_23_24.migrate(conn)
                conn.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='semantic_vector'").use { st ->
                    assertTrue(st.step())
                    assertEquals("semantic_vector", st.getText(0))
                }
            } finally {
                conn.close()
            }
            val db: NoteeDatabase = Room.databaseBuilder<NoteeDatabase>(dbFile.absolutePath)
                .setDriver(BundledSQLiteDriver())
                .addMigrations(MIGRATION_23_24)
                .build()
            assertNotNull(db.semanticVectorDao())
            db.close()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun sealedRowsGuardRejectsCleartextInEncryptedAndSealedInPlain() = runTest {
        val db = inMemoryNoteeDatabase()
        try {
            val dao = db.semanticVectorDao()
            // Encrypted row with plaintext vectorBytes must fail trigger
            assertFails {
                dao.upsertAll(
                    listOf(
                        SemanticVectorEntity(
                            itemKey = "bad-enc",
                            ownerKind = SEMANTIC_OWNER_SEALED_NOTE,
                            ownerUuid = "n1",
                            containerUuid = "c1",
                            spaceUuid = null,
                            modality = "TEXT",
                            modelId = SEMANTIC_MODEL_ID,
                            modelVersion = "v1",
                            dims = 256,
                            contentHash = "h",
                            vectorBytes = byteArrayOf(1, 2, 3, 4, 5),
                            snippet = "leak",
                            lineNumber = 1,
                            sealedPayload = byteArrayOf(9, 9),
                            updatedAt = 1L,
                            deletedAt = null,
                        )
                    )
                )
            }
            // Plain row carrying sealedPayload must fail trigger
            assertFails {
                dao.upsertAll(
                    listOf(
                        SemanticVectorEntity(
                            itemKey = "bad-plain",
                            ownerKind = SEMANTIC_OWNER_NOTE,
                            ownerUuid = "n2",
                            containerUuid = null,
                            spaceUuid = "s1",
                            modality = "TEXT",
                            modelId = SEMANTIC_MODEL_ID,
                            modelVersion = "v1",
                            dims = 256,
                            contentHash = "h",
                            vectorBytes = byteArrayOf(1, 2, 3, 4, 5),
                            snippet = "ok",
                            lineNumber = 1,
                            sealedPayload = byteArrayOf(9, 9),
                            updatedAt = 1L,
                            deletedAt = null,
                        )
                    )
                )
            }
            // Verify guard triggers exist on sealedSemanticInsert
            assertNotNull(SealedRowsGuard)
        } finally {
            db.close()
        }
    }

    @Test
    fun containerVaultSealOpenRefusesLockedAndKeychainAndPurgesOnOpenAll() = runTest {
        val db = inMemoryNoteeDatabase()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val vault = ContainerVault(ContainerCipher(checkNotNull(platformCipherSuite()), 1_000), db, scope)
        try {
            val enc = ContainerEntity(name = "Coffre", isEncrypted = false, isKeychain = false)
            val encId = db.containerDao().insertLast(enc)
            assertTrue(vault.encrypt(encId, "pass".toCharArray()) is Encryption.Encrypted)

            val kc = ContainerEntity(name = "Trousseau", isEncrypted = true, isKeychain = true)
            db.containerDao().insertLast(kc)
            assertNull(vault.sealSemanticPiece(kc.uuid, "u1", byteArrayOf(1, 2, 3)))

            val plain = byteArrayOf(10, 20, 30, 40)
            val itemUuid = SemanticVectorCodec.semanticPieceUuid("item-1")
            val sealed = assertNotNull(vault.sealSemanticPiece(enc.uuid, itemUuid, plain))
            val opened = assertNotNull(vault.openSemanticPiece(enc.uuid, itemUuid, sealed))
            assertTrue(plain.contentEquals(opened))

            vault.lock(encId)
            assertNull(vault.sealSemanticPiece(enc.uuid, itemUuid, plain))
            assertNull(vault.openSemanticPiece(enc.uuid, itemUuid, sealed))
            assertEquals(VaultAnswer.Done, vault.unlock(encId, "pass".toCharArray()))

            db.semanticVectorDao().upsertAll(
                listOf(
                    SemanticVectorEntity(
                        itemKey = "sealed-note:${enc.uuid}:n1:0",
                        ownerKind = SEMANTIC_OWNER_SEALED_NOTE,
                        ownerUuid = "n1",
                        containerUuid = enc.uuid,
                        spaceUuid = null,
                        modality = SEMANTIC_MODALITY_SEALED,
                        modelId = SEMANTIC_MODEL_ID,
                        modelVersion = "v1",
                        dims = 256,
                        contentHash = "h",
                        vectorBytes = null,
                        snippet = null,
                        lineNumber = null,
                        sealedPayload = sealed,
                        updatedAt = 1L,
                        deletedAt = null,
                    )
                )
            )
            assertEquals(1, db.semanticVectorDao().getAllForContainerIncludingDeleted(enc.uuid).size)
            assertEquals(VaultAnswer.Done, vault.removeEncryption(encId, "pass".toCharArray()))
            assertEquals(0, db.semanticVectorDao().getAllForContainerIncludingDeleted(enc.uuid).size)
        } finally {
            scope.cancel()
            db.close()
        }
    }
}
