package com.mitra.d3tec7or.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mitra.d3tec7or.data.wifi.WifiStatusRepository
import com.mitra.d3tec7or.domain.MonitorState
import com.mitra.d3tec7or.domain.NetworkMonitorEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val monitor: MonitorState? = null,
    val isLoading: Boolean = true
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    engine: NetworkMonitorEngine,
    private val wifiRepository: WifiStatusRepository
) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = engine.states
        .map { DashboardUiState(monitor = it, isLoading = false) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState()
        )

    /** Called on pull-to-refresh and right after a permission grant. */
    fun refresh() = wifiRepository.requestScan()
}
