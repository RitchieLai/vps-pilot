package com.vpspilot.ui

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vpspilot.feature.dashboard.DashboardScreen
import com.vpspilot.feature.nettest.NetTestScreen
import com.vpspilot.feature.servers.ServersScreen
import com.vpspilot.feature.settings.SettingsScreen
import com.vpspilot.feature.vpn.VpnScreen
import com.vpspilot.navigation.TopLevelDestination

/**
 * 应用主界面：底部导航 + 导航图。
 *
 * 五个目的地：首页 / 服务器 / VPN / 测速 / 我的。
 *
 * @param demo 演示数据提供者。Debug 构建传 [DebugDemoDataProvider]，
 *             Release 传 [ReleaseDemoDataProvider]（返回空数据）。
 */
@Composable
fun VpsPilotMainScreen(
    modifier: Modifier = Modifier,
    demo: DemoDataProvider = ReleaseDemoDataProvider
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == destination.route
                    } == true

                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = stringResource(destination.labelRes)
                            )
                        },
                        label = { Text(stringResource(destination.labelRes)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.DASHBOARD.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(TopLevelDestination.DASHBOARD.route) {
                DashboardScreen(state = demo.dashboardState() ?: defaultEmptyDashboard())
            }
            composable(TopLevelDestination.SERVERS.route) {
                ServersScreen(servers = demo.servers())
            }
            composable(TopLevelDestination.VPN.route) {
                VpnScreen(nodes = demo.nodes())
            }
            composable(TopLevelDestination.NETTEST.route) {
                NetTestScreen()
            }
            composable(TopLevelDestination.SETTINGS.route) {
                SettingsScreen()
            }
        }
    }
}

/** Release 或无数据时的首页默认状态（显示空态） */
@Composable
private fun defaultEmptyDashboard(): com.vpspilot.feature.dashboard.DashboardUiState =
    remember { com.vpspilot.feature.dashboard.DashboardUiState() }
