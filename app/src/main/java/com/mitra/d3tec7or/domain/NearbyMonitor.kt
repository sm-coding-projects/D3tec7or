package com.mitra.d3tec7or.domain

import com.mitra.d3tec7or.data.ble.BleScanRepository
import com.mitra.d3tec7or.data.wifi.WifiStatusRepository
import com.mitra.d3tec7or.di.ApplicationScope
import com.mitra.d3tec7or.domain.detect.BleThreatDetector
import com.mitra.d3tec7or.domain.detect.RogueApDetector
import com.mitra.d3tec7or.domain.model.BleAvailability
import com.mitra.d3tec7or.domain.model.SuspectDevice
import com.mitra.d3tec7or.domain.model.Transport
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn

data class NearbyState(
    val suspects: List<SuspectDevice>,
    val bleAvailability: BleAvailability
)

/**
 * Combines passive BLE advertisements and Wi-Fi scan results into a single
 * list of nearby suspect devices (Flipper Zero, Wi-Fi Pineapple, …) and
 * publishes them to the [FindingsBus] so they fold into the risk score,
 * alerts, and notifications like every other finding.
 *
 * Wi-Fi rogue-AP findings are also produced inside [NetworkMonitorEngine] for
 * the main pipeline; here they are recomputed purely for the Nearby screen's
 * live list (same pure function, same input → consistent results) without
 * creating a feedback loop through the bus.
 */
@Singleton
class NearbyMonitor @Inject constructor(
    private val bleScanRepository: BleScanRepository,
    wifiRepository: WifiStatusRepository,
    private val bleThreatDetector: BleThreatDetector,
    private val rogueApDetector: RogueApDetector,
    private val findingsBus: FindingsBus,
    @param:ApplicationScope scope: CoroutineScope
) {
    val state: Flow<NearbyState> = combine(
        bleScanRepository.observations,
        wifiRepository.sharedSnapshots
    ) { bleObs, snapshot ->
        val suspects = bleThreatDetector.detect(bleObs) +
            rogueApDetector.detect(snapshot.visibleAps)
        NearbyState(
            suspects = suspects.sortedByDescending { it.severity.ordinal },
            bleAvailability = bleScanRepository.availability()
        )
    }.onEach { st ->
        // Only BLE suspects are published here; Wi-Fi rogue-AP findings are
        // emitted by the engine to avoid double-counting in the risk score.
        findingsBus.publish(
            FindingsBus.SOURCE_NEARBY,
            st.suspects
                .filter { it.transport == Transport.BLE }
                .map { it.toFinding() }
        )
    }.shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)
}
