package com.mitra.d3tec7or.data.root

import com.mitra.d3tec7or.domain.detect.ArpEntry
import java.io.BufferedReader
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Optional root module — OFF by default, gated behind an explicit setting.
 *
 * Android blocks /proc/net/arp for apps since Android 10, so the only honest
 * way to read the device's own ARP/neighbour table is a root shell. This
 * class runs read-only commands (`ip neigh show`, `cat /proc/net/arp`) and
 * parses the output. It never writes, never injects, never modifies the
 * table — detection only.
 */
@Singleton
class RootArpReader @Inject constructor() {

    /** True if a root shell is actually available and grants us access. */
    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val process = ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor() == 0 && "uid=0" in output
        }.getOrDefault(false)
    }

    /** Reads the neighbour table via root; empty list if unavailable. */
    suspend fun readArpTable(): List<ArpEntry> = withContext(Dispatchers.IO) {
        readVia("ip neigh show").ifEmpty { readVia("cat /proc/net/arp") }
    }

    private fun readVia(command: String): List<ArpEntry> = runCatching {
        val process = ProcessBuilder("su", "-c", command)
            .redirectErrorStream(true)
            .start()
        val lines = BufferedReader(InputStreamReader(process.inputStream)).readLines()
        process.waitFor()
        lines.mapNotNull(::parseLine)
    }.getOrDefault(emptyList())

    private fun parseLine(line: String): ArpEntry? {
        val mac = MAC_PATTERN.find(line)?.value ?: return null
        val ip = IP_PATTERN.find(line)?.value ?: return null
        if (line.startsWith("IP address")) return null // /proc/net/arp header
        return ArpEntry(ip = ip, mac = mac.lowercase())
    }

    companion object {
        private val MAC_PATTERN = Regex("([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}")
        private val IP_PATTERN = Regex("(\\d{1,3}\\.){3}\\d{1,3}")
    }
}
