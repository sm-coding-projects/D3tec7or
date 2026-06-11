package com.mitra.d3tec7or.data.tls

import com.mitra.d3tec7or.data.db.CertFingerprintDao
import com.mitra.d3tec7or.data.db.CertFingerprintEntity
import com.mitra.d3tec7or.data.prefs.SettingsRepository
import com.mitra.d3tec7or.domain.FindingsBus
import com.mitra.d3tec7or.domain.detect.TlsAnalyzer
import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.PinnedHost
import com.mitra.d3tec7or.domain.model.TlsProbeResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class TlsProbeReport(
    val results: List<TlsProbeResult>,
    val findings: List<Finding>,
    val timestampMillis: Long
)

/**
 * Runs the TLS probe suite against the configured pinned hosts, compares
 * against the on-device last-seen baseline (trust on first use), persists
 * the new observations, and publishes findings to the monitor engine.
 */
@Singleton
class TlsProbeRepository @Inject constructor(
    private val prober: TlsProber,
    private val analyzer: TlsAnalyzer,
    private val certDao: CertFingerprintDao,
    private val findingsBus: FindingsBus,
    private val settingsRepository: SettingsRepository
) {
    private val _lastReport = MutableStateFlow<TlsProbeReport?>(null)
    val lastReport: StateFlow<TlsProbeReport?> = _lastReport

    private val _probing = MutableStateFlow(false)
    val probing: StateFlow<Boolean> = _probing

    suspend fun runProbes(hosts: List<PinnedHost>? = null): TlsProbeReport {
        _probing.value = true
        try {
            val targets = hosts
                ?: settingsRepository.currentPinnedHosts().map { PinnedHost(it) }
                    .ifEmpty { DEFAULT_HOSTS }
            val results = mutableListOf<TlsProbeResult>()
            val findings = mutableListOf<Finding>()

            for (host in targets) {
                val result = prober.probe(host)
                results += result

                val stored = certDao.forHost(host.host)
                findings += analyzer.analyze(host, result, stored?.leafSha256)

                // Record what we saw — but never overwrite a good baseline
                // with a chain that failed validation, or "cert changed"
                // would only ever fire once during an attack.
                val leaf = result.leafSha256
                if (leaf != null && result.trustedBySystem && result.hostnameMatches) {
                    certDao.upsert(
                        CertFingerprintEntity(
                            host = host.host,
                            leafSha256 = leaf,
                            chainSha256 = result.chainSha256.joinToString(","),
                            leafSubject = result.leafSubject,
                            leafIssuer = result.leafIssuer,
                            firstSeenMillis = stored?.firstSeenMillis
                                ?: result.timestampMillis,
                            lastSeenMillis = result.timestampMillis
                        )
                    )
                }
            }

            val report = TlsProbeReport(
                results = results,
                findings = findings,
                timestampMillis = System.currentTimeMillis()
            )
            _lastReport.value = report
            findingsBus.publish(FindingsBus.SOURCE_TLS, findings)
            return report
        } finally {
            _probing.value = false
        }
    }

    companion object {
        /**
         * Default probe targets: high-availability, geographically distributed
         * hosts whose TLS setups are professionally maintained — ideal canaries.
         * User-configurable in Settings.
         */
        val DEFAULT_HOSTS = listOf(
            PinnedHost("www.google.com"),
            PinnedHost("www.cloudflare.com"),
            PinnedHost("www.apple.com")
        )
    }
}
