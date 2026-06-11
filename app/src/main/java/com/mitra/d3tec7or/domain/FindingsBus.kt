package com.mitra.d3tec7or.domain

import com.mitra.d3tec7or.domain.model.Finding
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Detection sources that run on their own cadence (TLS probes, gateway
 * watcher, root ARP module) publish their latest findings here; the monitor
 * engine folds them into every assessment alongside the per-scan heuristics.
 */
@Singleton
class FindingsBus @Inject constructor() {

    private val _findingsBySource = MutableStateFlow<Map<String, List<Finding>>>(emptyMap())
    val findingsBySource: StateFlow<Map<String, List<Finding>>> = _findingsBySource

    fun publish(source: String, findings: List<Finding>) {
        _findingsBySource.update { it + (source to findings) }
    }

    fun clear(source: String) {
        _findingsBySource.update { it - source }
    }

    fun current(): List<Finding> = _findingsBySource.value.values.flatten()

    companion object {
        const val SOURCE_TLS = "tls"
        const val SOURCE_GATEWAY = "gateway"
        const val SOURCE_DNS = "dns"
        const val SOURCE_BASELINE = "baseline"
        const val SOURCE_ARP = "arp"
        const val SOURCE_NEARBY = "nearby"
    }
}
