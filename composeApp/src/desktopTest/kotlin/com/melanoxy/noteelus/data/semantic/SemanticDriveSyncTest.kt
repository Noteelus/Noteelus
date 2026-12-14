package com.melanoxy.noteelus.data.semantic

import com.melanoxy.noteelus.data.drive.DRIVE_KIND
import com.melanoxy.noteelus.data.drive.DRIVE_KIND_SEALED_SEMANTIC_INDEX
import com.melanoxy.noteelus.data.drive.DRIVE_KIND_SEMANTIC_INDEX
import com.melanoxy.noteelus.data.drive.DriveClient
import com.melanoxy.noteelus.data.drive.FakeDrive
import com.melanoxy.noteelus.data.drive.SyncDevice
import com.melanoxy.noteelus.data.drive.driveHttpClient
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_MODALITY_SEALED
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_OWNER_SEALED_NOTE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.data.vault.VaultAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SemanticDriveSyncTest {

    private fun qVec(seed: Float): ByteArray {
        val raw = FloatArray(SEMANTIC_DEFAULT_DIMS) { i -> (i + 1) * seed }
        return SemanticVectorCodec.quantizeInt8(SemanticVectorCodec.truncateAndNormalize(raw, SEMANTIC_DEFAULT_DIMS))
    }

    @Test
    fun syncsPlainAndSealedIndexesToAndroidReadOnlyWhileExcludingKeychain() = runTest {
        val drive = FakeDrive()
        val desktop = SyncDevice(drive)
        val android = SyncDevice(drive)
        val semScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val space = desktop.repository.ensureDefaultSpace("Perso")
            val fId = desktop.folder("Travail")
            val nId = desktop.note(fId, "Plan Q4", "Objectifs annuels")
            val encCont = ContainerEntity(name = "Coffre", isEncrypted = false, spaceId = space.id)
            val encId = desktop.database.containerDao().insertLast(encCont)
            val encFId = desktop.folder("Privé", containerId = encId)
            val encNoteId = desktop.note(encFId, "Contrat", "Clause confidentialité")
            assertTrue(checkNotNull(desktop.vault).encrypt(encId, "pw".toCharArray()) is Encryption.Encrypted)

            val kcCont = ContainerEntity(name = "Trousseau", isEncrypted = true, isKeychain = true, spaceId = space.id)
            desktop.database.containerDao().insertLast(kcCont)

            desktop.synced()
            android.synced()

            val spaceUuid = space.uuid
            val plainNote = desktop.note("Plan Q4")
            val encNoteUuid = checkNotNull(desktop.database.driveDao().allNotes().first { it.id == encNoteId }).uuid

            val sealedPayload = SemanticVectorCodec.encodeSealedPayload(
                SealedSemanticPayload(SemanticModality.TEXT, 256, qVec(2f), snippet = "secret snippet", lineNumber = 1)
            )
            val sealedItemKey = "sealed-note:${encCont.uuid}:$encNoteUuid:0"
            val sealedBytes = checkNotNull(
                desktop.vault!!.sealSemanticPiece(encCont.uuid, SemanticVectorCodec.semanticPieceUuid(sealedItemKey), sealedPayload)
            )

            desktop.database.semanticVectorDao().upsertAll(
                listOf(
                    SemanticVectorEntity(
                        itemKey = "note:${plainNote.uuid}:0",
                        ownerKind = SEMANTIC_OWNER_NOTE,
                        ownerUuid = plainNote.uuid,
                        containerUuid = null,
                        spaceUuid = spaceUuid,
                        modality = "TEXT",
                        modelId = SEMANTIC_MODEL_ID,
                        modelVersion = "v1",
                        dims = 256,
                        contentHash = "h-plain",
                        vectorBytes = qVec(1f),
                        snippet = "Objectifs annuels",
                        lineNumber = 1,
                        sealedPayload = null,
                        updatedAt = 100L,
                        deletedAt = null,
                    ),
                    SemanticVectorEntity(
                        itemKey = sealedItemKey,
                        ownerKind = SEMANTIC_OWNER_SEALED_NOTE,
                        ownerUuid = encNoteUuid,
                        containerUuid = encCont.uuid,
                        spaceUuid = null,
                        modality = SEMANTIC_MODALITY_SEALED,
                        modelId = SEMANTIC_MODEL_ID,
                        modelVersion = "v1",
                        dims = 256,
                        contentHash = "h-sealed",
                        vectorBytes = null,
                        snippet = null,
                        lineNumber = null,
                        sealedPayload = sealedBytes,
                        updatedAt = 100L,
                        deletedAt = null,
                    ),
                )
            )

            val desktopSettings = SemanticSettingsStore(InMemoryDeviceSettings()).apply {
                setEnabled(true)
                setDriveSyncEnabled(true)
                setInstalledVersion("v1")
            }
            val desktopSync = SemanticDriveSyncService(
                auth = desktop.auth,
                drive = DriveClient(driveHttpClient(drive.engine()), desktop.auth),
                database = desktop.database,
                scope = semScope,
                settingsStore = desktopSettings,
                canWriteIndex = true,
            )
            desktopSync.syncAllAccounts()

            val plainRemote = drive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEMANTIC_INDEX }
            val sealedRemote = drive.files.values.filter { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_SEMANTIC_INDEX }
            assertEquals(1, plainRemote.size)
            assertEquals(1, sealedRemote.size)
            assertFalse("secret snippet" in sealedRemote.single().content)

            // Android has enabled=false (zero model), showSimilarNotes=true, canWriteIndex=false
            val androidSettings = SemanticSettingsStore(InMemoryDeviceSettings()).apply {
                setEnabled(false)
                setDriveSyncEnabled(true)
                setShowSimilarNotes(true)
            }
            val androidSync = SemanticDriveSyncService(
                auth = android.auth,
                drive = DriveClient(driveHttpClient(drive.engine()), android.auth),
                database = android.database,
                scope = semScope,
                settingsStore = androidSettings,
                canWriteIndex = false,
            )
            val beforeRemoteContent = sealedRemote.single().content
            androidSync.syncAllAccounts()

            val androidRows = android.database.semanticVectorDao().getAllLive()
            assertEquals(2, androidRows.size)
            val syncedPlain = assertNotNull(androidRows.firstOrNull { it.containerUuid == null })
            assertEquals("Objectifs annuels", syncedPlain.snippet)
            val syncedSealed = assertNotNull(androidRows.firstOrNull { it.containerUuid == encCont.uuid })
            assertNull(syncedSealed.vectorBytes)
            assertNull(syncedSealed.snippet)
            assertNotNull(syncedSealed.sealedPayload)

            // Unlock coffre on Android with zero ML engine and open sealed piece in RAM
            val androidEnc = checkNotNull(android.database.sealedDao().containerByUuid(encCont.uuid))
            assertEquals(VaultAnswer.Done, checkNotNull(android.vault).unlock(androidEnc.id, "pw".toCharArray()))
            val openedPlain = assertNotNull(
                android.vault!!.openSemanticPiece(
                    containerUuid = encCont.uuid,
                    itemUuid = SemanticVectorCodec.semanticPieceUuid(syncedSealed.itemKey),
                    sealed = syncedSealed.sealedPayload!!,
                )
            )
            val decoded = SemanticVectorCodec.decodeSealedPayload(openedPlain)
            assertEquals("secret snippet", decoded?.snippet)

            // Verify read-only Android never mutates remote snapshots
            val afterRemote = drive.files.values.single { it.appProperties[DRIVE_KIND] == DRIVE_KIND_SEALED_SEMANTIC_INDEX }
            assertEquals(beforeRemoteContent, afterRemote.content)
        } finally {
            semScope.cancel()
            desktop.close()
            android.close()
        }
    }
}
