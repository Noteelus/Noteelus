package com.melanoxy.noteelus.data.cipher

import com.melanoxy.noteelus.data.lock.LOCK_ITERATIONS

// The cipher of encrypted containers (docs/design/encrypted-containers.md, §2 and §3): sealed
// pieces for heads and bodies, sealed files for attachments, the key file and its recovery key.
// It logs nothing. Its refusals are typed results; what it throws is a programming error (a wiped
// key, a text that is not a uuid) and its message holds no text and no key. Passwords come in as
// char arrays, which it never keeps: the caller wipes them. The derivation of a password is slow on
// purpose (about half a second on a phone), so the calls that take one run off the main thread
class ContainerCipher internal constructor(private val suite: CipherSuite) {

    private val keyFiles = KeyFiles(suite)

    // ---- Pieces: a note's head and body, a folder's head ----

    fun seal(key: ContainerKey, kind: PieceKind, itemUuid: String, plain: ByteArray): ByteArray {
        val associatedData = pieceAssociatedData(key.containerUuid, kind.label, canonicalUuid(itemUuid))
        return key.withBytes { sealPiece(suite, it, associatedData, plain) }
    }

    // A key wiped while it opens throws, rather than calling the piece damaged
    fun open(key: ContainerKey, kind: PieceKind, itemUuid: String, sealed: ByteArray): PieceOpening {
        val associatedData = pieceAssociatedData(key.containerUuid, kind.label, canonicalUuid(itemUuid))
        return key.withBytes { openPiece(suite, it, associatedData, sealed) }
    }

    // ---- Files: an attachment, streamed chunk by chunk ----

    fun sealFile(key: ContainerKey, fileUuid: String, from: ByteSource, to: ByteSink) =
        sealFileStream(suite, key, fileBinding(key, fileUuid), from, to)

    // On a refusal, what was written to the sink must be thrown away (FileOpening)
    fun openFile(key: ContainerKey, fileUuid: String, from: ByteSource, to: ByteSink): FileOpening =
        openFileStream(suite, key, fileBinding(key, fileUuid), from, to)

    // ---- The key file ----

    // A new random key for the container, its key file wrapped by the password and by a new recovery
    // key, which is shown once
    fun newKey(containerUuid: String, password: CharArray, nowMillis: Long, iterations: Int = LOCK_ITERATIONS): NewContainerKey =
        keyFiles.make(containerUuid, password, nowMillis, iterations)

    fun openKeyFile(keyFile: String, containerUuid: String, password: CharArray): KeyFileOpening =
        keyFiles.open(keyFile, containerUuid, password)

    fun openKeyFile(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey): KeyFileOpening =
        keyFiles.open(keyFile, containerUuid, recoveryKey)

    // Also how a later version raises the cost: the same password, more iterations
    fun changePassword(keyFile: String, containerUuid: String, current: CharArray, newPassword: CharArray, nowMillis: Long, iterations: Int = LOCK_ITERATIONS): KeyFileChange =
        keyFiles.changePassword(keyFile, containerUuid, current, newPassword, nowMillis, iterations)

    fun resetPassword(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey, newPassword: CharArray, nowMillis: Long, iterations: Int = LOCK_ITERATIONS): KeyFileChange =
        keyFiles.resetPassword(keyFile, containerUuid, recoveryKey, newPassword, nowMillis, iterations)

    // Whole, damaged or newer, with no password: which of two key files is the later
    fun keyFileFacts(keyFile: String): KeyFileFacts = keyFiles.facts(keyFile)

    private fun fileBinding(key: ContainerKey, fileUuid: String) =
        pieceAssociatedData(key.containerUuid, PieceKind.File.label, canonicalUuid(fileUuid))

    override fun toString() = "ContainerCipher"

    companion object {
        // This system's cipher, or why there is none. Asked before anything else, so that a system
        // without it never reaches a primitive it does not have
        fun onThisSystem(): CipherAvailability =
            platformCipherSuite()?.let { CipherAvailability.Available(ContainerCipher(it)) } ?: CipherAvailability.NotOnThisSystem
    }
}

sealed interface CipherAvailability {
    class Available(val cipher: ContainerCipher) : CipherAvailability

    // iOS: « Les conteneurs chiffrés ne s'ouvrent pas encore sur cet appareil. »
    data object NotOnThisSystem : CipherAvailability
}
