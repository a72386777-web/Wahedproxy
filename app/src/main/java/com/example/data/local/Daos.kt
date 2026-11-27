package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProxyDao {
    @Query("SELECT * FROM proxies ORDER BY isDefault DESC, lastUsedAt DESC, createdAt DESC")
    fun observeAll(): Flow<List<ProxyEntity>>

    @Query("SELECT * FROM proxies")
    suspend fun getAllOnce(): List<ProxyEntity>

    @Query("SELECT * FROM proxies WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProxyEntity?

    @Query("SELECT * FROM proxies WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultProxy(): ProxyEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(proxy: ProxyEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(proxies: List<ProxyEntity>): List<Long>

    @Update
    suspend fun update(proxy: ProxyEntity)

    @Query("UPDATE proxies SET isDefault = 0")
    suspend fun clearDefaultFlags()

    @Query("UPDATE proxies SET isDefault = 1 WHERE id = :id")
    suspend fun markDefault(id: Long)

    @Transaction
    suspend fun setDefaultProxy(id: Long) {
        clearDefaultFlags()
        markDefault(id)
    }

    @Query(
        "UPDATE proxies SET status = :status, latencyMs = :latencyMs, exitIp = :exitIp, " +
            "verifiedCountry = :verifiedCountry, lastError = :lastError, lastTestedAt = :testedAt " +
            "WHERE id = :id"
    )
    suspend fun updateTestResult(
        id: Long,
        status: String,
        latencyMs: Long?,
        exitIp: String?,
        verifiedCountry: String?,
        lastError: String?,
        testedAt: Long
    )

    @Query("UPDATE proxies SET lastUsedAt = :usedAt WHERE id = :id")
    suspend fun updateLastUsed(id: Long, usedAt: Long)

    @Query("DELETE FROM proxies WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM proxies WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM proxies")
    suspend fun deleteAll()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun observeIsBookmarked(url: String): Flow<Boolean>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("DELETE FROM bookmarks")
    suspend fun clearAll()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 200")
    fun observeRecent(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY visitCount DESC, visitedAt DESC LIMIT 12")
    fun observeFrequent(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity): Long

    @Query("UPDATE history SET title = :title, visitedAt = :visitedAt, visitCount = visitCount + 1 WHERE id = :id")
    suspend fun bumpVisit(id: Long, title: String, visitedAt: Long)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface ShortcutDao {
    @Query("SELECT * FROM shortcuts ORDER BY isCustom ASC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<ShortcutEntity>>

    @Query("SELECT COUNT(*) FROM shortcuts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(shortcut: ShortcutEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(shortcuts: List<ShortcutEntity>)

    @Query("DELETE FROM shortcuts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity): Long

    @Query(
        "UPDATE downloads SET status = :status, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, " +
            "supportsRange = :supportsRange, errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        downloadedBytes: Long,
        totalBytes: Long,
        supportsRange: Boolean,
        errorMessage: String?,
        updatedAt: Long
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)
}
