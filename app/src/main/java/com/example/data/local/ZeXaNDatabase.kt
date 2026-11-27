package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ProxyEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class,
        ShortcutEntity::class,
        DownloadEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ZeXaNDatabase : RoomDatabase() {
    abstract fun proxyDao(): ProxyDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun shortcutDao(): ShortcutDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: ZeXaNDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM shortcuts WHERE isCustom = 0")
                db.execSQL(
                    "INSERT INTO shortcuts (title, url, iconKey, isCustom, sortOrder) VALUES " +
                        "('Gmail', 'https://mail.google.com', 'gmail', 0, 1), " +
                        "('Google Chrome', 'https://www.google.com', 'chrome', 0, 2), " +
                        "('YouTube', 'https://m.youtube.com', 'youtube', 0, 3), " +
                        "('Facebook', 'https://m.facebook.com', 'facebook', 0, 4), " +
                        "('Instagram', 'https://www.instagram.com', 'instagram', 0, 5)"
                )
            }
        }

        fun getInstance(context: Context): ZeXaNDatabase {
            return INSTANCE ?: synchronized(this) {
                val db = Room.databaseBuilder(
                    context.applicationContext,
                    ZeXaNDatabase::class.java,
                    "zexan_proxy_browser.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.shortcutDao()?.let { dao ->
                                    if (dao.count() == 0) {
                                        dao.insertAll(defaultShortcuts())
                                    }
                                }
                            }
                        }
                    })
                    .build()
                INSTANCE = db
                CoroutineScope(Dispatchers.IO).launch {
                    if (db.shortcutDao().count() == 0) {
                        db.shortcutDao().insertAll(defaultShortcuts())
                    }
                }
                db
            }
        }

        fun defaultShortcuts(): List<ShortcutEntity> = listOf(
            ShortcutEntity(title = "Gmail", url = "https://mail.google.com", iconKey = "gmail", sortOrder = 1),
            ShortcutEntity(title = "Google Chrome", url = "https://www.google.com", iconKey = "chrome", sortOrder = 2),
            ShortcutEntity(title = "YouTube", url = "https://m.youtube.com", iconKey = "youtube", sortOrder = 3),
            ShortcutEntity(title = "Facebook", url = "https://m.facebook.com", iconKey = "facebook", sortOrder = 4),
            ShortcutEntity(title = "Instagram", url = "https://www.instagram.com", iconKey = "instagram", sortOrder = 5)
        )
    }
}
