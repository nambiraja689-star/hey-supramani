package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "command_history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val userText: String,
    val assistantReply: String,
    val language: String,
    val category: String,
    val actionName: String,
    val status: String,
    val errorReason: String? = null,
)
