package com.example.network

import android.content.Context
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.data.local.ProxyDao
import com.example.data.local.SettingsPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Central coordinator for ZeXaN browser-only proxy connections.
 * Never sets a system-wide VPN; configures WebView ProxyController to route through LocalProxyRelay.
 */
class ProxyConnectionManager(
    private val context: Context,
    private val proxyDao: ProxyDao,
    private val settingsPreferences: SettingsPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainExecutor = Executors.newSingleThreadExecutor()
    private val relay = LocalProxyRelay()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    val trafficStats: StateFlow<TrafficStats> = relay.trafficStats

    private val _webViewProxySupported = MutableStateFlow(true)
    val webViewProxySupported: StateFlow<Boolean> = _webViewProxySupported.asStateFlow()

    private val _isRefreshingIpCheck = MutableStateFlow(false)
    val isRefreshingIpCheck: StateFlow<Boolean> = _isRefreshingIpCheck.asStateFlow()

    @Volatile
    private var cachedProxyModeEnabled: Boolean = true

    @Volatile
    private var cachedActiveProxyId: Long? = null

    val browserEngine = ProxiedBrowserEngine(
        proxyDao = proxyDao,
        activeProxyIdProvider = { cachedActiveProxyId },
        activeProxyProfileProvider = { getActiveProxyForClient() },
        proxyModeProvider = { cachedProxyModeEnabled },
        onBytesTransferred = { tx, rx -> relay.recordExternalBytes(tx, rx) }
    )

    private var connectJob: Job? = null

    init {
        _webViewProxySupported.value = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
        scope.launch {
            settingsPreferences.settingsFlow.collect { s ->
                cachedProxyModeEnabled = s.proxyModeEnabled
                cachedActiveProxyId = s.activeProxyId
            }
        }
    }

    fun getActiveProxyForClient(): ProxyProfile? {
        return when (val st = _connectionState.value) {
            is ConnectionState.Connected -> st.proxy
            else -> null
        }
    }

    fun connect(proxy: ProxyProfile, onComplete: ((Boolean) -> Unit)? = null) {
        connectJob?.cancel()
        connectJob = scope.launch {
            val settings = settingsPreferences.settingsFlow.first()
            val timeoutMs = settings.connectTimeoutSeconds * 1000
            _connectionState.value = ConnectionState.Connecting(
                proxy = proxy,
                stage = "Performing ${proxy.protocol.label} handshake..."
            )

            val testResult = withContext(Dispatchers.IO) {
                ProxyTunnelEngine.testAndVerifyProxy(
                    proxy = proxy,
                    timeoutMs = timeoutMs,
                    remoteDnsEnabled = settings.remoteDnsEnabled
                )
            }

            val now = System.currentTimeMillis()
            if (testResult.success && !testResult.exitIp.isNullOrBlank()) {
                val resolvedCountry = testResult.verifiedCountry ?: "Unknown"
                val matchedCatalog = CountryCatalog.findByNameOrCode(resolvedCountry)
                    ?: CountryCatalog.findByNameOrCode(testResult.countryCode)
                val displayCountry = matchedCatalog?.name ?: resolvedCountry

                val updatedProxy = proxy.copy(
                    status = ProxyStatus.WORKING,
                    latencyMs = testResult.latencyMs,
                    exitIp = testResult.exitIp,
                    verifiedCountry = displayCountry,
                    countryLabel = if (proxy.countryLabel == "Unassigned" && matchedCatalog != null) {
                        matchedCatalog.name
                    } else proxy.countryLabel,
                    lastError = null,
                    lastTestedAt = now,
                    lastUsedAt = now
                )
                withContext(Dispatchers.IO) {
                    proxyDao.update(updatedProxy.toEntity())
                }
                settingsPreferences.setProxyModeEnabled(true)
                settingsPreferences.setActiveProxyId(updatedProxy.id)
                cachedProxyModeEnabled = true
                cachedActiveProxyId = updatedProxy.id
                browserEngine.resetClient()

                val relayPort = withContext(Dispatchers.IO) {
                    relay.resetCounters()
                    val p = relay.start()
                    relay.setUpstreamProxy(
                        proxy = updatedProxy,
                        timeoutSec = settings.connectTimeoutSeconds,
                        remoteDns = settings.remoteDnsEnabled
                    )
                    p
                }

                applyWebViewProxyOverride(relayPort)

                val latency = testResult.latencyMs ?: 0L
                val strengthPercent = computeConnectionPercent(
                    latencyMs = latency,
                    exitIp = testResult.exitIp,
                    verifiedCountry = displayCountry
                )
                _connectionState.value = ConnectionState.Connected(
                    proxy = updatedProxy,
                    exitIp = testResult.exitIp,
                    verifiedCountry = displayCountry,
                    countryCode = testResult.countryCode.orEmpty(),
                    isp = testResult.isp.orEmpty(),
                    connectedAtMs = now,
                    latencyMs = latency,
                    connectionStrengthPercent = strengthPercent,
                    lastIpCheckAtMs = now
                )
                onComplete?.invoke(true)
            } else {
                val errMsg = testResult.errorMessage ?: "Proxy connection verification failed."
                withContext(Dispatchers.IO) {
                    proxyDao.updateTestResult(
                        id = proxy.id,
                        status = ProxyStatus.FAILED.name,
                        latencyMs = null,
                        exitIp = null,
                        verifiedCountry = null,
                        lastError = errMsg,
                        testedAt = now
                    )
                }
                // Fail-closed: keep relay stopped / no upstream so WebView never silently falls back to direct
                relay.setUpstreamProxy(null, settings.connectTimeoutSeconds, settings.remoteDnsEnabled)
                browserEngine.resetClient()
                _connectionState.value = ConnectionState.Failed(
                    proxy = proxy.copy(status = ProxyStatus.FAILED, lastError = errMsg),
                    errorMessage = errMsg,
                    failedAtMs = now
                )
                onComplete?.invoke(false)
            }
        }
    }

    fun disconnect(disableProxyMode: Boolean = false) {
        connectJob?.cancel()
        relay.stop()
        browserEngine.resetClient()
        if (disableProxyMode) {
            cachedProxyModeEnabled = false
            clearWebViewProxyOverride()
            scope.launch { settingsPreferences.setProxyModeEnabled(false) }
        }
        _connectionState.value = ConnectionState.Disconnected
    }

    fun enableDirectMode() {
        disconnect(disableProxyMode = true)
    }

    fun enableProxyMode() {
        cachedProxyModeEnabled = true
        scope.launch {
            settingsPreferences.setProxyModeEnabled(true)
            val activeId = settingsPreferences.settingsFlow.first().activeProxyId
            val candidate = withContext(Dispatchers.IO) {
                (activeId?.let { proxyDao.getById(it) } ?: proxyDao.getDefaultProxy())?.toDomain()
            }
            if (candidate != null) {
                connect(candidate)
            }
        }
    }

    suspend fun testOnly(proxy: ProxyProfile): ProxyTestResult {
        val settings = settingsPreferences.settingsFlow.first()
        val result = withContext(Dispatchers.IO) {
            ProxyTunnelEngine.testAndVerifyProxy(
                proxy = proxy,
                timeoutMs = settings.connectTimeoutSeconds * 1000,
                remoteDnsEnabled = settings.remoteDnsEnabled
            )
        }
        val now = System.currentTimeMillis()
        val matchedCatalog = CountryCatalog.findByNameOrCode(result.verifiedCountry)
            ?: CountryCatalog.findByNameOrCode(result.countryCode)
        val verifiedCountryName = matchedCatalog?.name ?: result.verifiedCountry
        withContext(Dispatchers.IO) {
            proxyDao.updateTestResult(
                id = proxy.id,
                status = if (result.success) ProxyStatus.WORKING.name else ProxyStatus.FAILED.name,
                latencyMs = result.latencyMs,
                exitIp = result.exitIp,
                verifiedCountry = verifiedCountryName,
                lastError = result.errorMessage,
                testedAt = now
            )
        }
        return result
    }

    fun refreshActiveProxyIpCheck(onResult: ((Boolean, String) -> Unit)? = null) {
        val current = _connectionState.value
        if (current is ConnectionState.Connecting || _isRefreshingIpCheck.value) {
            return
        }
        if (current !is ConnectionState.Connected) {
            scope.launch {
                val candidate = withContext(Dispatchers.IO) {
                    val activeId = settingsPreferences.settingsFlow.first().activeProxyId
                    (activeId?.let { proxyDao.getById(it) }
                        ?: proxyDao.getDefaultProxy()
                        ?: proxyDao.getAllOnce().firstOrNull())?.toDomain()
                }
                if (candidate != null) {
                    connect(candidate) { ok ->
                        val st = _connectionState.value
                        if (ok && st is ConnectionState.Connected) {
                            onResult?.invoke(
                                true,
                                "${st.verifiedCountry} (${st.exitIp}) • ${st.connectionStrengthPercent}% Connected"
                            )
                        } else {
                            val err = (st as? ConnectionState.Failed)?.errorMessage ?: "Proxy check failed."
                            onResult?.invoke(false, err)
                        }
                    }
                } else {
                    onResult?.invoke(false, "No proxy saved. Add or select a proxy to connect.")
                }
            }
            return
        }

        scope.launch {
            _isRefreshingIpCheck.value = true
            try {
                val settings = settingsPreferences.settingsFlow.first()
                val testResult = withContext(Dispatchers.IO) {
                    ProxyTunnelEngine.testAndVerifyProxy(
                        proxy = current.proxy,
                        timeoutMs = settings.connectTimeoutSeconds * 1000,
                        remoteDnsEnabled = settings.remoteDnsEnabled
                    )
                }
                val now = System.currentTimeMillis()
                if (testResult.success && !testResult.exitIp.isNullOrBlank()) {
                    val resolvedCountry = testResult.verifiedCountry ?: "Unknown"
                    val matchedCatalog = CountryCatalog.findByNameOrCode(resolvedCountry)
                        ?: CountryCatalog.findByNameOrCode(testResult.countryCode)
                    val displayCountry = matchedCatalog?.name ?: resolvedCountry
                    val latency = testResult.latencyMs ?: current.latencyMs
                    val pct = computeConnectionPercent(latency, testResult.exitIp, displayCountry)

                    val updatedProxy = current.proxy.copy(
                        status = ProxyStatus.WORKING,
                        latencyMs = latency,
                        exitIp = testResult.exitIp,
                        verifiedCountry = displayCountry,
                        lastError = null,
                        lastTestedAt = now
                    )
                    withContext(Dispatchers.IO) {
                        proxyDao.update(updatedProxy.toEntity())
                    }
                    _connectionState.value = current.copy(
                        proxy = updatedProxy,
                        exitIp = testResult.exitIp,
                        verifiedCountry = displayCountry,
                        countryCode = testResult.countryCode.orEmpty(),
                        isp = testResult.isp.orEmpty(),
                        latencyMs = latency,
                        connectionStrengthPercent = pct,
                        lastIpCheckAtMs = now
                    )
                    onResult?.invoke(true, "$displayCountry • ${testResult.exitIp} • $pct% Connected")
                } else {
                    val err = testResult.errorMessage ?: "Live proxy IP check failed."
                    onResult?.invoke(false, err)
                }
            } finally {
                _isRefreshingIpCheck.value = false
            }
        }
    }

    private suspend fun applyWebViewProxyOverride(localPort: Int) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            _webViewProxySupported.value = false
            return
        }
        _webViewProxySupported.value = true
        val config = ProxyConfig.Builder()
            .addProxyRule("http://127.0.0.1:$localPort")
            .build()
        kotlinx.coroutines.withTimeoutOrNull(2500L) {
            kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
                ProxyController.getInstance().setProxyOverride(config, mainExecutor) {
                    if (cont.isActive) cont.resumeWith(Result.success(Unit))
                }
            }
        }
    }

    private fun clearWebViewProxyOverride() {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ProxyController.getInstance().clearProxyOverride(mainExecutor) { }
        }
    }

    fun release() {
        connectJob?.cancel()
        browserEngine.close()
        relay.stop()
        mainExecutor.shutdownNow()
    }
}
