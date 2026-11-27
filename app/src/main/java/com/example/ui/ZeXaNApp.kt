package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.GoogleAuthHelper
import com.example.network.ProxyProfile
import com.example.ui.screens.AddProxyScreen
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProxiesScreen
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZeXaNBackgroundBrush
import com.example.ui.theme.ZeXaNDeepNavy
import com.example.ui.theme.ZeXaNSurfaceElevated
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private object Routes {
    const val HOME = "home"
    const val SERVERS = "servers"
    const val PROXY = "proxy"
    const val PROFILE = "profile"
    const val BROWSER = "browser"
    const val ADD_PROXY = "add_proxy"
    const val DOWNLOADS = "downloads"
    const val HISTORY = "history"
    const val BOOKMARKS = "bookmarks"
    const val QR_SCANNER = "qr_scanner"
}

private data class BottomTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val bottomTabs = listOf(
    BottomTabItem(Routes.HOME, "HOME", Icons.Filled.Home, Icons.Outlined.Home),
    BottomTabItem(Routes.SERVERS, "SERVERS", Icons.Filled.Public, Icons.Outlined.Public),
    BottomTabItem(Routes.PROXY, "PROXY", Icons.Filled.Shield, Icons.Outlined.Shield),
    BottomTabItem(Routes.PROFILE, "PROFILE", Icons.Filled.Person, Icons.Outlined.Person)
)

