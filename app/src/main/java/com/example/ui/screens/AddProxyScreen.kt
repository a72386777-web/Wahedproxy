package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.network.CountryCatalog
import com.example.network.ProxyProfile
import com.example.network.ProxyProtocol
import com.example.network.ProxyStatus
import com.example.network.ProxyTestResult
import com.example.proxy.ImportPreviewResult
import com.example.proxy.ProxyParser
import com.example.security.CredentialCryptoManager
import com.example.ui.theme.CyberCyan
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddProxyScreen(
    editingProxy: ProxyProfile?,
    initialCountry: String = "Unassigned",
    existingProxies: List<ProxyProfile>,
    onBack: () -> Unit,
    onTestUnsaved: suspend (ProxyProfile) -> ProxyTestResult,
    onSaveProxy: (ProxyProfile, Boolean) -> Unit,
    onImportBatch: (List<ProxyProfile>) -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Manual", "Import", "Paste List")

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (editingProxy != null) "Edit Proxy" else "Add Proxy",
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = TextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (editingProxy == null) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.Transparent,
                    contentColor = CyberCyan,
                    indicator = { positions ->
                        if (selectedTab < positions.size) {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(positions[selectedTab]),
                                color = CyberCyan
                            )
                        }
                    }
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = {
                                Text(
                                    text = title,
                                    color = if (selectedTab == idx) CyberCyan else TextSecondary
                                )
                            }
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> ManualProxyTab(
                    editingProxy = editingProxy,
                    initialCountry = initialCountry,
                    onTestUnsaved = onTestUnsaved,
                    onSaveProxy = onSaveProxy
                )
                1 -> ImportFileTab(
                    existingProxies = existingProxies,
                    onImportBatch = onImportBatch
                )
                2 -> PasteListTab(
                    existingProxies = existingProxies,
                    onImportBatch = onImportBatch
                )
            }
        }
    }
}

