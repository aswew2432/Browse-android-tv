package com.example.tvbrave.data.repository

import com.example.tvbrave.data.db.Bookmark
import com.example.tvbrave.data.db.BookmarkDao
import kotlinx.coroutines.flow.Flow

class BookmarkRepository(private val dao: BookmarkDao) {

    fun observeAll(): Flow<List<Bookmark>> = dao.observeAll()

    suspend fun add(bookmark: Bookmark) {
        if (dao.countByUrl(bookmark.url) == 0) {
            dao.insert(bookmark)
        }
    }

    suspend fun delete(bookmark: Bookmark) = dao.delete(bookmark)

    suspend fun clear() = dao.clear()
}
