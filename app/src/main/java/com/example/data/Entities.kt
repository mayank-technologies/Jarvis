package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val timeString: String,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val recurrenceType: String = "NONE", // "NONE", "DAILY", "WEEKLY"
    val recurrenceDayOfWeek: Int = -1,   // Calendar.SUNDAY(1)..Calendar.SATURDAY(7), or -1
    val recurrenceLabel: String = ""     // e.g. "Daily" or "Every Monday"
)

@Entity(tableName = "voice_history")
data class VoiceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val query: String,
    val response: String,
    val category: String, // WEATHER, WIKIPEDIA, REMINDER, BROWSER, APP, TIME, AI
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "long_term_memories")
data class MemoryFactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val factKey: String,
    val factValue: String,
    val category: String = "Preference",
    val source: String = "Auto",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

