package com.melanoxy.noteelus.data.cipher

import com.melanoxy.noteelus.data.lock.LOCK_ITERATIONS

// The cipher of encrypted containers (docs/design/encrypted-containers.md, §2 and §3): sealed
// pieces for heads and bodies, sealed files for attachments, the key file and its recovery key.
// It logs nothing. Its refusals are typed results; what it throws is a programming error (a wiped
// key, a text that is not a uuid, an empty new password) and its message holds no text and no key.
// Passwords come in as char arrays, which it never keeps: the caller wipes them. The derivation of
// a password is slow on purpose (about half a second on a phone), so the calls that take one run
// off the main thread.
//
// The count of that derivation is not the caller's to choose: the app's cipher, onThisSystem(),
// writes the design's 600 000 and refuses a key file that claims fewer before it derives anything.
// Only a test builds a cipher with a small count
class ContainerCipher internal constructor(
    private val suite: CipherSuite,
    iterations: Int = LOCK_ITERATIONS,
    leastIterations: Int = iterations,
) {

    private val keyFiles = KeyFiles(suite, iterations, leastIterations)

    // ---- Pieces: a note's head and body, a folder's head ----

    fun seal(key: ContainerKey, kind: PieceKind, itemUuid: String, plain: ByteArray): ByteArray {
        val associatedData = pieceAssociatedData(key.containerUuid, kind.label, canonicalUuid(itemUuid))
        return key.withBytes { sealPieceOf(suite, it, associatedData, plain) }
    }

    // A key wiped while it opens throws, rather than calling the piece damaged
    fun open(key: ContainerKey, kind: PieceKind, itemUuid: String, sealed: ByteArray): PieceOpening {
        val associatedData = pieceAssociatedData(key.containerUuid, kind.label, canonicalUuid(itemUuid))
        return key.withBytes { openPieceOf(suite, it, associatedData, sealed) }
    }

    // ---- Files: an attachment, streamed chunk by chunk ----

    fun sealFile(key: ContainerKey, fileUuid: String, from: ByteSource, to: ByteSink) =
        sealFileStream(suite, key, fileBinding(key, fileUuid), from, to)

    suspend fun sealFileSuspend(key: ContainerKey, fileUuid: String, from: SuspendByteSource, to: ByteSink) =
        sealFileStreamSuspend(suite, key, fileBinding(key, fileUuid), from, to)

    // Chunks reach the sink before the file's end is checked. Whatever goes wrong, a refusal or an
    // exception, the sink is discarded here, before the caller sees the answer
    fun openFile(key: ContainerKey, fileUuid: String, from: ByteSource, to: OpenedFileSink): FileOpening {
        val binding = fileBinding(key, fileUuid)
        var whole = false
        try {
            val opening = openFileStream(suite, key, binding, from, to)
            whole = opening is FileOpening.Opened
            return opening
        } finally {
            if (!whole) to.discard()
        }
    }

    // A whole file in memory, for a picture: its bytes only once every chunk and the file's end are
    // checked, never the start of a cut file. Not for a video: the file is whole in memory
    fun openFileInMemory(key: ContainerKey, fileUuid: String, from: ByteSource): PieceOpening {
        val memory = MemorySink()
        return when (openFile(key, fileUuid, from, memory)) {
            is FileOpening.Opened -> PieceOpening.Opened(memory.take())
            FileOpening.Damaged -> PieceOpening.Damaged
            FileOpening.NewerFormat -> PieceOpening.NewerFormat
        }
    }

    // Random-access chunk reader, for streaming media without writing a plaintext copy to disk
    fun openFileReader(key: ContainerKey, fileUuid: String, source: RandomAccessByteSource): FileReaderOpening {
        var opening: FileReaderOpening? = null
        return try {
            openFileReaderStream(suite, key, fileBinding(key, fileUuid), source).also { opening = it }
        } finally {
            if (opening !is FileReaderOpening.Opened) runCatching { source.close() }
        }
    }

    // Re-seals a file chunk by chunk from one key to another without holding the whole file in memory.
    fun resealFile(
        fromKey: ContainerKey,
        toKey: ContainerKey,
        fileUuid: String,
        from: ByteSource,
        to: OpenedFileSink,
    ): FileOpening {
        val fromBinding = fileBinding(fromKey, fileUuid)
        val toBinding = fileBinding(toKey, fileUuid)
        var whole = false
        try {
            val opening = resealFileStream(suite, fromKey, fromBinding, toKey, toBinding, from, to)
            whole = opening is FileOpening.Opened
            return opening
        } finally {
            if (!whole) to.discard()
        }
    }

    // ---- The key file ----

    // A new random key for the container, its key file wrapped by the password and by a new recovery
    // key, which is shown once. An empty password is refused
    fun newKey(containerUuid: String, password: CharArray, nowMillis: Long): NewContainerKey =
        keyFiles.make(containerUuid, password, nowMillis)

    suspend fun newKeySuspend(containerUuid: String, password: CharArray, nowMillis: Long): NewContainerKey =
        keyFiles.makeSuspend(containerUuid, password, nowMillis)

    fun openKeyFile(keyFile: String, containerUuid: String, password: CharArray): KeyFileOpening =
        keyFiles.open(keyFile, containerUuid, password)

    suspend fun openKeyFileSuspend(keyFile: String, containerUuid: String, password: CharArray): KeyFileOpening =
        keyFiles.openSuspend(keyFile, containerUuid, password)

    fun openKeyFile(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey): KeyFileOpening =
        keyFiles.open(keyFile, containerUuid, recoveryKey)

    fun verifyKey(keyFile: String, key: ContainerKey): KeyFileOpening = keyFiles.verifyKey(keyFile, key)

    fun keyFromBytes(containerUuid: String, bytes: ByteArray): ContainerKey =
        ContainerKey(canonicalUuid(containerUuid), bytes)

    // Also how a later version raises the cost: the same password, wrapped again at its own count.
    // The key in Changed is a second open copy of the container's key: the caller wipes it, or keeps
    // it in place of the one it held
    fun changePassword(keyFile: String, containerUuid: String, current: CharArray, newPassword: CharArray, nowMillis: Long): KeyFileChange =
        keyFiles.changePassword(keyFile, containerUuid, current, newPassword, nowMillis)

    suspend fun changePasswordSuspend(keyFile: String, containerUuid: String, current: CharArray, newPassword: CharArray, nowMillis: Long): KeyFileChange =
        keyFiles.changePasswordSuspend(keyFile, containerUuid, current, newPassword, nowMillis)

    fun resetPassword(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey, newPassword: CharArray, nowMillis: Long): KeyFileChange =
        keyFiles.resetPassword(keyFile, containerUuid, recoveryKey, newPassword, nowMillis)

    suspend fun resetPasswordSuspend(keyFile: String, containerUuid: String, recoveryKey: RecoveryKey, newPassword: CharArray, nowMillis: Long): KeyFileChange =
        keyFiles.resetPasswordSuspend(keyFile, containerUuid, recoveryKey, newPassword, nowMillis)

    // Whole, damaged or newer, with no password. What it says is not proved yet: check is a sum
    // against damage, and the mac that proves the file is only checked once a wrap has opened. A key
    // file from elsewhere replaces the one kept here only once it has opened here
    fun keyFileFacts(keyFile: String): KeyFileFacts = keyFiles.facts(keyFile)

    fun wrapTheSameKey(one: String, other: String): Boolean? = keyFiles.wrapTheSameKey(one, other)

    // Zero-knowledge 64-bit fingerprint of the underlying ContainerKey (16 lowercase hex chars).
    // Invariant across password or recovery-key rotations; changes only when the container key changes.
    fun keyFingerprint(key: ContainerKey): String {
        val info = wrapAssociatedData(key.containerUuid, KEY_ID_LABEL)
        val digest = key.withBytes { derivedKey(suite, it, NO_SALT, info) }
        return try {
            buildString(16) {
                for (i in 0 until 8) {
                    val b = digest[i].toInt() and 0xFF
                    append(HEX_DIGITS[b ushr 4])
                    append(HEX_DIGITS[b and 0x0F])
                }
            }
        } finally {
            digest.fill(0)
        }
    }

    private fun fileBinding(key: ContainerKey, fileUuid: String) =
        pieceAssociatedData(key.containerUuid, FILE_LABEL, canonicalUuid(fileUuid))

    override fun toString() = "ContainerCipher"

    companion object {
        private const val KEY_ID_LABEL = "key-id"
        private const val HEX_DIGITS = "0123456789abcdef"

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
