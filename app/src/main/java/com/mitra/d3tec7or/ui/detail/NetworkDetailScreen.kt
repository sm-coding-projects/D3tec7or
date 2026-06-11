package com.mitra.d3tec7or.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mitra.d3tec7or.domain.model.ConnectionSnapshot
import com.mitra.d3tec7or.domain.model.TlsProbeResult
import com.mitra.d3tec7or.ui.components.FindingCard
import com.mitra.d3tec7or.ui.theme.CautionAmber
import com.mitra.d3tec7or.ui.theme.SafeLime

@Composable
fun NetworkDetailScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NetworkDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "NETWORK DETAIL",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        item { ConnectionDetailCard(uiState.monitor?.snapshot?.connection) }

        item {
            TlsProbeSection(
                probing = uiState.probing,
                onRunProbes = viewModel::runProbes
            )
        }

        uiState.tlsReport?.let { report ->
            items(report.results) { result -> TlsResultCard(result) }

            if (report.findings.isNotEmpty()) {
                item {
                    Text(
                        text = "TLS FINDINGS [${report.findings.size}]",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(report.findings) { finding -> FindingCard(finding) }
            } else {
                item {
                    Text(
                        text = "// all probes matched expectations",
                        style = MaterialTheme.typography.labelMedium,
                        color = SafeLime
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionDetailCard(conn: ConnectionSnapshot?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "LINK",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            if (conn == null) {
                Text(
                    text = "// not connected to Wi-Fi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }
            DetailRow("SSID", conn.ssid ?: "—")
            DetailRow("BSSID", conn.bssid ?: "—")
            DetailRow("SECURITY", conn.security?.name ?: "unknown")
            DetailRow("FREQ", conn.frequencyMhz?.let { "$it MHz" } ?: "—")
            DetailRow("LINK SPEED", conn.linkSpeedMbps?.let { "$it Mbps" } ?: "—")
            DetailRow("RSSI", conn.rssi?.let { "$it dBm" } ?: "—")
            DetailRow("IP", conn.ipAddress ?: "—")
            DetailRow("GATEWAY", conn.gatewayIp ?: "—")
            DetailRow("DHCP", conn.dhcpServerIp ?: "—")
            DetailRow("DNS", conn.dnsServers.joinToString().ifEmpty { "—" })
        }
    }
}

@Composable
private fun TlsProbeSection(probing: Boolean, onRunProbes: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "TLS PATH CHECK",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "probes pinned hosts over this connection",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (probing) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Button(
                onClick = onRunProbes,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("RUN PROBES", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun TlsResultCard(result: TlsProbeResult) {
    val healthy = result.reachable && result.trustedBySystem && result.hostnameMatches
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = result.host,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = when {
                        !result.reachable && result.leafSha256 == null -> "UNREACHABLE"
                        healthy -> "OK"
                        else -> "SUSPECT"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        !result.reachable && result.leafSha256 == null -> CautionAmber
                        healthy -> SafeLime
                        else -> MaterialTheme.colorScheme.error
                    }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            DetailRow("TLS", result.tlsVersion ?: "—")
            DetailRow("CIPHER", result.cipherSuite ?: "—")
            DetailRow(
                "LEAF SHA-256",
                result.leafSha256?.replace(":", "")?.take(24)?.plus("…") ?: "—"
            )
            DetailRow("CHAIN", "${result.chainSha256.size} cert(s)")
            DetailRow("SYSTEM TRUST", if (result.trustedBySystem) "yes" else "NO")
            DetailRow("HOSTNAME", if (result.hostnameMatches) "match" else "MISMATCH")
            result.errorMessage?.let { DetailRow("ERROR", it) }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.6f)
        )
    }
}
