package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.ConnectionSnapshot
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.WifiSecurity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GatewaySessionTrackerTest {

    private fun conn(
        ssid: String? = "HomeNet",
        bssid: String? = "aa:bb:cc:00:00:01",
        gateway: String? = "192.168.1.1",
        dhcp: String? = "192.168.1.1"
    ) = ConnectionSnapshot(
        ssid = ssid,
        bssid = bssid,
        rssi = -55,
        linkSpeedMbps = 433,
        frequencyMhz = 5180,
        security = WifiSecurity.WPA2,
        gatewayIp = gateway,
        dhcpServerIp = dhcp,
        dnsServers = listOf("192.168.1.1"),
        ipAddress = "192.168.1.23"
    )

    @Test
    fun `stable session produces no findings`() {
        val tracker = GatewaySessionTracker()
        assertTrue(tracker.track(conn()).isEmpty())
        assertTrue(tracker.track(conn()).isEmpty())
        assertTrue(tracker.track(conn()).isEmpty())
    }

    @Test
    fun `gateway change mid-session is danger`() {
        val tracker = GatewaySessionTracker()
        tracker.track(conn())
        val findings = tracker.track(conn(gateway = "192.168.1.254"))
        val f = findings.single { it.type == FindingType.GATEWAY_CHANGED }
        assertEquals(Severity.DANGER, f.severity)
    }

    @Test
    fun `gateway change is reported once then re-baselined`() {
        val tracker = GatewaySessionTracker()
        tracker.track(conn())
        assertTrue(tracker.track(conn(gateway = "192.168.1.254")).isNotEmpty())
        // Same (new) gateway again: no repeat alert spam.
        assertTrue(
            tracker.track(conn(gateway = "192.168.1.254", dhcp = "192.168.1.1"))
                .isEmpty()
        )
    }

    @Test
    fun `dhcp server change mid-session is danger`() {
        val tracker = GatewaySessionTracker()
        tracker.track(conn())
        val findings = tracker.track(conn(dhcp = "192.168.1.66"))
        assertTrue(findings.any { it.type == FindingType.GATEWAY_CHANGED })
    }

    @Test
    fun `switching SSIDs starts a fresh session without findings`() {
        val tracker = GatewaySessionTracker()
        tracker.track(conn(ssid = "HomeNet", gateway = "192.168.1.1"))
        val findings = tracker.track(conn(ssid = "Office", gateway = "10.0.0.1"))
        assertTrue(findings.isEmpty())
    }

    @Test
    fun `disconnect resets the session`() {
        val tracker = GatewaySessionTracker()
        tracker.track(conn(gateway = "192.168.1.1"))
        tracker.track(null)
        // New session after reconnect — a different gateway is fine now.
        assertTrue(tracker.track(conn(gateway = "192.168.1.254")).isEmpty())
    }

    @Test
    fun `roamed BSSIDs accumulate in the session`() {
        val tracker = GatewaySessionTracker()
        tracker.track(conn(bssid = "aa:bb:cc:00:00:01"))
        tracker.track(conn(bssid = "aa:bb:cc:00:00:02"))
        assertEquals(
            setOf("aa:bb:cc:00:00:01", "aa:bb:cc:00:00:02"),
            tracker.sessionBssids()
        )
    }
}
