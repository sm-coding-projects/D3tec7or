package com.mitra.d3tec7or.data.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.mitra.d3tec7or.di.ApplicationScope
import com.mitra.d3tec7or.domain.model.BleAvailability
import com.mitra.d3tec7or.domain.model.BleObservation
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.shareIn

/**
 * Passively scans for BLE advertisements. Bluetooth LE advertisements are
 * public broadcasts; reading them is the same category of observation as a
 * Wi-Fi scan. This class only *listens* — it never connects, pairs, bonds, or
 * transmits, and it never persists device addresses.
 *
 * Scanning runs only while the returned flow has a subscriber (the Nearby
 * screen or the foreground watchdog), so there is no battery cost when idle.
 */
@Singleton
class BleScanRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:ApplicationScope private val scope: CoroutineScope
) {
    private val adapter: BluetoothAdapter? by lazy {
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    }

    fun availability(): BleAvailability = when {
        !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) ->
            BleAvailability.NO_BLE_HARDWARE
        !hasScanPermission() -> BleAvailability.NO_BLUETOOTH_PERMISSION
        adapter?.isEnabled != true -> BleAvailability.BLUETOOTH_OFF
        else -> BleAvailability.READY
    }

    fun hasScanPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            // Pre-12, BLE scanning is gated by location, which the app already
            // requests for Wi-Fi scanning.
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }

    /**
     * Emits the set of advertisements seen in the recent window. Entries older
     * than [staleAfterMillis] are dropped so the list reflects what is actually
     * around right now. Shared so a single scan serves all subscribers.
     */
    val observations: Flow<List<BleObservation>> = callbackFlow {
        if (availability() != BleAvailability.READY) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }

        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }

        val seen = LinkedHashMap<String, BleObservation>()

        fun emitPruned() {
            val cutoff = System.currentTimeMillis() - STALE_AFTER_MILLIS
            val it = seen.entries.iterator()
            while (it.hasNext()) {
                if (it.next().value.timestampMillis < cutoff) it.remove()
            }
            trySend(seen.values.toList())
        }

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val obs = result.toObservation() ?: return
                seen[obs.address] = obs
                emitPruned()
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { r -> r.toObservation()?.let { seen[it.address] = it } }
                emitPruned()
            }

            override fun onScanFailed(errorCode: Int) {
                trySend(emptyList())
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
            .build()

        try {
            @SuppressLint("MissingPermission")
            scanner.startScan(null, settings, callback)
        } catch (_: SecurityException) {
            trySend(emptyList())
        }

        awaitClose {
            runCatching {
                @SuppressLint("MissingPermission")
                scanner.stopScan(callback)
            }
        }
    }.shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    private fun ScanResult.toObservation(): BleObservation? {
        val record = scanRecord ?: return null
        val companyIds = mutableListOf<Int>()
        val msd = record.manufacturerSpecificData
        for (i in 0 until msd.size()) companyIds += msd.keyAt(i)
        return BleObservation(
            address = device.address,
            name = record.deviceName,
            rssi = rssi,
            serviceUuids = record.serviceUuids?.map { it.uuid.toString() } ?: emptyList(),
            companyIds = companyIds,
            timestampMillis = System.currentTimeMillis()
        )
    }

    companion object {
        const val STALE_AFTER_MILLIS = 30_000L
    }
}
