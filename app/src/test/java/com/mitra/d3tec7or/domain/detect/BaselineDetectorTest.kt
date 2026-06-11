package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.ConnectionSnapshot
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.TrustedProfile
import com.mitra.d3tec7or.domain.model.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaselineDetectorTest {

    private val detector = BaselineDetector()

    private fun profile(
        ssid: String = "HomeNet",
        bssids: Set<String> = setOf("aa:bb:cc:00:00:01"),
        gateway: String? = "192.168.1.1",
        dhcp: String? = "192.168.1.1",
        security: WifiSecurity? = WifiSecurity.WPA2,
        certPrints: Map<String, String> = emptyMap()
    ) = TrustedProfile(
        ssid = ssid,
        bssids = bssids,
        gatewayIp = gateway,
        dhcpServerIp = dhcp,
        security = security,
        certPrints = certPrints,
        createdMillis = 0L,
        updatedMillis = 0L
    )

    private fun conn(
        ssid: String? = "HomeNet",
        bssid: String? = "aa:bb:cc:00:00:01",
        gateway: String? = "192.168.1.1",
        dhcp: String? = "192.168.1.1",
        security: WifiSecurity? = WifiSecurity.WPA2
    ) = ConnectionSnapshot(
        ssid = ssid,
        bssid = bssid,
        rssi = -50,
        linkSpeedMbps = 433,
        frequencyMhz = 5180,
        security = security,
        gatewayIp = gateway,
        dhcpServerIp = dhcp,
        dnsServers = emptyList(),
        ipAddress = "192.168.1.10"
    )

    @Test
    fun `matching baseline produces no findings`() {
        assertTrue(detector.analyze(conn(), profile()).isEmpty())
    }

    @Test
    fun `no profile means no findings`() {
        assertTrue(detector.analyze(conn(), null).isEmpty())
    }

    @Test
    fun `unknown bssid on trusted ssid is caution`() {
        val findings = detector.analyze(conn(bssid = "dd:ee:ff:00:00:09"), profile())
        val f = findings.single { it.type == FindingType.BASELINE_DEVIATION }
        assertEquals(Severity.CAUTION, f.severity)
    }

    @Test
    fun `gateway deviation is danger`() {
        val findings = detector.analyze(conn(gateway = "192.168.1.66"), profile())
        assertTrue(
            findings.any {
                it.type == FindingType.BASELINE_DEVIATION &&
                    it.severity == Severity.DANGER
            }
        )
    }

    @Test
    fun `dhcp deviation is danger`() {
        val findings = detector.analyze(conn(dhcp = "192.168.1.66"), profile())
        assertTrue(findings.any { it.severity == Severity.DANGER })
    }

    @Test
    fun `lost encryption on trusted network is downgrade danger`() {
        val findings = detector.analyze(conn(security = WifiSecurity.OPEN), profile())
        val f = findings.single { it.type == FindingType.ENCRYPTION_DOWNGRADE }
        assertEquals(Severity.DANGER, f.severity)
    }

    @Test
    fun `cert print deviation is flagged`() {
        val p = profile(certPrints = mapOf("www.google.com" to "aa:bb"))
        val findings = detector.analyze(
            conn(),
            p,
            currentCertPrints = mapOf("www.google.com" to "cc:dd")
        )
        assertTrue(findings.any { it.type == FindingType.BASELINE_DEVIATION })
    }

    @Test
    fun `matching cert prints are quiet`() {
        val p = profile(certPrints = mapOf("www.google.com" to "aa:bb"))
        val findings = detector.analyze(
            conn(),
            p,
            currentCertPrints = mapOf("www.google.com" to "AA:BB")
        )
        assertTrue(findings.isEmpty())
    }

    @Test
    fun `different ssid is ignored`() {
        val findings = detector.analyze(conn(ssid = "OtherNet"), profile())
        assertTrue(findings.isEmpty())
    }
}
