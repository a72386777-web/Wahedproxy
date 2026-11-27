package com.example.network

import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import com.example.data.local.ProxyDao
import kotlinx.coroutines.runBlocking
import okhttp3.Credentials
import okhttp3.Interceptor
import java.nio.charset.StandardCharsets
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import java.io.ByteArrayInputStream
import java.io.Closeable

/**
 * Core OkHttp Interceptor that enforces routing through the active SOCKS5 or HTTP
 * proxy profile stored in the database, fails closed when no proxy is connected,
 * and meters proxied RX/TX byte telemetry.
 */
class ZeXaNProxyInterceptor(
    private val proxyDao: ProxyDao,
    private val activeProxyIdProvider: () -> Long?,
    private val activeProxyProfileProvider: () -> ProxyProfile?,
    private val proxyModeProvider: () -> Boolean,
    private val onBytesTransferred: (txBytes: Long, rxBytes: Long) -> Unit = { _, _ -> }
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val proxyModeEnabled = proxyModeProvider()

        // Resolve the active proxy profile from memory or Room DB source of truth
        val activeProxy = activeProxyProfileProvider() ?: run {
            val id = activeProxyIdProvider()
            if (id != null && id > 0L) {
                runBlocking { proxyDao.getById(id)?.toDomain() }
            } else null
        }

        if (proxyModeEnabled && activeProxy == null) {
            throw ProxyConnectionException("Fail-closed: Proxy Mode is active, but no proxy profile is connected.")
        }

        val requestBuilder = originalRequest.newBuilder()
        if (originalRequest.header("User-Agent").isNullOrBlank()) {
            requestBuilder.header("User-Agent", MOBILE_CHROME_USER_AGENT)
        }
        if (activeProxy != null) {
            if (activeProxy.host.isBlank() || activeProxy.port !in 1..65535) {
                throw ProxyConnectionException("Invalid active proxy endpoint configured.")
            }
            // Enforce Proxy-Authorization for authenticated HTTP proxies on plain HTTP calls
            // (HTTPS CONNECT tunnels authenticate via ProxyTunnelEngine's proxyAuthenticator / LocalProxyRelay).
            if (activeProxy.protocol == ProxyProtocol.HTTP &&
                activeProxy.hasAuth &&
                !originalRequest.isHttps &&
                originalRequest.header("Proxy-Authorization").isNullOrBlank()
            ) {
                val credential = Credentials.basic(
                    activeProxy.username,
                    activeProxy.password,
                    StandardCharsets.UTF_8
                )
                requestBuilder.header("Proxy-Authorization", credential)
            }
            requestBuilder.tag(ProxyProfile::class.java, activeProxy)
        }

        val request = requestBuilder.build()

        val txEstimate = (request.url.toString().length +
            request.headers.toString().length +
            (request.body?.contentLength()?.coerceAtLeast(0L) ?: 0L)).toLong()
        if (txEstimate > 0L) {
            onBytesTransferred(txEstimate, 0L)
        }

        val response = chain.proceed(request)
        val body = response.body ?: return response
        val wrappedBody = MeteredResponseBody(body) { rxBytes ->
            if (rxBytes > 0L) onBytesTransferred(0L, rxBytes)
        }
        return response.newBuilder().body(wrappedBody).build()
    }

    private class MeteredResponseBody(
        private val delegate: okhttp3.ResponseBody,
        private val onBytesRead: (Long) -> Unit
    ) : okhttp3.ResponseBody() {
        private val countedSource by lazy {
            object : ForwardingSource(delegate.source()) {
                override fun read(sink: Buffer, byteCount: Long): Long {
                    val bytesRead = super.read(sink, byteCount)
                    if (bytesRead > 0L) {
                        onBytesRead(bytesRead)
                    }
                    return bytesRead
                }
            }.buffer()
        }

        override fun contentType() = delegate.contentType()
        override fun contentLength() = delegate.contentLength()
        override fun source(): okio.BufferedSource = countedSource
        override fun close() = delegate.close()
    }

    companion object {
        const val MOBILE_CHROME_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.6478.122 Mobile Safari/537.36"
    }
}