@Composable
fun ZeXaNApp(viewModel: ZeXaNViewModel) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val currentUser by GoogleAuthHelper.authStateFlow(Firebase.auth)
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    LaunchedEffect(currentUser?.uid) {
        if (currentUser != null) {
            viewModel.onGoogleUserSignedIn(currentUser)
        }
    }

    val proxies by viewModel.proxies.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val frequentHistory by viewModel.frequentHistory.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val trafficStats by viewModel.trafficStats.collectAsStateWithLifecycle()
    val webViewProxySupported by viewModel.webViewProxySupported.collectAsStateWithLifecycle()
    val isRefreshingIpCheck by viewModel.isRefreshingIpCheck.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val testingProxyIds by viewModel.testingProxyIds.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var editingProxy by remember { mutableStateOf<ProxyProfile?>(null) }
    var preselectedCountry by remember { mutableStateOf("Unassigned") }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusBanner()
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.HOME
    val showBottomBar = currentRoute in setOf(Routes.HOME, Routes.SERVERS, Routes.PROXY, Routes.PROFILE)

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openUrlInBrowser(urlOrQuery: String, incognito: Boolean = settings.privateModeDefault) {
        viewModel.openUrlInTab(urlOrQuery, incognito)
        navController.navigate(Routes.BROWSER) { launchSingleTop = true }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = showBottomBar,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = ZeXaNDeepNavy,
                drawerContentColor = TextPrimary
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_zexan_icon),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("ZeXaN", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text("PROXY BROWSER", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    }
                }
                HorizontalDivider(color = NeonPurple.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(8.dp))

                val drawerColors = NavigationDrawerItemDefaults.colors(
                    unselectedContainerColor = Color.Transparent,
                    unselectedIconColor = CyberCyan,
                    unselectedTextColor = TextPrimary
                )

                NavigationDrawerItem(
                    label = { Text("Open Browser") },
                    selected = false,
                    icon = { Icon(Icons.Default.Language, contentDescription = null) },
                    colors = drawerColors,
                    onClick = {
                        scope.launch { drawerState.close() }
                        if (tabs.isEmpty()) viewModel.createNewTab("https://www.google.com", settings.privateModeDefault)
                        navController.navigate(Routes.BROWSER) { launchSingleTop = true }
                    }
                )
                NavigationDrawerItem(
                    label = { Text("Add / Import Proxies") },
                    selected = false,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    colors = drawerColors,
                    onClick = {
                        scope.launch { drawerState.close() }
                        editingProxy = null
                        preselectedCountry = "Unassigned"
                        navController.navigate(Routes.ADD_PROXY)
                    }
                )
                NavigationDrawerItem(
                    label = { Text("Downloads (${downloads.size})") },
                    selected = false,
                    icon = { Icon(Icons.Default.Download, contentDescription = null) },
                    colors = drawerColors,
                    onClick = {
                        scope.launch { drawerState.close() }
                        navController.navigate(Routes.DOWNLOADS)
                    }
                )
                NavigationDrawerItem(
                    label = { Text("Bookmarks (${bookmarks.size})") },
                    selected = false,
                    icon = { Icon(Icons.Default.Bookmark, contentDescription = null) },
                    colors = drawerColors,
                    onClick = {
                        scope.launch { drawerState.close() }
                        navController.navigate(Routes.BOOKMARKS)
                    }
                )
                NavigationDrawerItem(
                    label = { Text("History") },
                    selected = false,
                    icon = { Icon(Icons.Default.History, contentDescription = null) },
                    colors = drawerColors,
                    onClick = {
                        scope.launch { drawerState.close() }
                        navController.navigate(Routes.HISTORY)
                    }
                )
                NavigationDrawerItem(
                    label = { Text("Scan QR URL") },
                    selected = false,
                    icon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null) },
                    colors = drawerColors,
                    onClick = {
                        scope.launch { drawerState.close() }
                        navController.navigate(Routes.QR_SCANNER)
                    }
                )
            }
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ZeXaNBackgroundBrush)
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showBottomBar) {
                        Surface(
                            color = ZeXaNDeepNavy,
                            border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.28f))
                        ) {
                            NavigationBar(
                                containerColor = Color.Transparent,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                bottomTabs.forEach { tab ->
                                    val selected = currentRoute == tab.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTopTab(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                )
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = CyberCyan,
                                            selectedTextColor = CyberCyan,
                                            indicatorColor = CyberCyan.copy(alpha = 0.14f),
                                            unselectedIconColor = TextMuted,
                                            unselectedTextColor = TextMuted
                                        ),
                                        modifier = Modifier.testTag("bottom_tab_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                val topModifier = if (showBottomBar) {
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(WindowInsets.statusBars)
                } else {
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = topModifier
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            currentUser = currentUser,
                            connectionState = connectionState,
                            trafficStats = trafficStats,
                            proxyModeEnabled = settings.proxyModeEnabled,
                            proxies = proxies,
                            recentTabs = tabs,
                            bookmarks = bookmarks,
                            recentHistory = recentHistory,
                            frequentHistory = frequentHistory,
                            onOpenMenu = { scope.launch { drawerState.open() } },
                            onOpenProfile = { navigateTopTab(Routes.PROFILE) },
                            onSearchOrNavigate = { openUrlInBrowser(it) },
                            onOpenQrScanner = { navController.navigate(Routes.QR_SCANNER) },
                            onSelectTab = { tabId ->
                                viewModel.selectTab(tabId)
                                navController.navigate(Routes.BROWSER) { launchSingleTop = true }
                            },
                            onConnectProxy = { viewModel.connectProxy(it) },
                            onDisconnectProxy = { viewModel.disconnectProxy(disableProxyMode = false) },
                            onRefreshIpCheck = { viewModel.refreshProxyIpCheck() },
                            isRefreshingIpCheck = isRefreshingIpCheck,
                            onOpenProxiesTab = { navigateTopTab(Routes.PROXY) },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    }

                    composable(Routes.SERVERS) {
                        ServersScreen(
                            proxies = proxies,
                            connectionState = connectionState,
                            testingProxyIds = testingProxyIds,
                            onConnectProxy = { viewModel.connectProxy(it) },
                            onTestProxy = { viewModel.testProxy(it) },
                            onAddProxyForCountry = { country ->
                                editingProxy = null
                                preselectedCountry = country
                                navController.navigate(Routes.ADD_PROXY)
                            }
                        )
                    }

                    composable(Routes.PROXY) {
                        ProxiesScreen(
                            proxies = proxies,
                            connectionState = connectionState,
                            testingProxyIds = testingProxyIds,
                            onAddProxy = {
                                editingProxy = null
                                preselectedCountry = "Unassigned"
                                navController.navigate(Routes.ADD_PROXY)
                            },
                            onEditProxy = { proxy ->
                                editingProxy = proxy
                                preselectedCountry = proxy.countryLabel
                                navController.navigate(Routes.ADD_PROXY)
                            },
                            onConnectProxy = { viewModel.connectProxy(it) },
                            onDisconnectProxy = { viewModel.disconnectProxy(disableProxyMode = false) },
                            onTestProxy = { viewModel.testProxy(it) },
                            onDeleteProxy = { viewModel.deleteProxy(it) },
                            onBulkDelete = { viewModel.bulkDeleteProxies(it) },
                            onSetDefault = { viewModel.setDefaultProxy(it) },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    }

                    composable(Routes.PROFILE) {
                        ProfileScreen(
                            currentUser = currentUser,
                            settings = settings,
                            proxyCount = proxies.size,
                            bookmarkCount = bookmarks.size,
                            downloadCount = downloads.size,
                            onOpenProxies = { navigateTopTab(Routes.PROXY) },
                            onOpenAddImport = {
                                editingProxy = null
                                preselectedCountry = "Unassigned"
                                navController.navigate(Routes.ADD_PROXY)
                            },
                            onOpenHistory = { navController.navigate(Routes.HISTORY) },
                            onOpenBookmarks = { navController.navigate(Routes.BOOKMARKS) },
                            onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                            onUpdateTimeout = { viewModel.updateConnectTimeout(it) },
                            onUpdateRemoteDns = { viewModel.updateRemoteDns(it) },
                            onUpdateHttpsOnly = { viewModel.updateHttpsOnly(it) },
                            onUpdateBlockThirdPartyCookies = { viewModel.updateBlockThirdPartyCookies(it) },
                            onUpdatePrivateDefault = { viewModel.updatePrivateDefault(it) },
                            onUpdateSearchEngine = { viewModel.updateSearchEngine(it) },
                            onClearBrowserData = { h, c, b -> viewModel.clearBrowserData(h, c, b) },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    }

                    composable(Routes.BROWSER) {
                        BrowserScreen(
                            tabs = tabs,
                            activeTabId = activeTabId,
                            webViewPool = viewModel.webViewPool,
                            proxiedBrowserEngine = viewModel.proxiedBrowserEngine,
                            bookmarks = bookmarks,
                            proxies = proxies,
                            connectionState = connectionState,
                            settings = settings,
                            webViewProxySupported = webViewProxySupported,
                            onResolveUrl = { viewModel.resolveInputToUrl(it) },
                            onUpdateTab = { id, transform -> viewModel.updateTabState(id, transform) },
                            onRecordVisit = { id, title, url -> viewModel.recordPageVisit(id, title, url) },
                            onSelectTab = { viewModel.selectTab(it) },
                            onCreateTab = { url, inc -> viewModel.createNewTab(url, inc) },
                            onCloseTab = { viewModel.closeTab(it) },
                            onToggleBookmark = { title, url -> viewModel.toggleBookmark(title, url) },
                            onEnqueueDownload = { u, cd, mime, len -> viewModel.enqueueDownload(u, cd, mime, len) },
                            onConnectProxy = { viewModel.connectProxy(it) },
                            onDisconnectProxy = { viewModel.disconnectProxy(disableProxyMode = false) },
                            onSwitchToDirectMode = { viewModel.switchToDirectMode() },
                            onOpenProxiesTab = {
                                navController.popBackStack(Routes.HOME, inclusive = false)
                                navigateTopTab(Routes.PROXY)
                            },
                            onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                            onOpenHistory = { navController.navigate(Routes.HISTORY) },
                            onOpenBookmarks = { navController.navigate(Routes.BOOKMARKS) },
                            onBackToHome = {
                                navController.popBackStack(Routes.HOME, inclusive = false)
                            }
                        )
                    }

                    composable(Routes.ADD_PROXY) {
                        AddProxyScreen(
                            editingProxy = editingProxy,
                            initialCountry = preselectedCountry,
                            existingProxies = proxies,
                            onBack = { navController.popBackStack() },
                            onTestUnsaved = { viewModel.testUnsavedProxy(it) },
                            onSaveProxy = { profile, connectAfter ->
                                viewModel.saveProxy(profile, connectAfter) {
                                    navController.popBackStack()
                                }
                            },
                            onImportBatch = { list ->
                                viewModel.importProxies(list) {
                                    navController.popBackStack()
                                }
                            }
                        )
                    }

                    composable(Routes.DOWNLOADS) {
                        DownloadsScreen(
                            downloads = downloads,
                            onBack = { navController.popBackStack() },
                            onPause = { viewModel.pauseDownload(it) },
                            onResume = { viewModel.resumeDownload(it) },
                            onCancel = { viewModel.cancelDownload(it) },
                            onDelete = { viewModel.deleteDownload(it) },
                            onOpenIntent = { viewModel.openDownloadIntent(it) },
                            onShareIntent = { viewModel.shareDownloadIntent(it) },
                            onShowMessage = { viewModel.showMessage(it) }
                        )
                    }

                    composable(Routes.BOOKMARKS) {
                        BookmarksScreen(
                            bookmarks = bookmarks,
                            onBack = { navController.popBackStack() },
                            onOpenUrl = { url -> openUrlInBrowser(url) },
                            onDeleteBookmark = { viewModel.deleteBookmark(it) }
                        )
                    }

                    composable(Routes.HISTORY) {
                        HistoryScreen(
                            history = recentHistory,
                            onBack = { navController.popBackStack() },
                            onOpenUrl = { url -> openUrlInBrowser(url) },
                            onDeleteItem = { viewModel.deleteHistory(it) },
                            onClearAll = { viewModel.clearBrowserData(clearHistory = true, clearCookies = false, clearBookmarks = false) }
                        )
                    }

                    composable(Routes.QR_SCANNER) {
                        QrScannerScreen(
                            onScannedValue = { scanned ->
                                navController.popBackStack()
                                openUrlInBrowser(scanned)
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
