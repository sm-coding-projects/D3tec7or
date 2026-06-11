package com.mitra.d3tec7or.domain.detect

import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.PinnedHost
import com.mitra.d3tec7or.domain.model.Severity
import com.mitra.d3tec7or.domain.model.TlsProbeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TlsAnalyzerTest {

    private val analyzer = TlsAnalyzer()
    private val host = PinnedHost("example.com")

    private fun result(
        reachable: Boolean = true,
        leafSha256: String? = "aa:bb:cc",
        selfSigned: Boolean = false,
        trustedBySystem: Boolean = true,
        hostnameMatches: Boolean = true,
        tlsVersion: String? = "TLSv1.3"
    ) = TlsProbeResult(
        host = host.host,
        port = 443,
        reachable = reachable,
        leafSha256 = leafSha256,
        chainSha256 = listOfNotNull(leafSha256),
        leafSubject = "CN=example.com",
        leafIssuer = if (selfSigned) "CN=example.com" else "CN=Some CA",
        selfSigned = selfSigned,
        trustedBySystem = trustedBySystem,
        hostnameMatches = hostnameMatches,
        tlsVersion = tlsVersion,
        cipherSuite = "TLS_AES_128_GCM_SHA256",
        timestampMillis = 1L
    )

    @Test
    fun `healthy probe produces no findings`() {
        val findings = analyzer.analyze(host, result(), lastSeenLeafSha256 = "aa:bb:cc")
        assertTrue(findings.isEmpty())
    }

    @Test
    fun `unreachable host with nothing observed is not a TLS verdict`() {
        val findings = analyzer.analyze(
            host,
            result(reachable = false, leafSha256 = null, trustedBySystem = false),
            lastSeenLeafSha256 = null
        )
        assertTrue(findings.isEmpty())
    }

    @Test
    fun `self-signed certificate is danger`() {
        val findings = analyzer.analyze(
            host,
            result(selfSigned = true, trustedBySystem = false),
            lastSeenLeafSha256 = null
        )
        val f = findings.single { it.type == FindingType.TLS_SELF_SIGNED }
        assertEquals(Severity.DANGER, f.severity)
    }

    @Test
    fun `untrusted CA is danger`() {
        val findings = analyzer.analyze(
            host,
            result(trustedBySystem = false),
            lastSeenLeafSha256 = null
        )
        val f = findings.single { it.type == FindingType.TLS_UNKNOWN_CA }
        assertEquals(Severity.DANGER, f.severity)
    }

    @Test
    fun `hostname mismatch is danger`() {
        val findings = analyzer.analyze(
            host,
            result(hostnameMatches = false),
            lastSeenLeafSha256 = null
        )
        assertTrue(findings.any { it.type == FindingType.TLS_CERT_MISMATCH })
    }

    @Test
    fun `user pin mismatch is danger even when system-trusted`() {
        val pinned = PinnedHost("example.com", expectedLeafSha256 = "11:22:33")
        val findings = analyzer.analyze(pinned, result(), lastSeenLeafSha256 = null)
        val f = findings.single { it.type == FindingType.TLS_CERT_MISMATCH }
        assertEquals(Severity.DANGER, f.severity)
    }

    @Test
    fun `valid rotation since last seen is caution only`() {
        val findings = analyzer.analyze(host, result(), lastSeenLeafSha256 = "00:11:22")
        val f = findings.single { it.type == FindingType.TLS_CERT_CHANGED }
        assertEquals(Severity.CAUTION, f.severity)
    }

    @Test
    fun `changed and invalid cert is danger`() {
        val findings = analyzer.analyze(
            host,
            result(trustedBySystem = false),
            lastSeenLeafSha256 = "00:11:22"
        )
        val changed = findings.single { it.type == FindingType.TLS_CERT_CHANGED }
        assertEquals(Severity.DANGER, changed.severity)
    }

    @Test
    fun `first contact does not report cert change`() {
        val findings = analyzer.analyze(host, result(), lastSeenLeafSha256 = null)
        assertTrue(findings.none { it.type == FindingType.TLS_CERT_CHANGED })
    }

    @Test
    fun `legacy TLS version is flagged as downgrade`() {
        val findings = analyzer.analyze(
            host,
            result(tlsVersion = "TLSv1"),
            lastSeenLeafSha256 = "aa:bb:cc"
        )
        assertTrue(findings.any { it.type == FindingType.TLS_DOWNGRADE })
    }

    @Test
    fun `modern TLS version is not flagged`() {
        val findings = analyzer.analyze(
            host,
            result(tlsVersion = "TLSv1.3"),
            lastSeenLeafSha256 = "aa:bb:cc"
        )
        assertTrue(findings.none { it.type == FindingType.TLS_DOWNGRADE })
    }
}
