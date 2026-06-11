package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.PinnedHost
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.TlsProbeResult
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns raw TLS probe observations into findings. Pure logic — no I/O —
 * so every rule is unit-testable.
 *
 * @param lastSeenLeafSha256 the fingerprint this host presented the last
 *   time we probed it (trust-on-first-use baseline), or null on first contact.
 */
@Singleton
class TlsAnalyzer @Inject constructor() {

    fun analyze(
        target: PinnedHost,
        result: TlsProbeResult,
        lastSeenLeafSha256: String?
    ): List<Finding> {
        if (!result.reachable && result.leafSha256 == null) {
            // Nothing observed — unreachable host is a connectivity issue,
            // not a TLS verdict.
            return emptyList()
        }

        val findings = mutableListOf<Finding>()
        val host = target.host

        if (result.selfSigned) {
            findings += Finding(
                type = FindingType.TLS_SELF_SIGNED,
                severity = Severity.DANGER,
                title = "Self-signed certificate for $host",
                detail = "Our probe to $host received a self-signed " +
                    "certificate instead of its real CA-issued one " +
                    "(subject: ${result.leafSubject ?: "unknown"}). This is " +
                    "the signature of TLS interception on this network.",
                recommendation = "Disconnect from this network. Do not log " +
                    "in to anything while connected."
            )
        } else if (!result.trustedBySystem) {
            findings += Finding(
                type = FindingType.TLS_UNKNOWN_CA,
                severity = Severity.DANGER,
                title = "Untrusted CA for $host",
                detail = "The certificate chain $host presented is not " +
                    "signed by any authority your device trusts " +
                    "(issuer: ${result.leafIssuer ?: "unknown"}). Someone on " +
                    "the network path may be re-signing TLS traffic.",
                recommendation = "Disconnect, or at minimum avoid logins and " +
                    "use a VPN."
            )
        }

        if (!result.hostnameMatches && result.leafSha256 != null) {
            findings += Finding(
                type = FindingType.TLS_CERT_MISMATCH,
                severity = Severity.DANGER,
                title = "Certificate doesn't match $host",
                detail = "The certificate presented for $host was issued " +
                    "for a different name (${result.leafSubject ?: "unknown"}). " +
                    "Traffic to $host is being answered by something else.",
                recommendation = "Disconnect from this network."
            )
        }

        target.expectedLeafSha256?.let { pin ->
            if (result.leafSha256 != null &&
                !result.leafSha256.equals(pin, ignoreCase = true)
            ) {
                findings += Finding(
                    type = FindingType.TLS_CERT_MISMATCH,
                    severity = Severity.DANGER,
                    title = "Pinned certificate mismatch: $host",
                    detail = "You pinned a known-good certificate for $host, " +
                        "but the network presented a different one " +
                        "(${shortPrint(result.leafSha256)} vs pinned " +
                        "${shortPrint(pin)}).",
                    recommendation = "Treat this network as hostile — " +
                        "disconnect now."
                )
            }
        }

        if (lastSeenLeafSha256 != null && result.leafSha256 != null &&
            !lastSeenLeafSha256.equals(result.leafSha256, ignoreCase = true) &&
            // A changed-but-valid cert is routine rotation; only worth a
            // caution when the rest of the chain doesn't check out, but we
            // still surface valid rotations as low-grade signal.
            true
        ) {
            val stillValid = result.trustedBySystem && result.hostnameMatches
            findings += Finding(
                type = FindingType.TLS_CERT_CHANGED,
                severity = if (stillValid) Severity.CAUTION else Severity.DANGER,
                title = "Certificate changed for $host",
                detail = "The certificate $host presents has changed since " +
                    "last seen on this device " +
                    "(${shortPrint(lastSeenLeafSha256)} → " +
                    "${shortPrint(result.leafSha256)})." +
                    if (stillValid) {
                        " The new certificate is validly signed — this is " +
                            "often routine rotation."
                    } else {
                        " The new certificate also fails validation."
                    },
                recommendation = if (stillValid) {
                    "No action needed if this host rotates certificates " +
                        "regularly; stay alert for other warnings."
                } else {
                    "Disconnect from this network."
                }
            )
        }

        tlsVersionFinding(host, result)?.let(findings::add)

        return findings
    }

    private fun tlsVersionFinding(host: String, result: TlsProbeResult): Finding? {
        val version = result.tlsVersion ?: return null
        if (version !in DOWNGRADED_VERSIONS) return null
        return Finding(
            type = FindingType.TLS_DOWNGRADE,
            severity = Severity.CAUTION,
            title = "Weak TLS negotiated with $host",
            detail = "Our probe to $host negotiated $version, although the " +
                "host normally supports modern TLS. Downgrades can indicate " +
                "an intermediary stripping strong crypto.",
            recommendation = "Avoid sensitive activity on this network; " +
                "use a VPN."
        )
    }

    private fun shortPrint(fingerprint: String): String =
        fingerprint.replace(":", "").take(12)

    companion object {
        val DOWNGRADED_VERSIONS = setOf("TLSv1", "TLSv1.1", "SSLv3")
    }
}
