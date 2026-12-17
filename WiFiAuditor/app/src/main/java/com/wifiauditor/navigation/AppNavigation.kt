package com.wifiauditor.navigation

import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wifiauditor.feature.dashboard.DashboardScreen
import com.wifiauditor.feature.lan.LanScreen
import com.wifiauditor.feature.networks.NetworkDetailScreen
import com.wifiauditor.feature.networks.NetworksScreen
import com.wifiauditor.feature.password.PasswordScreen
import com.wifiauditor.feature.report.ReportScreen
import com.wifiauditor.feature.simulation.SimulationScreen
import com.wifiauditor.feature.tools.ToolsScreen
import com.wifiauditor.ui.theme.CyberGreen
import com.wifiauditor.ui.theme.Navy500
import com.wifiauditor.ui.theme.Navy900

object Routes {
    const val DASHBOARD = "dashboard"
    const val NETWORKS_GRAPH = "networks_graph"
    const val NETWORKS = "networks"
    const val NETWORK_DETAIL = "network/{bssid}"
    const val LAN = "lan"
    const val TOOLS_GRAPH = "tools_graph"
    const val TOOLS = "tools"
    const val PASSWORD = "tools/password"
    const val SIMULATIONS = "tools/simulations"
    const val REPORT = "report"

    fun networkDetail(bssid: String) = "network/${Uri.encode(bssid)}"
}

private data class TopDestination(val route: String, val label: String, val icon: ImageVector)

private val topDestinations = listOf(
    TopDestination(Routes.DASHBOARD, "Painel", Icons.Outlined.Dashboard),
    TopDestination(Routes.NETWORKS_GRAPH, "Redes", Icons.Outlined.Wifi),
    TopDestination(Routes.LAN, "Rede local", Icons.Outlined.Lan),
    TopDestination(Routes.TOOLS_GRAPH, "Ferramentas", Icons.Outlined.Build),
    TopDestination(Routes.REPORT, "Relatório", Icons.Outlined.Description),
)

@Composable
fun WiFiAuditorRoot() {
    val nav = rememberNavController()
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = { BottomBar(nav) },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.DASHBOARD,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    onOpenReport = { nav.navigateTop(Routes.REPORT) },
                    onOpenNetworks = { nav.navigateTop(Routes.NETWORKS_GRAPH) },
                    onOpenLan = { nav.navigateTop(Routes.LAN) },
                )
            }
            navigation(startDestination = Routes.NETWORKS, route = Routes.NETWORKS_GRAPH) {
                composable(Routes.NETWORKS) { NetworksScreen(onOpenNetwork = { nav.navigate(Routes.networkDetail(it)) }) }
                composable(Routes.NETWORK_DETAIL, arguments = listOf(navArgument("bssid") { type = NavType.StringType })) { entry ->
                    NetworkDetailScreen(bssid = entry.arguments?.getString("bssid").orEmpty(), onBack = { nav.popBackStack() })
                }
            }
            composable(Routes.LAN) { LanScreen() }
            navigation(startDestination = Routes.TOOLS, route = Routes.TOOLS_GRAPH) {
                composable(Routes.TOOLS) {
                    ToolsScreen(onOpenPassword = { nav.navigate(Routes.PASSWORD) }, onOpenSimulations = { nav.navigate(Routes.SIMULATIONS) })
                }
                composable(Routes.PASSWORD) { PasswordScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.SIMULATIONS) { SimulationScreen(onBack = { nav.popBackStack() }) }
            }
            composable(Routes.REPORT) { ReportScreen() }
        }
    }
}

private fun NavHostController.navigateTop(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun BottomBar(nav: NavHostController) {
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination
    NavigationBar(containerColor = Navy900) {
        topDestinations.forEach { d ->
            val selected = current?.hierarchy?.any { it.route == d.route } == true
            NavigationBarItem(
                selected = selected,
                onClick = { nav.navigateTop(d.route) },
                icon = { Icon(d.icon, contentDescription = d.label) },
                label = { Text(d.label, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = Navy900, indicatorColor = CyberGreen, selectedTextColor = CyberGreen),
            )
        }
    }
}