@Composable
private fun ManualProxyTab(
    editingProxy: ProxyProfile?,
    initialCountry: String,
    onTestUnsaved: suspend (ProxyProfile) -> ProxyTestResult,
    onSaveProxy: (ProxyProfile, Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(editingProxy?.name ?: "") }
    var protocol by remember { mutableStateOf(editingProxy?.protocol ?: ProxyProtocol.SOCKS5) }
    var host by remember { mutableStateOf(editingProxy?.host ?: "") }
    var portStr by remember { mutableStateOf(editingProxy?.port?.toString() ?: "") }
    var username by remember { mutableStateOf(editingProxy?.username ?: "") }
    var password by remember { mutableStateOf(editingProxy?.password ?: "") }
    var showPassword by remember { mutableStateOf(false) }
    var countryLabel by remember { mutableStateOf(editingProxy?.countryLabel ?: initialCountry) }
    var showCountryDropdown by remember { mutableStateOf(false) }

    var validationError by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<ProxyTestResult?>(null) }

    fun buildValidatedProfile(): ProxyProfile? {
        val cleanHost = host.trim()
        val portInt = portStr.trim().toIntOrNull()
        if (!ProxyParser.isValidHost(cleanHost)) {
            validationError = "Please enter a valid IP address or hostname."
            return null
        }
        if (!ProxyParser.isValidPort(portInt)) {
            validationError = "Port must be a number between 1 and 65535."
            return null
        }
        validationError = null
        val tr = testResult
        return ProxyProfile(
            id = editingProxy?.id ?: 0L,
            name = name.trim().ifBlank { "${protocol.label} $cleanHost:$portInt" },
            protocol = protocol,
            host = cleanHost,
            port = portInt!!,
            username = username.trim(),
            password = password,
            countryLabel = countryLabel,
            verifiedCountry = tr?.takeIf { it.success }?.verifiedCountry ?: editingProxy?.verifiedCountry,
            exitIp = tr?.takeIf { it.success }?.exitIp ?: editingProxy?.exitIp,
            status = when {
                tr?.success == true -> ProxyStatus.WORKING
                tr?.success == false -> ProxyStatus.FAILED
                else -> editingProxy?.status ?: ProxyStatus.UNTESTED
            },
            latencyMs = tr?.latencyMs ?: editingProxy?.latencyMs,
            lastError = tr?.errorMessage,
            lastTestedAt = if (tr != null) System.currentTimeMillis() else editingProxy?.lastTestedAt,
            lastUsedAt = editingProxy?.lastUsedAt,
            isDefault = editingProxy?.isDefault ?: false,
            createdAt = editingProxy?.createdAt ?: System.currentTimeMillis()
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Proxy Protocol", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProxyProtocol.entries.forEach { proto ->
                    FilterChip(
                        selected = protocol == proto,
                        onClick = { protocol = proto },
                        label = { Text(proto.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (proto == ProxyProtocol.SOCKS5) NeonPurple.copy(alpha = 0.25f) else CyberCyan.copy(alpha = 0.2f),
                            selectedLabelColor = if (proto == ProxyProtocol.SOCKS5) NeonPurpleBright else CyberCyan
                        ),
                        modifier = Modifier.testTag("protocol_chip_${proto.name}")
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Profile Name (optional)") },
                placeholder = { Text("e.g., US Residential SOCKS5") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("proxy_name_input")
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it; validationError = null },
                    label = { Text("Server IP / Host *") },
                    placeholder = { Text("192.0.2.10 or proxy.host") },
                    singleLine = true,
                    modifier = Modifier.weight(2f).testTag("proxy_host_input")
                )
                OutlinedTextField(
                    value = portStr,
                    onValueChange = { if (it.length <= 5) portStr = it.filter { ch -> ch.isDigit() }; validationError = null },
                    label = { Text("Port *") },
                    placeholder = { Text("1080") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f).testTag("proxy_port_input")
                )
            }
        }

        item {
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("proxy_user_input")
            )
        }

        item {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password (optional)") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("proxy_pass_input")
            )
        }

        item {
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { showCountryDropdown = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Country Category: ${CountryCatalog.flagFor(countryLabel)} $countryLabel")
                }
                DropdownMenu(
                    expanded = showCountryDropdown,
                    onDismissRequest = { showCountryDropdown = false }
                ) {
                    CountryCatalog.allLabels.forEach { label ->
                        DropdownMenuItem(
                            text = { Text("${CountryCatalog.flagFor(label)} $label") },
                            onClick = { countryLabel = label; showCountryDropdown = false }
                        )
                    }
                }
            }
        }

        if (validationError != null) {
            item {
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusError
                )
            }
        }

        if (testResult != null) {
            item {
                val res = testResult!!
                ZeXaNGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderBrush = androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(
                            if (res.success) StatusConnected else StatusError,
                            CyberCyan
                        )
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (res.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (res.success) StatusConnected else StatusError
                        )
                        Column {
                            Text(
                                text = if (res.success) "Proxy Verified (${res.latencyMs}ms)" else "Connection Test Failed",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (res.success) StatusConnected else StatusError
                            )
                            Text(
                                text = if (res.success) {
                                    "Exit IP: ${res.exitIp} • ${res.verifiedCountry}"
                                } else {
                                    res.errorMessage ?: "Unknown error"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = {
                    val profile = buildValidatedProfile() ?: return@OutlinedButton
                    isTesting = true
                    testResult = null
                    scope.launch {
                        testResult = onTestUnsaved(profile)
                        isTesting = false
                    }
                },
                enabled = !isTesting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("test_connection_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Testing Proxy...")
                } else {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Test Connection")
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val profile = buildValidatedProfile() ?: return@OutlinedButton
                        onSaveProxy(profile, false)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_proxy_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Proxy")
                }

                Button(
                    onClick = {
                        val profile = buildValidatedProfile() ?: return@Button
                        onSaveProxy(profile, true)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_connect_proxy_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = ZeXaNBlack
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save & Connect")
                }
            }
        }
    }
}

@Composable
private fun PasteListTab(
    existingProxies: List<ProxyProfile>,
    onImportBatch: (List<ProxyProfile>) -> Unit
) {
    var rawText by remember { mutableStateOf("") }
    var batchProtocol by remember { mutableStateOf(ProxyProtocol.SOCKS5) }
    var batchCountry by remember { mutableStateOf("Unassigned") }
    var showCountryMenu by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<ImportPreviewResult?>(null) }

    BulkImportContent(
        headerTitle = "Paste Proxy List",
        headerSubtitle = "Supports IP:PORT:USERNAME:PASSWORD (uses selected batch protocol) or PROTOCOL|IP|PORT|USERNAME|PASSWORD (mixed per-line protocols).",
        batchProtocol = batchProtocol,
        onBatchProtocolChange = { batchProtocol = it; preview = null },
        batchCountry = batchCountry,
        showCountryMenu = showCountryMenu,
        onToggleCountryMenu = { showCountryMenu = it },
        onBatchCountryChange = { batchCountry = it; preview = null },
        inputSlot = {
            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it; preview = null },
                label = { Text("Paste proxies (one per line)") },
                placeholder = {
                    Text("192.0.2.1:1080:user:pass\nSOCKS5|198.51.100.2|1080|user|pass\nHTTP|203.0.113.5|8080|user|pass")
                },
                minLines = 5,
                maxLines = 9,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                modifier = Modifier.fillMaxWidth().testTag("paste_proxy_input")
            )
            Button(
                onClick = {
                    preview = ProxyParser.parseBatch(
                        rawText = rawText,
                        defaultProtocol = batchProtocol,
                        existingProxies = existingProxies,
                        defaultCountry = batchCountry
                    )
                },
                enabled = rawText.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("preview_paste_button"),
                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple, contentColor = TextPrimary),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Preview & Validate")
            }
        },
        preview = preview,
        onImportValid = { valid -> onImportBatch(valid) }
    )
}

