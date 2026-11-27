package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.browser.BrowserTab
import com.example.data.local.BookmarkEntity
import com.example.data.local.HistoryEntity
import com.example.network.ConnectionState
import com.example.network.ProxyProfile
import com.example.network.TrafficStats
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.NeonPurpleBright
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZeXaNBlack
import com.example.ui.theme.ZeXaNDeepNavy
import com.example.ui.theme.ZeXaNGlassCard
import com.example.ui.theme.ZeXaNPrimaryGradient
import com.example.ui.theme.ZeXaNSurfaceElevated
import com.google.firebase.auth.FirebaseUser

private data class DashboardAppSpec(
    val key: String,
    val title: String,
    val subtitle: String,
    val url: String,
    @DrawableRes val logoRes: Int,
    val accentColor: Color
)

private val CORE_DASHBOARD_APPS = listOf(
    DashboardAppSpec(
        key = "gmail",
        title = "Gmail",
        subtitle = "Encrypted Inbox",
        url = "https://mail.google.com",
        logoRes = R.drawable.ic_brand_gmail,
        accentColor = Color(0xFFEA4335)
    ),
    DashboardAppSpec(
        key = "chrome",
        title = "Google Chrome",
        subtitle = "Proxied Search & Web",
        url = "https://www.google.com",
        logoRes = R.drawable.ic_brand_chrome,
        accentColor = Color(0xFF4285F4)
    ),
    DashboardAppSpec(
        key = "youtube",
        title = "YouTube",
        subtitle = "Stream",
        url = "https://m.youtube.com",
        logoRes = R.drawable.ic_brand_youtube,
        accentColor = Color(0xFFFF0033)
    ),
    DashboardAppSpec(
        key = "facebook",
        title = "Facebook",
        subtitle = "Social",
        url = "https://m.facebook.com",
        logoRes = R.drawable.ic_brand_facebook,
        accentColor = Color(0xFF1877F2)
    ),
    DashboardAppSpec(
        key = "instagram",
        title = "Instagram",
        subtitle = "Media",
        url = "https://www.instagram.com",
        logoRes = R.drawable.ic_brand_instagram,
        accentColor = Color(0xFFE1306C)
    )
)

