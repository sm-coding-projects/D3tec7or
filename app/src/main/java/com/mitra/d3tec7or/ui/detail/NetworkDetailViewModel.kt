package com.mitra.d3tec7or.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mitra.d3tec7or.data.tls.TlsProbeReport
import com.mitra.d3tec7or.data.tls.TlsProbeRepository
import com.mitra.d3tec7or.domain.MonitorState
import com.mitra.d3tec7or.domain.NetworkMonitorEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NetworkDetailUiState(
    val monitor: MonitorState? = null,
    val tlsReport: TlsProbeReport? = null,
    val probing: Boolean = false
)

@HiltViewModel
class NetworkDetailViewModel @Inject constructor(
    engine: NetworkMonitorEngine,
    private val tlsRepository: TlsProbeRepository
) : ViewModel() {

    val uiState: StateFlow<NetworkDetailUiState> = combine(
        engine.states,
        tlsRepository.lastReport,
        tlsRepository.probing
    ) { monitor, report, probing ->
        NetworkDetailUiState(monitor = monitor, tlsReport = report, probing = probing)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NetworkDetailUiState()
    )

    fun runProbes() {
        viewModelScope.launch { tlsRepository.runProbes() }
    }
}
