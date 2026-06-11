package com.mitra.d3tec7or.ui.nearby

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mitra.d3tec7or.data.ble.BleScanRepository
import com.mitra.d3tec7or.domain.NearbyMonitor
import com.mitra.d3tec7or.domain.NearbyState
import com.mitra.d3tec7or.domain.model.BleAvailability
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class NearbyViewModel @Inject constructor(
    nearbyMonitor: NearbyMonitor,
    private val bleScanRepository: BleScanRepository
) : ViewModel() {

    val uiState: StateFlow<NearbyState> = nearbyMonitor.state
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = NearbyState(
                suspects = emptyList(),
                bleAvailability = bleScanRepository.availability()
            )
        )

    /** Re-checks BLE availability after a permission grant or BT toggle. */
    fun bleAvailability(): BleAvailability = bleScanRepository.availability()
}