/**
 * Pooled OkHttp browser networking engine wired to ZeXaNProxyInterceptor and the active
 * SOCKS5/HTTP proxy profile from the database. Used by WebView.shouldInterceptRequest
 * to route browser HTTP/HTTPS traffic through the active proxy and synchronize CookieManager.
 */
class ProxiedBrowserEngine(
    private val proxyDao: ProxyDao,
    private val activeProxyIdProvider: () -> Long?,
    private val activeProxyProfileProvider: () -> ProxyProfile?,
    private val proxyModeProvider: () -> Boolean,
    private val onBytesTransferred: (txBytes: Long, rxBytes: Long) -> Unit
) : Closeable {

    private val lock = Any()
    private var cachedProxyKey: String? = null
    private var cachedHandle: ProxiedOkHttpClient? = null
    private var cachedClient: OkHttpClient? = null

    private fun getOrBuildClient(proxy: ProxyProfile, timeoutMs: Int, remoteDns: Boolean): OkHttpClient {
        val key = "${proxy.id}:${proxy.protocol.name}:${proxy.host}:${proxy.port}:${proxy.username}:${proxy.password.hashCode()}:$timeoutMs:$remoteDns"
        synchronized(lock) {
            val existing = cachedClient
            if (existing != null && cachedProxyKey == key) {
                return existing
            }
            cachedHandle?.close()
            val interceptor = ZeXaNProxyInterceptor(
                proxyDao = proxyDao,
                activeProxyIdProvider = activeProxyIdProvider,
                activeProxyProfileProvider = activeProxyProfileProvider,
                proxyModeProvider = proxyModeProvider,
                onBytesTransferred = onBytesTransferred
            )
            val baseHandle = ProxyTunnelEngine.createProxiedOkHttpClient(
                proxy = proxy,
                timeoutMs = timeoutMs,
                remoteDnsEnabled = remoteDns
            )
            val browserClient = baseHandle.client.newBuilder()
                .followRedirects(true)
                .followSslRedirects(true)
                .addInterceptor(interceptor)
                .build()
            cachedHandle = baseHandle
            cachedClient = browserClient
            cachedProxyKey = key
            return browserClient
        }
    }

    fun resetClient() {
        synchronized(lock) {
            cachedProxyKey = null
            cachedClient = null
            try { cachedHandle?.close() } catch (_: Exception) {}
            cachedHandle = null
        }
    }

    /**
     * Intercepts WebView GET/HEAD requests through the OkHttp proxy interceptor engine.
     * POST/PUT/DELETE and Range media streaming requests return null when ProxyController
     * is active so request bodies and media streams pass untouched through LocalProxyRelay.
     */
    fun interceptWebViewRequest(
        view: WebView?,
        request: WebResourceRequest,
        timeoutMs: Int,
        remoteDns: Boolean,
        webViewProxySupported: Boolean
    ): WebResourceResponse? {
        val url = request.url?.toString().orEmpty()
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }

        val proxyMode = proxyModeProvider()
        val activeProxy = activeProxyProfileProvider()
        if (proxyMode && activeProxy == null) {
            return blockedResponse("Blocked: ZeXaN Proxy Mode is enabled, but no proxy is connected.")
        }

        // Direct Mode: allow WebView to proceed directly
        if (!proxyMode || activeProxy == null) {
            return null
        }

        val method = request.method.uppercase()
        val hasRange = request.requestHeaders.keys.any { it.equals("Range", ignoreCase = true) }

        // If ProxyController is active, let POST/PUT/PATCH/DELETE (which lack bodies in shouldInterceptRequest)
        // and Range video chunks stream natively through LocalProxyRelay -> upstream proxy.
        // If ProxyController is NOT supported on this device, fail closed for non-GET/HEAD writes so traffic never leaks.
        if ((method != "GET" && method != "HEAD") || hasRange) {
            return if (webViewProxySupported) {
                null
            } else {
                blockedResponse("Blocked: $method requests require WebView PROXY_OVERRIDE support when Proxy Mode is active.")
            }
        }

        return try {
            val client = getOrBuildClient(activeProxy, timeoutMs, remoteDns)
            val reqBuilder = Request.Builder().url(url)
            if (method == "HEAD") {
                reqBuilder.head()
            } else {
                reqBuilder.get()
            }

            request.requestHeaders.forEach { (k, v) ->
                if (!k.equals("If-None-Match", ignoreCase = true) &&
                    !k.equals("If-Modified-Since", ignoreCase = true) &&
                    !k.equals("Accept-Encoding", ignoreCase = true) &&
                    !k.equals("Host", ignoreCase = true) &&
                    !k.equals("Content-Length", ignoreCase = true)
                ) {
                    reqBuilder.header(k, v)
                }
            }

            // Inject CookieManager cookies into the OkHttp request
            val cookieManager = runCatching { CookieManager.getInstance() }.getOrNull()
            val existingCookieHeader = request.requestHeaders.entries
                .firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value
            if (existingCookieHeader.isNullOrBlank()) {
                val cmCookie = cookieManager?.getCookie(url)
                if (!cmCookie.isNullOrBlank()) {
                    reqBuilder.header("Cookie", cmCookie)
                }
            }

            val okResponse = client.newCall(reqBuilder.build()).execute()
            val finalUrl = okResponse.request.url.toString()

            // Persist all Set-Cookie headers back into WebView CookieManager
            if (cookieManager != null) {
                okResponse.headers("Set-Cookie").forEach { setCookie ->
                    cookieManager.setCookie(finalUrl, setCookie)
                }
                cookieManager.flush()
            }

            // If a main-frame navigation redirected to a different URL (e.g. mail.google.com -> accounts.google.com),
            // instruct WebView to navigate to the final URL so address bar & origin match cleanly.
            if (request.isForMainFrame && !urlsEquivalent(url, finalUrl) && view != null) {
                okResponse.close()
                view.post { view.loadUrl(finalUrl) }
                return WebResourceResponse(
                    "text/html",
                    "UTF-8",
                    200,
                    "OK",
                    mapOf("Cache-Control" to "no-store"),
                    ByteArrayInputStream(ByteArray(0))
                )
            }

            val headersMap = linkedMapOf<String, String>()
            for (i in 0 until okResponse.headers.size) {
                val name = okResponse.headers.name(i)
                val value = okResponse.headers.value(i)
                if (!name.equals("Content-Encoding", ignoreCase = true) &&
                    !name.equals("Content-Length", ignoreCase = true) &&
                    !name.equals("Transfer-Encoding", ignoreCase = true)
                ) {
                    headersMap[name] = value
                }
            }

            val rawContentType = okResponse.header("Content-Type").orEmpty()
            val mimeType = rawContentType.substringBefore(";").trim().ifBlank { "text/html" }
            val charset = Regex("charset=([^;\\s]+)", RegexOption.IGNORE_CASE)
                .find(rawContentType)?.groupValues?.getOrNull(1)?.trim()?.trim('"') ?: "UTF-8"

            val safeStatusCode = if (okResponse.code in 300..399) 200 else okResponse.code.coerceIn(100, 599)
            val reason = okResponse.message.ifBlank { "OK" }
            val body = okResponse.body
            val stream = if (body != null) {
                body.byteStream()
            } else {
                okResponse.close()
                ByteArrayInputStream(ByteArray(0))
            }

            WebResourceResponse(mimeType, charset, safeStatusCode, reason, headersMap, stream)
        } catch (e: Exception) {
            if (webViewProxySupported) {
                // Fall back to LocalProxyRelay when ProxyController is active for special subresources,
                // unless proxy was explicitly disconnected
                if (proxyModeProvider() && activeProxyProfileProvider() == null) {
                    blockedResponse(e.message ?: "Proxy disconnected")
                } else {
                    null
                }
            } else {
                blockedResponse("Proxy request failed: ${e.message ?: "Network error"}")
            }
        }
    }

    private fun urlsEquivalent(a: String, b: String): Boolean {
        val normA = a.trimEnd('/')
        val normB = b.trimEnd('/')
        return normA.equals(normB, ignoreCase = true)
    }

    private fun blockedResponse(message: String): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            503,
            "Service Unavailable",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(message.toByteArray())
        )
    }

    override fun close() {
        resetClient()
    }
}
