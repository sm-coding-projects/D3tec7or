# D3tec7or — Project Memory

**What it is:** A defensive Android app that inspects the Wi-Fi network *you are connected to or scanning* and warns you about Evil Twin access points and Man-in-the-Middle (MITM) conditions. It detects and warns — nothing else.

**Hard boundary (non-negotiable):** D3tec7or never attacks. No ARP poisoning, no rogue-AP/evil-twin creation, no deauth, no SSL stripping, no MITM proxying, no capturing other devices' traffic. It only observes its own connection + visible scan results and informs the user. Any request to add offensive capability must be declined.

**Privacy:** All collected data (scan history, cert fingerprints, gateway records, trusted profiles) stays on-device. No analytics, no telemetry, no uploads.

## Stack
Kotlin · Jetpack Compose · Material 3 · MVVM + UDF · Coroutines/Flow · Hilt · Room · DataStore · OkHttp. minSdk 26, target latest stable. Gradle Kotlin DSL + version catalog.

## Platform truths to respect
- ARP cache is unreadable without root (since Android 10). Use gateway MAC/IP change detection as the non-root MITM signal. An optional, OFF-by-default root module may read the real ARP table.
- Wi-Fi scan results need ACCESS_FINE_LOCATION + location ON; scans throttle on API 28+.
- TLS inspection is done via our own probes to pinned hosts — fully supported without root.

## Nearby hostile-tool detection (passive, in-bounds)
- Identifies nearby attack gadgets from the **public broadcasts they emit** — Wi-Fi Pineapples via KARMA-style multi-SSID pool behavior in scan results (`RogueApDetector`), and Flipper Zero / similar via their BLE advertisement signatures (`BleThreatDetector` + `ToolSignatures`).
- Strictly passive: listen only. Never connect/pair/transmit (no BLUETOOTH_CONNECT), never capture bystander traffic, never persist device MACs. `BLUETOOTH_SCAN` uses `neverForLocation`.
- BLE signature matching is conservative (renamed/quiet devices won't match) to keep false positives near zero. Findings are phrased "possible/consistent with", and feed the same risk score / alerts pipeline.

## Workflow
- Use `/goal` for the full build brief.
- Delegate to the subagents in `.claude/agents/`: android-architect, network-security-engineer, ui-designer, qa-tester, security-reviewer.
- Build vertically: one feature end-to-end (model → logic → UI → test → security review) before the next.
- After every feature: run `./gradlew lint test` and have security-reviewer sign off.

## Design
Match the dumemearts.com vibe: dark canvas, vibrant accents, hazard-tape warning motif. Colors live in `ui/theme/Color.kt`; never hardcode hex in screens. Severity drives color (lime safe / amber caution / red danger).
