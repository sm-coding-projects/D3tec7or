package com.mitra.d3tec7or.data.net

import com.mitra.d3tec7or.domain.model.Finding
import com.mitra.d3tec7or.domain.model.FindingType
import com.mitra.d3tec7or.domain.model.Severity
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Two cheap, read-only sanity checks of the network's name resolution and
 * HTTP path, using only our own requests:
 *
 * 1. Captive-portal / rewrite check: GET a known endpoint that must answer
 *    204 with no body. Any redirect or rewritten answer means something on
 *    this network intercepts plain HTTP.
 * 2. NXDOMAIN check: resolve a domain that cannot exist (.invalid TLD).
 *    If it "resolves", the network's DNS fabricates answers — the classic
 *    DNS-hijack tell.
 */
@Singleton
class DnsHealthChecker @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun check(): List<Finding> = withContext(Dispatchers.IO) {
        buildList {
            captivePortalFinding()?.let(::add)
            dnsHijackFinding()?.let(::add)
        }
    }

    private fun captivePortalFinding(): Finding? {
        val request = Request.Builder()
            .url(GENERATE_204_URL)
            .header("User-Agent", "D3tec7or-probe")
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                when {
                    response.code == 204 -> null
                    response.isRedirect -> Finding(
                        type = FindingType.CAPTIVE_PORTAL,
                        severity = Severity.CAUTION,
                        title = "Traffic is being redirected",
                        detail = "A connectivity check that must return " +
                            "\"204 No Content\" was redirected to " +
                            "${response.header("Location") ?: "another address"}. " +
                            "This is typical of captive portals — and of " +
                            "networks that rewrite your traffic.",
                        recommendation = "If you didn't expect a login portal " +
                            "here, don't browse on this network."
                    )
                    else -> Finding(
                        type = FindingType.CAPTIVE_PORTAL,
                        severity = Severity.CAUTION,
                        title = "Connectivity check answered wrongly",
                        detail = "A known endpoint that must answer " +
                            "\"204 No Content\" returned HTTP " +
                            "${response.code}. Something on this network " +
                            "tampers with plain HTTP responses.",
                        recommendation = "Avoid plain-HTTP sites here; " +
                            "prefer a VPN."
                    )
                }
            }
        } catch (_: Exception) {
            null // No connectivity is not a tampering verdict.
        }
    }

    private fun dnsHijackFinding(): Finding? = try {
        val answer = InetAddress.getByName(NXDOMAIN_CANARY)
        Finding(
            type = FindingType.DNS_HIJACK,
            severity = Severity.DANGER,
            title = "DNS fabricates answers",
            detail = "This network's DNS resolved \"$NXDOMAIN_CANARY\" to " +
                "${answer.hostAddress} — a domain that cannot exist. The " +
                "resolver is rewriting failed lookups, which lets it " +
                "redirect any site to a server of its choosing.",
            recommendation = "Disconnect, or switch to a trusted DNS/VPN " +
                "before doing anything sensitive."
        )
    } catch (_: UnknownHostException) {
        null // Expected: the canary must NOT resolve.
    } catch (_: Exception) {
        null
    }

    companion object {
        const val GENERATE_204_URL = "http://connectivitycheck.gstatic.com/generate_204"

        /** RFC 2606 reserves .invalid — a resolver that answers this is lying. */
        const val NXDOMAIN_CANARY = "canary-nxdomain.d3tec7or.invalid"
    }
}
