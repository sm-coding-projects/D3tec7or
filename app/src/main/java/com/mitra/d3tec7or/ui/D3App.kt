package com.mitra.d3tec7or.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mitra.d3tec7or.ui.alerts.AlertsScreen
import com.mitra.d3tec7or.ui.dashboard.DashboardScreen
import com.mitra.d3tec7or.ui.detail.NetworkDetailScreen
import com.mitra.d3tec7or.ui.nearby.NearbyScreen
import com.mitra.d3tec7or.ui.nav.NETWORK_DETAIL_ROUTE
import com.mitra.d3tec7or.ui.nav.TopDestination
import com.mitra.d3tec7or.ui.settings.SettingsScreen
import com.mitra.d3tec7or.ui.trusted.TrustedNetworksScreen

@Composable
fun D3App() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                TopDestination.entries.forEach { dest ->
                    val selected = currentDestination?.hierarchy
                        ?.any { it.route == dest.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(dest.route) {
                                popUpTo(navController.graph.startDestinationId) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                        label = {
                            Text(dest.label, style = MaterialTheme.typography.labelSmall)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopDestination.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopDestination.Dashboard.route) {
                DashboardScreen(
                    onOpenNetworkDetail = { navController.navigate(NETWORK_DETAIL_ROUTE) }
                )
            }
            composable(TopDestination.Nearby.route) { NearbyScreen() }
            composable(TopDestination.Alerts.route) { AlertsScreen() }
            composable(TopDestination.Trusted.route) { TrustedNetworksScreen() }
            composable(TopDestination.Settings.route) { SettingsScreen() }
            composable(NETWORK_DETAIL_ROUTE) {
                NetworkDetailScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
