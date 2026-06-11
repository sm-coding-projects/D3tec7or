package com.mitra.d3tec7or.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mitra.d3tec7or.data.db.AlertDao
import com.mitra.d3tec7or.data.db.AlertEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AlertsUiState(
    val alerts: List<AlertEntity> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
class AlertsViewModel @Inject constructor(
    private val alertDao: AlertDao
) : ViewModel() {

    val uiState: StateFlow<AlertsUiState> = alertDao.recent()
        .map { AlertsUiState(alerts = it, isLoading = false) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AlertsUiState()
        )

    fun acknowledge(id: Long) {
        viewModelScope.launch { alertDao.acknowledge(id) }
    }

    fun clearAll() {
        viewModelScope.launch { alertDao.clearAll() }
    }
}
