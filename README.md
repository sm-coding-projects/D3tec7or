<img src="docs/screenshots/00-icon.png" align="right" width="96" alt="D3tec7or icon" />

# D3tec7or

**A defensive Android app that watches the Wi-Fi network *you* are on and warns you about Evil Twin access points and Man-in-the-Middle (MITM) conditions.**

D3tec7or detects and warns. That's all it does. It inspects your own connection and the access points visible to your device, scores the risk, and tells you in plain language what's wrong and what to do about it.

```
  RISK 0──────33──────66──────100
       │ SAFE  │CAUTION│ DANGER │
       lime     amber     red
```

---

## ⛔ Hard boundary (non-negotiable)

**D3tec7or never attacks.** There is no offensive capability anywhere in this codebase, and there never will be:

- ❌ No ARP poisoning
- ❌ No rogue-AP / evil-twin creation
- ❌ No deauthentication
- ❌ No SSL stripping or TLS MITM proxying
- ❌ No capturing other devices' traffic

It only **observes its own connection plus visible scan results, and informs the user.** Every network request it makes is its own outbound probe to well-known public hosts. Any request to add offensive capability is out of scope by design.

## 🔒 Privacy

All collected data — scan history, certificate fingerprints, gateway records, trusted-network profiles, settings — **stays on the device.** No analytics, no telemetry, no uploads. Android Auto Backup and device-to-device transfer are explicitly excluded for the app's databases and preferences.

---

## Screenshots

| Dashboard | Network detail | TLS path check |
|:---:|:---:|:---:|
| ![Dashboard](docs/screenshots/01-dashboard.png) | ![Network detail](docs/screenshots/02-network-detail.png) | ![TLS probes](docs/screenshots/03-tls-probes.png) |
| Live risk dial, severity, and current-connection summary. | Full link readout: BSSID, security, gateway, DHCP, DNS. | Real OkHttp probes to pinned hosts with captured SHA-256 fingerprints, TLS version, and system-trust verdict. |

| Alerts / history | Trusted networks | Settings |
|:---:|:---:|:---:|
| ![Alerts](docs/screenshots/04-alerts.png) | ![Trusted networks](docs/screenshots/05-trusted.png) | ![Settings](docs/screenshots/06-settings.png) |
| On-device alert log with acknowledge / clear. | Per-SSID baselines (AP set, gateway, cert prints). | Probe hosts, interval, on-device privacy statement, and the opt-in root module. |

| Nearby (passive device sweep) |
|:---:|
| ![Nearby](docs/screenshots/07-nearby.png) |
| Passive sweep for Wi-Fi Pineapple / KARMA rogue APs and BLE gadgets like the Flipper Zero. Listen-only — never connects or transmits. |

> Captured on an Android emulator. On the emulator's simulated network the connection reads as an open `10.0.2.x` link, which is why the dashboard shows a SAFE baseline — on a real evil-twin or MITM situation the same screens surface DANGER findings with recommended actions.

---

## Features

### Detection engine (defensive heuristics only)

**Evil Twin**
- Same SSID broadcast by access points from **different hardware vendors** (mismatched OUIs)
- **Locally-administered (software) MAC** mimicking real infrastructure on the same SSID
- **Encryption downgrade** — an SSID known to be secured now appearing open (the classic lure)
- **Sudden RSSI jumps** on a known BSSID (a different transmitter taking over the address)
- **Repeated disconnect patterns** consistent with deauth-driven herding (observed on your own link only)

**TLS / MITM**
- OkHttp probes to a configurable set of pinned hosts
- Compares leaf + chain SHA-256 fingerprints against a trust-on-first-use baseline
- Flags **self-signed certs, unknown CA, hostname mismatch, user-pin mismatch, downgraded TLS**, and **"certificate changed since last seen"**

**Gateway / DNS**
- Records gateway IP + DHCP server per SSID; alerts on **mid-session change**
- **Captive-portal / response-rewrite** check against a known `204` endpoint
- **DNS-hijack** check using a reserved `.invalid` canary that must never resolve

**Trusted profiles**
- Fingerprints a network you trust (BSSID set, gateway MAC/IP, probe cert prints)
- Alerts on **deviation from the trusted baseline**

**Nearby hostile-tool detection** (passive)
- **Wi-Fi Pineapple / KARMA-style rogue APs** — spotted by their broadcast behavior: a single radio advertising a large pool of distinct SSIDs (often open) to impersonate many networks at once
- **Flipper Zero and similar gadgets** — identified from the public **Bluetooth LE advertisements** they emit, matched against an extensible signature table
- Strictly listen-only: D3tec7or never connects, pairs, or transmits, never captures bystander traffic, and never stores device MACs. `BLUETOOTH_SCAN` is declared `neverForLocation`. Signatures are conservative — a renamed or quiet device won't match — so findings are phrased as *possible*, and feed the same risk score, alerts, and notifications

**Optional root module** (OFF by default, gated behind a verified root check)
- Read-only inspection of *this device's own* ARP/neighbour table to detect ARP spoofing directly — the check Android blocks for regular apps. Never writes, never injects.

### Output

