package com.melanoxy.noteelus.data.vault

import androidx.room3.Room
import com.melanoxy.noteelus.data.cipher.ContainerCipher
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.cipher.RecoveryKeyReading
import com.melanoxy.noteelus.data.cipher.platformCipherSuite
import com.melanoxy.noteelus.data.local.database.NoteeDatabase
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.lock.FakeSystemUnlock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.lock.SystemUnlockKind
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepositoryImp
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.di.buildNoteeDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ContainerVaultBiometricTest {

    private val folder: File = createTempDirectory("vault-bio").toFile()
    private val databaseFile = File(folder, "database/notee.db").apply { parentFile.mkdirs() }
    private val database: NoteeDatabase = Room.databaseBuilder<NoteeDatabase>(name = databaseFile.path).buildNoteeDatabase()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cipher = ContainerCipher(checkNotNull(platformCipherSuite()), VAULT_TEST_ITERATIONS)
    private val files = SealedFiles(folder.path, okio.FileSystem.SYSTEM)
    private val biometricStore = InMemoryLockStore()
    private val system = FakeSystemUnlock(kind = SystemUnlockKind.TouchId, answer = SystemAnswer.Verified)
    private val vault = ContainerVault(
        cipher = cipher,
        database = database,
        scope = scope,
        files = files,
        settings = InMemoryDeviceSettings(),
        clipboard = FakeClipboard(),
        systemUnlock = system,
        biometricStore = biometricStore,
    )
    private val repository = NoteRepositoryImp(
        database.folderDao(), database.noteDao(), database.explorerOrderDao(), database.trashDao(), database.containerDao(), scope,
        autosaveDebounceMillis = 60_000, vault = vault,
    )

    @AfterTest
    fun close() = runBlocking {
        try {
            assertEquals(emptyList(), rowsBreakingTheRuleIn(database))
        } finally {
            scope.cancel()
            database.close()
            folder.deleteRecursively()
        }
    }

    @Test
    fun encryptUnlockExitAndDecryptWithPasswordAndSystemUnlock() = runBlocking<Unit> {
        val containerId = repository.createContainer("Privé")
        val noteId = repository.createNote(NotePlace.Container(containerId), "Secret", "Contenu privé", kotlin.uuid.Uuid.random().toString(), false)

        // Cancelled OS check prepares nothing
        system.answer = SystemAnswer.Cancelled
        val cancelled = vault.prepareEncryptionWithPasswordAndSystem(containerId, "mot-de-passe".toCharArray(), "confirm")
        assertIs<SystemPreparation.NotVerified>(cancelled)

        // Verified OS check encrypts with the user password and enrolls the key in biometricStore
        system.answer = SystemAnswer.Verified
        val prepared = assertIs<SystemPreparation.Prepared>(
            vault.prepareEncryptionWithPasswordAndSystem(containerId, "mot-de-passe".toCharArray(), "confirm")
        ).encryption
        val encrypted = assertIs<Encryption.Encrypted>(vault.encrypt(prepared))
        val recovery = encrypted.recoveryKey
        val uuid = checkNotNull(database.sealedDao().container(containerId)).uuid

        assertTrue(vault.hasSystemUnlock(uuid))
        assertFalse(vault.isSystemOnly(uuid))
        assertTrue(uuid in vault.state.value.biometricContainers)
        assertTrue(vault.lock(containerId))
        assertFalse(vault.isOpen(uuid))

        // Refused OS check keeps container locked
        system.answer = SystemAnswer.Refused
        val refused = assertIs<SystemVaultAnswer.NotVerified>(vault.unlockWithSystem(containerId, "unlock"))
        assertEquals(SystemAnswer.Refused, refused.answer)
        assertFalse(vault.isOpen(uuid))

        // Verified OS check unlocks the container
        system.answer = SystemAnswer.Verified
        assertEquals(SystemVaultAnswer.Done, vault.unlockWithSystem(containerId, "unlock"))
        assertTrue(vault.isOpen(uuid))
        assertEquals("Contenu privé", vault.fullOf(listOf(checkNotNull(database.sealedDao().note(noteId)))).single().content)

        // Password also unlocks the container (as needed on other devices)
        assertTrue(vault.lock(containerId))
        assertEquals(VaultAnswer.Done, vault.unlock(containerId, "mot-de-passe".toCharArray()))
        assertTrue(vault.isOpen(uuid))

        // Exit pass works via system unlock
        val exit = assertIs<SystemExitAnswer.Granted>(vault.passToLeaveWithSystem(containerId, "confirm"))
        assertEquals(setOf(uuid), vault.spend(listOf(exit.pass)))

        // Removing encryption via system unlock deletes the biometric store entry too
        assertEquals(SystemVaultAnswer.Done, vault.removeEncryptionWithSystem(containerId, "confirm"))
        assertFalse(vault.hasSystemUnlock(uuid))
        assertFalse(uuid in vault.state.value.biometricContainers)
        recovery.wipe()
    }

    @Test
    fun enrollDisableAndStaleDetectionOnPasswordContainer() = runBlocking<Unit> {
        val containerId = repository.createContainer("Mixte")
        repository.createNote(NotePlace.Container(containerId), "Note", "Texte", kotlin.uuid.Uuid.random().toString(), false)
        assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "mot-de-passe-long".toCharArray())).recoveryKey.wipe()
        val uuid = checkNotNull(database.sealedDao().container(containerId)).uuid

        assertFalse(vault.hasSystemUnlock(uuid))
        assertEquals(SystemAnswer.Verified, vault.enableSystemUnlock(containerId, "confirm"))
        assertTrue(vault.hasSystemUnlock(uuid))
        assertFalse(vault.isSystemOnly(uuid))

        assertTrue(vault.lock(containerId))
        assertEquals(SystemVaultAnswer.Done, vault.unlockWithSystem(containerId, "unlock"))
        assertTrue(vault.isOpen(uuid))

        // Simulate key re-encryption on another device (different container key) -> StaleKey
        vault.disableSystemUnlock(uuid)
        assertFalse(vault.hasSystemUnlock(uuid))

        // Re-enroll, then overwrite stored key bytes to trigger MAC mismatch -> StaleKey & auto-cleanup
        assertEquals(SystemAnswer.Verified, vault.enableSystemUnlock(containerId, "confirm"))
        assertTrue(vault.lock(containerId))
        val badBytes = ByteArray(32) { 7 }
        biometricStore.save(
            "vault_${uuid.lowercase()}",
            com.melanoxy.noteelus.notee.NoteeKey(
                host = uuid,
                secret = "key=${kotlin.io.encoding.Base64.encode(badBytes)}\nsystemOnly=0",
            ),
        )
        assertEquals(SystemVaultAnswer.StaleKey, vault.unlockWithSystem(containerId, "unlock"))
        assertFalse(vault.hasSystemUnlock(uuid))
    }

    @Test
    fun recoveryKeyRebindsLegacySystemOnlyContainerWithPasswordAndSystemUnlock() = runBlocking<Unit> {
        val containerId = repository.createContainer("Secours")
        repository.createNote(NotePlace.Container(containerId), "Note", "Texte", kotlin.uuid.Uuid.random().toString(), false)
        val encrypted = assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "ancien-mot-de-passe".toCharArray()))
        val recovery = encrypted.recoveryKey
        val uuid = checkNotNull(database.sealedDao().container(containerId)).uuid

        // Simulate a legacy systemOnly=1 local record from an older version
        assertEquals(SystemAnswer.Verified, vault.enableSystemUnlock(containerId, "confirm"))
        val existing = checkNotNull(biometricStore.keyOf("vault_${uuid.lowercase()}"))
        biometricStore.save(
            "vault_${uuid.lowercase()}",
            com.melanoxy.noteelus.notee.NoteeKey(
                host = existing.host,
                secret = existing.secret.replace("systemOnly=0", "systemOnly=1"),
            ),
        )
        assertTrue(vault.isSystemOnly(uuid))

        assertTrue(vault.lock(containerId))
        val (answer, _) = vault.unlockWithRecoveryKeyAndPasswordWithSystem(containerId, recovery, "nouveau-mdp".toCharArray(), "confirm")
        recovery.wipe()
        assertEquals(SystemVaultAnswer.Done, answer)
        assertTrue(vault.isOpen(uuid))
        assertTrue(vault.hasSystemUnlock(uuid))
        assertFalse(vault.isSystemOnly(uuid))

        assertTrue(vault.lock(containerId))
        assertEquals(SystemVaultAnswer.Done, vault.unlockWithSystem(containerId, "unlock"))
        assertTrue(vault.lock(containerId))
        assertEquals(VaultAnswer.Done, vault.unlock(containerId, "nouveau-mdp".toCharArray()))
        assertTrue(vault.isOpen(uuid))
    }

    @Test
    fun removeEncryptionWithSystemWorksWhileContainerIsLocked() = runBlocking<Unit> {
        val containerId = repository.createContainer("Verrouillé")
        val noteId = repository.createNote(NotePlace.Container(containerId), "Titre", "Contenu secret", kotlin.uuid.Uuid.random().toString(), false)
        system.answer = SystemAnswer.Verified
        val prepared = assertIs<SystemPreparation.Prepared>(
            vault.prepareEncryptionWithPasswordAndSystem(containerId, "mot-de-passe".toCharArray(), "confirm")
        ).encryption
        assertIs<Encryption.Encrypted>(vault.encrypt(prepared)).recoveryKey.wipe()
        val uuid = checkNotNull(database.sealedDao().container(containerId)).uuid

        assertTrue(vault.lock(containerId))
        assertFalse(vault.isOpen(uuid))

        var verifiedCalls = 0
        system.answer = SystemAnswer.Cancelled
        val cancelled = assertIs<SystemVaultAnswer.NotVerified>(
            vault.removeEncryptionWithSystem(containerId, "confirm") { verifiedCalls++ }
        )
        assertEquals(SystemAnswer.Cancelled, cancelled.answer)
        assertEquals(0, verifiedCalls)
        assertTrue(checkNotNull(database.sealedDao().container(containerId)).isEncrypted)

        system.answer = SystemAnswer.Verified
        val removed = vault.removeEncryptionWithSystem(containerId, "confirm") { verifiedCalls++ }
        assertEquals(SystemVaultAnswer.Done, removed)
        assertEquals(1, verifiedCalls)
        assertFalse(checkNotNull(database.sealedDao().container(containerId)).isEncrypted)
        assertFalse(vault.hasSystemUnlock(uuid))
        assertEquals("Contenu secret", database.sealedDao().note(noteId)?.content)
    }

    @Test
    fun removeEncryptionWithRecoveryKeyWorksWhileContainerIsLocked() = runBlocking<Unit> {
        val containerId = repository.createContainer("Secours")
        val noteId = repository.createNote(NotePlace.Container(containerId), "Titre", "Texte clair", kotlin.uuid.Uuid.random().toString(), false)
        val encrypted = assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "mot-de-passe-long".toCharArray()))
        val recovery = encrypted.recoveryKey
        val uuid = checkNotNull(database.sealedDao().container(containerId)).uuid

        assertEquals(SystemAnswer.Verified, vault.enableSystemUnlock(containerId, "confirm"))
        assertTrue(vault.hasSystemUnlock(uuid))
        assertTrue(vault.lock(containerId))
        assertFalse(vault.isOpen(uuid))

        val formatted = recovery.formatted()
        val wrongChars = formatted.copyOf().also { it[0] = if (it[0] == 'A') 'B' else 'A' }
        val wrongKey = (RecoveryKey.read(wrongChars) as? RecoveryKeyReading.Read)?.key
        wrongChars.fill(' ')
        if (wrongKey != null) {
            try {
                assertIs<VaultAnswer.Wrong>(vault.removeEncryptionWithRecoveryKey(containerId, wrongKey))
            } finally {
                wrongKey.wipe()
            }
        }
        assertTrue(checkNotNull(database.sealedDao().container(containerId)).isEncrypted)

        try {
            assertEquals(VaultAnswer.Done, vault.removeEncryptionWithRecoveryKey(containerId, recovery))
        } finally {
            recovery.wipe()
        }
        assertFalse(checkNotNull(database.sealedDao().container(containerId)).isEncrypted)
        assertFalse(vault.hasSystemUnlock(uuid))
        assertEquals("Texte clair", database.sealedDao().note(noteId)?.content)
    }

    @Test
    fun encryptWithBothPasswordAndSystemUnlockAllowsEitherToUnlockAndDecrypt() = runBlocking<Unit> {
        val containerId = repository.createContainer("Double")
        val noteId = repository.createNote(NotePlace.Container(containerId), "Titre", "Note mixte", kotlin.uuid.Uuid.random().toString(), false)
        system.answer = SystemAnswer.Verified
        val prepared = assertIs<SystemPreparation.Prepared>(
            vault.prepareEncryptionWithPasswordAndSystem(containerId, "123".toCharArray(), "confirm")
        ).encryption
        assertIs<Encryption.Encrypted>(vault.encrypt(prepared)).recoveryKey.wipe()
        val uuid = checkNotNull(database.sealedDao().container(containerId)).uuid

        assertTrue(vault.hasSystemUnlock(uuid))
        assertFalse(vault.isSystemOnly(uuid))
        assertTrue(vault.lock(containerId))
        assertFalse(vault.isOpen(uuid))

        // Unlock with biometrics
        assertEquals(SystemVaultAnswer.Done, vault.unlockWithSystem(containerId, "unlock"))
        assertTrue(vault.isOpen(uuid))
        assertTrue(vault.lock(containerId))

        // Unlock with the short password
        assertEquals(VaultAnswer.Done, vault.unlock(containerId, "123".toCharArray()))
        assertTrue(vault.isOpen(uuid))
        assertEquals("Note mixte", vault.fullOf(listOf(checkNotNull(database.sealedDao().note(noteId)))).single().content)

        // Remove encryption with the short password
        assertTrue(vault.lock(containerId))
        assertEquals(VaultAnswer.Done, vault.removeEncryption(containerId, "123".toCharArray()))
        assertFalse(checkNotNull(database.sealedDao().container(containerId)).isEncrypted)
        assertFalse(vault.hasSystemUnlock(uuid))

        // Second container: remove encryption with biometrics
        val secondId = repository.createContainer("Double2")
        repository.createNote(NotePlace.Container(secondId), "Titre2", "Bio", kotlin.uuid.Uuid.random().toString(), false)
        val prep2 = assertIs<SystemPreparation.Prepared>(
            vault.prepareEncryptionWithPasswordAndSystem(secondId, "a".toCharArray(), "confirm")
        ).encryption
        assertIs<Encryption.Encrypted>(vault.encrypt(prep2)).recoveryKey.wipe()
        assertTrue(vault.lock(secondId))
        assertEquals(SystemVaultAnswer.Done, vault.removeEncryptionWithSystem(secondId, "confirm"))
        assertFalse(checkNotNull(database.sealedDao().container(secondId)).isEncrypted)
    }

    @Test
    fun recoveryKeyCanSetBothPasswordAndSystemUnlock() = runBlocking<Unit> {
        val containerId = repository.createContainer("SecoursMixte")
        repository.createNote(NotePlace.Container(containerId), "Note", "Texte", kotlin.uuid.Uuid.random().toString(), false)
        val encrypted = assertIs<Encryption.Encrypted>(vault.encrypt(containerId, "ancien".toCharArray()))
        val recovery = encrypted.recoveryKey
        val uuid = checkNotNull(database.sealedDao().container(containerId)).uuid

        assertTrue(vault.lock(containerId))
        val (answer, _) = vault.unlockWithRecoveryKeyAndPasswordWithSystem(containerId, recovery, "ok".toCharArray(), "confirm")
        recovery.wipe()
        assertEquals(SystemVaultAnswer.Done, answer)
        assertTrue(vault.isOpen(uuid))
        assertTrue(vault.hasSystemUnlock(uuid))
        assertFalse(vault.isSystemOnly(uuid))

        assertTrue(vault.lock(containerId))
        assertEquals(SystemVaultAnswer.Done, vault.unlockWithSystem(containerId, "unlock"))
        assertTrue(vault.lock(containerId))
        assertEquals(VaultAnswer.Done, vault.unlock(containerId, "ok".toCharArray()))
        assertTrue(vault.isOpen(uuid))
    }
}