@Composable
private fun ImportFileTab(
    existingProxies: List<ProxyProfile>,
    onImportBatch: (List<ProxyProfile>) -> Unit
) {
    val context = LocalContext.current
    var batchProtocol by remember { mutableStateOf(ProxyProtocol.SOCKS5) }
    var batchCountry by remember { mutableStateOf("Unassigned") }
    var showCountryMenu by remember { mutableStateOf(false) }
    var fileContent by remember { mutableStateOf<String?>(null) }
    var fileError by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<ImportPreviewResult?>(null) }
    var encryptedBlobPrompt by remember { mutableStateOf<String?>(null) }
    var decryptPassphrase by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                .orEmpty()
            fileError = null
            if (CredentialCryptoManager.isEncryptedBackup(text)) {
                encryptedBlobPrompt = text
            } else {
                fileContent = text
                preview = ProxyParser.parseBatch(text, batchProtocol, existingProxies, batchCountry)
            }
        } catch (e: Exception) {
            fileError = e.message ?: "Unable to read selected file."
        }
    }

    BulkImportContent(
        headerTitle = "Import TXT / CSV / Backup",
        headerSubtitle = "Select a .txt, .csv, .json, or encrypted .zxbackup file from your device.",
        batchProtocol = batchProtocol,
        onBatchProtocolChange = {
            batchProtocol = it
            fileContent?.let { txt ->
                preview = ProxyParser.parseBatch(txt, it, existingProxies, batchCountry)
            }
        },
        batchCountry = batchCountry,
        showCountryMenu = showCountryMenu,
        onToggleCountryMenu = { showCountryMenu = it },
        onBatchCountryChange = {
            batchCountry = it
            fileContent?.let { txt ->
                preview = ProxyParser.parseBatch(txt, batchProtocol, existingProxies, it)
            }
        },
        inputSlot = {
            Button(
                onClick = { filePicker.launch(arrayOf("text/*", "application/json", "application/octet-stream", "*/*")) },
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("pick_proxy_file_button"),
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ZeXaNBlack),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Choose TXT / CSV / Backup File")
            }
            if (fileError != null) {
                Text(text = fileError!!, style = MaterialTheme.typography.bodySmall, color = StatusError)
            }
        },
        preview = preview,
        onImportValid = { valid -> onImportBatch(valid) }
    )

    if (encryptedBlobPrompt != null) {
        AlertDialog(
            onDismissRequest = { encryptedBlobPrompt = null; decryptPassphrase = "" },
            containerColor = ZeXaNSurfaceElevated,
            title = { Text("Decrypt ZeXaN Backup", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter the backup passphrase to decrypt saved proxy credentials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = decryptPassphrase,
                        onValueChange = { decryptPassphrase = it },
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
                        try {
                            val json = CredentialCryptoManager.decryptBackup(encryptedBlobPrompt!!, decryptPassphrase)
                            fileContent = json
                            preview = ProxyParser.parseBatch(json, batchProtocol, existingProxies, batchCountry)
                            fileError = null
                        } catch (e: Exception) {
                            fileError = "Decryption failed: wrong passphrase or corrupted file."
                        } finally {
                            encryptedBlobPrompt = null
                            decryptPassphrase = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ZeXaNBlack)
                ) {
                    Text("Decrypt")
                }
            },
            dismissButton = {
                TextButton(onClick = { encryptedBlobPrompt = null; decryptPassphrase = "" }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun BulkImportContent(
    headerTitle: String,
    headerSubtitle: String,
    batchProtocol: ProxyProtocol,
    onBatchProtocolChange: (ProxyProtocol) -> Unit,
    batchCountry: String,
    showCountryMenu: Boolean,
    onToggleCountryMenu: (Boolean) -> Unit,
    onBatchCountryChange: (String) -> Unit,
    inputSlot: @Composable () -> Unit,
    preview: ImportPreviewResult?,
    onImportValid: (List<ProxyProfile>) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(headerTitle, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(headerSubtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }

        item {
            Text(
                text = "Default Protocol (for IP:PORT:USER:PASS lines without protocol):",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProxyProtocol.entries.forEach { proto ->
                    FilterChip(
                        selected = batchProtocol == proto,
                        onClick = { onBatchProtocolChange(proto) },
                        label = { Text(proto.label) }
                    )
                }
                Box {
                    FilterChip(
                        selected = batchCountry != "Unassigned",
                        onClick = { onToggleCountryMenu(true) },
                        label = { Text("${CountryCatalog.flagFor(batchCountry)} $batchCountry") }
                    )
                    DropdownMenu(
                        expanded = showCountryMenu,
                        onDismissRequest = { onToggleCountryMenu(false) }
                    ) {
                        CountryCatalog.allLabels.forEach { label ->
                            DropdownMenuItem(
                                text = { Text("${CountryCatalog.flagFor(label)} $label") },
                                onClick = { onBatchCountryChange(label); onToggleCountryMenu(false) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                inputSlot()
            }
        }

        if (preview != null) {
            item {
                ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${preview.valid.size}", style = MaterialTheme.typography.titleLarge, color = StatusConnected)
                            Text("Valid", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${preview.duplicates.size}", style = MaterialTheme.typography.titleLarge, color = StatusWarning)
                            Text("Duplicates", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${preview.invalid.size}", style = MaterialTheme.typography.titleLarge, color = StatusError)
                            Text("Invalid", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }

            if (preview.valid.isNotEmpty()) {
                item {
                    Button(
                        onClick = { onImportValid(preview.valid) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("confirm_import_valid_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusConnected, contentColor = ZeXaNBlack),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Import ${preview.valid.size} Valid Proxies", fontWeight = FontWeight.Bold)
                    }
                }

                items(preview.valid.take(30)) { item ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusConnected.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, StatusConnected.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.host}:${item.port}" + if (item.hasAuth) " (auth)" else "",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextPrimary
                            )
                            ZeXaNProtocolBadge(item.protocol.label)
                        }
                    }
                }
            }

            if (preview.invalid.isNotEmpty()) {
                item {
                    Text("Invalid Records", style = MaterialTheme.typography.titleSmall, color = StatusError)
                }
                items(preview.invalid.take(20)) { err ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusError.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                            Text(
                                text = "Line ${err.lineNumber}: ${err.reason}",
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusError
                            )
                            Text(
                                text = err.rawLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
