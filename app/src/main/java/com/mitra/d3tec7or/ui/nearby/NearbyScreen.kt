package com.mitra.d3tec7or.ui.nearby

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mitra.d3tec7or.domain.model.BleAvailability
import com.mitra.d3tec7or.domain.model.SuspectDevice
import com.mitra.d3tec7or.domain.model.Transport
import com.mitra.d3tec7or.ui.components.SeverityBadge
import com.mitra.d3tec7or.ui.components.severityColor

@Composable
fun NearbyScreen(
    modifier: Modifier = Modifier,
    viewModel: NearbyViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* flow re-collects and picks up the new availability */ }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "NEARBY",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "passive sweep for rogue APs & hacking gadgets",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (state.bleAvailability) {
            BleAvailability.NO_BLUETOOTH_PERMISSION -> item {
                BleNoticeCard(
                    title = "BLUETOOTH SCAN PERMISSION NEEDED",
                    body = "To spot gadgets like a Flipper Zero, D3tec7or reads " +
                        "the Bluetooth advertisements they broadcast publicly. It " +
                        "never connects to or pairs with anything, and never uses " +
                        "Bluetooth for your location.",
                    actionLabel = "GRANT PERMISSION".takeIf {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    },
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            permissionLauncher.launch(Manifest.permission.BLUETOOTH_SCAN)
                        }
                    }
                )
            }
            BleAvailability.BLUETOOTH_OFF -> item {
                BleNoticeCard(
                    title = "BLUETOOTH IS OFF",
                    body = "Turn Bluetooth on to sweep for nearby BLE gadgets. " +
                        "Wi-Fi rogue-AP detection keeps working regardless.",
                    actionLabel = null,
                    onAction = {}
                )
            }
            BleAvailability.NO_BLE_HARDWARE -> item {
                BleNoticeCard(
                    title = "NO BLUETOOTH LE",
                    body = "This device has no Bluetooth LE radio, so gadget " +
                        "detection is unavailable. Wi-Fi rogue-AP detection still " +
                        "runs.",
                    actionLabel = null,
                    onAction = {}
                )
            }
            BleAvailability.READY -> {}
        }

        if (state.suspects.isEmpty()) {
            item {
                Text(
                    text = "// scanning… no rogue APs or known gadgets in range",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(state.suspects, key = { it.transport.name + it.identifier }) { suspect ->
                SuspectCard(suspect)
            }
        }
    }
}

@Composable
private fun SuspectCard(suspect: SuspectDevice) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SeverityBadge(suspect.severity)
                Text(
                    text = suspect.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (suspect.transport == Transport.BLE) "BLE" else "WI-FI",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Text(
                text = "${suspect.identifier} · ${suspect.proximity}" +
                    (suspect.rssi?.let { " · $it dBm" } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = suspect.detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "→ ${suspect.recommendation}",
                style = MaterialTheme.typography.bodyMedium,
                color = severityColor(suspect.severity)
            )
        }
    }
}

@Composable
private fun BleNoticeCard(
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
