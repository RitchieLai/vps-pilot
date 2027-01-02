package com.vpspilot.ui

import kotlinx.coroutines.launch

import com.vpspilot.core.model.uiText
import com.vpspilot.core.model.connectionLabel
import com.vpspilot.core.model.isActiveConnection
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.repeatOnLifecycle
import com.vpspilot.feature.dashboard.DashboardEvent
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
 * 看板 / 服务器 / VPN / 设置。网络诊断作为二级页面。
 *
 * 各页面通过 hiltViewModel() 获取真实 ViewModel。
 */
@Composable
fun VpsPilotMainScreen(
    activity: com.vpspilot.MainActivity,
    lockedSetting: Boolean,
    appSettings: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val navController = rememberNavController()
    val vpnVm: VpnViewModel = hiltViewModel()
    val nodes by vpnVm.nodes.collectAsStateWithLifecycle()
    val nodeError by vpnVm.nodeError.collectAsStateWithLifecycle()
    val vpnState by vpnVm.vpnState.collectAsStateWithLifecycle()
    val testing by vpnVm.isTestingAll.collectAsStateWithLifecycle()
    val selectedNode by vpnVm.selectedNodeId.collectAsStateWithLifecycle()
    val activeId by com.vpspilot.data.vpn.service.VpsPilotVpnService.activeId.collectAsStateWithLifecycle()
    val failure by com.vpspilot.data.vpn.service.VpsPilotVpnService.failure.collectAsStateWithLifecycle()
    val consent = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) vpnVm.toggleConnection()
        else vpnVm.permissionDenied()
    }
    val startOrStop = {
        val request = if (activeId == null && nodes.any { it.id == selectedNode && it.protocol in setOf("VLESS", "HYSTERIA2") })
            android.net.VpnService.prepare(context) else null
        if (request != null) consent.launch(request) else vpnVm.toggleConnection()
    }
    val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) android.widget.Toast.makeText(context,
            uiText("通知未获授权，可在系统应用设置中开启 VPN 通知", "Enable VPN notifications in system settings."), android.widget.Toast.LENGTH_LONG).show()
        if (activeId == null) startOrStop()
    }
    val toggleVpn: () -> Unit = {
        if (activeId == null && android.os.Build.VERSION.SDK_INT >= 33 &&
            nodes.any { it.id == selectedNode && it.protocol in setOf("VLESS", "HYSTERIA2") } &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else startOrStop()
    }
    val liveVpn = if (vpnState == com.vpspilot.core.model.VpnState.Disconnected && failure != null)
        com.vpspilot.core.model.VpnState.Error(failure.orEmpty(), com.vpspilot.core.model.VpnError.CORE_START_FAILED)
    else vpnState
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        modifier = modifier,
        bottomBar = {
            val tabs = TopLevelDestination.entries.filterNot { it == TopLevelDestination.NETTEST }
            if (tabs.any { it.route == currentDestination?.route }) NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEach { destination ->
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
                                contentDescription = null
                            )
                        },
                        label = {
                            Text(stringResource(destination.labelRes),
                                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold
                                    else androidx.compose.ui.text.font.FontWeight.Normal)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = .11f)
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
            composable(TopLevelDestination.DASHBOARD.route) { entry ->
                val vm: DashboardViewModel = hiltViewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                androidx.compose.runtime.LaunchedEffect(entry) {
                    entry.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                        kotlinx.coroutines.coroutineScope {
                            launch { vm.sampleNode() }
                            vm.monitor()
                        }
                    }
                }
                val probeVm: ProbeViewModel = hiltViewModel()
                val probe by probeVm.state.collectAsStateWithLifecycle()
                val preferred = activeId ?: selectedNode
                val session = (liveVpn as? com.vpspilot.core.model.VpnState.Connected)?.connectedSince
                fun retest(manual: Boolean, single: String? = null) {
                    probeVm.dashboard(preferred, session, manual, single)
                }
                androidx.compose.runtime.LaunchedEffect(entry, preferred, session) {
                    entry.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                        try {
                            retest(false)
                            kotlinx.coroutines.awaitCancellation()
                        } finally {
                            probeVm.pauseDashboard()
                        }
                    }
                }
                DashboardScreen(state = state.copy(liveVpn = liveVpn, isTestingSites = probe.running,
                    activeSite = probe.activeSite, probeLabel = probe.message, results = probe.rows.values.firstOrNull().orEmpty(),
                    targets = probeVm.sites.keys.toList()), onEvent = { event ->
                    when (event) {
                        DashboardEvent.ToggleVpnConnection -> {
                            if (activeId == null && nodes.none { it.id == selectedNode && it.protocol in setOf("VLESS", "HYSTERIA2") })
                                navController.navigate(TopLevelDestination.VPN.route)
                            else toggleVpn()
                        }
                        is DashboardEvent.Sites -> {
                            probeVm.saveSites(event.names)
                            retest(false)
                        }
                        is DashboardEvent.RetestSite -> retest(false, event.name)
                        DashboardEvent.RetestSites -> retest(true)
                        DashboardEvent.OpenDiagnostics -> navController.navigate(TopLevelDestination.NETTEST.route)
                        DashboardEvent.OpenTerminal -> {
                            val data = (state.dataState as? com.vpspilot.core.model.UiState.Success)?.data
                            navController.navigate((state.selectedServer?.id ?: data?.currentServerId)?.let { "terminal/$it" } ?: TopLevelDestination.SERVERS.route)
                        }
                        DashboardEvent.OpenFiles, DashboardEvent.OpenLogs -> {
                            val id = state.selectedServer?.id
                            val mode = if (event == DashboardEvent.OpenLogs) "logs" else "files"
                            navController.navigate(if (id == null) TopLevelDestination.SERVERS.route else "remote/$mode/$id") {
                                launchSingleTop = true
                            }
                        }
                        else -> vm.onEvent(event)
                    }
                })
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
                    onTerminal = { navController.navigate("terminal/$it") { launchSingleTop = true } },
                    onSelect = vm::select,
                    onAdd = { navController.navigate("server_form/new") },
                    onEdit = { id ->
                        val edit = { navController.navigate("server_form/$id") }
                        if (lockedSetting) activity.verify(edit) else edit()
                    },
                    onRemove = { ids ->
                        vm.removeSelected(ids)
                        val history = context.getSharedPreferences("line_history", 0)
                        val edit = history.edit()
                        history.all.keys.filter { it.substringBefore(':').toLongOrNull() in ids }.forEach { edit.remove(it) }
                        edit.apply()
                    },
                    vpnActive = activeId != null,
                    onRefresh = vm::refresh,
                    serverError = serverError
                )
            }
            composable(TopLevelDestination.VPN.route) {
                VpnScreen(
                    onRemove = vpnVm::removeSelected,
                    requireAuth = lockedSetting,
                    exportLinks = vpnVm::exportLinks,
                    exportYaml = vpnVm::exportYaml,
                    routeLocked = activeId != null,
                    connectedNodeId = activeId ?: selectedNode,
                    statusLabel = liveVpn.connectionLabel(),
                    nodes = nodes,
                    isConnected = liveVpn.isActiveConnection,
                    isTestingAll = testing,
                    onSelectNode = vpnVm::selectNode,
                    onToggleConnection = toggleVpn,
                    onTestAll = vpnVm::testAll,
                    onAddNode = { navController.navigate("node_form/new") },
                    onEditNode = { id -> navController.navigate("node_form/$id") },
                    onImportNode = { navController.navigate("node_import") },
                    onOpenSubscriptions = { navController.navigate("subscriptions") },
                    nodeError = nodeError ?: failure ?: (vpnState as? com.vpspilot.core.model.VpnState.Error)?.message
                )
            }
            composable(TopLevelDestination.NETTEST.route) {
                val vm: ProbeViewModel = hiltViewModel()
                val probe by vm.state.collectAsStateWithLifecycle()
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.TextButton(onClick = { navController.popBackStack() }) {
                        Text(uiText("‹ 返回看板", "‹ Back to dashboard"))
                    }
                    NetTestScreen(
                    matrixNodes = probe.rows.keys.toList(),
                    matrixSites = vm.sites.keys.toList(),
                    matrixData = probe.rows,
                    message = probe.message,
                    isTesting = probe.running,
                    onStartTest = vm::toggle
                    )
                }
            }
            composable(TopLevelDestination.SETTINGS.route) {
                val vm: SettingsViewModel = hiltViewModel()
                val settings by vm.settings.collectAsStateWithLifecycle()
                val theme by vm.themeMode.collectAsStateWithLifecycle()
                SettingsScreen(
                    themeMode = theme,
                    biometricEnabled = lockedSetting,
                    notificationsEnabled = settings.notificationsEnabled,
                    onThemeChange = vm::setTheme,
                    onBiometricToggle = activity::changeProtection,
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
                    onSelect = { appSettings.setLanguage(it); navController.popBackStack() },
                    onBack = { navController.popBackStack() }
                )
            }
            // 安全中心
            composable("security") {
                HostKeyPanel(activity, lockedSetting) { navController.popBackStack() }
            }
            // 关于
            composable("about") {
                AboutScreen(
                    versionName = com.vpspilot.BuildConfig.VERSION_NAME,
                    versionCode = com.vpspilot.BuildConfig.VERSION_CODE,
                    onBack = { navController.popBackStack() }
                )
            }
            // 服务器添加表单
            composable("server_form/{target}") { entry ->
                val vm: ServersViewModel = hiltViewModel()
                val saveError by vm.serverError.collectAsStateWithLifecycle()
                androidx.compose.runtime.LaunchedEffect(saveError) {
                    if (saveError != null) android.widget.Toast.makeText(context,
                        uiText("保存未完全成功，请核对输入并检查已保存的条目", "Some entries failed to save. Check the saved entries."), android.widget.Toast.LENGTH_LONG).show()
                }
                val target = requireNotNull(entry.arguments?.getString("target"))
                var initial by remember(target) { mutableStateOf<com.vpspilot.feature.servers.ServerForm?>(null) }
                androidx.compose.runtime.LaunchedEffect(target) {
                    try {
                        initial = if (target == "new") com.vpspilot.feature.servers.ServerForm() else vm.loadForm(target.toLong())
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) {
                        android.widget.Toast.makeText(context, uiText("无法读取服务器", "Could not load server"), android.widget.Toast.LENGTH_LONG).show()
                        if (navController.currentBackStackEntry == entry) navController.popBackStack()
                    }
                }
                val ready = initial
                if (ready != null) ServerFormScreen(
                    initial = ready,
                    onCancel = { navController.popBackStack() },
                    onSave = { form ->
                        vm.saveServer(form) { if (navController.currentBackStackEntry == entry) navController.popBackStack() }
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
                val saveError by vm.nodeError.collectAsStateWithLifecycle()
                androidx.compose.runtime.LaunchedEffect(saveError) {
                    if (saveError != null) android.widget.Toast.makeText(context,
                        saveError, android.widget.Toast.LENGTH_LONG).show()
                }
                NodeImportScreen(
                    onCancel = { navController.popBackStack() },
                    onImport = { nodes ->
                        vm.importNodes(nodes) { navController.popBackStack() }
                    }
                )
            }
            // 节点添加表单
            composable("node_form/{target}") { entry ->
                val target = requireNotNull(entry.arguments?.getString("target"))
                val id = if (target == "new") null else target.toLong()
                val vm: VpnViewModel = hiltViewModel()
                val saveError by vm.nodeError.collectAsStateWithLifecycle()
                androidx.compose.runtime.LaunchedEffect(saveError) {
                    if (saveError != null) android.widget.Toast.makeText(context,
                        saveError, android.widget.Toast.LENGTH_LONG).show()
                }
                var initial by remember(target) { mutableStateOf<com.vpspilot.feature.vpn.NodeForm?>(null) }
                var authorized by remember(target, lockedSetting) { mutableStateOf(id == null || !lockedSetting) }
                if (!authorized) {
                    androidx.compose.runtime.DisposableEffect(entry) {
                        val signal = android.os.CancellationSignal()
                        val prompt = android.hardware.biometrics.BiometricPrompt.Builder(context)
                            .setTitle(uiText("验证身份后编辑", "Verify to edit"))
                            .setDeviceCredentialAllowed(true).build()
                        prompt.authenticate(signal, context.mainExecutor,
                            object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                                override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult) {
                                    if (!signal.isCanceled) authorized = true
                                }
                                override fun onAuthenticationError(code: Int, message: CharSequence) {
                                    if (!signal.isCanceled && navController.currentBackStackEntry == entry) navController.popBackStack()
                                }
                            })
                        onDispose { signal.cancel() }
                    }
                }
                androidx.compose.runtime.LaunchedEffect(target, authorized) {
                    if (authorized) try {
                        initial = if (id == null) com.vpspilot.feature.vpn.NodeForm() else vm.loadForm(id)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(context, uiText("无法读取节点或凭据", "Could not load node or credentials"), android.widget.Toast.LENGTH_LONG).show()
                        if (navController.currentBackStackEntry == entry) navController.popBackStack()
                    }
                }
                val ready = initial
                if (ready != null && authorized) NodeFormScreen(
                    initial = ready,
                    onCancel = { navController.popBackStack() },
                    onSave = { form ->
                        vm.saveNode(form) {
                            if (id != null && activeId == id) android.widget.Toast.makeText(context,
                                uiText("已保存，重新连接后生效", "Saved. Reconnect to apply."), android.widget.Toast.LENGTH_LONG).show()
                            if (navController.currentBackStackEntry == entry) navController.popBackStack()
                        }
                    }
                )
            }
            // 历史数据（二级页面）
            composable("history") {
                HistoryScreen()
            }
            // SSH 终端（二级页面）
            composable("remote/{mode}/{serverId}") { entry ->
                val id = requireNotNull(entry.arguments?.getString("serverId")?.toLongOrNull())
                com.vpspilot.feature.terminal.RemoteScreen(
                    id, entry.arguments?.getString("mode") == "logs",
                    onExit = { navController.popBackStack() }
                )
            }
            composable("terminal/{serverId}") { entry ->
                val vm: TerminalViewModel = hiltViewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                val id = entry.arguments?.getString("serverId")?.toLongOrNull()
                androidx.compose.runtime.LaunchedEffect(id) { id?.let { vm.connect(it) } }
                TerminalScreen(state = state, onBack = { navController.popBackStack() }, onEvent = vm::onEvent)
                state.pendingKey?.let { key ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { vm.confirmKey(false) },
                        title = { Text(uiText("首次连接 · 核对主机指纹", "Verify host key")) },
                        text = { Text(uiText("${key.host}:${key.port} · ${key.type}\n主机指纹\n${com.vpspilot.core.model.HostFingerprint.display(key.fp)}\n请通过服务器控制台独立核对后再信任。", "${key.host}:${key.port} · ${key.type}\nFingerprint\n${com.vpspilot.core.model.HostFingerprint.display(key.fp)}\nVerify independently in the VPS console before trusting.")) },
                        confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.confirmKey(true) }) { Text(uiText("已核对并信任", "Verified · Trust")) } },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = { vm.confirmKey(false) }) { Text(uiText("取消", "Cancel")) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun HostKeyPanel(activity: com.vpspilot.MainActivity, protectedMode: Boolean, back: () -> Unit) {
    val store = activity.keys as com.vpspilot.data.ssh.security.PrefsHostKeyStore
    val flow = remember(activity) { activity.servers.observeAll() }
    val servers by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    var trusted by remember { mutableStateOf(store.all()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val labels = linkedMapOf<String, String>()
    val clear = mutableMapOf<String, () -> Unit>()
    fun display(raw: String) = runCatching { com.vpspilot.core.model.HostFingerprint.display(raw) }
        .getOrElse { uiText("指纹格式无效", "Invalid fingerprint") }
    trusted.forEach { (endpoint, raw) ->
        val label = endpoint + uiText(" · 首次信任", " · First use")
        labels[label] = display(raw)
        clear[label] = {
            val host = endpoint.substringBeforeLast(':')
            val port = endpoint.substringAfterLast(':').toIntOrNull()
            synchronized(store) {
                if (port != null && store.get(host, port) == raw) store.remove(host, port)
                trusted = store.all()
            }
        }
    }
    servers.forEach { server ->
        val raw = server.hostKeyFingerprint?.takeIf { it.isNotBlank() } ?: return@forEach
        val label = "${server.host}:${server.port} · ${server.alias} (#${server.id})" + uiText(" · 手动", " · Manual")
        labels[label] = display(raw)
        clear[label] = {
            scope.launch {
                try {
                    check(activity.servers.clearVerifiedPin(server.id, server.host, server.port, raw) == 1)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    android.widget.Toast.makeText(activity, uiText("清除失败，请重新核对", "Removal failed. Check the key again."), android.widget.Toast.LENGTH_LONG).show()
                }
            }
            Unit
        }
    }
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }
    SecurityScreen(pinnedFingerprints = labels, onClearFingerprint = { pending = it to labels.getValue(it) }, onBack = back)
    pending?.let { (label, fp) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(uiText("清除此主机指纹？", "Remove this host key?")) },
            text = { Text("$label\n$fp\n\n" + uiText(
                "只移除此记录，其他指纹仍生效。若无剩余记录，下次连接须通过服务器控制台重新核验。现有会话不会断开。",
                "Only this record will be removed. Other pins still apply. If none remain, verify the next connection against your server console. Existing sessions stay open.")) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    pending = null
                    val remove = clear[label]
                    if (remove != null && labels[label] == fp) {
                        if (protectedMode) activity.verify(remove) else remove()
                    }
                }) { Text(uiText("清除", "Remove"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pending = null }) { Text(uiText("取消", "Cancel")) } }
        )
    }
}
