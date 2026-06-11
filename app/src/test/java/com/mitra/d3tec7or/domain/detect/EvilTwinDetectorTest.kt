package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.ApObservation
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvilTwinDetectorTest {

    private val detector = EvilTwinDetector()

    private fun ap(
        ssid: String,
        bssid: String,
        rssi: Int = -60,
        security: WifiSecurity = WifiSecurity.WPA2
    ) = ApObservation(
        ssid = ssid,
        bssid = bssid,
        rssi = rssi,
        frequencyMhz = 2437,
        security = security,
        timestampMillis = 0L
    )

    @Test
    fun `clean scan produces no findings`() {
        val scan = listOf(
            ap("HomeNet", "aa:bb:cc:00:00:01"),
            ap("CoffeeShop", "11:22:33:00:00:01")
        )
        assertTrue(detector.analyze(scan, connectedSsid = "HomeNet").isEmpty())
    }

    @Test
    fun `same SSID from same vendor mesh is not flagged`() {
        val scan = listOf(
            ap("MeshNet", "aa:bb:cc:00:00:01"),
            ap("MeshNet", "aa:bb:cc:00:00:02"),
            ap("MeshNet", "aa:bb:cc:11:00:03")
        )
        val findings = detector.analyze(scan, connectedSsid = "MeshNet")
        assertTrue(findings.none { it.type == FindingType.EVIL_TWIN_MIXED_VENDORS })
    }

    @Test
    fun `same SSID from different vendors is flagged as possible evil twin`() {
        val scan = listOf(
            ap("Airport-WiFi", "aa:bb:cc:00:00:01"),
            ap("Airport-WiFi", "dd:ee:ff:00:00:02")
        )
        val findings = detector.analyze(scan, connectedSsid = null)
        val twin = findings.single { it.type == FindingType.EVIL_TWIN_MIXED_VENDORS }
        assertEquals(Severity.CAUTION, twin.severity)
    }

    @Test
    fun `mixed-vendor twin of the connected SSID escalates to danger`() {
        val scan = listOf(
            ap("Airport-WiFi", "aa:bb:cc:00:00:01"),
            ap("Airport-WiFi", "dd:ee:ff:00:00:02")
        )
        val findings = detector.analyze(scan, connectedSsid = "Airport-WiFi")
        val twin = findings.single { it.type == FindingType.EVIL_TWIN_MIXED_VENDORS }
        assertEquals(Severity.DANGER, twin.severity)
    }

    @Test
    fun `known secured SSID seen open is an encryption downgrade`() {
        val context = ScanContext(
            knownSecurityBySsid = mapOf("HomeNet" to WifiSecurity.WPA2)
        )
        val scan = listOf(ap("HomeNet", "aa:bb:cc:00:00:09", security = WifiSecurity.OPEN))
        val findings = detector.analyze(scan, connectedSsid = null, context = context)
        val downgrade = findings.single { it.type == FindingType.ENCRYPTION_DOWNGRADE }
        assertEquals(Severity.DANGER, downgrade.severity)
    }

    @Test
    fun `open SSID that was never secured is not a downgrade`() {
        val context = ScanContext(
            knownSecurityBySsid = mapOf("FreeWifi" to WifiSecurity.OPEN)
        )
        val scan = listOf(ap("FreeWifi", "aa:bb:cc:00:00:09", security = WifiSecurity.OPEN))
        val findings = detector.analyze(scan, connectedSsid = null, context = context)
        assertTrue(findings.none { it.type == FindingType.ENCRYPTION_DOWNGRADE })
    }

    @Test
    fun `locally administered MAC next to vendor MACs on same SSID is suspicious`() {
        val scan = listOf(
            ap("Office", "a0:bb:cc:00:00:01"),           // vendor OUI
            ap("Office", "02:11:22:33:44:55")            // locally administered
        )
        val findings = detector.analyze(scan, connectedSsid = null)
        assertTrue(findings.any { it.type == FindingType.SUSPICIOUS_OUI })
    }

    @Test
    fun `large RSSI jump on a known BSSID is flagged`() {
        val context = ScanContext(
            lastRssiByBssid = mapOf("aa:bb:cc:00:00:01" to -80)
        )
        val scan = listOf(ap("HomeNet", "aa:bb:cc:00:00:01", rssi = -40))
        val findings = detector.analyze(scan, connectedSsid = "HomeNet", context = context)
        assertTrue(findings.any { it.type == FindingType.RSSI_ANOMALY })
    }

    @Test
    fun `small RSSI drift is ignored`() {
        val context = ScanContext(
            lastRssiByBssid = mapOf("aa:bb:cc:00:00:01" to -70)
        )
        val scan = listOf(ap("HomeNet", "aa:bb:cc:00:00:01", rssi = -55))
        val findings = detector.analyze(scan, connectedSsid = "HomeNet", context = context)
        assertTrue(findings.none { it.type == FindingType.RSSI_ANOMALY })
    }

    @Test
    fun `repeated disconnects are flagged as a deauth-like pattern`() {
        val context = ScanContext(recentDisconnectCount = 4)
        val findings = detector.analyze(emptyList(), connectedSsid = "HomeNet", context = context)
        assertTrue(findings.any { it.type == FindingType.DISCONNECT_PATTERN })
    }

    @Test
    fun `every finding carries a plain-language recommendation`() {
        val context = ScanContext(
            knownSecurityBySsid = mapOf("HomeNet" to WifiSecurity.WPA2),
            lastRssiByBssid = mapOf("aa:bb:cc:00:00:01" to -90),
            recentDisconnectCount = 5
        )
        val scan = listOf(
            ap("HomeNet", "aa:bb:cc:00:00:01", rssi = -40, security = WifiSecurity.OPEN),
            ap("HomeNet", "dd:ee:ff:00:00:02")
        )
        val findings = detector.analyze(scan, connectedSsid = "HomeNet", context = context)
        assertTrue(findings.isNotEmpty())
        findings.forEach {
            assertTrue(it.recommendation.isNotBlank())
            assertTrue(it.detail.isNotBlank())
        }
    }
}
