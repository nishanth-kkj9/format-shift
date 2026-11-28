package com.example.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversion_history")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val originalName: String,
    val convertedName: String,
    val categoryId: String,
    val sourceFormat: String,
    val targetFormat: String,
    val originalSize: Long,
    val convertedSize: Long,
    val timestampLabel: String,
    val createdAtMs: Long,
    val sessionFilePath: String? = null,
    val savedOutputUri: String? = null,
    val convertedMime: String? = null,
    val engineUsed: String = "",
    val capabilityStatus: String = "",
    val validationDetail: String = "",
)

@Entity(tableName = "task_journal")
data class TaskJournalEntity(
    @PrimaryKey val taskId: String,
    val sourceUriString: String,
    val sourceName: String,
    val categoryId: String,
    val sourceFormat: String,
    val targetFormat: String,
    val state: String,
    val tempOutputPath: String? = null,
    val errorMessage: String? = null,
    val updatedAtMs: Long,
)

@Dao
interface FormatShiftDao {

    @Query("SELECT * FROM conversion_history ORDER BY createdAtMs DESC LIMIT 50")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM conversion_history ORDER BY createdAtMs DESC")
    suspend fun getAllHistory(): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entity: HistoryEntity)

    @Query("UPDATE conversion_history SET savedOutputUri = :savedUri WHERE sessionFilePath = :sessionPath")
    suspend fun updateSavedUriBySessionPath(sessionPath: String, savedUri: String)

    @Query("UPDATE conversion_history SET savedOutputUri = :savedUri WHERE id = :id")
    suspend fun updateSavedUriById(id: String, savedUri: String)

    @Query("DELETE FROM conversion_history WHERE id NOT IN (SELECT id FROM conversion_history ORDER BY createdAtMs DESC LIMIT :limit)")
    suspend fun trimHistoryToLimit(limit: Int)

    @Query("DELETE FROM conversion_history")
    suspend fun clearHistory()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaskJournal(entity: TaskJournalEntity)

    @Query("SELECT * FROM task_journal WHERE state IN ('PREPARING', 'RUNNING') ORDER BY updatedAtMs DESC")
    suspend fun getInterruptedTasks(): List<TaskJournalEntity>

    @Query("UPDATE task_journal SET state = 'FAILED', errorMessage = :reason, updatedAtMs = :nowMs WHERE state IN ('PREPARING', 'RUNNING')")
    suspend fun markInterruptedTasksFailed(reason: String, nowMs: Long)

    @Query("DELETE FROM task_journal WHERE taskId = :taskId")
    suspend fun deleteTaskJournal(taskId: String)

    @Query("DELETE FROM task_journal WHERE state IN ('COMPLETED', 'FAILED', 'CANCELLED', 'UNSUPPORTED') AND updatedAtMs < :cutoffMs")
    suspend fun pruneOldJournalEntries(cutoffMs: Long)
}
