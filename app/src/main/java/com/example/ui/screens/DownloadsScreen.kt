package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DownloadEntity
import com.example.downloads.DownloadManagerRepository
import com.example.downloads.DownloadStatus
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonPurpleBright
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZeXaNBlack
import com.example.ui.theme.ZeXaNGlassCard
import com.example.ui.theme.ZeXaNStatusChip

private enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    onBack: () -> Unit,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenIntent: (DownloadEntity) -> android.content.Intent?,
    onShareIntent: (DownloadEntity) -> android.content.Intent?,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var filter by remember { mutableStateOf(DownloadFilter.ALL) }

    val filtered = remember(downloads, filter) {
        downloads.filter { d ->
            val st = DownloadStatus.fromRaw(d.status)
            when (filter) {
                DownloadFilter.ALL -> true
                DownloadFilter.ACTIVE -> st == DownloadStatus.DOWNLOADING || st == DownloadStatus.QUEUED || st == DownloadStatus.PAUSED
                DownloadFilter.COMPLETED -> st == DownloadStatus.COMPLETED
                DownloadFilter.FAILED -> st == DownloadStatus.FAILED || st == DownloadStatus.CANCELLED
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Download Manager", color = TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DownloadFilter.entries) { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { filter = f },
                            label = { Text(f.label) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    ZeXaNGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(42.dp)
                            )
                            Text("No Downloads", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "Files downloaded in ZeXaN Proxy Browser are routed through your active proxy and saved here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    val status = DownloadStatus.fromRaw(item.status)
                    val statusColor = when (status) {
                        DownloadStatus.COMPLETED -> StatusConnected
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> CyberCyan
                        DownloadStatus.PAUSED -> StatusWarning
                        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> StatusError
                    }

                    ZeXaNGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_card_${item.id}"),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                ZeXaNStatusChip(label = status.name, color = statusColor)
                            }

                            Text(
                                text = "Via: ${item.proxyProfileName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonPurpleBright
                            )

                            val progress = if (item.totalBytes > 0L) {
                                (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else 0f

                            if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.PAUSED) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = CyberCyan,
                                    trackColor = ZeXaNBlack,
                                    modifier = Modifier.fillMaxWidth().height(6.dp)
                                )
                            }

                            val sizeText = if (item.totalBytes > 0L) {
                                "${DownloadManagerRepository.formatBytes(item.downloadedBytes)} / ${DownloadManagerRepository.formatBytes(item.totalBytes)}"
                            } else {
                                DownloadManagerRepository.formatBytes(item.downloadedBytes)
                            }
                            Text(
                                text = sizeText,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextSecondary
                            )

                            if (!item.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = item.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusError
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                when (status) {
                                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                                        OutlinedButton(
                                            onClick = { onPause(item.id) },
                                            modifier = Modifier.weight(1f).height(44.dp)
                                        ) {
                                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Pause")
                                        }
                                        OutlinedButton(
                                            onClick = { onCancel(item.id) },
                                            modifier = Modifier.weight(1f).height(44.dp)
                                        ) {
                                            Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Cancel")
                                        }
                                    }
                                    DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                                        Button(
                                            onClick = { onResume(item.id) },
                                            modifier = Modifier.weight(1f).height(44.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ZeXaNBlack)
                                        ) {
                                            Icon(
                                                imageVector = if (status == DownloadStatus.PAUSED) Icons.Default.PlayArrow else Icons.Default.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (status == DownloadStatus.PAUSED) "Resume" else "Retry")
                                        }
                                        IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(44.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete download", tint = StatusError)
                                        }
                                    }
                                    DownloadStatus.COMPLETED -> {
                                        Button(
                                            onClick = {
                                                val intent = onOpenIntent(item)
                                                if (intent != null) {
                                                    try { context.startActivity(intent) }
                                                    catch (_: Exception) { onShowMessage("No app installed to open this file type.") }
                                                } else {
                                                    onShowMessage("File no longer exists on disk.")
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(44.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusConnected, contentColor = ZeXaNBlack)
                                        ) {
                                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Open")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val intent = onShareIntent(item)
                                                if (intent != null) {
                                                    context.startActivity(android.content.Intent.createChooser(intent, "Share file"))
                                                } else {
                                                    onShowMessage("File not found.")
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(44.dp)
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Share")
                                        }
                                        IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(44.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete file", tint = StatusError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
