package com.melanoxy.noteelus.ui.components.items.vault

import com.melanoxy.noteelus.data.drive.DriveSync
import com.melanoxy.noteelus.data.drive.DriveSyncState
import com.melanoxy.noteelus.data.drive.TakenOutElsewhere
import com.melanoxy.noteelus.data.cipher.RecoveryKey
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.lock.SystemAnswer
import com.melanoxy.noteelus.data.services.AutoBackup
import com.melanoxy.noteelus.data.services.FileSaver
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.localOffsetAt
import com.melanoxy.noteelus.data.vault.ContainerVault
import com.melanoxy.noteelus.data.vault.Encryption
import com.melanoxy.noteelus.data.vault.ExitPass
import com.melanoxy.noteelus.data.vault.ExitScope
import com.melanoxy.noteelus.data.vault.FileRecoveryResult
import com.melanoxy.noteelus.data.vault.KeychainCreation
import com.melanoxy.noteelus.data.vault.KeychainPreparation
import com.melanoxy.noteelus.data.vault.MergeAnswer
import com.melanoxy.noteelus.data.vault.PreparedKeychainCreation
import com.melanoxy.noteelus.data.vault.SystemKeychainPreparation
import noteelus.composeapp.generated.resources.merge_done
import com.melanoxy.noteelus.data.vault.Preparation
import com.melanoxy.noteelus.data.vault.PreparedEncryption
import com.melanoxy.noteelus.data.vault.SystemClipboard
import com.melanoxy.noteelus.data.vault.SystemExitAnswer
import com.melanoxy.noteelus.data.vault.SystemPreparation
import com.melanoxy.noteelus.data.vault.SystemVaultAnswer
import com.melanoxy.noteelus.data.vault.VaultAnswer
import com.melanoxy.noteelus.ui.components.items.lock.containerReason
import com.melanoxy.noteelus.ui.components.items.lock.methodName
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.change_password_done
import noteelus.composeapp.generated.resources.container_gone
import noteelus.composeapp.generated.resources.container_lock_refused
import noteelus.composeapp.generated.resources.container_system_disabled
import noteelus.composeapp.generated.resources.container_system_enabled
import noteelus.composeapp.generated.resources.decrypt_done
import noteelus.composeapp.generated.resources.encrypt_conflicts_first
import noteelus.composeapp.generated.resources.encrypt_done
import noteelus.composeapp.generated.resources.encrypt_needs_drive
import noteelus.composeapp.generated.resources.encrypt_paused
import noteelus.composeapp.generated.resources.lock_system_not_verified
import noteelus.composeapp.generated.resources.recovery_copied
import noteelus.composeapp.generated.resources.recover_files_done
import noteelus.composeapp.generated.resources.recovery_file_line_1
import noteelus.composeapp.generated.resources.recovery_file_line_2
import noteelus.composeapp.generated.resources.recovery_file_name
import noteelus.composeapp.generated.resources.recovery_saved
import noteelus.composeapp.generated.resources.remove_encryption_conflicts_first
import noteelus.composeapp.generated.resources.remove_encryption_files_not_local
import noteelus.composeapp.generated.resources.unlock_damaged
import noteelus.composeapp.generated.resources.unlock_newer
import noteelus.composeapp.generated.resources.unlock_unavailable
import org.jetbrains.compose.resources.StringResource
import com.melanoxy.noteelus.utils.getString
import kotlin.time.Clock
import kotlin.time.Instant

// The dialog of an encrypted container that is up (docs/design/encrypted-containers.md, §7)
sealed interface ContainerDialog {
    val container: ContainerEntity

    // « Chiffrer « Coffre » »: its three steps in one dialog
    data class Encrypt(override val container: ContainerEntity, val step: EncryptStep) : ContainerDialog

    // « Déverrouiller « Coffre » ». then: what asked for it, done once it is open (a link's chip
    // opens its note)
    data class Unlock(override val container: ContainerEntity, val then: (suspend () -> Unit)? = null) : ContainerDialog

    // « Clé de secours de « Coffre » », from Déverrouiller or from « Mot de passe oublié ? »: the key,
    // then a new password. toChange: the container stays as it is, only its password changes
    data class Recovery(
        override val container: ContainerEntity,
        val toChange: Boolean = false,
        val then: (suspend () -> Unit)? = null,
        // From the exit's question: the pass, once the key opened and the new password is set
        val atTheExit: (suspend (ExitPass) -> Unit)? = null,
        // What the exit's pass is bound to, as the question that led here asked
        val exitScope: com.melanoxy.noteelus.data.vault.ExitScope? = null,
    ) : ContainerDialog

    // « Sortir de « Coffre » ? » with the password of the container left, open or not (the owner's
    // decision of 14 November, data/vault/ExitPass.kt). then: what asked for it, with the pass, once
    // the password opened the container's key file. Annuler: nothing moves
    data class Exit(override val container: ContainerEntity, val question: ExitQuestion, val then: suspend (ExitPass) -> Unit) : ContainerDialog

