package com.vpspilot.data.db.alert

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 告警通知发送器。
 *
 * 审计发现：AlertEvaluator 有判定逻辑，但**从未真正发出通知**。
 * 这里补上 NotificationManager 接线。
 */
@Singleton
class AlertNotifier @Inject constructor(
    @ApplicationContext private val context: Context
) {

    companion object {
        const val CHANNEL_ID = "vps_pilot_alerts"
        private const val NOTIFICATION_ID_BASE = 2000
    }

    private val notificationManager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VPS 告警",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "服务器状态、资源使用率、VPN 连接异常告警"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * 发送一条告警通知。
     *
     * 需求要求：支持告警冷却、恢复通知、夜间免打扰。
     * 冷却与免打扰由调用方（AlertEvaluator / QuietHoursChecker）判定后再调用本方法。
     *
     * @param type 告警类型
     * @param message 消息正文
     */
    fun notify(type: AlertType, message: String) {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }

        val notification = builder
            .setContentTitle(type.displayName)
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setAutoCancel(true)
            .build()

        runCatching {
            notificationManager.notify(NOTIFICATION_ID_BASE + type.ordinal, notification)
        }
    }

    /** 取消某类告警通知（恢复时调用） */
    fun cancel(type: AlertType) {
        runCatching {
            notificationManager.cancel(NOTIFICATION_ID_BASE + type.ordinal)
        }
    }
}
