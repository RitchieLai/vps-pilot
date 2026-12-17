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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import com.vpspilot.feature.dashboard.DashboardViewModel
import com.vpspilot.feature.servers.ServersViewModel
import com.vpspilot.feature.servers.ServerFormScreen
import com.vpspilot.feature.vpn.NodeFormScreen
import com.vpspilot.feature.vpn.NodeImportScreen
import com.vpspilot.feature.vpn.SubscriptionScreen
import com.vpspilot.feature.settings.SettingsViewModel
import com.vpspilot.feature.vpn.VpnViewModel
import com.vpspilot.feature.history.HistoryScreen
import com.vpspilot.feature.terminal.TerminalScreen
import com.vpspilot.feature.terminal.TerminalUiState
import com.vpspilot.feature.terminal.TerminalViewModel
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.vpspilot.feature.dashboard.DashboardScreen
import com.vpspilot.feature.nettest.NetTestScreen
import com.vpspilot.feature.servers.ServersScreen
import com.vpspilot.feature.settings.SettingsScreen
import com.vpspilot.feature.settings.LanguageScreen
import com.vpspilot.feature.settings.SecurityScreen
import com.vpspilot.feature.settings.AboutScreen
import com.vpspilot.feature.vpn.VpnScreen
import com.vpspilot.navigation.TopLevelDestination

/**
 * 应用主界面：底部导航 + 导航图。
 *
 * 五个目的地：首页 / 服务器 / VPN / 测速 / 我的。
 *
 * 各页面通过 hiltViewModel() 获取真实 ViewModel。
 */
@Composable
fun VpsPilotMainScreen(
    modifier: Modifier = Modifier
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
                val vm: DashboardViewModel = hiltViewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                DashboardScreen(state = state, onEvent = vm::onEvent)
            }
            composable(TopLevelDestination.SERVERS.route) {
                val vm: ServersViewModel = hiltViewModel()
                val servers by vm.servers.collectAsStateWithLifecycle()
                val selected by vm.selectedId.collectAsStateWithLifecycle()
                val refreshing by vm.isRefreshing.collectAsStateWithLifecycle()
                val svm: SettingsViewModel = hiltViewModel()
                val settings by svm.settings.collectAsStateWithLifecycle()
                val serverError by vm.serverError.collectAsStateWithLifecycle()
                ServersScreen(
                    servers = servers,
                    selectedId = selected,
                    isRefreshing = refreshing,
                    privacyMode = settings.privacyMode,
                    onSelect = vm::select,
                    onAdd = { navController.navigate("server_form") },
                    onRefresh = vm::refresh,
                    serverError = serverError
                )
            }
            composable(TopLevelDestination.VPN.route) {
                val vm: VpnViewModel = hiltViewModel()
                val nodes by vm.nodes.collectAsStateWithLifecycle()
                val nodeError by vm.nodeError.collectAsStateWithLifecycle()
                val vpnState by vm.vpnState.collectAsStateWithLifecycle()
                val testing by vm.isTestingAll.collectAsStateWithLifecycle()
                VpnScreen(
                    nodes = nodes,
                    isConnected = vpnState is com.vpspilot.core.model.VpnState.Connected,
                    isTestingAll = testing,
                    onSelectNode = vm::selectNode,
                    onToggleConnection = vm::toggleConnection,
                    onTestAll = vm::testAll,
                    onAddNode = { navController.navigate("node_form") },
                    onImportNode = { navController.navigate("node_import") },
                    onOpenSubscriptions = { navController.navigate("subscriptions") },
                    nodeError = nodeError
                )
            }
            composable(TopLevelDestination.NETTEST.route) {
                NetTestScreen()
            }
            composable(TopLevelDestination.SETTINGS.route) {
                val vm: SettingsViewModel = hiltViewModel()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val theme by vm.themeMode.collectAsStateWithLifecycle()
                SettingsScreen(
                    themeMode = theme,
                    biometricEnabled = settings.biometricEnabled,
                    notificationsEnabled = settings.notificationsEnabled,
                    onThemeChange = vm::setTheme,
                    onBiometricToggle = vm::setBiometric,
                    onNotificationsToggle = vm::setNotifications,
                    onCpuThresholdChange = vm::setCpuThreshold,
                    onMemThresholdChange = vm::setMemoryThreshold,
                    onDiskThresholdChange = vm::setDiskThreshold,
                    onRetentionDaysChange = vm::setRetentionDays,
                    onPrivacyModeChange = vm::setPrivacyMode,
                    cpuThreshold = settings.cpuAlertThreshold,
                    memThreshold = settings.memoryAlertThreshold,
                    diskThreshold = settings.diskAlertThreshold,
                    retentionDays = settings.retentionDays,
                    privacyMode = settings.privacyMode,
                    onOpenLanguage = { navController.navigate("language") },
                    onOpenSecurity = { navController.navigate("security") },
                    onOpenAbout = { navController.navigate("about") }
                )
            }
            // 语言设置
            composable("language") {
                val vm: SettingsViewModel = hiltViewModel()
                val settings by vm.settings.collectAsStateWithLifecycle()
                LanguageScreen(
                    current = settings.language,
                    onSelect = { vm.setLanguage(it); navController.popBackStack() },
                    onBack = { navController.popBackStack() }
                )
            }
            // 安全中心
            composable("security") {
                SecurityScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            // 关于
            composable("about") {
                AboutScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            // 服务器添加表单
            composable("server_form") {
                val vm: ServersViewModel = hiltViewModel()
                ServerFormScreen(
                    onCancel = { navController.popBackStack() },
                    onSave = { form ->
                        vm.saveServer(form)
                        navController.popBackStack()
                    }
                )
            }
            // 订阅管理
            composable("subscriptions") {
                val vm: VpnViewModel = hiltViewModel()
                val subs by vm.subscriptions.collectAsStateWithLifecycle()
                val updating by vm.subscriptionUpdating.collectAsStateWithLifecycle()
                val msg by vm.subscriptionMessage.collectAsStateWithLifecycle()
                SubscriptionScreen(
                    subscriptions = subs.map { s ->
                        com.vpspilot.feature.vpn.SubscriptionUiItem(
                            id = s.id,
                            name = s.name,
                            lastUpdated = s.lastUpdated,
                            enabled = s.enabled
                        )
                    },
                    isUpdating = updating,
                    lastMessage = msg,
                    onAdd = vm::addSubscription,
                    onUpdate = vm::updateSubscription,
                    onDelete = vm::deleteSubscription,
                    onBack = { navController.popBackStack() }
                )
            }
            // 节点导入（URI 粘贴）
            composable("node_import") {
                val vm: VpnViewModel = hiltViewModel()
                NodeImportScreen(
                    onCancel = { navController.popBackStack() },
                    onImport = { nodes ->
                        vm.importNodes(nodes)
                        navController.popBackStack()
                    }
                )
            }
            // 节点添加表单
            composable("node_form") {
                val vm: VpnViewModel = hiltViewModel()
                NodeFormScreen(
                    onCancel = { navController.popBackStack() },
                    onSave = { form ->
                        vm.saveNode(form)
                        navController.popBackStack()
                    }
                )
            }
            // 历史数据（二级页面）
            composable("history") {
                HistoryScreen()
            }
            // SSH 终端（二级页面）
            composable("terminal") {
                val vm: TerminalViewModel = hiltViewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                TerminalScreen(state = state, onEvent = vm::onEvent)
            }
        }
    }
}