    // « Fusionner « Coffre » »: a container encrypted on two devices, merged here under the first
    // device's key with its password (the owner's answer of 14 November). isWorking: the re-seal runs
    data class Merge(override val container: ContainerEntity, val isWorking: Boolean = false) : ContainerDialog

    // « Récupérer des fichiers illisibles… »: re-seals unreadable .nfile / .nposter files using
    // archived/Drive historical keys, other open containers, or user-supplied old credentials
    data class RecoverFiles(
        override val container: ContainerEntity,
        val damagedNames: Set<String> = emptySet(),
        val isWorking: Boolean = false,
        val progress: RecoveryProgress? = null,
    ) : ContainerDialog

    data class ChangePassword(override val container: ContainerEntity) : ContainerDialog

    // « Retirer le chiffrement de « Coffre » ? », then its progress while isRemoving
    data class RemoveEncryption(override val container: ContainerEntity, val isRemoving: Boolean = false) : ContainerDialog

    // Atomic creation of a Keychain container ("Trousseau"): password/biometric + recovery key before any DB insert
    data class CreateKeychain(
        val name: String,
        val color: ContainerColor,
        val spaceId: Long?,
        val step: KeychainCreateStep,
        val onCreated: (Long) -> Unit = {},
        override val container: ContainerEntity = ContainerEntity(
            name = name,
            color = color,
            isEncrypted = true,
            isKeychain = true,
            spaceId = spaceId,
        ),
    ) : ContainerDialog
}

sealed interface KeychainCreateStep {
    data object Password : KeychainCreateStep
    data class Refused(val message: StringResource) : KeychainCreateStep
    class Key(val shown: String) : KeychainCreateStep {
        override fun toString() = "Key"
    }
    data object Creating : KeychainCreateStep
}

enum class RecoveryStage {
    ScanningLocal,
    ScanningDrive,
    CheckingDriveKeys,
    DownloadingFromDrive,
    RecoveringFiles,
}

data class RecoveryProgress(
    val stage: RecoveryStage,
    val done: Int? = null,
    val total: Int? = null,
)

// What the exit's question says
sealed interface ExitQuestion {
    // By hand: moved (isCut) or copied, to a plain place (into null) or into another encrypted
    // container. notes: those that leave this container, outOf: those the action carries in all
    // rows: the rows of the paste it is asked for, which the pass is bound to (ExitScope)
    data class ByHand(val isCut: Boolean, val notes: Int, val outOf: Int, val into: ContainerEntity?, val rows: Set<com.melanoxy.noteelus.data.local.domain.model.PastedRow>? = null) : ExitQuestion

    // Taken out on another device, followed here too once the password is typed here. isWhole: the
    // encryption of the whole container was removed there
    data class Elsewhere(val notes: Int, val isWhole: Boolean = false) : ExitQuestion
}

sealed interface EncryptStep {
    // Before the password: Drive's conflicts, and a sync when Drive is signed in
    data class Checking(val isSyncing: Boolean) : EncryptStep

    // Step 1
    data object Password : EncryptStep

    // Asked for nothing more: why it cannot be done, with Annuler alone
    data class Refused(val message: StringResource) : EncryptStep

    // Step 2: the recovery key as it is shown, nothing sealed yet
    class Key(val shown: String) : EncryptStep {
        override fun toString() = "Key"
    }

    // Step 3: the notes being sealed, then the files, counted from the vault
    data object Sealing : EncryptStep
    data object Files : EncryptStep
}

data class RecoveryScanInfo(
    val damagedNames: Set<String>,
    val candidateKeyFiles: List<String>,
)

