package com.mitra.d3tec7or.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/** Bottom-bar destinations. Network Detail is a pushed route, not a tab. */
enum class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    Dashboard("dashboard", "DASH", Icons.Default.Home),
    Nearby("nearby", "NEARBY", Icons.Default.Search),
    Alerts("alerts", "ALERTS", Icons.Default.Notifications),
    Trusted("trusted", "TRUSTED", Icons.Default.Lock),
    Settings("settings", "CONFIG", Icons.Default.Settings)
}

const val NETWORK_DETAIL_ROUTE = "network_detail"
