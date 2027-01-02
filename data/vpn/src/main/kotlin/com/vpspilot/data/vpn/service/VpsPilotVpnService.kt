package com.vpspilot.data.vpn.service

import com.vpspilot.core.model.uiText
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

import kotlinx.coroutines.*
import com.vpspilot.core.model.NodeRepository
import com.vpspilot.core.model.VpnEngine

@dagger.hilt.android.AndroidEntryPoint
class VpsPilotVpnService : VpnService() {
    @javax.inject.Inject lateinit var engine: VpnEngine
    @javax.inject.Inject lateinit var repo: NodeRepository
    companion object {
        const val NOTIFICATION_CHANNEL_ID = "vpn_status"
        const val NOTIFICATION_ID = 1001
        const val ACTION_DISCONNECT = "com.vpspilot.vpn.DISCONNECT"
        val tunFd = MutableStateFlow<Int?>(null)
        val failure = MutableStateFlow<String?>(null)
        val activeId = MutableStateFlow<Long?>(null)
    }
    private var profileName = "VPS Pilot"
    private var tun: ParcelFileDescriptor? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var task: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_DISCONNECT) {
            task?.cancel() ?: stopSelf()
            return START_NOT_STICKY
        }
        if (task?.isCompleted == false) return START_NOT_STICKY
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(uiText("正在建立 VPN", "Starting VPN")))
        failure.value = null
        val id = intent.getLongExtra("nodeId", -1)
        activeId.value = id
        val prefs = getSharedPreferences("vpn_route", 0)
        val rules = prefs.getBoolean("rules", true)
        val mode = com.vpspilot.core.model.DirectAppPolicy.mode(rules, isLockdownEnabled,
            prefs.getBoolean(com.vpspilot.core.model.DirectAppPolicy.SPLIT_DNS, com.vpspilot.core.model.DirectAppPolicy.DEFAULT_SPLIT_DNS))
        task = scope.launch {
            try {
                val node = requireNotNull(repo.getNode(id))
                check(VpnService.prepare(this@VpsPilotVpnService) == null)
                profileName = node.name.replace('\n', ' ').trim().take(80).ifBlank { "VPS Pilot" }
                val builder = Builder().setSession(profileName).setMtu(1400)
                    .addAddress("10.10.0.2", 32).addRoute("0.0.0.0", 0)
                    .addAddress("fd00:1::2", 128).addRoute("::", 0)
                    .addDnsServer("1.1.1.1").addDnsServer("8.8.8.8")
                    .setMetered(false) // inherit the cost of the underlying network
                    .addDisallowedApplication(packageName)
                val direct = com.vpspilot.core.model.DirectAppPolicy.select(
                    rules, isLockdownEnabled,
                    prefs.getStringSet(com.vpspilot.core.model.DirectAppPolicy.KEY, emptySet()).orEmpty(), packageName
                )
                for (pkg in direct) {
                    try {
                        builder.addDisallowedApplication(pkg)
                    } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                        // An uninstalled app must not prevent VPN startup.
                    }
                }
                val descriptor = checkNotNull(builder.establish())
                tun = descriptor
                tunFd.value = descriptor.fd
                if (!engine.start(node, repo.credentialResolver(), mode)) {
                    failure.value = (engine.state.value as? com.vpspilot.core.model.VpnState.Error)?.message ?: uiText("内核未启动", "Core did not start")
                    return@launch
                }
                updateNotification(if (rules) uiText("系统 VPN 已启动 · 规则代理", "VPN active · Rules") else uiText("系统 VPN 已启动 · 全局代理", "VPN active · Global"))
                engine.awaitTermination()
                failure.value = uiText("内核已停止", "Core stopped")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure.value = uiText("VPN 建立失败（${e.javaClass.simpleName}）", "VPN failed (${e.javaClass.simpleName})")
            } finally {
                withContext(NonCancellable) {
                    runCatching { engine.stop() }
                    tunFd.value = null
                    runCatching { tun?.close() }
                    tun = null
                    activeId.value = null
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() { task?.cancel() ?: stopSelf() }
    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                uiText("VPN 状态", "VPN status"),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = uiText("显示 VPN 连接状态", "VPN connection status")
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, NOTIFICATION_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        // 点通知打开 App
        val contentIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(
                this, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        // 通知栏断开按钮（需求要求）
        val disconnectIntent = PendingIntent.getService(
            this, 1,
            Intent(this, VpsPilotVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return builder
            .setContentTitle(profileName)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .apply {
                if (Build.VERSION.SDK_INT >= 31) {
                    setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                }
            }
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(contentIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                uiText("断开", "Disconnect"),
                disconnectIntent
            )
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }
}
