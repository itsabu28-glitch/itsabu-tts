package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transcriptions")
data class TranscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val languageCode: String,
    val languageName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val durationMs: Long = 0L,
    val source: String = SOURCE_IN_APP,
) {
    companion object {
        const val SOURCE_IN_APP = "in_app"
        const val SOURCE_BUBBLE = "bubble"
    }
}
