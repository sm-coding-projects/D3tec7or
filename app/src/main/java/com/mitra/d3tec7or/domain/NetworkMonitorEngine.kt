package com.mitra.d3tec7or.domain

import com.mitra.d3tec7or.data.prefs.TrustedNetworksRepository
import com.mitra.d3tec7or.data.tls.TlsProbeRepository
import com.mitra.d3tec7or.data.wifi.WifiStatusRepository
import com.mitra.d3tec7or.di.ApplicationScope
import com.mitra.d3tec7or.domain.detect.BaselineDetector
import com.mitra.d3tec7or.domain.detect.EvilTwinDetector
import com.mitra.d3tec7or.domain.detect.RiskScorer
import com.mitra.d3tec7or.domain.detect.RogueApDetector
import com.mitra.d3tec7or.domain.detect.ScanContext
import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.RiskAssessment
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.TrustedProfile
import com.mitra.d3tec7or.domain.model.WifiSnapshot
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.shareIn

data class MonitorState(
    val snapshot: WifiSnapshot,
    val assessment: RiskAssessment
)

/**
 * Pipes Wi-Fi snapshots through the detectors, merges in findings from
 * asynchronous sources (TLS probes, gateway watcher), and keeps cross-scan
 * memory (best security seen per SSID, last RSSI per BSSID, disconnects) so
 * change-based heuristics have something to compare against.
 */
@Singleton
class NetworkMonitorEngine @Inject constructor(
    private val wifiRepository: WifiStatusRepository,
    private val evilTwinDetector: EvilTwinDetector,
    private val baselineDetector: BaselineDetector,
    private val rogueApDetector: RogueApDetector,
    private val riskScorer: RiskScorer,
    private val findingsBus: FindingsBus,
    trustedRepository: TrustedNetworksRepository,
    tlsRepository: TlsProbeRepository,
    @param:ApplicationScope scope: CoroutineScope
) {
    private var scanContext = ScanContext.EMPTY

    /** Shared so every screen/service observes one underlying pipeline. */
    val states: Flow<MonitorState> = combine(
        wifiRepository.sharedSnapshots,
        findingsBus.findingsBySource,
        trustedRepository.profiles,
        tlsRepository.lastReport
    ) { snapshot, external, profiles, tlsReport ->
        val certPrints = tlsReport?.results
            ?.mapNotNull { r -> r.leafSha256?.let { r.host to it } }
            ?.toMap()
            .orEmpty()
        evaluate(snapshot, external.values.flatten(), profiles, certPrints)
    }.shareIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5_000),
        replay = 1
    )

    fun evaluate(
        snapshot: WifiSnapshot,
        externalFindings: List<Finding>,
        trustedProfiles: Map<String, TrustedProfile> = emptyMap(),
        currentCertPrints: Map<String, String> = emptyMap()
    ): MonitorState {
        // Trusted profiles seed the cross-session security memory so the
        // downgrade detector works from the first scan of a session.
        val seededSecurity = buildMap {
            for ((ssid, profile) in trustedProfiles) {
                profile.security?.takeIf { it.isEncrypted }?.let { put(ssid, it) }
            }
            putAll(scanContext.knownSecurityBySsid)
        }

        val context = scanContext.copy(
            knownSecurityBySsid = seededSecurity,
            recentDisconnectCount = wifiRepository.recentDisconnectCount()
        )

        val findings = buildList {
            addAll(
                evilTwinDetector.analyze(
                    scan = snapshot.visibleAps,
                    connectedSsid = snapshot.connection?.ssid,
                    context = context
                )
            )
            addAll(
                baselineDetector.analyze(
                    connection = snapshot.connection,
                    profile = snapshot.connection?.ssid?.let(trustedProfiles::get),
                    currentCertPrints = currentCertPrints
                )
            )
            // Wi-Fi Pineapple / KARMA-style rogue APs from the scan results.
            rogueApDetector.detect(snapshot.visibleAps).forEach { add(it.toFinding()) }
            openNetworkFinding(snapshot)?.let(::add)
            addAll(externalFindings)
        }

        scanContext = advanceContext(context, snapshot)

        return MonitorState(
            snapshot = snapshot,
            assessment = riskScorer.assess(findings, snapshot.timestampMillis)
        )
    }

    private fun openNetworkFinding(snapshot: WifiSnapshot): Finding? {
        val conn = snapshot.connection ?: return null
        val ssid = conn.ssid ?: return null
        if (conn.security?.isEncrypted != false) return null
        return Finding(
            type = FindingType.OPEN_NETWORK,
            severity = Severity.CAUTION,
            title = "Unencrypted network",
            detail = "\"$ssid\" is an open network — anyone in radio range " +
                "can read unprotected traffic, and open SSIDs are trivial " +
                "to impersonate.",
            recommendation = "Use a VPN here and avoid logging into " +
                "anything sensitive."
        )
    }

    private fun advanceContext(context: ScanContext, snapshot: WifiSnapshot): ScanContext {
        // Remember the strongest security seen per SSID (never downgrade the
        // memory — that's exactly what the downgrade detector compares against).
        val security = context.knownSecurityBySsid.toMutableMap()
        for (ap in snapshot.visibleAps) {
            val known = security[ap.ssid]
            if (ap.security.isEncrypted && (known == null || !known.isEncrypted)) {
                security[ap.ssid] = ap.security
            }
        }
        snapshot.connection?.let { conn ->
            val ssid = conn.ssid
            if (ssid != null && conn.security?.isEncrypted == true &&
                security[ssid]?.isEncrypted != true
            ) {
                security[ssid] = conn.security
            }
        }

        val rssi = if (snapshot.visibleAps.isEmpty()) {
            context.lastRssiByBssid
        } else {
            snapshot.visibleAps.associate { it.bssid to it.rssi }
        }

        return context.copy(
            knownSecurityBySsid = security,
            lastRssiByBssid = rssi
        )
    }

    /** Session memory feeding downgrade and RSSI heuristics. */
    fun currentScanContext(): ScanContext = scanContext
}
