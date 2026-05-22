package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "history_logs")
data class HistoryLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long,
    val voiceQuery: String,
    val geminiResponse: String, // Stringified list of commands
    val status: String, // "SUCCESS", "FAILED", "RUNNING"
    val details: String? = null
)
