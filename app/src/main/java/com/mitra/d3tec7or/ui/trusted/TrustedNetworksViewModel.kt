package com.mitra.d3tec7or.ui.trusted

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mitra.d3tec7or.data.prefs.TrustedNetworksRepository
import com.mitra.d3tec7or.data.tls.TlsProbeRepository
import com.mitra.d3tec7or.domain.NetworkMonitorEngine
import com.mitra.d3tec7or.domain.detect.GatewaySessionTracker
import com.mitra.d3tec7or.domain.model.ConnectionSnapshot
import com.mitra.d3tec7or.domain.model.TrustedProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TrustedUiState(
    val profiles: List<TrustedProfile> = emptyList(),
    val connection: ConnectionSnapshot? = null,
    val currentSsidTrusted: Boolean = false
)

@HiltViewModel
class TrustedNetworksViewModel @Inject constructor(
    engine: NetworkMonitorEngine,
    private val trustedRepository: TrustedNetworksRepository,
    private val tlsRepository: TlsProbeRepository,
    private val gatewayTracker: GatewaySessionTracker
) : ViewModel() {

    val uiState: StateFlow<TrustedUiState> = combine(
        trustedRepository.profiles,
        engine.states
    ) { profiles, monitor ->
        val conn = monitor.snapshot.connection
        TrustedUiState(
            profiles = profiles.values.sortedBy { it.ssid.lowercase() },
            connection = conn,
            currentSsidTrusted = conn?.ssid != null && conn.ssid in profiles
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrustedUiState()
    )

    /** Fingerprints the network we're on right now and stores it as trusted. */
    fun trustCurrentNetwork() {
        val conn = uiState.value.connection ?: return
        val ssid = conn.ssid ?: return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = trustedRepository.profileFor(ssid)
            val certPrints = tlsRepository.lastReport.value?.results
                ?.filter { it.trustedBySystem && it.hostnameMatches }
                ?.mapNotNull { r -> r.leafSha256?.let { r.host to it } }
                ?.toMap()
                .orEmpty()
            trustedRepository.upsert(
                TrustedProfile(
                    ssid = ssid,
                    bssids = (existing?.bssids.orEmpty()) +
                        gatewayTracker.sessionBssids() +
                        setOfNotNull(conn.bssid),
                    gatewayIp = conn.gatewayIp ?: existing?.gatewayIp,
                    dhcpServerIp = conn.dhcpServerIp ?: existing?.dhcpServerIp,
                    security = conn.security ?: existing?.security,
                    certPrints = existing?.certPrints.orEmpty() + certPrints,
                    createdMillis = existing?.createdMillis ?: now,
                    updatedMillis = now
                )
            )
        }
    }

    fun revoke(ssid: String) {
        viewModelScope.launch { trustedRepository.revoke(ssid) }
    }
}
