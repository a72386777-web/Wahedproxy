package com.example

import android.content.Context
import com.example.data.ProxyRepository
import com.example.data.local.SettingsPreferences
import com.example.data.local.ZeXaNDatabase
import com.example.data.remote.UserProfileRepository
import com.example.downloads.DownloadManagerRepository
import com.example.network.ProxyConnectionManager

class ZeXaNAppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: ZeXaNDatabase = ZeXaNDatabase.getInstance(appContext)
    val settingsPreferences = SettingsPreferences(appContext)
    val proxyRepository = ProxyRepository(
        proxyDao = database.proxyDao(),
        bookmarkDao = database.bookmarkDao(),
        historyDao = database.historyDao(),
        shortcutDao = database.shortcutDao()
    )
    val proxyConnectionManager = ProxyConnectionManager(
        context = appContext,
        proxyDao = database.proxyDao(),
        settingsPreferences = settingsPreferences
    )
    val downloadManagerRepository = DownloadManagerRepository(
        context = appContext,
        downloadDao = database.downloadDao(),
        proxyConnectionManager = proxyConnectionManager,
        settingsPreferences = settingsPreferences
    )
    val userProfileRepository = UserProfileRepository(appContext)
}
