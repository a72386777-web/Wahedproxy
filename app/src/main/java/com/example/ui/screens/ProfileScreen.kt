package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.auth.GoogleAuthHelper
import com.example.data.local.BrowserSettings
import com.example.data.local.SearchEngineOption
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.NeonPurpleBright
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZeXaNBlack
import com.example.ui.theme.ZeXaNGlassCard
import com.example.ui.theme.ZeXaNSurfaceElevated
import com.google.firebase.auth.FirebaseUser

@Composable
fun ProfileScreen(
    currentUser: FirebaseUser?,
    settings: BrowserSettings,
    proxyCount: Int,
    bookmarkCount: Int,
    downloadCount: Int,
    onOpenProxies: () -> Unit,
    onOpenAddImport: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenDownloads: () -> Unit,
    onUpdateTimeout: (Int) -> Unit,
    onUpdateRemoteDns: (Boolean) -> Unit,
    onUpdateHttpsOnly: (Boolean) -> Unit,
    onUpdateBlockThirdPartyCookies: (Boolean) -> Unit,
    onUpdatePrivateDefault: (Boolean) -> Unit,
    onUpdateSearchEngine: (SearchEngineOption) -> Unit,
    onClearBrowserData: (Boolean, Boolean, Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isSigningIn by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showSearchMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Profile & Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
        }

        // 1. Google Account Card
        item {
            ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(NeonPurple, ElectricBlue, CyberCyan)))
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(ZeXaNBlack),
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentUser?.photoUrl != null) {
                                AsyncImage(
                                    model = currentUser.photoUrl,
                                    contentDescription = "Google avatar",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = CyberCyan,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "ZeXaN Guest Browser",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = currentUser?.email ?: "Sign in with Google to sync browser preferences",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    if (currentUser == null) {
                        Button(
                            onClick = {
                                isSigningIn = true
                                GoogleAuthHelper.signInWithGoogle(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        onShowMessage("Signed in with Google.")
                                    },
                                    onAuthError = { err ->
                                        isSigningIn = false
                                        onShowMessage(err)
                                    },
                                    onAuthCancelled = {
                                        isSigningIn = false
                                    },
                                    scope = scope
                                )
                            },
                            enabled = !isSigningIn,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("google_sign_in_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberCyan,
                                contentColor = ZeXaNBlack
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = ZeXaNBlack,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Sign in with Google", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                GoogleAuthHelper.signOut(credentialManager, scope) {
                                    onShowMessage("Signed out.")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("google_sign_out_button"),
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = StatusError)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign Out", color = StatusError)
                        }
                    }
                }
            }
        }

        // 2. Quick Hub Section
        item {
            ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ProfileNavRow(
                        icon = Icons.Default.Public,
                        title = "My Proxies",
                        subtitle = "$proxyCount saved profiles",
                        onClick = onOpenProxies
                    )
                    ProfileNavRow(
                        icon = Icons.Default.SwapVert,
                        title = "Import / Export & Backup",
                        subtitle = "Bulk TXT, CSV & AES-encrypted .zxbackup",
                        onClick = onOpenAddImport
                    )
                    ProfileNavRow(
                        icon = Icons.Default.History,
                        title = "Browser History",
                        subtitle = "View or remove visited pages",
                        onClick = onOpenHistory
                    )
                    ProfileNavRow(
                        icon = Icons.Default.Bookmark,
                        title = "Bookmarks",
                        subtitle = "$bookmarkCount saved pages",
                        onClick = onOpenBookmarks
                    )
                    ProfileNavRow(
                        icon = Icons.Default.Download,
                        title = "Downloads",
                        subtitle = "$downloadCount files",
                        onClick = onOpenDownloads
                    )
                }
            }
        }

        // 3. Connection Settings
        item {
            ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Connection Settings", style = MaterialTheme.typography.titleMedium, color = CyberCyan)

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Connection Timeout", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("${settings.connectTimeoutSeconds}s", style = MaterialTheme.typography.labelLarge, color = CyberCyan)
                        }
                        Slider(
                            value = settings.connectTimeoutSeconds.toFloat(),
                            onValueChange = { onUpdateTimeout(it.toInt()) },
                            valueRange = 5f..60f,
                            colors = SliderDefaults.colors(
                                thumbColor = CyberCyan,
                                activeTrackColor = CyberCyan
                            )
                        )
                    }

                    SettingToggleRow(
                        title = "SOCKS5 Remote DNS Resolution",
                        subtitle = "Resolve hostnames through the proxy to prevent DNS leaks",
                        checked = settings.remoteDnsEnabled,
                        onCheckedChange = onUpdateRemoteDns
                    )

                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showSearchMenu = true }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Search Engine", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text(settings.searchEngine.label, style = MaterialTheme.typography.bodySmall, color = CyberCyan)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                        }
                        DropdownMenu(expanded = showSearchMenu, onDismissRequest = { showSearchMenu = false }) {
                            SearchEngineOption.entries.forEach { engine ->
                                DropdownMenuItem(
                                    text = { Text(engine.label) },
                                    onClick = { onUpdateSearchEngine(engine); showSearchMenu = false }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Privacy & Security
        item {
            ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = StatusConnected, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Privacy & Security", style = MaterialTheme.typography.titleMedium, color = StatusConnected)
                    }

                    SettingToggleRow(
                        title = "HTTPS-Only Upgrade",
                        subtitle = "Automatically upgrade HTTP URLs to HTTPS",
                        checked = settings.httpsOnlyUpgrade,
                        onCheckedChange = onUpdateHttpsOnly
                    )

                    SettingToggleRow(
                        title = "Block Third-Party Cookies",
                        subtitle = "Reduce cross-site tracking inside WebView",
                        checked = settings.blockThirdPartyCookies,
                        onCheckedChange = onUpdateBlockThirdPartyCookies
                    )

                    SettingToggleRow(
                        title = "Private Browsing by Default",
                        subtitle = "Open new tabs without saving history or cookies",
                        checked = settings.privateModeDefault,
                        onCheckedChange = onUpdatePrivateDefault
                    )

                    OutlinedButton(
                        onClick = { showClearDataDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_browser_data_button"),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, tint = StatusError)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Browser Data", color = StatusError)
                    }
                }
            }
        }

        // 5. About ZeXaN
        item {
            ZeXaNGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAboutDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = NeonPurpleBright)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("About ZeXaN Proxy Browser", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("v1.0 • Browser-only SOCKS5 & HTTP engine", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showClearDataDialog) {
        var clearHistory by remember { mutableStateOf(true) }
        var clearCookies by remember { mutableStateOf(true) }
        var clearBookmarks by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            containerColor = ZeXaNSurfaceElevated,
            title = { Text("Clear Browser Data", color = TextPrimary) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { clearHistory = !clearHistory }) {
                        Checkbox(checked = clearHistory, onCheckedChange = { clearHistory = it })
                        Text("Browsing History", color = TextPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { clearCookies = !clearCookies }) {
                        Checkbox(checked = clearCookies, onCheckedChange = { clearCookies = it })
                        Text("Cookies & Web Cache", color = TextPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { clearBookmarks = !clearBookmarks }) {
                        Checkbox(checked = clearBookmarks, onCheckedChange = { clearBookmarks = it })
                        Text("Bookmarks", color = TextPrimary)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearBrowserData(clearHistory, clearCookies, clearBookmarks)
                        showClearDataDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError, contentColor = TextPrimary)
                ) {
                    Text("Clear Selected")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = ZeXaNSurfaceElevated,
            icon = { Icon(Icons.Default.Shield, contentDescription = null, tint = CyberCyan) },
            title = { Text("ZeXaN Proxy Browser", color = TextPrimary) },
            text = {
                Text(
                    text = "ZeXaN Proxy Browser routes in-app browser traffic and downloads exclusively through your authenticated SOCKS5 and HTTP proxies via a local in-process relay.\n\n" +
                        "• Not a system VPN: other phone apps are not routed.\n" +
                        "• Proxy credentials are encrypted locally with Android Keystore AES-256-GCM and never uploaded.\n" +
                        "• Fail-closed protection prevents silent direct fallback when Proxy Mode is enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Got it") }
            }
        )
    }
}

@Composable
private fun ProfileNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(icon, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
