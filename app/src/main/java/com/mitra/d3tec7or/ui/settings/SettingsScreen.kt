package com.mitra.d3tec7or.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mitra.d3tec7or.ui.components.HazardTape

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "SETTINGS",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "all data stays on this device — no analytics, no uploads",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { PinnedHostsCard(uiState.pinnedHosts, viewModel::savePinnedHosts) }

        item {
            IntervalCard(
                minutes = uiState.probeIntervalMinutes,
                onChange = viewModel::setProbeInterval
            )
        }

        item {
            RootModuleCard(
                enabled = uiState.rootModuleEnabled,
                check = uiState.rootCheckResult,
                onToggle = viewModel::setRootModule
            )
        }

        item { PrivacyCard() }
    }
}

@Composable
private fun PinnedHostsCard(hosts: List<String>, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(hosts.joinToString(", ")) }
    LaunchedEffect(hosts) { text = hosts.joinToString(", ") }

    SettingsCard(title = "TLS PROBE HOSTS") {
        Text(
            text = "Well-known hosts we handshake with to detect TLS " +
                "interception. Comma-separated.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.titleSmall,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            minLines = 2
        )
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onSave(text) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("SAVE", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun IntervalCard(minutes: Int, onChange: (Int) -> Unit) {
    SettingsCard(title = "PROBE INTERVAL") {
        Text(
            text = "How often the watchdog re-runs TLS/DNS probes: every " +
                "$minutes min",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = minutes.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = 5f..60f,
            steps = 10,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            )
        )
    }
}

@Composable
private fun RootModuleCard(
    enabled: Boolean,
    check: RootCheck,
    onToggle: (Boolean) -> Unit
) {
    SettingsCard(title = "ROOT ARP MODULE") {
        HazardTape()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Off by default. On rooted devices only, reads this " +
                        "device's own ARP table (read-only) to detect ARP " +
                        "spoofing directly — the check Android blocks for " +
                        "regular apps. Never modifies anything.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                when (check) {
                    RootCheck.CHECKING -> Text(
                        text = "checking for root…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    RootCheck.UNAVAILABLE -> Text(
                        text = "root not available on this device",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    RootCheck.AVAILABLE -> Text(
                        text = "root verified",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    RootCheck.UNKNOWN -> {}
                }
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    }
}

@Composable
private fun PrivacyCard() {
    SettingsCard(title = "WHAT D3TEC7OR DOES — AND DOESN'T") {
        Text(
            text = "Detects and warns: evil-twin access points, TLS " +
                "interception, gateway/DNS tampering, deviations from your " +
                "trusted baselines.\n\n" +
                "Never attacks: no deauth, no rogue AP, no ARP poisoning, no " +
                "proxying, no capture of anyone's traffic.\n\n" +
                "Scan history, alerts, certificate fingerprints and trusted " +
                "profiles are stored only on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
            content()
        }
    }
}
