package com.example.ui

import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ZeXaNAppContainer
import com.example.browser.BrowserTab
import com.example.browser.WebViewPool
import com.example.data.local.BookmarkEntity
import com.example.data.local.BrowserSettings
import com.example.data.local.DownloadEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.SearchEngineOption
import com.example.data.local.ShortcutEntity
import com.example.network.ConnectionState
import com.example.network.ProxyProfile
import com.example.network.ProxyProtocol
import com.example.network.ProxyTestResult
import com.example.network.TrafficStats
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder

class ZeXaNViewModel(
    private val container: ZeXaNAppContainer
) : ViewModel() {

    val proxies: StateFlow<List<ProxyProfile>> = container.proxyRepository.proxiesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = container.proxyRepository.bookmarksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<HistoryEntity>> = container.proxyRepository.recentHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val frequentHistory: StateFlow<List<HistoryEntity>> = container.proxyRepository.frequentHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shortcuts: StateFlow<List<ShortcutEntity>> = container.proxyRepository.shortcutsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = container.downloadManagerRepository.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<BrowserSettings> = container.settingsPreferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BrowserSettings())

    val connectionState: StateFlow<ConnectionState> = container.proxyConnectionManager.connectionState
    val trafficStats: StateFlow<TrafficStats> = container.proxyConnectionManager.trafficStats
    val webViewProxySupported: StateFlow<Boolean> = container.proxyConnectionManager.webViewProxySupported
    val isRefreshingIpCheck: StateFlow<Boolean> = container.proxyConnectionManager.isRefreshingIpCheck
    val proxiedBrowserEngine = container.proxyConnectionManager.browserEngine

    // Browser Multi-Tab State
    val webViewPool = WebViewPool()
    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _testingProxyIds = MutableStateFlow<Set<Long>>(emptySet())
    val testingProxyIds: StateFlow<Set<Long>> = _testingProxyIds.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showMessage(msg: String) {
        _statusBanner.value = msg
    }

    // --- Proxy Actions ---
    fun connectProxy(proxy: ProxyProfile) {
        container.proxyConnectionManager.connect(proxy)
    }

    fun disconnectProxy(disableProxyMode: Boolean = false) {
        container.proxyConnectionManager.disconnect(disableProxyMode = disableProxyMode)
    }

    fun switchToDirectMode() {
        container.proxyConnectionManager.enableDirectMode()
    }

    fun enableProxyMode() {
        container.proxyConnectionManager.enableProxyMode()
    }

    fun refreshProxyIpCheck() {
        container.proxyConnectionManager.refreshActiveProxyIpCheck { _, msg ->
            _statusBanner.value = msg
        }
    }

    fun testProxy(proxy: ProxyProfile, onResult: ((ProxyTestResult) -> Unit)? = null) {
        viewModelScope.launch {
            _testingProxyIds.value = _testingProxyIds.value + proxy.id
            val result = container.proxyConnectionManager.testOnly(proxy)
            _testingProxyIds.value = _testingProxyIds.value - proxy.id
            onResult?.invoke(result)
        }
    }

    suspend fun testUnsavedProxy(proxy: ProxyProfile): ProxyTestResult {
        val currentSettings = settings.value
        return withContext(Dispatchers.IO) {
            com.example.network.ProxyTunnelEngine.testAndVerifyProxy(
                proxy = proxy,
                timeoutMs = currentSettings.connectTimeoutSeconds * 1000,
                remoteDnsEnabled = currentSettings.remoteDnsEnabled
            )
        }
    }

    fun saveProxy(profile: ProxyProfile, connectAfterSave: Boolean = false, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            val savedId = withContext(Dispatchers.IO) {
                container.proxyRepository.saveProxy(profile)
            }
            if (savedId > 0L) {
                val finalProfile = profile.copy(id = if (profile.id == 0L) savedId else profile.id)
                val active = connectionState.value
                val isEditingActive = active is ConnectionState.Connected && active.proxy.id == finalProfile.id
                if (connectAfterSave || isEditingActive) {
                    container.proxyConnectionManager.connect(finalProfile)
                }
                _statusBanner.value = "Saved ${finalProfile.name}"
                onSaved()
            } else {
                _statusBanner.value = "Duplicate proxy entry already exists."
            }
        }
    }

    fun importProxies(profiles: List<ProxyProfile>, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) {
                container.proxyRepository.importProxies(profiles)
            }
            _statusBanner.value = "Imported $count proxy profile(s)."
            onDone(count)
        }
    }

    fun deleteProxy(proxy: ProxyProfile) {
        viewModelScope.launch {
            val current = connectionState.value
            if (current is ConnectionState.Connected && current.proxy.id == proxy.id) {
                container.proxyConnectionManager.disconnect(disableProxyMode = false)
            }
            withContext(Dispatchers.IO) {
                container.proxyRepository.deleteProxy(proxy.id)
            }
        }
    }

    fun bulkDeleteProxies(ids: List<Long>) {
        viewModelScope.launch {
            val current = connectionState.value
            if (current is ConnectionState.Connected && ids.contains(current.proxy.id)) {
                container.proxyConnectionManager.disconnect(disableProxyMode = false)
            }
            withContext(Dispatchers.IO) {
                container.proxyRepository.deleteProxies(ids)
            }
            _statusBanner.value = "Deleted ${ids.size} proxies."
        }
    }

    fun setDefaultProxy(proxy: ProxyProfile) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.proxyRepository.setDefaultProxy(proxy.id)
            }
            _statusBanner.value = "${proxy.name} set as default."
        }
    }

    // --- Browser Tab & Navigation Actions ---
    fun resolveInputToUrl(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return if (settings.value.httpsOnlyUpgrade && trimmed.startsWith("http://", ignoreCase = true)) {
                "https://" + trimmed.removePrefix("http://")
            } else trimmed
        }
        val looksLikeDomain = !trimmed.contains(" ") && trimmed.contains(".") && !trimmed.endsWith(".")
        return if (looksLikeDomain) {
            "https://$trimmed"
        } else {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            settings.value.searchEngine.queryUrlTemplate.format(encoded)
        }
    }

    fun openUrlInTab(inputOrUrl: String, incognito: Boolean = settings.value.privateModeDefault): String {
        val resolved = resolveInputToUrl(inputOrUrl)
        val existingActive = _tabs.value.firstOrNull { it.id == _activeTabId.value }
        return if (existingActive != null && existingActive.isIncognito == incognito) {
            val updated = existingActive.copy(url = resolved, updatedAt = System.currentTimeMillis())
            _tabs.value = _tabs.value.map { if (it.id == existingActive.id) updated else it }
            webViewPool.get(existingActive.id)?.loadUrl(resolved)
            existingActive.id
        } else {
            createNewTab(resolved, incognito)
        }
    }

    fun createNewTab(url: String = "https://www.google.com", incognito: Boolean = settings.value.privateModeDefault): String {
        val tab = BrowserTab(
            title = if (incognito) "Private Tab" else "New Tab",
            url = url,
            isIncognito = incognito,
            isDesktopMode = settings.value.desktopModeDefault
        )
        _tabs.value = _tabs.value + tab
        _activeTabId.value = tab.id
        return tab.id
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        webViewPool.removeAndDestroy(tabId)
        val remaining = _tabs.value.filterNot { it.id == tabId }
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            _activeTabId.value = remaining.lastOrNull()?.id
        }
    }

    fun updateTabState(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.value = _tabs.value.map { if (it.id == tabId) transform(it) else it }
    }

    fun recordPageVisit(tabId: String, title: String, url: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId }
        if (tab?.isIncognito == true) return
        viewModelScope.launch(Dispatchers.IO) {
            container.proxyRepository.recordVisit(title, url)
        }
    }

    // --- Bookmarks, History, Shortcuts ---
    fun toggleBookmark(title: String, url: String) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) {
                container.proxyRepository.toggleBookmark(title, url)
            }
            _statusBanner.value = if (added) "Bookmarked page" else "Removed bookmark"
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { container.proxyRepository.deleteBookmark(id) }
    }

    fun deleteHistory(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { container.proxyRepository.deleteHistoryItem(id) }
    }

    fun addCustomShortcut(title: String, url: String) {
        val normalized = resolveInputToUrl(url)
        viewModelScope.launch(Dispatchers.IO) {
            container.proxyRepository.addCustomShortcut(title, normalized)
        }
    }

    fun deleteShortcut(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { container.proxyRepository.deleteShortcut(id) }
    }

    // --- Downloads ---
    fun enqueueDownload(url: String, contentDisposition: String?, mimeType: String?, contentLength: Long) {
        container.downloadManagerRepository.enqueueDownload(url, contentDisposition, mimeType, contentLength)
        _statusBanner.value = "Download started"
    }

    fun pauseDownload(id: Long) = container.downloadManagerRepository.pauseDownload(id)
    fun resumeDownload(id: Long) = container.downloadManagerRepository.resumeDownload(id)
    fun cancelDownload(id: Long) = container.downloadManagerRepository.cancelDownload(id)
    fun deleteDownload(id: Long) = container.downloadManagerRepository.deleteDownload(id)
    fun openDownloadIntent(item: DownloadEntity) = container.downloadManagerRepository.openFileIntent(item)
    fun shareDownloadIntent(item: DownloadEntity) = container.downloadManagerRepository.shareFileIntent(item)

    // --- Settings & Privacy ---
    fun updateConnectTimeout(seconds: Int) {
        viewModelScope.launch {
            container.settingsPreferences.setConnectTimeoutSeconds(seconds)
            syncSettingsIfSignedIn()
        }
    }

    fun updateRemoteDns(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsPreferences.setRemoteDnsEnabled(enabled)
            syncSettingsIfSignedIn()
        }
    }

    fun updateHttpsOnly(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsPreferences.setHttpsOnlyUpgrade(enabled)
            syncSettingsIfSignedIn()
        }
    }

    fun updateBlockThirdPartyCookies(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsPreferences.setBlockThirdPartyCookies(enabled)
            syncSettingsIfSignedIn()
        }
    }

    fun updateDesktopDefault(enabled: Boolean) {
        viewModelScope.launch { container.settingsPreferences.setDesktopModeDefault(enabled) }
    }

    fun updatePrivateDefault(enabled: Boolean) {
        viewModelScope.launch { container.settingsPreferences.setPrivateModeDefault(enabled) }
    }

    fun updateSearchEngine(engine: SearchEngineOption) {
        viewModelScope.launch {
            container.settingsPreferences.setSearchEngine(engine)
            syncSettingsIfSignedIn()
        }
    }

    fun clearBrowserData(clearHistory: Boolean, clearCookies: Boolean, clearBookmarks: Boolean) {
        viewModelScope.launch {
            if (clearHistory) withContext(Dispatchers.IO) { container.proxyRepository.clearHistory() }
            if (clearBookmarks) withContext(Dispatchers.IO) { container.proxyRepository.clearBookmarks() }
            if (clearCookies) {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                _tabs.value.forEach { webViewPool.get(it.id)?.clearCache(true) }
            }
            _statusBanner.value = "Browser data cleared."
        }
    }

    fun onGoogleUserSignedIn(user: FirebaseUser?) {
        if (user == null) return
        viewModelScope.launch {
            container.userProfileRepository.ensureProfileInitialized(settings.value)
        }
    }

    private suspend fun syncSettingsIfSignedIn() {
        container.userProfileRepository.syncBrowserPreferences(settings.value)
    }

    override fun onCleared() {
        super.onCleared()
        webViewPool.destroyAll()
        container.proxyConnectionManager.release()
    }
}
