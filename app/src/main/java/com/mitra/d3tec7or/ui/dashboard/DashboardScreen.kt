package com.mitra.d3tec7or.ui.dashboard

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.Build
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.platform.LocalContext
import com.mitra.d3tec7or.domain.MonitorState
import com.mitra.d3tec7or.domain.model.ScanAvailability
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.service.MonitorService
import com.mitra.d3tec7or.ui.components.FindingCard
import com.mitra.d3tec7or.ui.components.HazardTape
import com.mitra.d3tec7or.ui.components.severityColor

@Composable
fun DashboardScreen(
    onOpenNetworkDetail: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refresh() }

    val monitor = uiState.monitor
    if (uiState.isLoading || monitor == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Header(monitor) }

        item { WatchdogToggle() }

        if (monitor.assessment.severity == Severity.DANGER) {
            item { HazardTape() }
        }

        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                RiskDial(
                    score = monitor.assessment.score,
                    severity = monitor.assessment.severity
                )
            }
        }

        monitor.assessment.primaryRecommendation?.let { recommendation ->
            item {
                Text(
                    text = "→ $recommendation",
                    style = MaterialTheme.typography.bodyLarge,
                    color = severityColor(monitor.assessment.severity),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        when (monitor.snapshot.availability) {
            ScanAvailability.NO_LOCATION_PERMISSION -> item {
                DegradedCard(
                    title = "LOCATION PERMISSION NEEDED",
                    body = "Android only reveals Wi-Fi scan results to apps " +
                        "holding the location permission. D3tec7or uses it " +
                        "exclusively to read nearby access points — your " +
                        "location is never stored or sent anywhere.",
                    actionLabel = "GRANT PERMISSION",
                    onAction = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                )
            }
            ScanAvailability.LOCATION_SERVICES_OFF -> item {
                DegradedCard(
                    title = "LOCATION SERVICES OFF",
                    body = "Wi-Fi scanning is blocked while location services " +
                        "are off. Evil-twin detection is degraded to " +
                        "connection-only checks.",
                    actionLabel = null,
                    onAction = {}
                )
            }
            ScanAvailability.WIFI_OFF -> item {
                DegradedCard(
                    title = "WI-FI IS OFF",
                    body = "Turn Wi-Fi on to monitor nearby access points.",
                    actionLabel = null,
                    onAction = {}
                )
            }
            ScanAvailability.READY -> {}
        }

        item { ConnectionCard(monitor, onOpenNetworkDetail) }

        if (monitor.assessment.findings.isNotEmpty()) {
            item {
                Text(
                    text = "FINDINGS [${monitor.assessment.findings.size}]",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            items(monitor.assessment.findings) { finding ->
                FindingCard(finding)
            }
        } else {
            item {
                Text(
                    text = "// no anomalies detected",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Header(monitor: MonitorState) {
    Column {
        Text(
            text = "D3TEC7OR",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "evil twin & mitm watchdog · " +
                "${monitor.snapshot.visibleAps.size} APs visible",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WatchdogToggle() {
    val context = LocalContext.current
    val running by MonitorService.isRunning.collectAsStateWithLifecycle()
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Start regardless of the answer — without the permission the user
        // simply won't see notifications; monitoring still works.
        MonitorService.start(context)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "BACKGROUND WATCHDOG",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (running) "live — monitoring this connection" else "off",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = running,
                onCheckedChange = { wantOn ->
                    if (wantOn) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        } else {
                            MonitorService.start(context)
                        }
                    } else {
                        MonitorService.stop(context)
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    }
}

@Composable
private fun ConnectionCard(monitor: MonitorState, onOpenNetworkDetail: () -> Unit) {
    val conn = monitor.snapshot.connection
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "CURRENT CONNECTION",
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
            } else {
                InfoRow("SSID", conn.ssid ?: "—")
                InfoRow("BSSID", conn.bssid ?: "—")
                InfoRow("SECURITY", conn.security?.name ?: "unknown")
                InfoRow("GATEWAY", conn.gatewayIp ?: "—")
                InfoRow("RSSI", conn.rssi?.let { "$it dBm" } ?: "—")
                Row(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onOpenNetworkDetail) {
                        Text(
                            text = "DETAILS →",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.35f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.65f)
        )
    }
}

@Composable
private fun DegradedCard(
    title: String,
    body: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null) {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
