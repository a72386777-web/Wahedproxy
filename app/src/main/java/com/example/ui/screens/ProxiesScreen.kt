package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.network.ConnectionState
import com.example.network.CountryCatalog
import com.example.network.ProxyProfile
import com.example.network.ProxyProtocol
import com.example.network.ProxyStatus
import com.example.network.computeConnectionPercent
import com.example.proxy.ProxyParser
import com.example.security.CredentialCryptoManager
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.NeonPurpleBright
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZeXaNBlack
import com.example.ui.theme.ZeXaNGlassCard
import com.example.ui.theme.ZeXaNProtocolBadge
import com.example.ui.theme.ZeXaNSurfaceElevated
import com.example.ui.theme.ZeXaNStatusChip
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProxySortMode(val label: String) {
    RECENTLY_USED("Recently Used"),
    LATENCY("Lowest Latency"),
    NAME("Name A-Z")
}

private enum class ExportFormat(val label: String, val ext: String, val mime: String, val isEncrypted: Boolean) {
    ENCRYPTED_BACKUP("Encrypted Backup (.zxbackup)", "zxbackup", "application/octet-stream", true),
    TXT_PIPE("Plain TXT (PROTOCOL|IP|PORT|USER|PASS)", "txt", "text/plain", false),
    CSV("Plain CSV", "csv", "text/csv", false)
}

