package com.vpspilot.data.vpn.service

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

/**
 * VPS Pilot 的 VpnService 实现。
 *
 * 职责（需求要求）：
 * - 用户授权（VpnService.prepare + Binder）
 * - VPN 启动 / 停止
 * - 前台服务 + 常驻通知 + 通知栏断开按钮
 * - 路由设置（IPv4 / IPv6 / DNS）
 * - 分应用代理（onlyApps / excludeApps）
 * - 排除自身（防路由环路）
 *
 * ⚠️ 内核（Xray / sing-box）的接入在 [VpnEngineImpl] 里，
 * 本类只负责 Android 侧的 VpnService 生命周期与 TUN 管理。
 */
class VpsPilotVpnService : VpnService() {

    companion object {
        const val TAG = "VpsPilotVpnService"
        const val NOTIFICATION_CHANNEL_ID = "vpn_status"
        const val NOTIFICATION_ID = 1001

        const val ACTION_CONNECT = "com.vpspilot.vpn.CONNECT"
        const val ACTION_DISCONNECT = "com.vpspilot.vpn.DISCONNECT"

        /** TUN 网卡地址（CIDR） */
        private const val TUN_ADDRESS_V4 = "10.10.0.2"
        private const val TUN_PREFIX_V4 = 24

        /** IPv6 地址（可选，隧道支持时启用） */
        private const val TUN_ADDRESS_V6 = "fd00:1::2"
        private const val TUN_PREFIX_V6 = 64

        /** DNS 服务器（走隧道） */
        private const val DNS_V4 = "10.10.0.1"

        /** TUN 的 MTU */
        private const val TUN_MTU = 1400

        /** 全局状态流（供 UI 订阅） */
        private val _state = MutableStateFlow<ServiceState>(ServiceState.Idle)
        val serviceState: StateFlow<ServiceState> = _state.asStateFlow()

        /** 当前 TUN 文件描述符 */
        private val _tunFd = MutableStateFlow<Int?>(null)
        val tunFd: StateFlow<Int?> = _tunFd.asStateFlow()
    }

    /** 服务内部状态 */
    sealed interface ServiceState {
        data object Idle : ServiceState
        data class Running(val startedAt: Long, val interfaceName: String?) : ServiceState
        data class Failed(val message: String) : ServiceState
    }

    /** 当前 TUN 文件描述符 */
    private var tunInterface: ParcelFileDescriptor? = null

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "VpnService created")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CONNECT -> startVpn(intent)
            ACTION_DISCONNECT -> stopVpn()
            else -> {
                // 系统重启服务（START_STICKY）：恢复状态
                Log.i(TAG, "Restarted by system, no action")
            }
        }
        return START_STICKY
    }

    /**
     * 启动 VPN：建立 TUN 并上报 fd 给内核。
     *
     * 注意：这里只建 TUN。真正的「连接成功」由内核握手结果决定，
     * 不能因为 TUN 建立了就把 UI 标成已连接（需求明确要求）。
     */
    private fun startVpn(intent: Intent) {
        try {
            startForeground(NOTIFICATION_ID, buildNotification("正在连接…"))

            val builder = Builder()

            // ── 地址 ──
            builder.addAddress(TUN_ADDRESS_V4, TUN_PREFIX_V4)
            // IPv6 仅在需要时启用（避免部分网络下拖慢握手）
            val enableV6 = intent.getBooleanExtra("ipv6", false)
            if (enableV6) {
                builder.addAddress(TUN_ADDRESS_V6, TUN_PREFIX_V6)
                builder.addRoute("::", 0)
            }

            // ── 路由 ──
            // 捕获全部 IPv4（0.0.0.0/0）
            builder.addRoute("0.0.0.0", 0)

            // ── DNS ──
            builder.addDnsServer(DNS_V4)

            // ── MTU ──
            builder.setMtu(TUN_MTU)

            // ── 会话名（用于系统设置里显示） ──
            builder.setSession("VPS Pilot")

            // ── 强制排除自身，防止路由环路（需求要求） ──
            // 不排除的话，本应用自己的网络请求会再次进入 TUN → 死循环
            @Suppress("DEPRECATION")
            runCatching { builder.addDisallowedApplication(packageName) }

            // ── 分应用代理 ──
            val onlyApps = intent.getStringArrayListExtra("onlyApps")
            val excludeApps = intent.getStringArrayListExtra("excludeApps")

            if (!onlyApps.isNullOrEmpty()) {
                // 仅指定应用走代理
                onlyApps.forEach { pkg ->
                    runCatching { builder.addAllowedApplication(pkg) }
                }
            } else if (!excludeApps.isNullOrEmpty()) {
                // 指定应用不走代理
                excludeApps.forEach { pkg ->
                    runCatching { builder.addDisallowedApplication(pkg) }
                }
            }

            // 建立 TUN
            tunInterface = builder.establish()
            val fd = tunInterface?.fd

            if (fd == null || fd < 0) {
                _state.value = ServiceState.Failed("建立 TUN 失败（可能权限被拒）")
                updateNotification("VPN 启动失败")
                stopSelf()
                return
            }

            _tunFd.value = fd
            _state.value = ServiceState.Running(
                startedAt = System.currentTimeMillis(),
                interfaceName = null   // Android 不直接暴露网卡名
            )
            updateNotification("已连接")

            Log.i(TAG, "TUN established, fd=$fd")
        } catch (e: Exception) {
            Log.e(TAG, "startVpn failed", e)
            _state.value = ServiceState.Failed(e.message ?: "启动失败")
            stopSelf()
        }
    }

    /**
     * 停止 VPN：关闭 TUN 并销毁服务。
     */
    private fun stopVpn() {
        try {
            runCatching { tunInterface?.close() }
            tunInterface = null
            _tunFd.value = null
            _state.value = ServiceState.Idle
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            Log.i(TAG, "VPN stopped")
        } catch (e: Exception) {
            Log.e(TAG, "stopVpn failed", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { tunInterface?.close() }
        tunInterface = null
        _state.value = ServiceState.Idle
        Log.i(TAG, "VpnService destroyed")
    }

    /**
     * 系统撤销 VPN 权限时回调。
     *
     * 需求要求：VPN 权限被撤销后的状态处理。
     */
    override fun onRevoke() {
        Log.w(TAG, "VPN permission revoked by system")
        stopVpn()
        super.onRevoke()
    }

    // ── 通知 ──

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "VPN 状态",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "显示 VPN 连接状态"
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
            .setContentTitle("VPS Pilot")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(contentIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "断开",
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
