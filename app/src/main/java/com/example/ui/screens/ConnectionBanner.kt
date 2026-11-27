package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.downloads.DownloadManagerRepository
import com.example.network.ConnectionState
import com.example.network.CountryCatalog
import com.example.network.ProxyProfile
import com.example.network.TrafficStats
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusConnecting
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZeXaNBlack
import com.example.ui.theme.ZeXaNGlassCard
import com.example.ui.theme.ZeXaNProtocolBadge
import com.example.ui.theme.ZeXaNStatusChip
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Big Home Dashboard Hero Card displaying the currently connected country name,
 * custom vector country crest logo, live connection percentage gauge, verified exit IP,
 * and a dedicated Refresh & Check Proxy IP button.
 */
@Composable
fun CountryIpShowcaseCard(
    connectionState: ConnectionState,
    defaultOrRecentProxy: ProxyProfile?,
    isRefreshingIpCheck: Boolean,
    onRefreshIpCheck: () -> Unit,
    onOpenProxies: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = connectionState is ConnectionState.Connected
    val isConnecting = connectionState is ConnectionState.Connecting || isRefreshingIpCheck

    val countryName = when (connectionState) {
        is ConnectionState.Connected -> connectionState.verifiedCountry.ifBlank { "Verified Proxy" }
        is ConnectionState.Connecting -> connectionState.proxy.countryLabel.takeIf {
            !it.equals("Unassigned", ignoreCase = true)
        } ?: "Connecting..."
        is ConnectionState.Failed -> "Connection Failed"
        ConnectionState.Disconnected -> defaultOrRecentProxy?.countryLabel?.takeIf {
            !it.equals("Unassigned", ignoreCase = true)
        } ?: "Not Connected"
    }

    val countryCode = when (connectionState) {
        is ConnectionState.Connected -> CountryCatalog.isoCodeFor(
            connectionState.verifiedCountry,
            connectionState.countryCode
        )
        is ConnectionState.Connecting -> CountryCatalog.isoCodeFor(connectionState.proxy.countryLabel)
        else -> CountryCatalog.isoCodeFor(defaultOrRecentProxy?.countryLabel)
    }

    val percent = when {
        isRefreshingIpCheck && connectionState is ConnectionState.Connected -> connectionState.connectionStrengthPercent
        connectionState is ConnectionState.Connected -> connectionState.connectionStrengthPercent
        connectionState is ConnectionState.Connecting -> 52
        else -> 0
    }

    val accentColor by animateColorAsState(
        targetValue = when {
            isConnected -> StatusConnected
            isConnecting -> StatusConnecting
            connectionState is ConnectionState.Failed -> StatusError
            else -> CyberCyan
        },
        label = "countryCardAccent"
    )

    val qualityLabel = when {
        isRefreshingIpCheck -> "Checking live proxy IP..."
        connectionState is ConnectionState.Connecting -> connectionState.stage
        connectionState is ConnectionState.Connected -> {
            val tier = when {
                percent >= 90 -> "Excellent"
                percent >= 75 -> "Strong"
                percent >= 55 -> "Stable"
                else -> "High Latency"
            }
            "$percent% Connected • $tier"
        }
        connectionState is ConnectionState.Failed -> "0% Connected • Retry check"
        else -> "0% Connected • Standby"
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    ZeXaNGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("country_ip_showcase_card"),
        borderBrush = Brush.linearGradient(
            listOf(
                accentColor.copy(alpha = 0.85f),
                ElectricBlue.copy(alpha = 0.55f),
                NeonPurple.copy(alpha = 0.75f)
            )
        ),
        borderWidth = 1.4.dp,
        shape = RoundedCornerShape(26.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.18f),
                            ZeXaNBlack.copy(alpha = 0.86f),
                            ZeXaNBlack.copy(alpha = 0.96f)
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Badge Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = if (isConnected) "ACTIVE PROXY COUNTRY" else "EXIT COUNTRY & IP CHECK",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accentColor
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accentColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = when {
                                connectionState is ConnectionState.Connected -> {
                                    val code = countryCode.ifBlank { "IP" }
                                    "${connectionState.proxy.protocol.label} • $code"
                                }
                                countryCode.isNotBlank() -> countryCode
                                else -> "GLOBAL"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Big Country Logo + Country Name + Percentage Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CountryConnectionGauge(
                        countryName = countryName,
                        countryCode = countryCode,
                        percent = percent,
                        accentColor = accentColor,
                        isActive = isConnected || isConnecting,
                        size = 106.dp
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = countryName,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("showcase_country_name")
                        )

                        Text(
                            text = qualityLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = accentColor,
                            modifier = Modifier.testTag("showcase_connection_percent")
                        )

                        // Sleek horizontal neon strength bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.10f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((percent.coerceIn(0, 100) / 100f).coerceAtLeast(if (isConnected) 0.08f else 0f))
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(CyberCyan, accentColor, NeonPurple)
                                        )
                                    )
                            )
                        }

                        // Exit IP & ISP readout
                        when (connectionState) {
                            is ConnectionState.Connected -> {
                                Text(
                                    text = "IP: ${connectionState.exitIp}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = CyberCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = buildString {
                                    if (connectionState.isp.isNotBlank()) append(connectionState.isp).append(" • ")
                                    append("${connectionState.latencyMs}ms • ")
                                    append(timeFormat.format(Date(connectionState.lastIpCheckAtMs)))
                                }
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            is ConnectionState.Failed -> {
                                Text(
                                    text = connectionState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusError,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            else -> {
                                Text(
                                    text = if (defaultOrRecentProxy != null) {
                                        "Ready: ${defaultOrRecentProxy.name} (${defaultOrRecentProxy.endpointLabel})"
                                    } else {
                                        "Import a SOCKS5 or HTTP proxy to verify your exit country & IP."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Bottom Proxy IP Check / Refresh Button
                val buttonAction: () -> Unit = if (connectionState !is ConnectionState.Connected && defaultOrRecentProxy == null) {
                    onOpenProxies
                } else {
                    onRefreshIpCheck
                }

                Button(
                    onClick = buttonAction,
                    enabled = !isConnecting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("refresh_proxy_ip_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) CyberCyan else ElectricBlue,
                        contentColor = if (isConnected) ZeXaNBlack else Color.White,
                        disabledContainerColor = CyberCyan.copy(alpha = 0.35f),
                        disabledContentColor = TextPrimary
                    )
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = ZeXaNBlack
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Checking Proxy IP & Country...",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    } else {
                        Icon(
                            imageVector = if (isConnected) Icons.Default.Refresh else Icons.Default.Language,
                            contentDescription = "Refresh Proxy IP Check",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                isConnected -> "Refresh & Check Proxy IP"
                                defaultOrRecentProxy != null -> "Connect & Check Proxy IP"
                                else -> "Add Proxy to Check Country"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConnectionStatusHeroCard(
    connectionState: ConnectionState,
    trafficStats: TrafficStats,
    proxyModeEnabled: Boolean,
    defaultOrRecentProxy: ProxyProfile?,
    onConnectQuick: (ProxyProfile) -> Unit,
    onDisconnect: () -> Unit,
    onOpenProxies: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor by animateColorAsState(
        targetValue = when (connectionState) {
            is ConnectionState.Connected -> StatusConnected
            is ConnectionState.Connecting -> StatusConnecting
            is ConnectionState.Failed -> StatusError
            ConnectionState.Disconnected -> if (proxyModeEnabled) StatusWarning else TextMuted
        },
        label = "statusColor"
    )

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            statusColor.copy(alpha = 0.7f),
            ElectricBlue.copy(alpha = 0.45f),
            NeonPurple.copy(alpha = 0.65f)
        )
    )

    // Live duration ticker when connected
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connectionState) {
        if (connectionState is ConnectionState.Connected) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    ZeXaNGlassCard(
        modifier = modifier.fillMaxWidth(),
        borderBrush = borderBrush,
        borderWidth = 1.25.dp,
        shape = RoundedCornerShape(24.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Subtle hero background art
            Image(
                painter = painterResource(id = R.drawable.img_hero_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.24f)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                statusColor.copy(alpha = 0.16f),
                                ZeXaNBlack.copy(alpha = 0.82f),
                                ZeXaNBlack.copy(alpha = 0.94f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header status row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val statusLabel = when (connectionState) {
                        is ConnectionState.Connected -> "CONNECTED"
                        is ConnectionState.Connecting -> "CONNECTING"
                        is ConnectionState.Failed -> "CONNECTION FAILED"
                        ConnectionState.Disconnected -> if (proxyModeEnabled) "DISCONNECTED" else "DIRECT MODE"
                    }
                    ZeXaNStatusChip(label = statusLabel, color = statusColor)

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CyberCyan.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.30f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Browser-Only Proxy",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = CyberCyan
                            )
                        }
                    }
                }

                when (connectionState) {
                    is ConnectionState.Connected -> {
                        val elapsedSec = ((nowMs - connectionState.connectedAtMs) / 1000L).coerceAtLeast(0L)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = connectionState.proxy.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    ZeXaNProtocolBadge(protocol = connectionState.proxy.protocol.label)
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = "${CountryCatalog.flagFor(connectionState.verifiedCountry)} ${connectionState.verifiedCountry} • Exit IP: ${connectionState.exitIp}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = CyberCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatDuration(elapsedSec),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = StatusConnected
                                )
                                Text(
                                    text = "${connectionState.latencyMs} ms",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextSecondary
                                )
                            }
                        }

                        // Speed & Transfer Telemetry Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TelemetryStat(
                                icon = Icons.Default.ArrowDownward,
                                label = "DOWN",
                                value = "${DownloadManagerRepository.formatBytes(trafficStats.downloadBytesPerSec)}/s",
                                accent = CyberCyan
                            )
                            TelemetryStat(
                                icon = Icons.Default.ArrowUpward,
                                label = "UP",
                                value = "${DownloadManagerRepository.formatBytes(trafficStats.uploadBytesPerSec)}/s",
                                accent = NeonPurple
                            )
                            TelemetryStat(
                                icon = Icons.Default.Bolt,
                                label = "TRANSFERRED",
                                value = DownloadManagerRepository.formatBytes(trafficStats.totalBytes),
                                accent = StatusConnected
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenProxies,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("switch_proxy_button"),
                                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Switch Proxy")
                            }
                            Button(
                                onClick = onDisconnect,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("disconnect_proxy_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StatusError.copy(alpha = 0.2f),
                                    contentColor = StatusError
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Disconnect")
                            }
                        }
                    }

                    is ConnectionState.Connecting -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                            val pulseAlpha by infiniteTransition.animateFloat(
                                initialValue = 0.4f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(700, easing = LinearEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "pulseAlpha"
                            )
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .alpha(pulseAlpha),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = CyberCyan,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Connecting to ${connectionState.proxy.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${connectionState.proxy.protocol.label} • ${connectionState.stage}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyberCyan
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Cancel Connection", color = StatusError)
                        }
                    }

                    is ConnectionState.Failed -> {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = "Connection failed",
                                tint = StatusError,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = connectionState.proxy?.let { "${it.name} (${it.endpointLabel})" }
                                        ?: "Proxy Connection Failed",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = connectionState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusError
                                )
                                Text(
                                    text = "Fail-closed active: browser will not bypass to direct internet.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (connectionState.proxy != null) {
                                Button(
                                    onClick = { onConnectQuick(connectionState.proxy) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberCyan,
                                        contentColor = ZeXaNBlack
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Retry")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenProxies,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                                border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Choose Proxy")
                            }
                        }
                    }

                    ConnectionState.Disconnected -> {
                        Text(
                            text = if (defaultOrRecentProxy != null) {
                                "Ready: ${defaultOrRecentProxy.name} (${defaultOrRecentProxy.protocol.label} • ${defaultOrRecentProxy.endpointLabel})"
                            } else {
                                "No active proxy connected. Import or add your own SOCKS5 or HTTP proxy to browse securely."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (defaultOrRecentProxy != null) {
                                Button(
                                    onClick = { onConnectQuick(defaultOrRecentProxy) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("quick_connect_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberCyan,
                                        contentColor = ZeXaNBlack
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Connect")
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenProxies,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("manage_proxies_button"),
                                border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (defaultOrRecentProxy != null) "All Proxies" else "Add Proxy")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    Column(horizontalAlignment = Alignment.Start) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = TextPrimary
        )
    }
}

@Composable
fun ProxyIndicatorPill(
    connectionState: ConnectionState,
    proxyModeEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (label, color) = when (connectionState) {
        is ConnectionState.Connected -> {
            val latency = "${connectionState.latencyMs}ms"
            val cc = connectionState.countryCode.ifBlank { "OK" }
            "${connectionState.proxy.protocol.label} • $cc • $latency" to StatusConnected
        }
        is ConnectionState.Connecting -> "CONNECTING..." to StatusConnecting
        is ConnectionState.Failed -> "PROXY FAILED" to StatusError
        ConnectionState.Disconnected -> if (proxyModeEnabled) "NO PROXY" to StatusWarning else "DIRECT" to TextMuted
    }
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("proxy_indicator_pill"),
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1
            )
        }
    }
}

fun formatDuration(totalSeconds: Long): String {
    val hrs = totalSeconds / 3600
    val mins = (totalSeconds % 3600) / 60
    val secs = totalSeconds % 60
    return String.format("%02d:%02d:%02d", hrs, mins, secs)
}
