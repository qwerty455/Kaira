package com.example.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<HistoryLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: HistoryLog): Long

    @Query("UPDATE history_logs SET status = :status, details = :details WHERE id = :id")
    suspend fun updateStatus(id: Int, status: String, details: String?)

    @Query("DELETE FROM history_logs")
    suspend fun clearLogs()
}