// What the dialogs of the encrypted containers show and do, one per app: the explorer's menus, the
// Corbeille's lines and a link's chip open the same ones, and what an encryption or its removal does
// runs in the app's scope, past its dialog (K2's review: the recovery key is given once, there)
class ContainerDialogs(
    val vault: ContainerVault,
    private val scope: CoroutineScope,
    private val noteeManager: NoteeManager? = null,
    private val driveSync: () -> DriveSync? = { null },
    private val autoBackup: () -> AutoBackup? = { null },
    val clipboard: SystemClipboard? = null,
    val printer: RecoveryKeyPrinter? = null,
    private val fileSaver: () -> FileSaver? = { null },
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    // How long the recovery key stays in the clipboard after Copier
    private val clipboardMillis: Long = 2 * 60_000L,
) {
    private val dialogFlow = MutableStateFlow<ContainerDialog?>(null)
    val dialog: StateFlow<ContainerDialog?> = dialogFlow.asStateFlow()

    // Whether the recovery key is on the screen: the window is then kept out of Recents and of
    // screenshots, as while a container is open (the container is still plain at that step)
    val showsARecoveryKey: Flow<Boolean> = dialogFlow.map {
        (it is ContainerDialog.Encrypt && it.step is EncryptStep.Key) ||
            (it is ContainerDialog.CreateKeychain && it.step is KeychainCreateStep.Key)
    }.distinctUntilChanged()

    // The key made at step 1, until Continuer hands it to the vault or Annuler wipes it
    private val prepared = MutableStateFlow<PreparedEncryption?>(null)
    private val preparedKeychain = MutableStateFlow<PreparedKeychainCreation?>(null)
    private var deletesTheBackups = false

    init {
        // A lock that could not save the open note, whoever asked for it: said, the container open
        scope.launch {
            vault.lockRefused.collect { container -> say(Res.string.container_lock_refused, container.name) }
        }
    }

    fun nowMillis(): Long = now()

    // ---- OPENING THEM ----

    fun unlock(container: ContainerEntity, then: (suspend () -> Unit)? = null) {
        if (vault.isOpen(container.uuid)) {
            then?.let { scope.launch { it() } }
            return
        }
        show(ContainerDialog.Unlock(container, then))
    }

    fun changePassword(container: ContainerEntity) = show(ContainerDialog.ChangePassword(container))

    fun removeEncryption(container: ContainerEntity) = show(ContainerDialog.RemoveEncryption(container))

    fun useRecoveryKey(
        container: ContainerEntity, toChange: Boolean, then: (suspend () -> Unit)? = null, atTheExit: (suspend (ExitPass) -> Unit)? = null,
        exitScope: com.melanoxy.noteelus.data.vault.ExitScope? = null,
    ) = show(ContainerDialog.Recovery(container, toChange, then, atTheExit, exitScope))

    // The exit's question: asked whether the container is open or not, as the owner decided
    fun askToLeave(container: ContainerEntity, question: ExitQuestion, then: suspend (ExitPass) -> Unit) =
        show(ContainerDialog.Exit(container, question, then))

    // « Sortir aussi ici… » of Réglages: the same question, for what another device took out of the
    // container; its pass is spent by Drive, which follows the move out at the sync it starts
    fun followOutHere(taken: TakenOutElsewhere) =
        askToLeave(taken.container, ExitQuestion.Elsewhere(taken.notes, taken.isWhole)) { pass -> driveSync()?.followOut(taken, pass) }

    // « Fusionner… » of Réglages, by the container's name as its line says it
    fun mergeByName(name: String) {
        scope.launch { vault.encryptedContainers().firstOrNull { it.name == name }?.let { show(ContainerDialog.Merge(it)) } }
    }

    // The merge itself, in the app's scope: its progress shows while it runs, a wrong password brings
    // the dialog back with what to say, Done closes it and says so
    suspend fun merge(container: ContainerEntity, thisPassword: CharArray?, otherPassword: CharArray?, otherRecovery: com.melanoxy.noteelus.data.cipher.RecoveryKey?): MergeAnswer {
        val drive = driveSync() ?: return MergeAnswer.Refused(VaultAnswer.Unavailable)
        setMerging(container, true)
        val answer = inTheAppsScope { drive.merge(container.uuid, thisPassword, otherPassword, otherRecovery) }
        if (answer == MergeAnswer.Done) {
            dialogFlow.update { shown -> if (shown is ContainerDialog.Merge && shown.container.id == container.id) null else shown }
            say(Res.string.merge_done, container.name)
        } else {
            setMerging(container, false)
        }
        return answer
    }

    private fun setMerging(container: ContainerEntity, isWorking: Boolean) = dialogFlow.update { shown ->
        if (shown is ContainerDialog.Merge && shown.container.id == container.id) shown.copy(isWorking = isWorking) else shown
    }

    fun recoverFiles(container: ContainerEntity) {
        val known = vault.damagedFiles.value[container.uuid].orEmpty()
        show(ContainerDialog.RecoverFiles(container, damagedNames = known))
    }

    fun recoverFilesByUuid(containerUuid: String, damagedName: String? = null) {
        scope.launch {
            val container = vault.encryptedContainers().firstOrNull { it.uuid == containerUuid } ?: return@launch
            val combined = vault.damagedFiles.value[containerUuid].orEmpty() + listOfNotNull(damagedName)
            val current = dialogFlow.value
            if (current is ContainerDialog.RecoverFiles && current.container.id == container.id) {
                dialogFlow.value = current.copy(damagedNames = current.damagedNames + combined)
            } else {
                show(ContainerDialog.RecoverFiles(container, damagedNames = combined))
            }
        }
    }

    private fun setRecovering(
        container: ContainerEntity,
        isWorking: Boolean,
        damagedNames: Set<String>? = null,
        progress: RecoveryProgress? = null,
    ) = dialogFlow.update { shown ->
        if (shown is ContainerDialog.RecoverFiles && shown.container.id == container.id) {
            shown.copy(
                isWorking = isWorking,
                damagedNames = damagedNames ?: shown.damagedNames,
                progress = if (isWorking) progress ?: shown.progress else null,
            )
        } else {
            shown
        }
    }

    suspend fun prepareRecoveryScan(
        containerUuid: String,
        knownDamaged: Set<String>,
        onProgress: (RecoveryProgress) -> Unit = {},
    ): RecoveryScanInfo =
        inTheAppsScope {
            val sync = driveSync()
            onProgress(RecoveryProgress(RecoveryStage.ScanningLocal))
            val localScanned = vault.scanDamagedFiles(containerUuid) { done, total ->
                onProgress(RecoveryProgress(RecoveryStage.ScanningLocal, done, total))
            }
            var repairedRemote = 0
            val remoteScanned = if (sync != null) {
                onProgress(RecoveryProgress(RecoveryStage.ScanningDrive))
                sync.probeRemoteDamagedSealedFiles(
                    containerUuid = containerUuid,
                    onProgress = { done, total ->
                        onProgress(RecoveryProgress(RecoveryStage.ScanningDrive, done, total))
                    },
                    onRemoteRepaired = { count -> repairedRemote += count },
                )
            } else {
                emptySet()
            }
            if (repairedRemote > 0) {
                say(Res.string.recover_files_done, repairedRemote)
            }
            val combined = knownDamaged + localScanned + remoteScanned
            val remoteKeys = if (sync != null) {
                onProgress(RecoveryProgress(RecoveryStage.CheckingDriveKeys))
                sync.fetchCandidateKeyFiles(containerUuid)
            } else {
                emptyList()
            }
            val keys = (vault.archivedKeyFilesOf(containerUuid) + remoteKeys).distinct()
            RecoveryScanInfo(damagedNames = combined, candidateKeyFiles = keys)
        }

    suspend fun runRecovery(
        container: ContainerEntity,
        passwords: List<CharArray>,
        recoveryKeys: List<RecoveryKey>,
        extraKeyFiles: List<String>,
        tryOtherOpenContainers: Boolean = true,
    ): FileRecoveryResult {
        setRecovering(container, isWorking = true, progress = RecoveryProgress(RecoveryStage.RecoveringFiles))
        val result = try {
            inTheAppsScope {
                val sync = driveSync()
                val toFetch = vault.damagedFiles.value[container.uuid].orEmpty() +
                    (dialogFlow.value as? ContainerDialog.RecoverFiles)?.damagedNames.orEmpty()
                if (toFetch.isNotEmpty() && sync != null) {
                    setRecovering(container, isWorking = true, progress = RecoveryProgress(RecoveryStage.DownloadingFromDrive))
                    sync.downloadSealedFilesForRecovery(container.uuid, toFetch) { done, total ->
                        setRecovering(
                            container,
                            isWorking = true,
                            progress = RecoveryProgress(RecoveryStage.DownloadingFromDrive, done, total),
                        )
                    }
                }
                setRecovering(container, isWorking = true, progress = RecoveryProgress(RecoveryStage.RecoveringFiles))
                vault.recoverDamagedFiles(
                    containerId = container.id,
                    passwords = passwords,
                    recoveryKeys = recoveryKeys,
                    extraKeyFiles = extraKeyFiles,
                    tryOtherOpenContainers = tryOtherOpenContainers,
                ) { done, total ->
                    setRecovering(
                        container,
                        isWorking = true,
                        progress = RecoveryProgress(RecoveryStage.RecoveringFiles, done, total),
                    )
                }
            }
        } finally {
            passwords.forEach { it.fill('\u0000') }
            recoveryKeys.forEach { it.wipe() }
        }
        val remaining = vault.damagedFiles.value[container.uuid].orEmpty()
        if (result.recovered > 0) {
            scope.launch { driveSync()?.syncNow() }
        }
        if (result.recovered > 0 && result.remainingDamaged == 0) {
            dialogFlow.update { shown ->
                if (shown is ContainerDialog.RecoverFiles && shown.container.id == container.id) null else shown
            }
            say(Res.string.recover_files_done, result.recovered)
        } else {
            setRecovering(container, isWorking = false, damagedNames = remaining)
        }
        return result
    }

    // The exit's question answered: closed, and what asked for it goes on with the pass
    fun leaveWith(dialog: ContainerDialog, then: suspend (ExitPass) -> Unit, pass: ExitPass) {
        dialogFlow.update { shown -> if (shown == dialog) null else shown }
        scope.launch { then(pass) }
    }

    // Before step 1: refused at once on a system without the cipher, with a Drive conflict of it, or
    // when Drive is signed in and a sync does not succeed (§5: Drive must hold nothing newer in clear)
    fun encrypt(container: ContainerEntity) {
        if (!vault.isAvailable) return show(ContainerDialog.Encrypt(container, EncryptStep.Refused(Res.string.unlock_unavailable)))
        val drive = driveSync()?.takeIf { it.state.value !is DriveSyncState.Off }
        show(ContainerDialog.Encrypt(container, EncryptStep.Checking(isSyncing = drive != null)))
        scope.launch {
            val step = when {
                vault.hasDriveConflicts(container.id) -> EncryptStep.Refused(Res.string.encrypt_conflicts_first)
                drive == null -> EncryptStep.Password
                else -> {
                    drive.syncNow()
                    when {
                        drive.state.value !is DriveSyncState.Synced -> EncryptStep.Refused(Res.string.encrypt_needs_drive)
                        vault.hasDriveConflicts(container.id) -> EncryptStep.Refused(Res.string.encrypt_conflicts_first)
                        else -> EncryptStep.Password
                    }
                }
            }
            dialogFlow.update { shown ->
                if (shown is ContainerDialog.Encrypt && shown.container.id == container.id && shown.step is EncryptStep.Checking) shown.copy(step = step) else shown
            }
        }
    }

    // « Reprendre le chiffrement (12 fichiers) »: the files' job again, its progress shown
    fun resumeEncryption(container: ContainerEntity) {
        show(ContainerDialog.Encrypt(container, EncryptStep.Files))
        scope.launch {
            vault.resumeFiles(container.id)
            waitForTheFiles(container)
        }
    }

    // « Verrouiller ». A lock that cannot save its note is said by the vault's lockRefused
    fun lock(container: ContainerEntity) {
        scope.launch { vault.lock(container.id) }
    }

    internal fun show(dialog: ContainerDialog) {
        prepared.getAndUpdate { null }?.discard()
        preparedKeychain.getAndUpdate { null }?.discard()
        dialogFlow.value = dialog
    }

    fun startCreateKeychain(
        name: String,
        color: ContainerColor,
        spaceId: Long?,
        onCreated: (Long) -> Unit = {},
    ) {
        if (!vault.isAvailable) {
            return show(ContainerDialog.CreateKeychain(name, color, spaceId, KeychainCreateStep.Refused(Res.string.unlock_unavailable), onCreated))
        }
        show(ContainerDialog.CreateKeychain(name, color, spaceId, KeychainCreateStep.Password, onCreated))
    }

    suspend fun prepareKeychain(dialog: ContainerDialog.CreateKeychain, password: CharArray) {
        val asking = dialogFlow.value
        when (val prep = inTheAppsScope { vault.prepareKeychainCreation(dialog.name, dialog.color, dialog.spaceId, password) }) {
            is KeychainPreparation.Prepared -> applyPreparedKeychain(asking, dialog, prep.creation)
            is KeychainPreparation.Refused -> setKeychainStep(dialog, KeychainCreateStep.Refused(messageOf(prep.answer) ?: Res.string.unlock_unavailable))
        }
    }

    suspend fun prepareKeychainWithPasswordAndSystem(
        dialog: ContainerDialog.CreateKeychain,
        password: CharArray,
        reason: String,
    ): SystemAnswer {
        val asking = dialogFlow.value
        return when (val prep = inTheAppsScope { vault.prepareKeychainCreationWithPasswordAndSystem(dialog.name, dialog.color, dialog.spaceId, password, reason) }) {
            is SystemKeychainPreparation.Prepared -> {
                applyPreparedKeychain(asking, dialog, prep.creation)
                SystemAnswer.Verified
            }
            is SystemKeychainPreparation.NotVerified -> prep.answer
            is SystemKeychainPreparation.Refused -> {
                setKeychainStep(dialog, KeychainCreateStep.Refused(messageOf(prep.answer) ?: Res.string.unlock_unavailable))
                SystemAnswer.Unavailable
            }
        }
    }

    private fun applyPreparedKeychain(
        asking: ContainerDialog?,
        dialog: ContainerDialog.CreateKeychain,
        made: PreparedKeychainCreation,
    ) {
        val chars = made.recoveryKey.formatted()
        val shown = chars.concatToString()
        chars.fill(' ')
        val stillAsked = dialogFlow.value.let { it === asking && it is ContainerDialog.CreateKeychain && it.step == KeychainCreateStep.Password }
        if (!stillAsked) return made.discard()
        preparedKeychain.getAndUpdate { made }?.discard()
        setKeychainStep(dialog, KeychainCreateStep.Key(shown))
    }

    fun confirmKeychainCreation(dialog: ContainerDialog.CreateKeychain) {
        val made = preparedKeychain.getAndUpdate { null } ?: return
        setKeychainStep(dialog, KeychainCreateStep.Creating)
        scope.launch {
            when (val res = inTheAppsScope { vault.commitKeychainCreation(made) }) {
                is KeychainCreation.Created -> {
                    res.recoveryKey.wipe()
                    dialogFlow.update { shown -> if (shown is ContainerDialog.CreateKeychain && shown.name == dialog.name) null else shown }
                    say(Res.string.encrypt_done, dialog.name)
                    dialog.onCreated(res.containerId)
                }
                is KeychainCreation.Refused -> {
                    setKeychainStep(dialog, KeychainCreateStep.Refused(messageOf(res.answer) ?: Res.string.unlock_unavailable))
                }
            }
        }
    }

    private fun setKeychainStep(dialog: ContainerDialog.CreateKeychain, step: KeychainCreateStep) {
        dialogFlow.update { shown ->
            if (shown is ContainerDialog.CreateKeychain && shown.name == dialog.name && shown.color == dialog.color) {
                shown.copy(step = step)
            } else shown
        }
    }

    // Annuler, Esc, a click beside it. Nothing stops the sealing of the notes once it started; the
    // files go on behind a dialog closed, and their end is still said
    fun dismiss() {
        val shown = dialogFlow.value
        if (shown is ContainerDialog.Encrypt && shown.step == EncryptStep.Sealing) return
        if (shown is ContainerDialog.CreateKeychain && shown.step == KeychainCreateStep.Creating) return
        if (shown is ContainerDialog.RemoveEncryption && shown.isRemoving) return
        if (shown is ContainerDialog.Merge && shown.isWorking) return
        if (shown is ContainerDialog.RecoverFiles && shown.isWorking) return
        prepared.getAndUpdate { null }?.discard()
        preparedKeychain.getAndUpdate { null }?.discard()
        dialogFlow.value = null
    }

    // The dialogs leave the screen with what shows them (the app lock): a key made and not given yet
    // is wiped, and nothing stays to come back over the lock
    fun leave() {
        prepared.getAndUpdate { null }?.discard()
        preparedKeychain.getAndUpdate { null }?.discard()
        val shown = dialogFlow.value
        val isWorking = (shown is ContainerDialog.Encrypt && (shown.step == EncryptStep.Sealing || shown.step == EncryptStep.Files)) ||
            (shown is ContainerDialog.CreateKeychain && shown.step == KeychainCreateStep.Creating) ||
            (shown is ContainerDialog.RemoveEncryption && shown.isRemoving) ||
            (shown is ContainerDialog.Merge && shown.isWorking) ||
            (shown is ContainerDialog.RecoverFiles && shown.isWorking)
        if (!isWorking) dialogFlow.value = null
    }

    fun close() {
        dialogFlow.value = null
    }

    // ---- WHAT THEY ASK THE VAULT ----

    // In the app's scope, so that a call the vault started finishes whatever happens to the dialog:
    // a key opened is never left unwiped by a dialog closed during its derivation
    suspend fun <T> inTheAppsScope(block: suspend () -> T): T = scope.async { block() }.await()

    // Step 1's Continuer: the key is made, nothing is sealed. Its recovery key goes to step 2. The
    // password is the caller's to wipe
    suspend fun prepare(container: ContainerEntity, password: CharArray, deleteBackups: Boolean) {
        val asking = dialogFlow.value
        when (val preparation = inTheAppsScope { vault.prepareEncryption(container.id, password) }) {
            is Preparation.Prepared -> applyPreparedEncryption(asking, container, preparation.encryption, deleteBackups)
            is Preparation.Refused -> refuse(container, preparation.answer)
        }
    }

    // Step 1 using both a user password and OS biometric/system unlock
    suspend fun prepareWithPasswordAndSystem(container: ContainerEntity, password: CharArray, reason: String, deleteBackups: Boolean): SystemAnswer {
        val asking = dialogFlow.value
        val preparation = inTheAppsScope { vault.prepareEncryptionWithPasswordAndSystem(container.id, password, reason) }
        return applySystemPreparation(asking, container, preparation, deleteBackups)
    }

    private suspend fun applySystemPreparation(
        asking: ContainerDialog?,
        container: ContainerEntity,
        preparation: SystemPreparation,
        deleteBackups: Boolean,
    ): SystemAnswer = when (preparation) {
        is SystemPreparation.Prepared -> {
            applyPreparedEncryption(asking, container, preparation.encryption, deleteBackups)
            SystemAnswer.Verified
        }
        is SystemPreparation.NotVerified -> preparation.answer
        is SystemPreparation.Refused -> {
            refuse(container, preparation.answer)
            SystemAnswer.Unavailable
        }
    }

    private fun applyPreparedEncryption(
        asking: ContainerDialog?,
        container: ContainerEntity,
        made: PreparedEncryption,
        deleteBackups: Boolean,
    ) {
        val chars = made.recoveryKey.formatted()
        val shown = chars.concatToString()
        chars.fill(' ')
        val isStillAsked = dialogFlow.value.let { it === asking && it is ContainerDialog.Encrypt && it.container.id == container.id && it.step == EncryptStep.Password }
        if (!isStillAsked) return made.discard()
        prepared.getAndUpdate { made }?.discard()
        deletesTheBackups = deleteBackups
        setStep(container, EncryptStep.Key(shown))
    }

    fun enableSystemUnlock(container: ContainerEntity) {
        val kind = vault.systemKind() ?: return
        scope.launch {
            val reason = getString(kind.containerReason(isConfirm = true), container.name)
            val answer = inTheAppsScope { vault.enableSystemUnlock(container.id, reason) }
            val method = getString(kind.methodName)
            if (answer == SystemAnswer.Verified) say(Res.string.container_system_enabled, method, container.name)
            else say(Res.string.lock_system_not_verified)
        }
    }

    fun disableSystemUnlock(container: ContainerEntity) {
        val kind = vault.systemKind()
        vault.disableSystemUnlock(container.uuid)
        if (kind != null) {
            scope.launch {
                val method = getString(kind.methodName)
                say(Res.string.container_system_disabled, method, container.name)
            }
        }
    }

    suspend fun unlockWithSystem(container: ContainerEntity, reason: String): SystemVaultAnswer =
        inTheAppsScope { vault.unlockWithSystem(container.id, reason) }

    suspend fun passToLeaveWithSystem(container: ContainerEntity, reason: String, scope: ExitScope?): SystemExitAnswer =
        inTheAppsScope { vault.passToLeaveWithSystem(container.id, reason, scope) }

    suspend fun unlockWithRecoveryKeyAndPasswordWithSystem(
        container: ContainerEntity,
        recoveryKey: RecoveryKey,
        newPassword: CharArray,
        reason: String,
        toChange: Boolean,
        atTheExit: Boolean,
        exitScope: ExitScope?,
    ): Pair<SystemVaultAnswer, ExitPass?> =
        inTheAppsScope { vault.unlockWithRecoveryKeyAndPasswordWithSystem(container.id, recoveryKey, newPassword, reason, toChange, atTheExit, exitScope) }

    // Step 2's Continuer, once the box is ticked: the container is sealed with the key shown
    fun confirmEncryption(container: ContainerEntity) {
        val made = prepared.getAndUpdate { null } ?: return
        setStep(container, EncryptStep.Sealing)
        val deleteBackups = deletesTheBackups
        scope.launch {
            when (val encryption = vault.encrypt(made)) {
                is Encryption.Encrypted -> {
                    // Shown already at step 2: the caller's to wipe once given (K2)
                    encryption.recoveryKey.wipe()
                    if (deleteBackups) runCatching { autoBackup()?.deleteEveryBackup() }
                    setStep(container, EncryptStep.Files)
                    waitForTheFiles(container)
                }
                is Encryption.Refused -> refuse(container, encryption.answer)
            }
        }
    }

    // Step 3 until the files are sealed, or « Arrêter »: then the dialog closes and says which
    private suspend fun waitForTheFiles(container: ContainerEntity) {
        vault.filesDone(container.uuid)
        // Stopped by Arrêter, or by a lock (the app lock, the time away), which stops the job too
        val isPaused = container.uuid in vault.state.value.filesPaused || !vault.isOpen(container.uuid)
        dialogFlow.update { shown -> if (shown is ContainerDialog.Encrypt && shown.container.id == container.id) null else shown }
        if (isPaused) say(Res.string.encrypt_paused) else say(Res.string.encrypt_done, container.name)
    }

    fun stopTheFiles(container: ContainerEntity) = vault.stopFiles(container.uuid)

    private suspend fun refuse(container: ContainerEntity, answer: VaultAnswer) {
        val message = when (answer) {
            VaultAnswer.ConflictsFirst -> Res.string.encrypt_conflicts_first
            VaultAnswer.Unavailable -> Res.string.unlock_unavailable
            else -> {
                dialogFlow.update { shown -> if (shown?.container?.id == container.id) null else shown }
                return say(Res.string.container_gone)
            }
        }
        setStep(container, EncryptStep.Refused(message))
    }

    private fun setStep(container: ContainerEntity, step: EncryptStep) {
        dialogFlow.update { shown ->
            if (shown is ContainerDialog.Encrypt && shown.container.id == container.id) shown.copy(step = step) else shown
        }
    }

    // « Retirer le chiffrement »: the progress shows while it runs; a wrong password brings the
    // question back with what to say
    suspend fun removeEncryption(container: ContainerEntity, password: CharArray): VaultAnswer {
        dialogFlow.value = ContainerDialog.RemoveEncryption(container, isRemoving = true)
        var succeeded = false
        return try {
            val answer = inTheAppsScope {
                var res = vault.removeEncryption(container.id, password)
                if (res == VaultAnswer.FilesNotLocal && driveSync()?.downloadSealedContainerFiles(container.uuid) == true) {
                    res = vault.removeEncryption(container.id, password)
                }
                res
            }
            if (answer == VaultAnswer.Done) {
                succeeded = true
                dialogFlow.update { shown -> if (shown?.container?.id == container.id) null else shown }
                say(Res.string.decrypt_done, container.name)
            }
            answer
        } finally {
            if (!succeeded) {
                dialogFlow.update { shown -> if (shown is ContainerDialog.RemoveEncryption && shown.container.id == container.id) shown.copy(isRemoving = false) else shown }
            }
        }
    }

    suspend fun removeEncryptionWithSystem(container: ContainerEntity, reason: String): SystemVaultAnswer {
        var succeeded = false
        return try {
            val answer = inTheAppsScope {
                if (vault.hasOnlineOnlyFiles(container.uuid)) {
                    dialogFlow.update { shown ->
                        if (shown is ContainerDialog.RemoveEncryption && shown.container.id == container.id) shown.copy(isRemoving = true) else shown
                    }
                    driveSync()?.downloadSealedContainerFiles(container.uuid)
                }
                vault.removeEncryptionWithSystem(container.id, reason) {
                    dialogFlow.update { shown ->
                        if (shown is ContainerDialog.RemoveEncryption && shown.container.id == container.id) shown.copy(isRemoving = true) else shown
                    }
                }
            }
            if (answer == SystemVaultAnswer.Done) {
                succeeded = true
                dialogFlow.update { shown -> if (shown?.container?.id == container.id) null else shown }
                say(Res.string.decrypt_done, container.name)
            }
            answer
        } finally {
            if (!succeeded) {
                dialogFlow.update { shown -> if (shown is ContainerDialog.RemoveEncryption && shown.container.id == container.id) shown.copy(isRemoving = false) else shown }
            }
        }
    }

    suspend fun removeEncryptionWithRecoveryKey(container: ContainerEntity, recoveryKey: RecoveryKey): VaultAnswer {
        dialogFlow.value = ContainerDialog.RemoveEncryption(container, isRemoving = true)
        var succeeded = false
        return try {
            val answer = inTheAppsScope {
                var res = vault.removeEncryptionWithRecoveryKey(container.id, recoveryKey)
                if (res == VaultAnswer.FilesNotLocal && driveSync()?.downloadSealedContainerFiles(container.uuid) == true) {
                    res = vault.removeEncryptionWithRecoveryKey(container.id, recoveryKey)
                }
                res
            }
            if (answer == VaultAnswer.Done) {
                succeeded = true
                dialogFlow.update { shown -> if (shown?.container?.id == container.id) null else shown }
                say(Res.string.decrypt_done, container.name)
            }
            answer
        } finally {
            if (!succeeded) {
                dialogFlow.update { shown -> if (shown is ContainerDialog.RemoveEncryption && shown.container.id == container.id) shown.copy(isRemoving = false) else shown }
            }
        }
    }

    // What an answer says, the waits apart: those count down in the dialog
    fun messageOf(answer: VaultAnswer): StringResource? = when (answer) {
        VaultAnswer.KeyFileDamaged -> Res.string.unlock_damaged
        VaultAnswer.NewerFormat -> Res.string.unlock_newer
        VaultAnswer.Unavailable -> Res.string.unlock_unavailable
        VaultAnswer.FilesNotLocal -> Res.string.remove_encryption_files_not_local
        VaultAnswer.ConflictsFirst -> Res.string.remove_encryption_conflicts_first
        else -> null
    }

    // The dialog's job done: closed, and what asked for it goes on
    fun finish(dialog: ContainerDialog, then: (suspend () -> Unit)?, message: StringResource? = null) {
        dialogFlow.update { shown -> if (shown == dialog) null else shown }
        scope.launch {
            message?.let { say(it) }
            then?.invoke()
        }
    }

    fun passwordChanged(dialog: ContainerDialog) = finish(dialog, null, Res.string.change_password_done)

    // ---- THE RECOVERY KEY OF STEP 2 ----

    // Copier: emptied after two minutes if it still holds the key, never what was copied since (a
    // text, a picture). A phone in the background does not let the app read it: the look is made
    // again every half minute until it can, an hour at most
    fun copyRecoveryKey(shown: String) {
        val clipboard = clipboard ?: return
        runCatching { clipboard.copy(shown) }
        scope.launch {
            say(Res.string.recovery_copied)
            delay(clipboardMillis)
            repeat(CLIPBOARD_TRIES) {
                val now = runCatching { clipboard.text() }.getOrNull()
                when {
                    now == shown -> {
                        runCatching { clipboard.clear() }
                        return@launch
                    }
                    now != null || !clipboard.isReadOnlyInFront -> return@launch
                    else -> delay(30_000)
                }
            }
        }
    }

    // Enregistrer…: a .txt through the save dialog, with the key, the container's name, the date and
    // two lines that say what it is. Never the password
    suspend fun saveRecoveryKey(container: ContainerEntity, shown: String) {
        val saver = fileSaver() ?: return
        val text = recoveryKeyLines(container, shown).joinToString("\n", postfix = "\n")
        if (saver.saveFile(text.encodeToByteArray(), getString(Res.string.recovery_file_name, container.name), "txt")) say(Res.string.recovery_saved)
    }

    // Imprimer…: the system's print dialog, one page, no file
    suspend fun printRecoveryKey(container: ContainerEntity, shown: String) {
        val printer = printer ?: return
        printer.print(getString(Res.string.recovery_file_name, container.name), recoveryKeyLines(container, shown))
    }

    suspend fun recoveryKeyLines(container: ContainerEntity, shown: String): List<String> {
        val at = Instant.fromEpochMilliseconds(now())
        val date = (at + localOffsetAt(at)).toString().substring(0, 10)
        return listOf(
            getString(Res.string.recovery_file_line_1, container.name, date),
            getString(Res.string.recovery_file_line_2),
            "",
            shown,
        )
    }

    private suspend fun say(message: StringResource, vararg args: Any) {
        val manager = noteeManager ?: return
        manager.triggerNoteeSnackBar(NativeText.StringText(getString(message, *args)))
    }
}

// Half a minute apart: an hour
private const val CLIPBOARD_TRIES = 120

// The system's print dialog with one page of these lines, the last one in a fixed-width font: the
// Mac and Windows through Java's PrinterJob, Android through its PrintManager. false when it could
// not be shown
interface RecoveryKeyPrinter {
    suspend fun print(jobName: String, lines: List<String>): Boolean
}