@Composable
fun ProxiesScreen(
    proxies: List<ProxyProfile>,
    connectionState: ConnectionState,
    testingProxyIds: Set<Long>,
    onAddProxy: () -> Unit,
    onEditProxy: (ProxyProfile) -> Unit,
    onConnectProxy: (ProxyProfile) -> Unit,
    onDisconnectProxy: () -> Unit,
    onTestProxy: (ProxyProfile) -> Unit,
    onDeleteProxy: (ProxyProfile) -> Unit,
    onBulkDelete: (List<Long>) -> Unit,
    onSetDefault: (ProxyProfile) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var protocolFilter by remember { mutableStateOf<ProxyProtocol?>(null) }
    var statusFilter by remember { mutableStateOf<ProxyStatus?>(null) }
    var countryFilter by remember { mutableStateOf<String?>(null) }
    var sortMode by remember { mutableStateOf(ProxySortMode.RECENTLY_USED) }

    var showCountryMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    var bulkMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }

    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportFormat by remember { mutableStateOf<ExportFormat?>(null) }
    var pendingPassphrase by remember { mutableStateOf("") }
    var showUnencryptedWarning by remember { mutableStateOf<ExportFormat?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val fmt = pendingExportFormat ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        val targetList = if (bulkMode && selectedIds.isNotEmpty()) {
            proxies.filter { selectedIds.contains(it.id) }
        } else {
            proxies
        }
        try {
            val content = when (fmt) {
                ExportFormat.ENCRYPTED_BACKUP -> {
                    val json = ProxyParser.exportAsJson(targetList)
                    CredentialCryptoManager.encryptBackup(json, pendingPassphrase)
                }
                ExportFormat.TXT_PIPE -> ProxyParser.exportAsTxtPipe(targetList)
                ExportFormat.CSV -> ProxyParser.exportAsCsv(targetList)
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            }
            onShowMessage("Exported ${targetList.size} proxies (${fmt.label}).")
        } catch (e: Exception) {
            onShowMessage(e.message ?: "Export failed.")
        } finally {
            pendingExportFormat = null
            pendingPassphrase = ""
        }
    }

    val totalCount = proxies.size
    val socks5Count = proxies.count { it.protocol == ProxyProtocol.SOCKS5 }
    val httpCount = proxies.count { it.protocol == ProxyProtocol.HTTP }
    val workingCount = proxies.count { it.status == ProxyStatus.WORKING }
    val failedCount = proxies.count { it.status == ProxyStatus.FAILED }
    val untestedCount = proxies.count { it.status == ProxyStatus.UNTESTED }

    val filteredProxies = remember(
        proxies, searchQuery, protocolFilter, statusFilter, countryFilter, sortMode
    ) {
        proxies.filter { p ->
            val q = searchQuery.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.host.lowercase().contains(q) ||
                p.countryLabel.lowercase().contains(q) ||
                (p.verifiedCountry?.lowercase()?.contains(q) == true)
            val matchesProto = protocolFilter == null || p.protocol == protocolFilter
            val matchesStatus = statusFilter == null || p.status == statusFilter
            val matchesCountry = countryFilter == null ||
                p.countryLabel.equals(countryFilter, ignoreCase = true) ||
                (p.verifiedCountry?.equals(countryFilter, ignoreCase = true) == true)
            matchesSearch && matchesProto && matchesStatus && matchesCountry
        }.let { list ->
            when (sortMode) {
                ProxySortMode.RECENTLY_USED -> list.sortedWith(
                    compareByDescending<ProxyProfile> { it.isDefault }
                        .thenByDescending { it.lastUsedAt ?: 0L }
                        .thenByDescending { it.createdAt }
                )
                ProxySortMode.LATENCY -> list.sortedWith(
                    compareBy<ProxyProfile> { it.latencyMs ?: Long.MAX_VALUE }
                        .thenByDescending { it.isDefault }
                )
                ProxySortMode.NAME -> list.sortedBy { it.name.lowercase() }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddProxy,
                containerColor = CyberCyan,
                contentColor = ZeXaNBlack,
                modifier = Modifier.testTag("add_proxy_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Proxy")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Bulk Controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "My Proxies",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { showExportDialog = true },
                            enabled = proxies.isNotEmpty(),
                            modifier = Modifier.size(44.dp).testTag("export_proxies_button")
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = "Export proxies", tint = CyberCyan)
                        }
                        TextButton(
                            onClick = {
                                bulkMode = !bulkMode
                                selectedIds = emptySet()
                            },
                            modifier = Modifier.testTag("bulk_select_toggle")
                        ) {
                            Text(if (bulkMode) "Done" else "Select")
                        }
                    }
                }
            }

            // Stats Dashboard Grid (2 rows of 3)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniBox("TOTAL", totalCount.toString(), CyberCyan, Modifier.weight(1f))
                        StatMiniBox("SOCKS5", socks5Count.toString(), NeonPurpleBright, Modifier.weight(1f))
                        StatMiniBox("HTTP", httpCount.toString(), ElectricBlue, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniBox("WORKING", workingCount.toString(), StatusConnected, Modifier.weight(1f))
                        StatMiniBox("FAILED", failedCount.toString(), StatusError, Modifier.weight(1f))
                        StatMiniBox("UNTESTED", untestedCount.toString(), TextMuted, Modifier.weight(1f))
                    }
                }
            }

            // Bulk Action Bar
            if (bulkMode) {
                item {
                    ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                color = CyberCyan
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        selectedIds = if (selectedIds.size == filteredProxies.size) {
                                            emptySet()
                                        } else {
                                            filteredProxies.map { it.id }.toSet()
                                        }
                                    }
                                ) {
                                    Text(if (selectedIds.size == filteredProxies.size) "None" else "All")
                                }
                                Button(
                                    onClick = {
                                        onBulkDelete(selectedIds.toList())
                                        selectedIds = emptySet()
                                        bulkMode = false
                                    },
                                    enabled = selectedIds.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = StatusError.copy(alpha = 0.2f),
                                        contentColor = StatusError
                                    )
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            }

            // Search + Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CyberCyan) },
                        placeholder = { Text("Search name, IP, or country...", color = TextMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = NeonPurple.copy(alpha = 0.35f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("proxy_search_input")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = protocolFilter == ProxyProtocol.SOCKS5,
                                onClick = {
                                    protocolFilter = if (protocolFilter == ProxyProtocol.SOCKS5) null else ProxyProtocol.SOCKS5
                                },
                                label = { Text("SOCKS5") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonPurple.copy(alpha = 0.25f),
                                    selectedLabelColor = NeonPurpleBright
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = protocolFilter == ProxyProtocol.HTTP,
                                onClick = {
                                    protocolFilter = if (protocolFilter == ProxyProtocol.HTTP) null else ProxyProtocol.HTTP
                                },
                                label = { Text("HTTP") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = CyberCyan
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = statusFilter == ProxyStatus.WORKING,
                                onClick = {
                                    statusFilter = if (statusFilter == ProxyStatus.WORKING) null else ProxyStatus.WORKING
                                },
                                label = { Text("Working") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusConnected.copy(alpha = 0.22f),
                                    selectedLabelColor = StatusConnected
                                )
                            )
                        }
                        item {
                            FilterChip(
                                selected = statusFilter == ProxyStatus.FAILED,
                                onClick = {
                                    statusFilter = if (statusFilter == ProxyStatus.FAILED) null else ProxyStatus.FAILED
                                },
                                label = { Text("Failed") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StatusError.copy(alpha = 0.22f),
                                    selectedLabelColor = StatusError
                                )
                            )
                        }
                        item {
                            Box {
                                FilterChip(
                                    selected = countryFilter != null,
                                    onClick = { showCountryMenu = true },
                                    label = { Text(countryFilter ?: "Country") },
                                    leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                                DropdownMenu(
                                    expanded = showCountryMenu,
                                    onDismissRequest = { showCountryMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Countries") },
                                        onClick = { countryFilter = null; showCountryMenu = false }
                                    )
                                    CountryCatalog.allLabels.forEach { label ->
                                        DropdownMenuItem(
                                            text = { Text("${CountryCatalog.flagFor(label)} $label") },
                                            onClick = { countryFilter = label; showCountryMenu = false }
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            Box {
                                FilterChip(
                                    selected = true,
                                    onClick = { showSortMenu = true },
                                    label = { Text("Sort: ${sortMode.label}") }
                                )
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    ProxySortMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text(mode.label) },
                                            onClick = { sortMode = mode; showSortMenu = false }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Empty State
            if (filteredProxies.isEmpty()) {
                item {
                    ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NetworkCheck,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = if (proxies.isEmpty()) "No Proxies Saved Yet" else "No Matching Proxies",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (proxies.isEmpty()) {
                                    "Tap + to add a manual SOCKS5/HTTP proxy, paste IP:PORT:USER:PASS lists, or import TXT/CSV files."
                                } else {
                                    "Adjust your search or filter criteria."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (proxies.isEmpty()) {
                                Button(
                                    onClick = onAddProxy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberCyan,
                                        contentColor = ZeXaNBlack
                                    )
                                ) {
                                    Text("Add / Import Proxies")
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredProxies, key = { it.id }) { proxy ->
                    val isConnected = connectionState is ConnectionState.Connected &&
                        connectionState.proxy.id == proxy.id
                    val isTesting = testingProxyIds.contains(proxy.id)
                    val isSelected = selectedIds.contains(proxy.id)

                    ProxyProfileCard(
                        proxy = proxy,
                        isConnected = isConnected,
                        isTesting = isTesting,
                        bulkMode = bulkMode,
                        isSelected = isSelected,
                        onToggleSelect = {
                            selectedIds = if (isSelected) selectedIds - proxy.id else selectedIds + proxy.id
                        },
                        onConnect = {
                            if (isConnected) onDisconnectProxy() else onConnectProxy(proxy)
                        },
                        onTest = { onTestProxy(proxy) },
                        onEdit = { onEditProxy(proxy) },
                        onDelete = { onDeleteProxy(proxy) },
                        onSetDefault = { onSetDefault(proxy) }
                    )
                }
            }
        }
    }

    // Export Options Dialog
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = ZeXaNSurfaceElevated,
            title = { Text("Export Proxies", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose an export format. Encrypted backups protect usernames and passwords with AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    ExportFormat.entries.forEach { fmt ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showExportDialog = false
                                    if (fmt.isEncrypted) {
                                        pendingExportFormat = fmt
                                    } else {
                                        showUnencryptedWarning = fmt
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.05f),
                            border = BorderStroke(
                                1.dp,
                                if (fmt.isEncrypted) StatusConnected.copy(alpha = 0.5f) else StatusWarning.copy(alpha = 0.4f)
                            )
                        ) {
                            Text(
                                text = fmt.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (fmt.isEncrypted) StatusConnected else TextPrimary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Close") }
            }
        )
    }

    // Passphrase Prompt for Encrypted Export
    if (pendingExportFormat == ExportFormat.ENCRYPTED_BACKUP) {
        AlertDialog(
            onDismissRequest = { pendingExportFormat = null; pendingPassphrase = "" },
            containerColor = ZeXaNSurfaceElevated,
            title = { Text("Set Backup Passphrase", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a passphrase (min 6 characters) to encrypt your proxy credentials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = pendingPassphrase,
                        onValueChange = { pendingPassphrase = it },
                        label = { Text("Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        exportLauncher.launch("zexan_proxies_backup.zxbackup")
                    },
                    enabled = pendingPassphrase.length >= 6,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ZeXaNBlack)
                ) {
                    Text("Export Encrypted")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingExportFormat = null; pendingPassphrase = "" }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Security Warning Before Unencrypted Credential Export
    showUnencryptedWarning?.let { fmt ->
        AlertDialog(
            onDismissRequest = { showUnencryptedWarning = null },
            containerColor = ZeXaNSurfaceElevated,
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = StatusWarning) },
            title = { Text("Unencrypted Credentials Warning", color = TextPrimary) },
            text = {
                Text(
                    text = "Exporting to ${fmt.label} will write proxy usernames and passwords in plain text. Anyone who accesses that file can read your credentials. Continue?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnencryptedWarning = null
                        pendingExportFormat = fmt
                        exportLauncher.launch("zexan_proxies.${fmt.ext}")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusWarning, contentColor = ZeXaNBlack)
                ) {
                    Text("Export Plaintext")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnencryptedWarning = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatMiniBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    ZeXaNGlassCard(modifier = modifier, shape = RoundedCornerShape(14.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ProxyProfileCard(
    proxy: ProxyProfile,
    isConnected: Boolean,
    isTesting: Boolean,
    bulkMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onConnect: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetDefault: () -> Unit
) {
    val statusColor = when {
        isConnected -> StatusConnected
        proxy.status == ProxyStatus.WORKING -> StatusConnected
        proxy.status == ProxyStatus.FAILED -> StatusError
        else -> TextMuted
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    ZeXaNGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (bulkMode) Modifier.clickable(onClick = onToggleSelect) else Modifier)
            .testTag("proxy_card_${proxy.id}"),
        borderBrush = if (isConnected) {
            androidx.compose.ui.graphics.Brush.linearGradient(listOf(StatusConnected, CyberCyan))
        } else {
            com.example.ui.theme.ZeXaNSubtleBorderGradient
        },
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (bulkMode) {
                        Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
                    }
                    val badgeCountry = proxy.verifiedCountry ?: proxy.countryLabel
                    CountryEmblemBadge(
                        countryName = badgeCountry,
                        countryCode = CountryCatalog.isoCodeFor(badgeCountry),
                        accentColor = statusColor,
                        isActive = isConnected || proxy.status == ProxyStatus.WORKING,
                        size = 42.dp
                    )
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = proxy.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ZeXaNProtocolBadge(proxy.protocol.label)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${proxy.host}:${proxy.port}" + if (proxy.hasAuth) " • Auth" else "",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = TextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onSetDefault,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = if (proxy.isDefault) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = "Set Default",
                        tint = if (proxy.isDefault) StatusWarning else TextMuted
                    )
                }
            }

            // Metadata chips row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZeXaNStatusChip(
                    label = if (isConnected) "ACTIVE" else proxy.status.label.uppercase(),
                    color = statusColor
                )

                val countryDisplay = proxy.verifiedCountry?.let { "$it (Verified)" } ?: proxy.countryLabel
                Text(
                    text = countryDisplay,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (proxy.latencyMs != null) {
                    val strengthPct = computeConnectionPercent(
                        latencyMs = proxy.latencyMs,
                        exitIp = proxy.exitIp,
                        verifiedCountry = proxy.verifiedCountry
                    )
                    val latencyLabel = if (strengthPct > 0) {
                        "$strengthPct% • ${proxy.latencyMs}ms"
                    } else {
                        "${proxy.latencyMs}ms"
                    }
                    Text(
                        text = latencyLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (proxy.latencyMs < 500) StatusConnected else StatusWarning
                    )
                }
            }

            if (proxy.lastTestedAt != null) {
                Text(
                    text = "Last tested: ${dateFmt.format(Date(proxy.lastTestedAt))}" +
                        (proxy.exitIp?.let { " • Exit IP: $it" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            if (!proxy.lastError.isNullOrBlank() && proxy.status == ProxyStatus.FAILED) {
                Text(
                    text = proxy.lastError,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusError,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onConnect,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) StatusError.copy(alpha = 0.2f) else CyberCyan,
                        contentColor = if (isConnected) StatusError else ZeXaNBlack
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isConnected) "Disconnect" else "Connect", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onTest,
                    enabled = !isTesting,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isTesting) "Testing" else "Test", maxLines = 1)
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit proxy", tint = TextSecondary)
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete proxy", tint = StatusError)
                }
            }
        }
    }
}