Every assessment produces a **risk score (0–100)** and **severity (SAFE / CAUTION / DANGER)**, and every finding carries a plain-language reason **and** a recommended action (e.g. *disconnect*, *enable a VPN*, *avoid logins*).

### App

- Foreground monitoring service with severity-driven notifications
- Screens: **Dashboard** (live risk dial), **Nearby** (passive sweep for rogue APs & gadgets), **Network Detail**, **Alerts / History**, **Trusted Networks**, **Settings**
- Permissions requested with clear rationale; the app keeps working in a degraded mode when they're denied

---

## Respecting non-rooted Android limits

These platform truths are honored, not faked:

| Limit | How D3tec7or handles it |
|---|---|
| ARP cache is **unreadable without root** (since Android 10) | MITM is detected via gateway/DHCP change mid-session + reachability anomalies. The real ARP read is in the **optional, off-by-default root module** only. |
| Wi-Fi scan results need **`ACCESS_FINE_LOCATION` + location ON**, and scans **throttle** on API 28+ | Location is used solely to read scan results (never stored/sent); the UI degrades gracefully and serves the OS scan cache when throttled. |
| TLS inspection without root | Done via our **own outbound probes** to pinned hosts — fully supported. |

---

## Tech stack

Kotlin · Jetpack Compose · Material 3 (custom dark theme) · MVVM + unidirectional data flow · Coroutines / Flow · Hilt · Room (scan/alert history) · DataStore (trusted profiles & settings) · OkHttp (TLS probes).

- **minSdk 26**, target SDK 36
- No third-party analytics. All data on-device.

## Architecture

```
app/src/main/java/com/mitra/d3tec7or/
├─ domain/
│  ├─ model/                 # WifiModels, TlsModels, Finding, RiskAssessment, TrustedProfile, Severity
│  ├─ detect/                # PURE Kotlin detectors (no Android deps → fully unit-tested)
│  │  ├─ EvilTwinDetector    # mixed-vendor twins, OUI, RSSI, downgrade, disconnects
│  │  ├─ TlsAnalyzer         # self-signed / unknown CA / mismatch / rotation / downgrade
│  │  ├─ GatewaySessionTracker  # mid-session gateway & DHCP changes
│  │  ├─ BaselineDetector    # deviation from a trusted profile
│  │  ├─ ArpAnalyzer         # ARP-spoof signatures (root module input)
│  │  └─ RiskScorer          # findings → 0–100 score + severity
│  ├─ NetworkMonitorEngine   # folds snapshots + async findings into one assessment stream
│  └─ FindingsBus            # async sources (TLS/DNS/gateway/ARP) publish here
├─ data/
│  ├─ wifi/                  # WifiManager / ConnectivityManager (read-only)
│  ├─ tls/                   # OkHttp prober + repository (TOFU baseline)
│  ├─ net/                   # DNS / captive-portal health checks
│  ├─ db/                    # Room: alert history + cert fingerprints
│  ├─ prefs/                 # DataStore: settings + trusted profiles
│  ├─ root/                  # optional read-only ARP reader (su)
│  └─ alerts/                # alert persistence with dedup window
├─ service/MonitorService    # foreground watchdog + notifications
├─ ui/                       # Compose screens, ViewModels, theme, components
└─ di/                       # Hilt modules
```

The detection logic lives in `domain/detect` as pure Kotlin with no Android dependencies, so the heuristics are exhaustively unit-tested in isolation.

## Build & run

```bash
# Debug build
./gradlew :app:assembleDebug

# Unit tests + lint
./gradlew lint test

# Install on a connected device / emulator
./gradlew installDebug
```

> Requires the Android SDK. Create a `local.properties` with `sdk.dir=/path/to/Android/sdk` (this file is git-ignored and must not be committed).

### Toolchain note

This project builds on **AGP 9 / Gradle 9.4** with the standalone Kotlin Android plugin (Kotlin 2.3.x, KSP 2.3.x, Hilt 2.59.x) because KSP does not yet support AGP 9's built-in Kotlin. The required `gradle.properties` flags (`android.builtInKotlin=false`, `android.newDsl=false`) are committed; keep the Kotlin / KSP / Hilt versions in sync when upgrading.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Our own TLS/DNS probes and connection state. No other device's traffic is touched. |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` | Read scan results / request a scan. The app never connects, disconnects, or configures networks. |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Android requires it to return Wi-Fi scan results. Location is never stored or transmitted. |
| `BLUETOOTH_SCAN` (`neverForLocation`) | Passively read BLE advertisements to spot nearby gadgets (e.g. Flipper Zero). Listen-only — no connect/pair (`BLUETOOTH_CONNECT` is deliberately not requested) and never used to derive location. |
| `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Background monitoring of your own connection with severity alerts. |

## Testing

52 unit tests across the detection engine — Evil Twin, TLS, gateway, baseline, ARP, risk scoring, and capability parsing — all pure-Kotlin and run with `./gradlew test`.

## License

No license has been declared yet. Until one is added, all rights are reserved by the author.

---

*D3tec7or is a defensive security tool. Use it to understand the safety of networks you connect to. It is not, and will not become, an attack tool.*
