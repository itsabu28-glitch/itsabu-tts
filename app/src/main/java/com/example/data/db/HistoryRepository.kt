package com.example.data.db

import kotlinx.coroutines.flow.Flow

class HistoryRepository(private val dao: TranscriptionDao) {
    val allTranscriptions: Flow<List<TranscriptionEntity>> = dao.observeAll()

    fun search(query: String): Flow<List<TranscriptionEntity>> {
        return if (query.isBlank()) dao.observeAll() else dao.search(query.trim())
    }

    suspend fun save(
        text: String,
        languageCode: String,
        languageName: String,
        durationMs: Long,
        source: String,
    ) {
        if (text.isBlank()) return
        dao.insert(
            TranscriptionEntity(
                text = text.trim(),
                languageCode = languageCode,
                languageName = languageName,
                durationMs = durationMs,
                source = source,
            ),
        )
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
