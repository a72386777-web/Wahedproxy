package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.network.ConnectionState
import com.example.network.CountryCatalog
import com.example.network.ProxyProfile
import com.example.network.ProxyStatus
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ZeXaNBlack
import com.example.ui.theme.ZeXaNGlassCard
import com.example.ui.theme.ZeXaNProtocolBadge
import com.example.ui.theme.ZeXaNStatusChip

@Composable
fun ServersScreen(
    proxies: List<ProxyProfile>,
    connectionState: ConnectionState,
    testingProxyIds: Set<Long>,
    onConnectProxy: (ProxyProfile) -> Unit,
    onTestProxy: (ProxyProfile) -> Unit,
    onAddProxyForCountry: (String) -> Unit
) {
    var expandedCountry by remember { mutableStateOf<String?>(null) }

    val groupedByCountry = remember(proxies) {
        val map = mutableMapOf<String, MutableList<ProxyProfile>>()
        CountryCatalog.countries.forEach { map[it.name] = mutableListOf() }
        map["Unassigned"] = mutableListOf()

        proxies.forEach { proxy ->
            val effectiveCountry = proxy.verifiedCountry?.takeIf {
                CountryCatalog.findByNameOrCode(it) != null
            } ?: CountryCatalog.findByNameOrCode(proxy.countryLabel)?.name ?: "Unassigned"
            map.getOrPut(effectiveCountry) { mutableListOf() }.add(proxy)
        }
        map
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Country Categories",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Your imported SOCKS5 & HTTP proxies organized by region. Countries show as Verified only after live exit-IP verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        items(CountryCatalog.countries, key = { it.name }) { category ->
            val list = groupedByCountry[category.name].orEmpty()
            val verifiedCount = list.count {
                it.verifiedCountry?.equals(category.name, ignoreCase = true) == true
            }
            val isExpanded = expandedCountry == category.name

            CountryBucketCard(
                flag = category.flagEmoji,
                countryName = category.name,
                isoCode = category.isoCode,
                proxies = list,
                verifiedCount = verifiedCount,
                isExpanded = isExpanded,
                connectionState = connectionState,
                testingProxyIds = testingProxyIds,
                onToggleExpand = {
                    expandedCountry = if (isExpanded) null else category.name
                },
                onConnectProxy = onConnectProxy,
                onTestProxy = onTestProxy,
                onAddHere = { onAddProxyForCountry(category.name) }
            )
        }

        val unassigned = groupedByCountry["Unassigned"].orEmpty()
        if (unassigned.isNotEmpty()) {
            item {
                val isExpanded = expandedCountry == "Unassigned"
                CountryBucketCard(
                    flag = "🌐",
                    countryName = "Unassigned / Custom",
                    isoCode = "ANY",
                    proxies = unassigned,
                    verifiedCount = 0,
                    isExpanded = isExpanded,
                    connectionState = connectionState,
                    testingProxyIds = testingProxyIds,
                    onToggleExpand = {
                        expandedCountry = if (isExpanded) null else "Unassigned"
                    },
                    onConnectProxy = onConnectProxy,
                    onTestProxy = onTestProxy,
                    onAddHere = { onAddProxyForCountry("Unassigned") }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun CountryBucketCard(
    flag: String,
    countryName: String,
    isoCode: String,
    proxies: List<ProxyProfile>,
    verifiedCount: Int,
    isExpanded: Boolean,
    connectionState: ConnectionState,
    testingProxyIds: Set<Long>,
    onToggleExpand: () -> Unit,
    onConnectProxy: (ProxyProfile) -> Unit,
    onTestProxy: (ProxyProfile) -> Unit,
    onAddHere: () -> Unit
) {
    ZeXaNGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .testTag("country_card_$isoCode"),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = flag, style = MaterialTheme.typography.headlineSmall)
                    Column {
                        Text(
                            text = countryName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${proxies.size} saved",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (verifiedCount > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = "Verified exit country",
                                        tint = StatusConnected,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "$verifiedCount verified",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusConnected
                                    )
                                }
                            }
                        }
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = CyberCyan
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (proxies.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CyberCyan.copy(alpha = 0.05f),
                            border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.2f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "No proxies in $countryName",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Add or import your own proxy to organize it here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }
                                Button(
                                    onClick = onAddHere,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyberCyan,
                                        contentColor = ZeXaNBlack
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add")
                                }
                            }
                        }
                    } else {
                        proxies.forEach { proxy ->
                            val isActive = connectionState is ConnectionState.Connected &&
                                connectionState.proxy.id == proxy.id
                            val isVerified = proxy.verifiedCountry?.equals(countryName, ignoreCase = true) == true
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) StatusConnected.copy(alpha = 0.12f) else TextPrimary.copy(alpha = 0.04f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) StatusConnected.copy(alpha = 0.6f) else NeonPurple.copy(alpha = 0.25f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = proxy.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = TextPrimary
                                                )
                                                ZeXaNProtocolBadge(proxy.protocol.label)
                                            }
                                            Text(
                                                text = proxy.endpointLabel,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = TextSecondary
                                            )
                                        }

                                        if (isVerified) {
                                            ZeXaNStatusChip(
                                                label = "VERIFIED${proxy.latencyMs?.let { " ${it}ms" } ?: ""}",
                                                color = StatusConnected
                                            )
                                        } else {
                                            val statusColor = when (proxy.status) {
                                                ProxyStatus.WORKING -> StatusConnected
                                                ProxyStatus.FAILED -> StatusError
                                                ProxyStatus.UNTESTED -> TextMuted
                                            }
                                            ZeXaNStatusChip(
                                                label = proxy.status.label.uppercase(),
                                                color = statusColor
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onTestProxy(proxy) },
                                            enabled = !testingProxyIds.contains(proxy.id),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (testingProxyIds.contains(proxy.id)) "Testing..." else "Verify")
                                        }
                                        Button(
                                            onClick = { onConnectProxy(proxy) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isActive) StatusConnected else CyberCyan,
                                                contentColor = ZeXaNBlack
                                            ),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (isActive) "Connected" else "Connect")
                                        }
                                    }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onAddHere,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Proxy to $countryName")
                        }
                    }
                }
            }
        }
    }
}
