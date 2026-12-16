package com.example.tvbrave.data.repository

import com.example.tvbrave.data.db.HistoryDao
import com.example.tvbrave.data.db.HistoryEntry
import kotlinx.coroutines.flow.Flow

class HistoryRepository(private val dao: HistoryDao) {

    fun observeRecent(): Flow<List<HistoryEntry>> = dao.observeRecent()

    suspend fun add(entry: HistoryEntry) {
        dao.insert(entry)
    }

    suspend fun delete(entry: HistoryEntry) = dao.delete(entry)

    suspend fun clear() = dao.clear()
}
