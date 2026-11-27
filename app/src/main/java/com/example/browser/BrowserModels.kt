package com.example.browser

import android.webkit.WebView
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "https://www.google.com",
    val isIncognito: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isSecureHttps: Boolean = false,
    val sslErrorMessage: String? = null,
    val lastError: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

class WebViewPool {
    private val views = mutableMapOf<String, WebView>()

    fun get(tabId: String): WebView? = views[tabId]

    fun put(tabId: String, webView: WebView) {
        views[tabId] = webView
    }

    fun removeAndDestroy(tabId: String) {
        views.remove(tabId)?.let { wv ->
            wv.stopLoading()
            wv.destroy()
        }
    }

    fun destroyAll() {
        views.values.forEach { wv ->
            wv.stopLoading()
            wv.destroy()
        }
        views.clear()
    }
}
