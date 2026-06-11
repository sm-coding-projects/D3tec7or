package com.mitra.d3tec7or.domain.model

/** A host we probe with our own TLS connection to sanity-check the path. */
data class PinnedHost(
    val host: String,
    val port: Int = 443,
    /** Optional user-supplied SHA-256 leaf pin ("aa:bb:..."), verified exactly. */
    val expectedLeafSha256: String? = null
)

/**
 * Outcome of one of our own TLS handshakes to a pinned host. This is data we
 * observed on our own connection — nothing here involves other devices.
 */
data class TlsProbeResult(
    val host: String,
    val port: Int,
    val reachable: Boolean,
    val errorMessage: String? = null,
    val leafSha256: String? = null,
    val chainSha256: List<String> = emptyList(),
    val leafSubject: String? = null,
    val leafIssuer: String? = null,
    val selfSigned: Boolean = false,
    val trustedBySystem: Boolean = false,
    val hostnameMatches: Boolean = false,
    val tlsVersion: String? = null,
    val cipherSuite: String? = null,
    val timestampMillis: Long
)