@Composable
fun HomeScreen(
    currentUser: FirebaseUser?,
    connectionState: ConnectionState,
    trafficStats: TrafficStats,
    proxyModeEnabled: Boolean,
    proxies: List<ProxyProfile>,
    recentTabs: List<BrowserTab>,
    bookmarks: List<BookmarkEntity>,
    recentHistory: List<HistoryEntity>,
    frequentHistory: List<HistoryEntity>,
    onOpenMenu: () -> Unit,
    onOpenProfile: () -> Unit,
    onSearchOrNavigate: (String) -> Unit,
    onOpenQrScanner: () -> Unit,
    onSelectTab: (String) -> Unit,
    onConnectProxy: (ProxyProfile) -> Unit,
    onDisconnectProxy: () -> Unit,
    onRefreshIpCheck: () -> Unit,
    isRefreshingIpCheck: Boolean,
    onOpenProxiesTab: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                searchQuery = spoken
                onSearchOrNavigate(spoken)
            }
        }
    }

    val defaultOrRecentProxy = remember(proxies) {
        proxies.firstOrNull { it.isDefault } ?: proxies.firstOrNull()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Premium Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(ZeXaNSurfaceElevated.copy(alpha = 0.8f))
                            .border(
                                1.dp,
                                NeonPurple.copy(alpha = 0.35f),
                                RoundedCornerShape(15.dp)
                            )
                            .testTag("home_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Open menu",
                            tint = TextPrimary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ZeXaNPrimaryGradient)
                            .padding(1.5.dp)
                            .clip(RoundedCornerShape(12.5.dp))
                            .background(ZeXaNBlack),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_zexan_icon),
                            contentDescription = "ZeXaN logo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Column {
                        Text(
                            text = "ZeXaN",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (connectionState is ConnectionState.Connected) StatusConnected else CyberCyan
                                    )
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "PROXY BROWSER",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberCyan
                            )
                        }
                    }
                }

                // User Avatar
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(NeonPurple, ElectricBlue, CyberCyan)))
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(ZeXaNBlack)
                        .clickable(onClick = onOpenProfile)
                        .testTag("home_avatar_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (currentUser?.photoUrl != null) {
                        AsyncImage(
                            model = currentUser.photoUrl,
                            contentDescription = "User profile avatar",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Profile",
                            tint = CyberCyan,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        // 2. Big Country Crest & Live Proxy IP Check Showcase Card
        item {
            CountryIpShowcaseCard(
                connectionState = connectionState,
                defaultOrRecentProxy = defaultOrRecentProxy,
                isRefreshingIpCheck = isRefreshingIpCheck,
                onRefreshIpCheck = onRefreshIpCheck,
                onOpenProxies = onOpenProxiesTab
            )
        }

        // 3. Live Proxy Connection Telemetry & Tunnel Controls
        item {
            ConnectionStatusHeroCard(
                connectionState = connectionState,
                trafficStats = trafficStats,
                proxyModeEnabled = proxyModeEnabled,
                defaultOrRecentProxy = defaultOrRecentProxy,
                onConnectQuick = onConnectProxy,
                onDisconnect = onDisconnectProxy,
                onOpenProxies = onOpenProxiesTab
            )
        }

        // 3. Futuristic Search / URL Omnibox with Voice & QR
        item {
            ZeXaNGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                borderWidth = 1.2.dp,
                borderBrush = Brush.linearGradient(
                    listOf(
                        CyberCyan.copy(alpha = 0.65f),
                        ElectricBlue.copy(alpha = 0.45f),
                        NeonPurple.copy(alpha = 0.65f)
                    )
                ),
                backgroundColor = ZeXaNDeepNavy.copy(alpha = 0.85f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (searchQuery.isNotBlank()) onSearchOrNavigate(searchQuery)
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = CyberCyan
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search or enter URL",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                if (searchQuery.isNotBlank()) onSearchOrNavigate(searchQuery)
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = CyberCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_search_input")
                    )

                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH
                                )
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak URL or search query")
                            }
                            try {
                                voiceLauncher.launch(intent)
                            } catch (_: Exception) {
                                onShowMessage("Voice input service unavailable on this device.")
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Voice search",
                            tint = NeonPurpleBright
                        )
                    }

                    IconButton(
                        onClick = onOpenQrScanner,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("qr_scan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = "Scan QR URL",
                            tint = CyberCyan
                        )
                    }
                }
            }
        }

        // 4. Dashboard Apps (ONLY Gmail, Google Chrome, YouTube, Facebook, Instagram with Real Brand Logos)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Browser Apps",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = if (connectionState is ConnectionState.Connected) "Routed via Proxy" else "5 Apps",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (connectionState is ConnectionState.Connected) StatusConnected else CyberCyan
                    )
                }

                // Top Row: Gmail & Google Chrome featured wide glass cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CORE_DASHBOARD_APPS.take(2).forEach { app ->
                        FeaturedDashboardAppCard(
                            app = app,
                            onClick = { onSearchOrNavigate(app.url) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Bottom Row: YouTube, Facebook & Instagram balanced 3-card row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CORE_DASHBOARD_APPS.drop(2).forEach { app ->
                        CompactDashboardAppCard(
                            app = app,
                            onClick = { onSearchOrNavigate(app.url) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 5. Recent Browser Tabs
        if (recentTabs.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Recent Browser Tabs",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recentTabs, key = { it.id }) { tab ->
                            ZeXaNGlassCard(
                                modifier = Modifier
                                    .width(185.dp)
                                    .clickable { onSelectTab(tab.id) },
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (tab.isIncognito) Icons.Default.Lock else Icons.Default.Tab,
                                        contentDescription = null,
                                        tint = if (tab.isIncognito) NeonPurpleBright else CyberCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = tab.title.ifBlank { "Tab" },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = tab.url,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Bookmarks Strip
        if (bookmarks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Bookmarks",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(bookmarks.take(10), key = { it.id }) { bm ->
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSearchOrNavigate(bm.url) },
                                shape = RoundedCornerShape(14.dp),
                                color = ZeXaNSurfaceElevated,
                                border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bookmark,
                                        contentDescription = null,
                                        tint = NeonPurpleBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = bm.title.take(22),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Frequently Visited & Recently Visited
        if (frequentHistory.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Frequently Visited",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(frequentHistory.take(8), key = { "freq_${it.id}" }) { item ->
                            HistoryPillCard(
                                title = item.title,
                                subtitle = "${item.visitCount} visits",
                                onClick = { onSearchOrNavigate(item.url) }
                            )
                        }
                    }
                }
            }
        }

        if (recentHistory.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Recently Visited",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentHistory.take(5).forEach { entry ->
                            ZeXaNGlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSearchOrNavigate(entry.url) },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = CyberCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = entry.url,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun FeaturedDashboardAppCard(
    app: DashboardAppSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ZeXaNGlassCard(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("shortcut_${app.key}"),
        shape = RoundedCornerShape(20.dp),
        borderWidth = 1.1.dp,
        borderBrush = Brush.linearGradient(
            listOf(
                app.accentColor.copy(alpha = 0.6f),
                ElectricBlue.copy(alpha = 0.35f),
                NeonPurple.copy(alpha = 0.45f)
            )
        ),
        backgroundColor = ZeXaNDeepNavy.copy(alpha = 0.85f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            app.accentColor.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, app.accentColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = app.logoRes),
                        contentDescription = "${app.title} logo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = app.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactDashboardAppCard(
    app: DashboardAppSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ZeXaNGlassCard(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("shortcut_${app.key}"),
        shape = RoundedCornerShape(20.dp),
        borderWidth = 1.1.dp,
        borderBrush = Brush.linearGradient(
            listOf(
                app.accentColor.copy(alpha = 0.55f),
                NeonPurple.copy(alpha = 0.4f)
            )
        ),
        backgroundColor = ZeXaNDeepNavy.copy(alpha = 0.85f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            app.accentColor.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, app.accentColor.copy(alpha = 0.4f), RoundedCornerShape(15.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = app.logoRes),
                        contentDescription = "${app.title} logo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
                Text(
                    text = app.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun HistoryPillCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    ZeXaNGlassCard(
        modifier = Modifier
            .width(150.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Language,
                contentDescription = null,
                tint = ElectricBlue,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}
