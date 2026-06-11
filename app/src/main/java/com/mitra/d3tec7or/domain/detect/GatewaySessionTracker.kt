package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.ConnectionSnapshot
import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Watches the gateway our own connection uses and flags mid-session changes.
 *
 * Background: since Android 10 the ARP table is unreadable without root, so
 * the classic "gateway MAC changed in ARP" check is impossible here. What we
 * *can* observe without root: the gateway/DHCP IP from LinkProperties and the
 * AP's BSSID. A gateway IP or DHCP server that changes while we stay on the
 * same SSID is a strong MITM/rogue-DHCP signal. (The optional root module
 * does the real ARP read.)
 */
@Singleton
class GatewaySessionTracker @Inject constructor() {

    /** State of the current same-SSID connection session. */
    data class Session(
        val ssid: String,
        val firstGatewayIp: String?,
        val firstDhcpServerIp: String?,
        val bssidsSeen: Set<String>
    )

    private var session: Session? = null

    /**
     * Feed every connection snapshot; returns findings when something about
     * the gateway changed underneath an ongoing session.
     */
    @Synchronized
    fun track(connection: ConnectionSnapshot?): List<Finding> {
        val ssid = connection?.ssid
        if (connection == null || ssid == null) {
            session = null
            return emptyList()
        }

        val current = session
        if (current == null || current.ssid != ssid) {
            session = Session(
                ssid = ssid,
                firstGatewayIp = connection.gatewayIp,
                firstDhcpServerIp = connection.dhcpServerIp,
                bssidsSeen = setOfNotNull(connection.bssid)
            )
            return emptyList()
        }

        val findings = mutableListOf<Finding>()

        val gatewayBefore = current.firstGatewayIp
        val gatewayNow = connection.gatewayIp
        if (gatewayBefore != null && gatewayNow != null && gatewayBefore != gatewayNow) {
            findings += Finding(
                type = FindingType.GATEWAY_CHANGED,
                severity = Severity.DANGER,
                title = "Gateway changed mid-session",
                detail = "While connected to \"$ssid\", the default gateway " +
                    "moved from $gatewayBefore to $gatewayNow without a " +
                    "reconnect. Traffic may have been rerouted through " +
                    "different hardware.",
                recommendation = "Disconnect and rejoin the network. If it " +
                    "recurs, treat the network as compromised."
            )
            // Re-baseline so the same change isn't reported on every poll.
            session = current.copy(firstGatewayIp = gatewayNow)
        }

        val dhcpBefore = current.firstDhcpServerIp
        val dhcpNow = connection.dhcpServerIp
        if (dhcpBefore != null && dhcpNow != null && dhcpBefore != dhcpNow) {
            findings += Finding(
                type = FindingType.GATEWAY_CHANGED,
                severity = Severity.DANGER,
                title = "DHCP server changed mid-session",
                detail = "While connected to \"$ssid\", the DHCP server " +
                    "changed from $dhcpBefore to $dhcpNow. A rogue DHCP " +
                    "server can silently redirect all traffic.",
                recommendation = "Disconnect from \"$ssid\" now."
            )
            session = (session ?: current).copy(firstDhcpServerIp = dhcpNow)
        }

        connection.bssid?.let { bssid ->
            val s = session ?: current
            if (bssid !in s.bssidsSeen) {
                session = s.copy(bssidsSeen = s.bssidsSeen + bssid)
            }
        }

        return findings
    }

    /** BSSIDs our session has roamed across (useful for trusted profiles). */
    @Synchronized
    fun sessionBssids(): Set<String> = session?.bssidsSeen ?: emptySet()

    @Synchronized
    fun reset() {
        session = null
    }
}
