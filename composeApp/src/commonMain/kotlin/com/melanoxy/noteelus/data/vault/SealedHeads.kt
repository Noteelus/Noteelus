package com.melanoxy.noteelus.data.vault

import com.melanoxy.noteelus.data.local.domain.model.MEDIA_STORAGE_LOCAL
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// What a sealed head holds (docs/design/encrypted-containers.md, §2 and §3): the title and the
// dates of a note, the name and the dates of a folder, as JSON, in milliseconds. The dates are
// inside so that the files do not tell when the owner wrote. A folder keeps its edit date too, so
// that removing the encryption gives back the very rows that were sealed

@Serializable
internal data class NoteHead(
    val title: String,
    val created: Long,
    val edited: Long,
    val mediaStorage: String = MEDIA_STORAGE_LOCAL,
    val icon: String? = null,
    val iconColor: String? = null,
)

@Serializable
internal data class FolderHead(val name: String, val created: Long, val edited: Long)

// A later version may add a field: this one reads what it knows
private val headJson = Json { ignoreUnknownKeys = true }

internal fun NoteHead.bytes(): ByteArray = headJson.encodeToString(NoteHead.serializer(), this).encodeToByteArray()

internal fun FolderHead.bytes(): ByteArray = headJson.encodeToString(FolderHead.serializer(), this).encodeToByteArray()

// null for bytes that open but do not read as a head: damaged as surely as a refused tag
internal fun noteHeadOf(bytes: ByteArray): NoteHead? =
    runCatching { headJson.decodeFromString(NoteHead.serializer(), bytes.decodeToString(throwOnInvalidSequence = true)) }.getOrNull()

internal fun folderHeadOf(bytes: ByteArray): FolderHead? =
    runCatching { headJson.decodeFromString(FolderHead.serializer(), bytes.decodeToString(throwOnInvalidSequence = true)) }.getOrNull()

// A body is the note's text in UTF-8; one that is not UTF-8 is damaged
internal fun textOf(bytes: ByteArray): String? = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull()
