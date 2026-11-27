package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "proxies",
    indices = [Index(value = ["protocol", "host", "port", "username"], unique = true)]
)
data class ProxyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: String, // "SOCKS5" or "HTTP"
    val host: String,
    val port: Int,
    val username: String = "",
    val encryptedPassword: String = "",
    val countryLabel: String = "Unassigned",
    val verifiedCountry: String? = null,
    val exitIp: String? = null,
    val status: String = "UNTESTED", // "UNTESTED", "WORKING", "FAILED"
    val latencyMs: Long? = null,
    val lastError: String? = null,
    val lastTestedAt: Long? = null,
    val lastUsedAt: Long? = null,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis(),
    val visitCount: Int = 1
)

@Entity(tableName = "shortcuts")
data class ShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val iconKey: String,
    val isCustom: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val url: String,
    val mimeType: String,
    val filePath: String,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: String = "QUEUED", // QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED, CANCELLED
    val errorMessage: String? = null,
    val supportsRange: Boolean = false,
    val proxyProfileName: String = "Direct",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
