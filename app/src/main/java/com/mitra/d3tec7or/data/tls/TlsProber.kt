package com.mitra.d3tec7or.data.tls

import com.mitra.d3tec7or.domain.model.PinnedHost
import com.mitra.d3tec7or.domain.model.TlsProbeResult
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Performs D3tec7or's *own* TLS handshakes to pinned public hosts and records
 * what certificate chain the network presents to us. If someone is
 * intercepting TLS on this network, the chain we receive won't be the real
 * host's chain — that's the whole detection signal.
 *
 * Defensive by construction: we connect outward to well-known endpoints with
 * a HEAD request carrying no credentials. We never proxy, strip, or touch
 * any other device's traffic.
 */
@Singleton
class TlsProber @Inject constructor() {

    private val systemTrustManager: X509TrustManager by lazy {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    suspend fun probe(target: PinnedHost): TlsProbeResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val recorder = RecordingTrustManager(systemTrustManager)

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(recorder), null)
        }

        val client = OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, recorder)
            // We must observe a bad hostname rather than abort, so the
            // verifier records and allows; the mismatch is reported as a
            // finding instead of an exception.
            .hostnameVerifier { _, session ->
                recorder.hostnameMatches = sessionMatchesHost(target.host, session.peerHost)
                true
            }
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        val request = Request.Builder()
            .url("https://${target.host}:${target.port}/")
            .head()
            .header("User-Agent", "D3tec7or-probe")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val handshake = response.handshake
                buildResult(
                    target = target,
                    recorder = recorder,
                    reachable = true,
                    tlsVersion = handshake?.tlsVersion?.javaName,
                    cipherSuite = handshake?.cipherSuite?.javaName,
                    now = now
                )
            }
        } catch (e: Exception) {
            // Even on failure the trust manager may have seen a chain —
            // report whatever was observed plus the error.
            buildResult(
                target = target,
                recorder = recorder,
                reachable = false,
                tlsVersion = null,
                cipherSuite = null,
                now = now,
                error = e.message ?: e.javaClass.simpleName
            )
        } finally {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    private fun buildResult(
        target: PinnedHost,
        recorder: RecordingTrustManager,
        reachable: Boolean,
        tlsVersion: String?,
        cipherSuite: String?,
        now: Long,
        error: String? = null
    ): TlsProbeResult {
        val chain = recorder.observedChain
        val leaf = chain.firstOrNull()
        return TlsProbeResult(
            host = target.host,
            port = target.port,
            reachable = reachable,
            errorMessage = error,
            leafSha256 = leaf?.let(::sha256),
            chainSha256 = chain.map(::sha256),
            leafSubject = leaf?.subjectX500Principal?.name,
            leafIssuer = leaf?.issuerX500Principal?.name,
            selfSigned = leaf != null && chain.size == 1 &&
                leaf.subjectX500Principal == leaf.issuerX500Principal,
            trustedBySystem = recorder.trustedBySystem,
            hostnameMatches = recorder.hostnameMatches,
            tlsVersion = tlsVersion,
            cipherSuite = cipherSuite,
            timestampMillis = now
        )
    }

    private fun sessionMatchesHost(expected: String, peerHost: String?): Boolean =
        peerHost.equals(expected, ignoreCase = true)

    companion object {
        fun sha256(cert: X509Certificate): String =
            MessageDigest.getInstance("SHA-256")
                .digest(cert.encoded)
                .joinToString(":") { "%02x".format(it) }
    }
}

/**
 * Records the server chain and whether the system trust store accepts it,
 * without aborting the handshake — the point of the probe is to *see* a bad
 * chain, not to refuse to look at it. No application data beyond our own
 * credential-free HEAD request ever travels over this connection.
 */
private class RecordingTrustManager(
    private val system: X509TrustManager
) : X509TrustManager {

    var observedChain: List<X509Certificate> = emptyList()
        private set
    var trustedBySystem: Boolean = false
        private set
    var hostnameMatches: Boolean = true

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
        throw CertificateException("Client authentication is not supported by the probe")
    }

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        observedChain = chain.toList()
        trustedBySystem = runCatching {
            system.checkServerTrusted(chain, authType)
        }.isSuccess
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
}
