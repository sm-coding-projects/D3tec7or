package com.mitra.d3tec7or.data.wifi

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.mitra.d3tec7or.domain.model.ApObservation
import com.mitra.d3tec7or.domain.model.ConnectionSnapshot
import com.mitra.d3tec7or.domain.model.ScanAvailability
import com.mitra.d3tec7or.domain.model.WifiSecurity
import com.mitra.d3tec7or.di.ApplicationScope
import com.mitra.d3tec7or.domain.model.WifiSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

/**
 * Read-only view of the device's own Wi-Fi world: the connection we hold and
 * the access points the OS has scanned. This class never connects, never
 * disconnects, and never transmits on the Wi-Fi layer — `startScan()` is the
 * only state it touches, and that just asks the OS to refresh its scan cache.
 */
@Singleton
class WifiStatusRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope
) {
    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    /** Unexpected drops of our own Wi-Fi link (epoch millis), newest last. */
    private val disconnectTimestamps = ArrayDeque<Long>()

    /**
     * The most recent un-redacted [WifiInfo], delivered by a network callback
     * that opted into location info. Since Android 12, the WifiInfo pulled from
     * [ConnectivityManager.getNetworkCapabilities] is location-redacted (SSID =
     * "<unknown ssid>", BSSID = 02:00:00:00:00:00) — only a callback created
     * with NetworkRequest.Builder.setIncludeLocationInfo(true) carries the real
     * SSID/BSSID. We cache it here so the synchronous snapshot() can use it.
     */
    @Volatile
    private var locationAwareWifiInfo: WifiInfo? = null

    /** Pokes every open [snapshots] flow to re-emit immediately. */
    private val manualRefresh = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(
        extraBufferCapacity = 1
    )

    fun availability(): ScanAvailability = when {
        !hasLocationPermission() -> ScanAvailability.NO_LOCATION_PERMISSION
        !isLocationEnabled() -> ScanAvailability.LOCATION_SERVICES_OFF
        !wifiManager.isWifiEnabled -> ScanAvailability.WIFI_OFF
        else -> ScanAvailability.READY
    }

    fun hasLocationPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun isLocationEnabled(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }

    /**
     * Best-effort request for a fresh OS scan. Throttled by the platform on
     * API 28+ (a handful per couple of minutes); when throttled the OS keeps
     * serving cached results, which is fine for our purposes.
     */
    @SuppressLint("MissingPermission")
    fun requestScan() {
        manualRefresh.tryEmit(Unit)
        if (availability() != ScanAvailability.READY) return
        @Suppress("DEPRECATION")
        runCatching { wifiManager.startScan() }
    }

    fun snapshot(): WifiSnapshot {
        val now = System.currentTimeMillis()
        val availability = availability()
        return WifiSnapshot(
            availability = availability,
            connection = readConnection(),
            visibleAps = if (availability == ScanAvailability.READY) readScanResults(now) else emptyList(),
            timestampMillis = now
        )
    }

    /** Disconnects of our own link within [windowMillis] of now. */
    fun recentDisconnectCount(windowMillis: Long = DISCONNECT_WINDOW_MILLIS): Int {
        val cutoff = System.currentTimeMillis() - windowMillis
        synchronized(disconnectTimestamps) {
            while (disconnectTimestamps.isNotEmpty() && disconnectTimestamps.first() < cutoff) {
                disconnectTimestamps.removeFirst()
            }
            return disconnectTimestamps.size
        }
    }

    /**
     * Emits a fresh [WifiSnapshot] when scan results land, when connectivity
     * changes, and on a steady poll as a fallback.
     */
    fun snapshots(pollIntervalMillis: Long = DEFAULT_POLL_MILLIS): Flow<WifiSnapshot> =
        callbackFlow {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    trySend(snapshot())
                }
            }
            context.registerReceiver(
                receiver,
                IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            )

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(snapshot())
                }

                override fun onLost(network: Network) {
                    locationAwareWifiInfo = null
                    synchronized(disconnectTimestamps) {
                        disconnectTimestamps.addLast(System.currentTimeMillis())
                    }
                    trySend(snapshot())
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    caps: NetworkCapabilities
                ) {
                    // WifiInfo as transportInfo exists from API 29; delivered to
                    // a callback it carries the real (un-redacted) SSID/BSSID
                    // because we hold ACCESS_FINE_LOCATION. On 26–28 we rely on
                    // the legacy connectionInfo path in readConnection().
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        (caps.transportInfo as? WifiInfo)?.let { locationAwareWifiInfo = it }
                    }
                    trySend(snapshot())
                }

                override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
                    trySend(snapshot())
                }
            }

            // Watch the Wi-Fi network specifically. The WifiInfo delivered to
            // onCapabilitiesChanged carries the real SSID/BSSID because we hold
            // ACCESS_FINE_LOCATION — unlike the synchronous
            // getNetworkCapabilities(), which always redacts them (Android 12+).
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            runCatching { connectivityManager.registerNetworkCallback(request, callback) }

            val refresher = launch {
                manualRefresh.collect { trySend(snapshot()) }
            }

            val poller = launch {
                while (true) {
                    requestScan()
                    trySend(snapshot())
                    delay(pollIntervalMillis)
                }
            }

            awaitClose {
                refresher.cancel()
                poller.cancel()
                runCatching { context.unregisterReceiver(receiver) }
                runCatching { connectivityManager.unregisterNetworkCallback(callback) }
            }
        }.conflate()

    /**
     * A single shared snapshot stream. Both the risk engine and the nearby
     * monitor read this, so only one OS scan poller runs regardless of how many
     * observers are active.
     */
    val sharedSnapshots: Flow<WifiSnapshot> =
        snapshots().shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    // --- internals ---

    @SuppressLint("MissingPermission")
    private fun readScanResults(now: Long): List<ApObservation> {
        if (!hasLocationPermission()) return emptyList()
        @Suppress("DEPRECATION")
        return runCatching { wifiManager.scanResults }.getOrDefault(emptyList()).map { sr ->
            ApObservation(
                ssid = scanResultSsid(sr),
                bssid = sr.BSSID?.lowercase().orEmpty(),
                rssi = sr.level,
                frequencyMhz = sr.frequency,
                security = parseCapabilities(sr.capabilities.orEmpty()),
                timestampMillis = now
            )
        }
    }

    private fun scanResultSsid(sr: ScanResult): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sr.wifiSsid?.toString()?.removeSurrounding("\"").orEmpty()
        } else {
            @Suppress("DEPRECATION")
            sr.SSID.orEmpty()
        }

    private fun readConnection(): ConnectionSnapshot? {
        val network = connectivityManager.activeNetwork ?: return null
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null

        // SSID/BSSID are location-sensitive and get redacted unless they're read
        // with location permission while in the foreground. Three possible
        // sources, in order of reliability:
        //  1. the network callback's WifiInfo (real values, but only if the
        //     callback last fired while we were foreground),
        //  2. the deprecated connectionInfo, read here synchronously while the
        //     UI/flow is active (a fresh foreground location check → real SSID),
        //  3. getNetworkCapabilities().transportInfo, which is ALWAYS redacted.
        // Prefer whichever source actually carries a usable SSID.
        @Suppress("DEPRECATION")
        val legacyInfo: WifiInfo? = runCatching { wifiManager.connectionInfo }.getOrNull()
        val capsInfo: WifiInfo? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                caps.transportInfo as? WifiInfo
            } else {
                null
            }
        val wifiInfo: WifiInfo? = sequenceOf(locationAwareWifiInfo, legacyInfo, capsInfo)
            .firstOrNull { hasUsableSsid(it) }
            ?: locationAwareWifiInfo ?: legacyInfo ?: capsInfo

        val lp = connectivityManager.getLinkProperties(network)
        val gateway = lp?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
        val dns = lp?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val ip = lp?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address }
            ?.address?.hostAddress

        @Suppress("DEPRECATION")
        val dhcpServer = runCatching { wifiManager.dhcpInfo?.serverAddress }
            .getOrNull()
            ?.takeIf { it != 0 }
            ?.let(::formatIntIp)

        val ssid = wifiInfo?.ssid
            ?.removeSurrounding("\"")
            ?.takeIf { it.isNotBlank() && it != WifiManager.UNKNOWN_SSID }
        val bssid = wifiInfo?.bssid?.lowercase()?.takeIf { it != INVALID_BSSID }

        return ConnectionSnapshot(
            ssid = ssid,
            bssid = bssid,
            rssi = wifiInfo?.rssi?.takeIf { it != INVALID_RSSI },
            linkSpeedMbps = wifiInfo?.linkSpeed?.takeIf { it > 0 },
            frequencyMhz = wifiInfo?.frequency?.takeIf { it > 0 },
            security = currentSecurity(wifiInfo, bssid),
            gatewayIp = gateway,
            dhcpServerIp = dhcpServer,
            dnsServers = dns,
            ipAddress = ip
        )
    }

    private fun hasUsableSsid(info: WifiInfo?): Boolean {
        val ssid = info?.ssid?.removeSurrounding("\"")
        return ssid != null && ssid.isNotBlank() && ssid != WifiManager.UNKNOWN_SSID
    }

    private fun currentSecurity(wifiInfo: WifiInfo?, bssid: String?): WifiSecurity? {
        if (wifiInfo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            mapSecurityType(wifiInfo.currentSecurityType)?.let { return it }
        }
        // Fall back to the scan cache entry for our own BSSID.
        if (bssid != null && hasLocationPermission()) {
            @SuppressLint("MissingPermission")
            @Suppress("DEPRECATION")
            val match = runCatching { wifiManager.scanResults }.getOrNull()
                ?.firstOrNull { it.BSSID?.lowercase() == bssid }
            if (match != null) return parseCapabilities(match.capabilities.orEmpty())
        }
        return null
    }

    private fun mapSecurityType(type: Int): WifiSecurity? = when (type) {
        WifiInfo.SECURITY_TYPE_OPEN -> WifiSecurity.OPEN
        WifiInfo.SECURITY_TYPE_OWE -> WifiSecurity.OWE
        WifiInfo.SECURITY_TYPE_WEP -> WifiSecurity.WEP
        WifiInfo.SECURITY_TYPE_PSK -> WifiSecurity.WPA2
        WifiInfo.SECURITY_TYPE_SAE -> WifiSecurity.WPA3
        WifiInfo.SECURITY_TYPE_EAP,
        WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE,
        WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> WifiSecurity.EAP
        else -> null
    }

    private fun formatIntIp(ip: Int): String =
        "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"

    companion object {
        const val DEFAULT_POLL_MILLIS = 15_000L
        const val DISCONNECT_WINDOW_MILLIS = 5 * 60_000L
        private const val INVALID_BSSID = "02:00:00:00:00:00"
        private const val INVALID_RSSI = -127

        /** Parses a ScanResult capabilities string like "[WPA2-PSK-CCMP][ESS]". */
        fun parseCapabilities(capabilities: String): WifiSecurity {
            val caps = capabilities.uppercase()
            return when {
                "WPA3" in caps || "SAE" in caps -> WifiSecurity.WPA3
                "EAP" in caps -> WifiSecurity.EAP
                "WPA2" in caps || "RSN" in caps -> WifiSecurity.WPA2
                "WPA" in caps -> WifiSecurity.WPA
                "WEP" in caps -> WifiSecurity.WEP
                "OWE" in caps -> WifiSecurity.OWE
                else -> WifiSecurity.OPEN
            }
        }
    }
}
