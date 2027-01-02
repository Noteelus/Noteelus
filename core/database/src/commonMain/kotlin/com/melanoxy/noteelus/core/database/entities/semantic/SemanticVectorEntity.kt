package com.melanoxy.noteelus.core.database.entities.semantic

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

const val SEMANTIC_VECTOR_TABLE = "semantic_vector"

const val SEMANTIC_OWNER_NOTE = "NOTE"
const val SEMANTIC_OWNER_FILE = "FILE"
const val SEMANTIC_OWNER_SEALED_NOTE = "SEALED_NOTE"
const val SEMANTIC_OWNER_SEALED_FILE = "SEALED_FILE"
const val SEMANTIC_OWNER_COMIC_SERIES = "COMIC_SERIES"
const val SEMANTIC_OWNER_COMIC_TAXONOMY = "COMIC_TAXONOMY"
const val SEMANTIC_COMIC_SPACE_UUID = "comic-library"

const val SEMANTIC_MODALITY_TEXT = "TEXT"
const val SEMANTIC_MODALITY_IMAGE = "IMAGE"
const val SEMANTIC_MODALITY_VIDEO = "VIDEO"
const val SEMANTIC_MODALITY_AUDIO = "AUDIO"
const val SEMANTIC_MODALITY_SEALED = "SEALED"

@Entity(
    tableName = SEMANTIC_VECTOR_TABLE,
    indices = [
        Index(value = ["ownerKind", "ownerUuid"]),
        Index(value = ["containerUuid"]),
        Index(value = ["spaceUuid"]),
        Index(value = ["modelId", "modelVersion"]),
    ],
)
data class SemanticVectorEntity(
    @PrimaryKey val itemKey: String,
    val ownerKind: String,
    val ownerUuid: String,
    val containerUuid: String? = null,
    val spaceUuid: String? = null,
    val modality: String,
    val modelId: String,
    val modelVersion: String,
    val dims: Int,
    val contentHash: String,
    val vectorBytes: ByteArray? = null,
    val snippet: String? = null,
    val lineNumber: Int? = null,
    val sealedPayload: ByteArray? = null,
    @ColumnInfo(defaultValue = "0")
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SemanticVectorEntity) return false
        return itemKey == other.itemKey &&
            ownerKind == other.ownerKind &&
            ownerUuid == other.ownerUuid &&
            containerUuid == other.containerUuid &&
            spaceUuid == other.spaceUuid &&
            modality == other.modality &&
            modelId == other.modelId &&
            modelVersion == other.modelVersion &&
            dims == other.dims &&
            contentHash == other.contentHash &&
            vectorBytes.contentEqualsNullable(other.vectorBytes) &&
            snippet == other.snippet &&
            lineNumber == other.lineNumber &&
            sealedPayload.contentEqualsNullable(other.sealedPayload) &&
            updatedAt == other.updatedAt &&
            deletedAt == other.deletedAt
    }

    override fun hashCode(): Int {
        var result = itemKey.hashCode()
        result = 31 * result + ownerKind.hashCode()
        result = 31 * result + ownerUuid.hashCode()
        result = 31 * result + (containerUuid?.hashCode() ?: 0)
        result = 31 * result + (spaceUuid?.hashCode() ?: 0)
        result = 31 * result + modality.hashCode()
        result = 31 * result + modelId.hashCode()
        result = 31 * result + modelVersion.hashCode()
        result = 31 * result + dims
        result = 31 * result + contentHash.hashCode()
        result = 31 * result + (vectorBytes?.contentHashCode() ?: 0)
        result = 31 * result + (snippet?.hashCode() ?: 0)
        result = 31 * result + (lineNumber ?: 0)
        result = 31 * result + (sealedPayload?.contentHashCode() ?: 0)
        result = 31 * result + updatedAt.hashCode()
        result = 31 * result + (deletedAt?.hashCode() ?: 0)
        return result
    }
}

private fun ByteArray?.contentEqualsNullable(other: ByteArray?): Boolean =
    if (this == null) other == null else other != null && this.contentEquals(other)
