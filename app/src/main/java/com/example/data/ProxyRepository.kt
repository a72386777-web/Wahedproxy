package com.example.data

import com.example.data.local.BookmarkDao
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryDao
import com.example.data.local.HistoryEntity
import com.example.data.local.ProxyDao
import com.example.data.local.ShortcutDao
import com.example.data.local.ShortcutEntity
import com.example.network.ProxyProfile
import com.example.network.toDomain
import com.example.network.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProxyRepository(
    private val proxyDao: ProxyDao,
    private val bookmarkDao: BookmarkDao,
    private val historyDao: HistoryDao,
    private val shortcutDao: ShortcutDao
) {
    val proxiesFlow: Flow<List<ProxyProfile>> =
        proxyDao.observeAll().map { list -> list.map { it.toDomain() } }

    val bookmarksFlow: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val recentHistoryFlow: Flow<List<HistoryEntity>> = historyDao.observeRecent()
    val frequentHistoryFlow: Flow<List<HistoryEntity>> = historyDao.observeFrequent()
    val shortcutsFlow: Flow<List<ShortcutEntity>> = shortcutDao.observeAll()

    suspend fun getAllProxiesOnce(): List<ProxyProfile> =
        proxyDao.getAllOnce().map { it.toDomain() }

    suspend fun saveProxy(profile: ProxyProfile): Long {
        return if (profile.id == 0L) {
            proxyDao.insert(profile.toEntity())
        } else {
            proxyDao.update(profile.toEntity())
            profile.id
        }
    }

    suspend fun importProxies(profiles: List<ProxyProfile>): Int {
        if (profiles.isEmpty()) return 0
        val ids = proxyDao.insertAll(profiles.map { it.toEntity() })
        return ids.count { it > 0L }
    }

    suspend fun deleteProxy(id: Long) {
        proxyDao.deleteById(id)
    }

    suspend fun deleteProxies(ids: List<Long>) {
        if (ids.isNotEmpty()) proxyDao.deleteByIds(ids)
    }

    suspend fun setDefaultProxy(id: Long) {
        proxyDao.setDefaultProxy(id)
    }

    suspend fun recordVisit(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        val existing = historyDao.getByUrl(url)
        val now = System.currentTimeMillis()
        if (existing != null) {
            historyDao.bumpVisit(existing.id, title.ifBlank { url }, now)
        } else {
            historyDao.insert(HistoryEntity(title = title.ifBlank { url }, url = url, visitedAt = now))
        }
    }

    suspend fun deleteHistoryItem(id: Long) = historyDao.deleteById(id)
    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun toggleBookmark(title: String, url: String): Boolean {
        val existing = bookmarkDao.getByUrl(url)
        return if (existing != null) {
            bookmarkDao.deleteById(existing.id)
            false
        } else {
            bookmarkDao.insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
            true
        }
    }

    suspend fun addBookmark(title: String, url: String) {
        if (bookmarkDao.getByUrl(url) == null) {
            bookmarkDao.insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
        }
    }

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)
    suspend fun clearBookmarks() = bookmarkDao.clearAll()

    suspend fun addCustomShortcut(title: String, url: String) {
        shortcutDao.insert(
            ShortcutEntity(
                title = title.trim(),
                url = url.trim(),
                iconKey = "custom",
                isCustom = true,
                sortOrder = 100
            )
        )
    }

    suspend fun deleteShortcut(id: Long) = shortcutDao.deleteById(id)
}
