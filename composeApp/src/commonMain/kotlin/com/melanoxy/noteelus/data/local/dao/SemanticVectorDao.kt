package com.melanoxy.noteelus.data.local.dao

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SEMANTIC_VECTOR_TABLE
import com.melanoxy.noteelus.data.local.domain.entities.semantic.SemanticVectorEntity
import kotlinx.coroutines.flow.Flow

data class SemanticIndexStats(
    val totalRows: Int,
    val plainNoteRows: Int,
    val plainFileRows: Int,
    val sealedRows: Int,
)

@Dao
interface SemanticVectorDao {

    @Query("SELECT * FROM $SEMANTIC_VECTOR_TABLE WHERE deletedAt IS NULL")
    suspend fun getAllLive(): List<SemanticVectorEntity>

    @Query("SELECT * FROM $SEMANTIC_VECTOR_TABLE WHERE deletedAt IS NULL AND modelId = :modelId AND modelVersion = :modelVersion")
    suspend fun getLiveForModel(modelId: String, modelVersion: String): List<SemanticVectorEntity>

    @Query("SELECT * FROM $SEMANTIC_VECTOR_TABLE WHERE deletedAt IS NULL AND spaceUuid = :spaceUuid")
    suspend fun getLiveForSpace(spaceUuid: String): List<SemanticVectorEntity>

    @Query("SELECT * FROM $SEMANTIC_VECTOR_TABLE WHERE spaceUuid = :spaceUuid AND containerUuid IS NULL")
    suspend fun getAllPlainForSpaceIncludingDeleted(spaceUuid: String): List<SemanticVectorEntity>

    @Query("SELECT * FROM $SEMANTIC_VECTOR_TABLE WHERE containerUuid = :containerUuid")
    suspend fun getAllForContainerIncludingDeleted(containerUuid: String): List<SemanticVectorEntity>

    @Query("SELECT * FROM $SEMANTIC_VECTOR_TABLE WHERE ownerKind = :ownerKind AND ownerUuid = :ownerUuid AND deletedAt IS NULL")
    suspend fun getByOwner(ownerKind: String, ownerUuid: String): List<SemanticVectorEntity>

    @Query("SELECT * FROM $SEMANTIC_VECTOR_TABLE WHERE ownerUuid IN (:ownerUuids) AND deletedAt IS NULL")
    suspend fun getLiveByOwners(ownerUuids: List<String>): List<SemanticVectorEntity>

    @Upsert
    suspend fun upsertAll(rows: List<SemanticVectorEntity>)

    @Query(
        "UPDATE $SEMANTIC_VECTOR_TABLE SET deletedAt = :deletedAt, updatedAt = :deletedAt " +
            "WHERE ownerKind = :ownerKind AND ownerUuid = :ownerUuid AND deletedAt IS NULL"
    )
    suspend fun markDeletedByOwner(ownerKind: String, ownerUuid: String, deletedAt: Long)

    @Query(
        "UPDATE $SEMANTIC_VECTOR_TABLE SET deletedAt = :deletedAt, updatedAt = :deletedAt " +
            "WHERE itemKey IN (:keys) AND deletedAt IS NULL"
    )
    suspend fun markDeletedByItemKeys(keys: List<String>, deletedAt: Long)

    @Query("DELETE FROM $SEMANTIC_VECTOR_TABLE WHERE containerUuid = :containerUuid")
    suspend fun deleteForContainer(containerUuid: String)

    @Query("DELETE FROM $SEMANTIC_VECTOR_TABLE WHERE containerUuid IS NULL AND spaceUuid = :spaceUuid")
    suspend fun deletePlainForSpace(spaceUuid: String)

    @Query("DELETE FROM $SEMANTIC_VECTOR_TABLE")
    suspend fun deleteAll()

    @Query("DELETE FROM $SEMANTIC_VECTOR_TABLE WHERE deletedAt IS NOT NULL AND deletedAt < :cutoffMs")
    suspend fun purgeTombstonesOlderThan(cutoffMs: Long)

    @Query(
        "SELECT " +
            "COUNT(*) AS totalRows, " +
            "SUM(CASE WHEN ownerKind = 'NOTE' THEN 1 ELSE 0 END) AS plainNoteRows, " +
            "SUM(CASE WHEN ownerKind = 'FILE' THEN 1 ELSE 0 END) AS plainFileRows, " +
            "SUM(CASE WHEN containerUuid IS NOT NULL THEN 1 ELSE 0 END) AS sealedRows " +
            "FROM $SEMANTIC_VECTOR_TABLE WHERE deletedAt IS NULL"
    )
    fun observeStats(): Flow<SemanticIndexStats>

    @Query("SELECT COUNT(*) FROM $SEMANTIC_VECTOR_TABLE WHERE deletedAt IS NULL")
    fun observeLiveCount(): Flow<Int>
}
