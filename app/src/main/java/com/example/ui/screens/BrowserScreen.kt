package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.browser.BrowserTab
import com.example.browser.WebViewPool
import com.example.data.local.BookmarkEntity
import com.example.data.local.BrowserSettings
import com.example.network.ConnectionState
import com.example.network.ProxiedBrowserEngine
import com.example.network.ProxyProfile
import com.example.network.ZeXaNProxyInterceptor
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.NeonPurpleBright
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZeXaNBlack
import com.example.ui.theme.ZeXaNDeepNavy
import com.example.ui.theme.ZeXaNGlassCard
import com.example.ui.theme.ZeXaNSurfaceElevated
import java.io.ByteArrayInputStream

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    tabs: List<BrowserTab>,
    activeTabId: String?,
    webViewPool: WebViewPool,
    proxiedBrowserEngine: ProxiedBrowserEngine,
    bookmarks: List<BookmarkEntity>,
    proxies: List<ProxyProfile>,
    connectionState: ConnectionState,
    settings: BrowserSettings,
    webViewProxySupported: Boolean,
    onResolveUrl: (String) -> String,
    onUpdateTab: (String, (BrowserTab) -> BrowserTab) -> Unit,
    onRecordVisit: (String, String, String) -> Unit,
    onSelectTab: (String) -> Unit,
    onCreateTab: (String, Boolean) -> Unit,
    onCloseTab: (String) -> Unit,
    onToggleBookmark: (String, String) -> Unit,
    onEnqueueDownload: (String, String?, String?, Long) -> Unit,
    onConnectProxy: (ProxyProfile) -> Unit,
    onDisconnectProxy: () -> Unit,
    onSwitchToDirectMode: () -> Unit,
    onOpenProxiesTab: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onBackToHome: () -> Unit
) {
    val context = LocalContext.current
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    BackHandler {
        val wv = activeTab?.let { webViewPool.get(it.id) }
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBackToHome()
        }
    }

    if (activeTab == null) {
        LaunchedEffect(Unit) { onCreateTab("https://www.google.com", settings.privateModeDefault) }
        return
    }

    var urlBarText by remember(activeTab.id, activeTab.url) { mutableStateOf(activeTab.url) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showProxySheet by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findMatchInfo by remember { mutableStateOf("0/0") }

    val isBookmarked = remember(bookmarks, activeTab.url) {
        bookmarks.any { it.url == activeTab.url }
    }

    val isProxyBlocked = settings.proxyModeEnabled && connectionState !is ConnectionState.Connected

    // Reload when proxy connects if previous error/block occurred
    var prevConnectedId by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(connectionState) {
        if (connectionState is ConnectionState.Connected && prevConnectedId != connectionState.proxy.id) {
            prevConnectedId = connectionState.proxy.id
            webViewPool.get(activeTab.id)?.let { wv ->
                if (wv.url.isNullOrBlank()) wv.loadUrl(activeTab.url) else wv.reload()
            }
        } else if (connectionState !is ConnectionState.Connected) {
            prevConnectedId = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZeXaNBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Top Omnibox & Proxy Pill Header
        Surface(
            color = ZeXaNDeepNavy,
            border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.25f))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onBackToHome,
                        modifier = Modifier.size(44.dp).testTag("browser_home_button")
                    ) {
                        Icon(Icons.Default.Home, contentDescription = "Home", tint = CyberCyan)
                    }

                    ProxyIndicatorPill(
                        connectionState = connectionState,
                        proxyModeEnabled = settings.proxyModeEnabled,
                        onClick = { showProxySheet = true }
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    if (activeTab.isIncognito) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = NeonPurple.copy(alpha = 0.22f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.VisibilityOff,
                                    contentDescription = "Private tab",
                                    tint = NeonPurpleBright,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("PRIVATE", style = MaterialTheme.typography.labelSmall, color = NeonPurpleBright)
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            val wv = webViewPool.get(activeTab.id)
                            if (activeTab.isLoading) wv?.stopLoading() else wv?.reload()
                        },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = if (activeTab.isLoading) "Stop" else "Refresh",
                            tint = TextPrimary
                        )
                    }
                }

                // URL Input Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = urlBarText,
                        onValueChange = { urlBarText = it },
                        leadingIcon = {
                            Icon(
                                imageVector = if (activeTab.isSecureHttps) Icons.Default.Lock else Icons.Default.Public,
                                contentDescription = if (activeTab.isSecureHttps) "HTTPS Secure" else "Web",
                                tint = if (activeTab.isSecureHttps) StatusConnected else TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                val resolved = onResolveUrl(urlBarText)
                                urlBarText = resolved
                                onUpdateTab(activeTab.id) { it.copy(url = resolved, lastError = null, sslErrorMessage = null) }
                                if (!isProxyBlocked) {
                                    webViewPool.get(activeTab.id)?.loadUrl(resolved)
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("browser_url_input")
                    )
                }

                if (activeTab.isLoading && activeTab.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { activeTab.progress / 100f },
                        color = CyberCyan,
                        trackColor = ZeXaNBlack,
                        modifier = Modifier.fillMaxWidth().height(2.dp)
                    )
                }
            }
        }

        // Find in page bar
        AnimatedVisibility(visible = showFindBar) {
            Surface(color = ZeXaNSurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = { q ->
                            findQuery = q
                            val wv = webViewPool.get(activeTab.id)
                            if (q.isEmpty()) {
                                wv?.clearMatches()
                                findMatchInfo = "0/0"
                            } else {
                                wv?.findAllAsync(q)
                            }
                        },
                        placeholder = { Text("Find in page") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = findMatchInfo,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    IconButton(onClick = { webViewPool.get(activeTab.id)?.findNext(false) }) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match", tint = TextPrimary)
                    }
                    IconButton(onClick = { webViewPool.get(activeTab.id)?.findNext(true) }) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match", tint = TextPrimary)
                    }
                    IconButton(onClick = {
                        showFindBar = false
                        findQuery = ""
                        webViewPool.get(activeTab.id)?.clearMatches()
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Close find", tint = TextSecondary)
                    }
                }
            }
        }

        // 2. Main WebView Viewport OR Fail-Closed Proxy Gate
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (isProxyBlocked) {
                val defaultProxy = proxies.firstOrNull { it.isDefault } ?: proxies.firstOrNull()
                val failureMsg = (connectionState as? ConnectionState.Failed)?.errorMessage
                    ?: if (connectionState is ConnectionState.Connecting) {
                        "Connecting to ${connectionState.proxy.name}..."
                    } else {
                        "Proxy Mode is active, but no proxy is connected. ZeXaN blocks direct connections so your real IP is never leaked."
                    }

                ProxyNoticeOverlay(
                    title = when (connectionState) {
                        is ConnectionState.Failed -> "Proxy Connection Failed"
                        is ConnectionState.Connecting -> "Establishing Proxy Tunnel..."
                        else -> "Proxy Not Connected"
                    },
                    message = failureMsg,
                    primaryLabel = if (defaultProxy != null) "Connect ${defaultProxy.name}" else "Add / Select Proxy",
                    onPrimary = {
                        if (defaultProxy != null) onConnectProxy(defaultProxy) else onOpenProxiesTab()
                    },
                    secondaryLabel = "Browse Direct (Disable Proxy)",
                    onSecondary = onSwitchToDirectMode
                )
            } else {
                key(activeTab.id) {
                    ZeXaNWebView(
                        tab = activeTab,
                        settings = settings,
                        isProxyModeBlocked = isProxyBlocked,
                        webViewProxySupported = webViewProxySupported,
                        proxiedBrowserEngine = proxiedBrowserEngine,
                        webViewPool = webViewPool,
                        onUpdateTab = { transform -> onUpdateTab(activeTab.id, transform) },
                        onUrlChanged = { newUrl -> urlBarText = newUrl },
                        onRecordVisit = { title, url -> onRecordVisit(activeTab.id, title, url) },
                        onCreateTab = onCreateTab,
                        onFindMatchUpdate = { activeIdx, total ->
                            findMatchInfo = if (total == 0) "0/0" else "${activeIdx + 1}/$total"
                        },
                        onDownload = onEnqueueDownload
                    )
                }

                // SSL / Page Error Banner if triggered
                val errorNotice = activeTab.sslErrorMessage ?: activeTab.lastError
                if (errorNotice != null) {
                    Surface(
                        color = StatusError.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(errorNotice, style = MaterialTheme.typography.bodySmall, color = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    onUpdateTab(activeTab.id) { it.copy(sslErrorMessage = null, lastError = null) }
                                }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // 3. One-Handed Bottom Browser Toolbar
        Surface(
            color = ZeXaNDeepNavy,
            border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { webViewPool.get(activeTab.id)?.goBack() },
                    enabled = activeTab.canGoBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = if (activeTab.canGoBack) TextPrimary else TextMuted
                    )
                }

                IconButton(
                    onClick = { webViewPool.get(activeTab.id)?.goForward() },
                    enabled = activeTab.canGoForward,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward",
                        tint = if (activeTab.canGoForward) TextPrimary else TextMuted
                    )
                }

                // Multi-tab switcher badge
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showTabsSheet = true }
                        .testTag("browser_tabs_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.5.dp, CyberCyan)
                    ) {
                        Text(
                            text = "${tabs.size}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = CyberCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { onToggleBookmark(activeTab.title, activeTab.url) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Bookmark page",
                        tint = if (isBookmarked) NeonPurpleBright else TextPrimary
                    )
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.size(48.dp).testTag("browser_more_button")
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Browser menu", tint = TextPrimary)
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (activeTab.isDesktopMode) "Mobile Site" else "Desktop Site") },
                            leadingIcon = { Icon(Icons.Default.DesktopWindows, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                val nextDesktop = !activeTab.isDesktopMode
                                onUpdateTab(activeTab.id) { it.copy(isDesktopMode = nextDesktop) }
                                webViewPool.get(activeTab.id)?.let { wv ->
                                    wv.settings.userAgentString = if (nextDesktop) {
                                        DESKTOP_USER_AGENT
                                    } else {
                                        ZeXaNProxyInterceptor.MOBILE_CHROME_USER_AGENT
                                    }
                                    wv.settings.useWideViewPort = nextDesktop
                                    wv.settings.loadWithOverviewMode = nextDesktop
                                    wv.reload()
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Find in Page") },
                            leadingIcon = { Icon(Icons.Default.FindInPage, contentDescription = null) },
                            onClick = { showOverflowMenu = false; showFindBar = true }
                        )
                        DropdownMenuItem(
                            text = { Text("Share Webpage") },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                            onClick = {
                                showOverflowMenu = false
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, activeTab.title)
                                    putExtra(Intent.EXTRA_TEXT, activeTab.url)
                                }
                                context.startActivity(Intent.createChooser(share, "Share webpage"))
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Downloads") },
                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                            onClick = { showOverflowMenu = false; onOpenDownloads() }
                        )
                        DropdownMenuItem(
                            text = { Text("Bookmarks") },
                            leadingIcon = { Icon(Icons.Default.Bookmark, contentDescription = null) },
                            onClick = { showOverflowMenu = false; onOpenBookmarks() }
                        )
                        DropdownMenuItem(
                            text = { Text("History") },
                            leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                            onClick = { showOverflowMenu = false; onOpenHistory() }
                        )
                    }
                }
            }
        }
    }

    // Tab Switcher Bottom Sheet
    if (showTabsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTabsSheet = false },
            containerColor = ZeXaNSurfaceElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onCreateTab("https://www.google.com", false)
                            showTabsSheet = false
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ZeXaNBlack)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Tab")
                    }
                    OutlinedButton(
                        onClick = {
                            onCreateTab("https://duckduckgo.com", true)
                            showTabsSheet = false
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Private Tab")
                    }
                }

                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tabs, key = { it.id }) { t ->
                        val isCurrent = t.id == activeTab.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onSelectTab(t.id)
                                    showTabsSheet = false
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) CyberCyan.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f),
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) CyberCyan else Color.White.copy(alpha = 0.1f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (t.isIncognito) Icons.Default.VisibilityOff else Icons.Default.Public,
                                    contentDescription = null,
                                    tint = if (t.isIncognito) NeonPurpleBright else CyberCyan
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = t.title.ifBlank { "Tab" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = t.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onCloseTab(t.id) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close tab", tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Quick Proxy Switcher Bottom Sheet
    if (showProxySheet) {
        ModalBottomSheet(
            onDismissRequest = { showProxySheet = false },
            containerColor = ZeXaNSurfaceElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Browser Proxy Routing", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (connectionState is ConnectionState.Connected) {
                        Button(
                            onClick = { onDisconnectProxy(); showProxySheet = false },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StatusError.copy(alpha = 0.2f),
                                contentColor = StatusError
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Disconnect")
                        }
                    }
                    OutlinedButton(
                        onClick = { onSwitchToDirectMode(); showProxySheet = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Direct Mode")
                    }
                    OutlinedButton(
                        onClick = { showProxySheet = false; onOpenProxiesTab() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Manage")
                    }
                }

                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(proxies, key = { it.id }) { proxy ->
                        val active = connectionState is ConnectionState.Connected && connectionState.proxy.id == proxy.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onConnectProxy(proxy)
                                    showProxySheet = false
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) StatusConnected.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f),
                            border = BorderStroke(1.dp, if (active) StatusConnected else NeonPurple.copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(proxy.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(
                                        "${proxy.protocol.label} • ${proxy.endpointLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                if (active) {
                                    Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = StatusConnected)
                                } else {
                                    Icon(Icons.Default.Bolt, contentDescription = "Connect", tint = CyberCyan)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ZeXaNWebView(
    tab: BrowserTab,
    settings: BrowserSettings,
    isProxyModeBlocked: Boolean,
    webViewProxySupported: Boolean,
    proxiedBrowserEngine: ProxiedBrowserEngine,
    webViewPool: WebViewPool,
    onUpdateTab: ((BrowserTab) -> BrowserTab) -> Unit,
    onUrlChanged: (String) -> Unit,
    onRecordVisit: (String, String) -> Unit,
    onCreateTab: (String, Boolean) -> Unit,
    onFindMatchUpdate: (Int, Int) -> Unit,
    onDownload: (String, String?, String?, Long) -> Unit
) {
    val context = LocalContext.current
    val latestProxyBlocked by rememberUpdatedState(isProxyModeBlocked)
    val latestProxySupported by rememberUpdatedState(webViewProxySupported)
    val latestSettings by rememberUpdatedState(settings)
    val latestOnUpdateTab by rememberUpdatedState(onUpdateTab)
    val latestOnUrlChanged by rememberUpdatedState(onUrlChanged)
    val latestOnRecordVisit by rememberUpdatedState(onRecordVisit)
    val latestOnCreateTab by rememberUpdatedState(onCreateTab)
    val latestOnFindMatchUpdate by rememberUpdatedState(onFindMatchUpdate)
    val latestOnDownload by rememberUpdatedState(onDownload)

    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customVideoCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        pendingFileCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        pendingFileCallback = null
    }

    BackHandler(enabled = customVideoView != null) {
        customVideoCallback?.onCustomViewHidden()
        customVideoView = null
        customVideoCallback = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val existing = webViewPool.get(tab.id)
                if (existing != null) {
                    existing
                } else {
                    WebView(ctx).apply {
                        this.settings.javaScriptEnabled = true
                        this.settings.domStorageEnabled = true
                        this.settings.databaseEnabled = !tab.isIncognito
                        this.settings.setSupportZoom(true)
                        this.settings.builtInZoomControls = true
                        this.settings.displayZoomControls = false
                        this.settings.useWideViewPort = tab.isDesktopMode
                        this.settings.loadWithOverviewMode = tab.isDesktopMode
                        this.settings.mediaPlaybackRequiresUserGesture = false
                        this.settings.setSupportMultipleWindows(true)
                        this.settings.javaScriptCanOpenWindowsAutomatically = true
                        this.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        this.settings.allowFileAccess = false
                        this.settings.allowContentAccess = true
                        this.settings.userAgentString = if (tab.isDesktopMode) {
                            DESKTOP_USER_AGENT
                        } else {
                            ZeXaNProxyInterceptor.MOBILE_CHROME_USER_AGENT
                        }
                        if (tab.isIncognito) {
                            this.settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        }

                        CookieManager.getInstance().setAcceptCookie(!tab.isIncognito)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(
                            this,
                            !tab.isIncognito && !settings.blockThirdPartyCookies
                        )

                        setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                            latestOnFindMatchUpdate(activeMatchOrdinal, numberOfMatches)
                        }

                        setDownloadListener { url, _, contentDisposition, mimeType, contentLength ->
                            if (url != null) {
                                latestOnDownload(url, contentDisposition, mimeType, contentLength)
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                latestOnUpdateTab { it.copy(progress = newProgress) }
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) {
                                    latestOnUpdateTab { it.copy(title = title) }
                                }
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                pendingFileCallback?.onReceiveValue(null)
                                pendingFileCallback = filePathCallback
                                val acceptTypes = fileChooserParams?.acceptTypes
                                    ?.mapNotNull { raw ->
                                        val trimmed = raw.trim()
                                        when {
                                            trimmed.isEmpty() -> null
                                            trimmed.contains("/") -> trimmed
                                            trimmed.startsWith(".") -> MimeTypeMap.getSingleton()
                                                .getMimeTypeFromExtension(trimmed.removePrefix("."))
                                            else -> null
                                        }
                                    }
                                    ?.distinct()
                                    ?.toTypedArray()
                                    ?.takeIf { it.isNotEmpty() }
                                    ?: arrayOf("*/*")
                                return try {
                                    fileChooserLauncher.launch(acceptTypes)
                                    true
                                } catch (_: Exception) {
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = null
                                    false
                                }
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val hitUrl = view?.hitTestResult?.extra
                                if (!hitUrl.isNullOrBlank() &&
                                    (hitUrl.startsWith("http://", ignoreCase = true) ||
                                        hitUrl.startsWith("https://", ignoreCase = true))
                                ) {
                                    latestOnCreateTab(hitUrl, tab.isIncognito)
                                    return false
                                }
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val tempWebView = WebView(ctx).apply {
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            v: WebView?,
                                            req: WebResourceRequest?
                                        ): Boolean {
                                            val target = req?.url?.toString().orEmpty()
                                            if (target.startsWith("http://", ignoreCase = true) ||
                                                target.startsWith("https://", ignoreCase = true)
                                            ) {
                                                latestOnCreateTab(target, tab.isIncognito)
                                            }
                                            v?.destroy()
                                            return true
                                        }
                                    }
                                }
                                transport.webView = tempWebView
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                customVideoCallback?.onCustomViewHidden()
                                customVideoView = view
                                customVideoCallback = callback
                            }

                            override fun onHideCustomView() {
                                customVideoView = null
                                customVideoCallback?.onCustomViewHidden()
                                customVideoCallback = null
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                if (request == null) return null
                                if (latestProxyBlocked) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "UTF-8",
                                        ByteArrayInputStream("Blocked: Proxy not connected".toByteArray())
                                    )
                                }
                                return proxiedBrowserEngine.interceptWebViewRequest(
                                    view = view,
                                    request = request,
                                    timeoutMs = latestSettings.connectTimeoutSeconds * 1000,
                                    remoteDns = latestSettings.remoteDnsEnabled,
                                    webViewProxySupported = latestProxySupported
                                )
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val url = uri.toString()
                                val scheme = uri.scheme?.lowercase().orEmpty()
                                if (scheme == "http" || scheme == "https") {
                                    return false
                                }
                                if (scheme == "intent") {
                                    return try {
                                        val parsed = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                                        val fallback = parsed.getStringExtra("browser_fallback_url")
                                        if (!fallback.isNullOrBlank() &&
                                            (fallback.startsWith("http://", true) ||
                                                fallback.startsWith("https://", true))
                                        ) {
                                            view?.loadUrl(fallback)
                                        }
                                        true
                                    } catch (_: Exception) {
                                        true
                                    }
                                }
                                if (scheme == "mailto" || scheme == "tel" || scheme == "sms") {
                                    return try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        true
                                    } catch (_: Exception) {
                                        true
                                    }
                                }
                                // Keep custom app-scheme links (fb://, vnd.youtube://, instagram://) inside browser
                                return true
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                val u = url.orEmpty()
                                latestOnUrlChanged(u)
                                latestOnUpdateTab {
                                    it.copy(
                                        url = u.ifBlank { it.url },
                                        isLoading = true,
                                        isSecureHttps = u.startsWith("https://", ignoreCase = true),
                                        canGoBack = view?.canGoBack() ?: false,
                                        canGoForward = view?.canGoForward() ?: false,
                                        sslErrorMessage = null,
                                        lastError = null
                                    )
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                val u = url.orEmpty()
                                val title = view?.title.orEmpty().ifBlank { u }
                                latestOnUpdateTab {
                                    it.copy(
                                        url = u.ifBlank { it.url },
                                        title = title,
                                        isLoading = false,
                                        progress = 100,
                                        isSecureHttps = u.startsWith("https://", ignoreCase = true),
                                        canGoBack = view?.canGoBack() ?: false,
                                        canGoForward = view?.canGoForward() ?: false
                                    )
                                }
                                if (u.startsWith("http")) {
                                    latestOnRecordVisit(title, u)
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                // Strictly enforce certificate validation: cancel untrusted SSL
                                handler?.cancel()
                                latestOnUpdateTab {
                                    it.copy(
                                        isLoading = false,
                                        sslErrorMessage = "Blocked untrusted HTTPS certificate (${error?.primaryError ?: "SSL error"})."
                                    )
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    latestOnUpdateTab {
                                        it.copy(
                                            isLoading = false,
                                            lastError = "Page load failed: ${error?.description ?: "Proxy or network error"}"
                                        )
                                    }
                                }
                            }
                        }

                        webViewPool.put(tab.id, this)
                        loadUrl(tab.url)
                    }
                }
            },
            update = { wv ->
                CookieManager.getInstance().setAcceptThirdPartyCookies(
                    wv,
                    !tab.isIncognito && !settings.blockThirdPartyCookies
                )
                if (wv.url.isNullOrBlank() && !isProxyModeBlocked) {
                    wv.loadUrl(tab.url)
                }
            }
        )

        customVideoView?.let { videoView ->
            AndroidView(
                factory = { videoView },
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        }
    }
}

@Composable
private fun ProxyNoticeOverlay(
    title: String,
    message: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZeXaNBlack)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = StatusWarning,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Button(
                    onClick = onPrimary,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ZeXaNBlack),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(primaryLabel, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onSecondary,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(secondaryLabel)
                }
            }
        }
    }
}
