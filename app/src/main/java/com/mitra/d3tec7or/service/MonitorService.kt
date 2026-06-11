package com.mitra.d3tec7or.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.mitra.d3tec7or.MainActivity
import com.mitra.d3tec7or.R
import com.mitra.d3tec7or.data.alerts.AlertRecorder
import com.mitra.d3tec7or.data.net.DnsHealthChecker
import com.mitra.d3tec7or.data.prefs.SettingsRepository
import com.mitra.d3tec7or.data.root.RootArpReader
import com.mitra.d3tec7or.data.tls.TlsProbeRepository
import com.mitra.d3tec7or.domain.detect.ArpAnalyzer
import com.mitra.d3tec7or.domain.FindingsBus
import com.mitra.d3tec7or.domain.MonitorState
import com.mitra.d3tec7or.domain.NearbyMonitor
import com.mitra.d3tec7or.domain.NetworkMonitorEngine
import com.mitra.d3tec7or.domain.detect.GatewaySessionTracker
import com.mitra.d3tec7or.domain.model.Severity
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground watchdog: observes the monitor engine, feeds the gateway
 * tracker, runs TLS/DNS probes on a slow cadence, persists alerts, and
 * raises notifications when severity crosses into CAUTION/DANGER.
 *
 * Purely observational — it watches the device's own connection and warns.
 */
@AndroidEntryPoint
class MonitorService : LifecycleService() {

    @Inject lateinit var engine: NetworkMonitorEngine
    @Inject lateinit var nearbyMonitor: NearbyMonitor
    @Inject lateinit var gatewayTracker: GatewaySessionTracker
    @Inject lateinit var findingsBus: FindingsBus
    @Inject lateinit var tlsRepository: TlsProbeRepository
    @Inject lateinit var dnsHealthChecker: DnsHealthChecker
    @Inject lateinit var alertRecorder: AlertRecorder
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var rootArpReader: RootArpReader
    @Inject lateinit var arpAnalyzer: ArpAnalyzer

    private var lastProbeMillis = 0L
    private var lastProbedSsid: String? = null
    private var lastNotifiedSeverity = Severity.SAFE
    private var monitorJob: kotlinx.coroutines.Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        ServiceCompat.startForeground(
            this,
            STATUS_NOTIFICATION_ID,
            statusNotification(null),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        )
        running.value = true

        monitorJob?.cancel()
        monitorJob = lifecycleScope.launch {
            engine.states.collect { state -> onState(state) }
        }
        // Keep the passive nearby sweep (BLE + rogue-AP) alive in the
        // background; it publishes its own findings into the engine via the bus.
        lifecycleScope.launch {
            nearbyMonitor.state.collect { /* side effects happen upstream */ }
        }
        return START_STICKY
    }

    private suspend fun onState(state: MonitorState) {
        // Gateway watch on every snapshot.
        val gatewayFindings = gatewayTracker.track(state.snapshot.connection)
        if (gatewayFindings.isNotEmpty()) {
            findingsBus.publish(FindingsBus.SOURCE_GATEWAY, gatewayFindings)
        }

        // TLS + DNS (+ optional root ARP) probes when the network changes or
        // the configured interval lapses.
        val ssid = state.snapshot.connection?.ssid
        val now = System.currentTimeMillis()
        val intervalMillis = settingsRepository.probeIntervalMinutes.first() * 60_000L
        val due = now - lastProbeMillis > intervalMillis || ssid != lastProbedSsid
        if (ssid != null && due) {
            lastProbeMillis = now
            lastProbedSsid = ssid
            lifecycleScope.launch {
                runCatching { tlsRepository.runProbes() }
                runCatching {
                    findingsBus.publish(FindingsBus.SOURCE_DNS, dnsHealthChecker.check())
                }
                runCatching {
                    // Root ARP module: opt-in, read-only, detection only.
                    if (settingsRepository.rootModuleEnabled.first()) {
                        val entries = rootArpReader.readArpTable()
                        findingsBus.publish(
                            FindingsBus.SOURCE_ARP,
                            arpAnalyzer.analyze(
                                entries,
                                state.snapshot.connection?.gatewayIp
                            )
                        )
                    }
                }
            }
        }

        // Persist + notify new alerts.
        val newAlerts = alertRecorder.record(
            findings = state.assessment.findings,
            ssid = state.snapshot.connection?.ssid,
            bssid = state.snapshot.connection?.bssid
        )

        updateStatusNotification(state)

        val worst = state.assessment.severity
        if (newAlerts.isNotEmpty() && worst != Severity.SAFE &&
            worst.ordinal >= lastNotifiedSeverity.ordinal
        ) {
            raiseAlertNotification(state)
        }
        lastNotifiedSeverity = worst
    }

    private fun updateStatusNotification(state: MonitorState) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(STATUS_NOTIFICATION_ID, statusNotification(state))
    }

    private fun statusNotification(state: MonitorState?): Notification {
        val text = when {
            state == null -> "Monitoring your Wi-Fi connection"
            state.snapshot.connection?.ssid == null -> "Not connected to Wi-Fi"
            else -> {
                val a = state.assessment
                "\"${state.snapshot.connection.ssid}\" — risk ${a.score}/100 (${a.severity})"
            }
        }
        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("D3tec7or watchdog")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent())
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun raiseAlertNotification(state: MonitorState) {
        val assessment = state.assessment
        val top = assessment.findings.firstOrNull() ?: return
        val manager = getSystemService(NotificationManager::class.java)
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${assessment.severity}: ${top.title}")
            .setContentText(top.recommendation)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${top.detail}\n\n→ ${top.recommendation}")
            )
            .setContentIntent(contentIntent())
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify(ALERT_NOTIFICATION_ID, notification)
    }

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATUS,
                "Monitoring status",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Persistent watchdog status" }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERTS,
                "Security alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Evil twin / MITM warnings" }
        )
    }

    override fun onDestroy() {
        running.value = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_STATUS = "monitor_status"
        private const val CHANNEL_ALERTS = "security_alerts"
        private const val STATUS_NOTIFICATION_ID = 1
        private const val ALERT_NOTIFICATION_ID = 2
        const val ACTION_STOP = "com.mitra.d3tec7or.action.STOP_MONITOR"
        const val PROBE_INTERVAL_MILLIS = 15 * 60_000L

        private val running = MutableStateFlow(false)

        /** Observed by the dashboard's monitor toggle. */
        val isRunning: StateFlow<Boolean> = running

        fun start(context: Context) {
            context.startForegroundService(Intent(context, MonitorService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, MonitorService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
