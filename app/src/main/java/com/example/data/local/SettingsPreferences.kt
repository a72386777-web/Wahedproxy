package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "zexan_settings")

enum class SearchEngineOption(val label: String, val queryUrlTemplate: String) {
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s"),
    STARTPAGE("Startpage", "https://www.startpage.com/sp/search?query=%s")
}

data class BrowserSettings(
    val proxyModeEnabled: Boolean = true,
    val activeProxyId: Long? = null,
    val connectTimeoutSeconds: Int = 15,
    val remoteDnsEnabled: Boolean = true,
    val httpsOnlyUpgrade: Boolean = false,
    val blockThirdPartyCookies: Boolean = true,
    val desktopModeDefault: Boolean = false,
    val privateModeDefault: Boolean = false,
    val searchEngine: SearchEngineOption = SearchEngineOption.GOOGLE
)

class SettingsPreferences(private val context: Context) {

    private object Keys {
        val PROXY_MODE_ENABLED = booleanPreferencesKey("proxy_mode_enabled")
        val ACTIVE_PROXY_ID = longPreferencesKey("active_proxy_id")
        val CONNECT_TIMEOUT_SEC = intPreferencesKey("connect_timeout_sec")
        val REMOTE_DNS_ENABLED = booleanPreferencesKey("remote_dns_enabled")
        val HTTPS_ONLY_UPGRADE = booleanPreferencesKey("https_only_upgrade")
        val BLOCK_THIRD_PARTY_COOKIES = booleanPreferencesKey("block_third_party_cookies")
        val DESKTOP_MODE_DEFAULT = booleanPreferencesKey("desktop_mode_default")
        val PRIVATE_MODE_DEFAULT = booleanPreferencesKey("private_mode_default")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
    }

    val settingsFlow: Flow<BrowserSettings> = context.settingsDataStore.data.map { prefs ->
        val engineRaw = prefs[Keys.SEARCH_ENGINE] ?: SearchEngineOption.GOOGLE.name
        val engine = SearchEngineOption.entries.firstOrNull { it.name == engineRaw }
            ?: SearchEngineOption.GOOGLE
        BrowserSettings(
            proxyModeEnabled = prefs[Keys.PROXY_MODE_ENABLED] ?: true,
            activeProxyId = prefs[Keys.ACTIVE_PROXY_ID],
            connectTimeoutSeconds = (prefs[Keys.CONNECT_TIMEOUT_SEC] ?: 15).coerceIn(5, 60),
            remoteDnsEnabled = prefs[Keys.REMOTE_DNS_ENABLED] ?: true,
            httpsOnlyUpgrade = prefs[Keys.HTTPS_ONLY_UPGRADE] ?: false,
            blockThirdPartyCookies = prefs[Keys.BLOCK_THIRD_PARTY_COOKIES] ?: true,
            desktopModeDefault = prefs[Keys.DESKTOP_MODE_DEFAULT] ?: false,
            privateModeDefault = prefs[Keys.PRIVATE_MODE_DEFAULT] ?: false,
            searchEngine = engine
        )
    }

    suspend fun setProxyModeEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PROXY_MODE_ENABLED] = enabled }
    }

    suspend fun setActiveProxyId(id: Long?) {
        context.settingsDataStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.ACTIVE_PROXY_ID)
            else prefs[Keys.ACTIVE_PROXY_ID] = id
        }
    }

    suspend fun setConnectTimeoutSeconds(seconds: Int) {
        context.settingsDataStore.edit {
            it[Keys.CONNECT_TIMEOUT_SEC] = seconds.coerceIn(5, 60)
        }
    }

    suspend fun setRemoteDnsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.REMOTE_DNS_ENABLED] = enabled }
    }

    suspend fun setHttpsOnlyUpgrade(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HTTPS_ONLY_UPGRADE] = enabled }
    }

    suspend fun setBlockThirdPartyCookies(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BLOCK_THIRD_PARTY_COOKIES] = enabled }
    }

    suspend fun setDesktopModeDefault(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DESKTOP_MODE_DEFAULT] = enabled }
    }

    suspend fun setPrivateModeDefault(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PRIVATE_MODE_DEFAULT] = enabled }
    }

    suspend fun setSearchEngine(option: SearchEngineOption) {
        context.settingsDataStore.edit { it[Keys.SEARCH_ENGINE] = option.name }
    }
}
