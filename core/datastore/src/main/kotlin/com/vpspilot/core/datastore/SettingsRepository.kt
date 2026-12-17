package com.vpspilot.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 应用设置项。
 *
 * 仅存放**非敏感**配置。任何凭据必须走 [com.vpspilot.core.security.CredentialStore]。
 */
data class AppSettings(
    /** 主题：SYSTEM / LIGHT / DARK */
    val themeMode: String = "SYSTEM",

    /** 语言：SYSTEM / ZH / EN */
    val language: String = "SYSTEM",

    /** 监控采样间隔（分钟），最低 1 */
    val monitorIntervalMinutes: Int = 5,

    /** 是否启用生物识别保护敏感页面 */
    val biometricEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,

    /** 服务器离线告警阈值（连续失败次数） */
    val offlineThreshold: Int = 3,

    /** CPU 告警阈值（百分比） */
    val cpuAlertThreshold: Int = 90,

    /** 内存告警阈值（百分比） */
    val memoryAlertThreshold: Int = 90,

    /** 磁盘告警阈值（百分比） */
    val diskAlertThreshold: Int = 85,

    /** 测速默认目标 URL */
    val defaultTestTarget: String = "https://www.gstatic.com/generate_204",

    /** 测速重复次数 */
    val testRepeatCount: Int = 5,

    /** 历史数据保留天数 */
    val retentionDays: Int = 30,

    /** 是否在界面上隐藏 IP 与节点认证信息（截图/分享场景） */
    val privacyMode: Boolean = false
)

/**
 * 基于 Preferences DataStore 的设置存储。
 *
 * DataStore 相比 SharedPreferences 的优势：
 * - 异步、事务性、无 ANR 风险
 * - 类型安全
 * - 支持 Flow 响应式读取
 */
@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private companion object {
        val KEY_THEME = stringPreferencesKey("theme_mode")
        val KEY_LANGUAGE = stringPreferencesKey("language")
        val KEY_MONITOR_INTERVAL = intPreferencesKey("monitor_interval_min")
        val KEY_BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val KEY_OFFLINE_THRESHOLD = intPreferencesKey("offline_threshold")
        val KEY_CPU_ALERT = intPreferencesKey("cpu_alert_threshold")
        val KEY_MEM_ALERT = intPreferencesKey("memory_alert_threshold")
        val KEY_DISK_ALERT = intPreferencesKey("disk_alert_threshold")
        val KEY_TEST_TARGET = stringPreferencesKey("default_test_target")
        val KEY_TEST_REPEAT = intPreferencesKey("test_repeat_count")
        val KEY_RETENTION = intPreferencesKey("retention_days")
        val KEY_PRIVACY = booleanPreferencesKey("privacy_mode")

        val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
            name = "vpspilot_settings"
        )
    }

    private val dataStore = context.dataStore

    /**
     * 设置项的响应式数据流。
     * UI 层通过 collect 此 Flow 即可自动响应设置变化。
     */
    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME] ?: "SYSTEM",
            language = prefs[KEY_LANGUAGE] ?: "SYSTEM",
            monitorIntervalMinutes = (prefs[KEY_MONITOR_INTERVAL] ?: 5).coerceIn(1, 60),
            biometricEnabled = prefs[KEY_BIOMETRIC] ?: false,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: true,
            offlineThreshold = (prefs[KEY_OFFLINE_THRESHOLD] ?: 3).coerceIn(1, 10),
            cpuAlertThreshold = (prefs[KEY_CPU_ALERT] ?: 90).coerceIn(50, 100),
            memoryAlertThreshold = (prefs[KEY_MEM_ALERT] ?: 90).coerceIn(50, 100),
            diskAlertThreshold = (prefs[KEY_DISK_ALERT] ?: 85).coerceIn(50, 100),
            defaultTestTarget = prefs[KEY_TEST_TARGET]
                ?: "https://www.gstatic.com/generate_204",
            testRepeatCount = (prefs[KEY_TEST_REPEAT] ?: 5).coerceIn(1, 20),
            retentionDays = (prefs[KEY_RETENTION] ?: 30).coerceIn(7, 365),
            privacyMode = prefs[KEY_PRIVACY] ?: false
        )
    }

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { it[KEY_THEME] = mode }
    }

    suspend fun setLanguage(lang: String) {
        dataStore.edit { it[KEY_LANGUAGE] = lang }
    }

    suspend fun setMonitorInterval(minutes: Int) {
        dataStore.edit { it[KEY_MONITOR_INTERVAL] = minutes.coerceIn(1, 60) }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_NOTIFICATIONS] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_BIOMETRIC] = enabled }
    }

    suspend fun setOfflineThreshold(count: Int) {
        dataStore.edit { it[KEY_OFFLINE_THRESHOLD] = count.coerceIn(1, 10) }
    }

    suspend fun setCpuAlertThreshold(percent: Int) {
        dataStore.edit { it[KEY_CPU_ALERT] = percent.coerceIn(50, 100) }
    }

    suspend fun setMemoryAlertThreshold(percent: Int) {
        dataStore.edit { it[KEY_MEM_ALERT] = percent.coerceIn(50, 100) }
    }

    suspend fun setDiskAlertThreshold(percent: Int) {
        dataStore.edit { it[KEY_DISK_ALERT] = percent.coerceIn(50, 100) }
    }

    suspend fun setDefaultTestTarget(url: String) {
        dataStore.edit { it[KEY_TEST_TARGET] = url }
    }

    suspend fun setTestRepeatCount(count: Int) {
        dataStore.edit { it[KEY_TEST_REPEAT] = count.coerceIn(1, 20) }
    }

    suspend fun setRetentionDays(days: Int) {
        dataStore.edit { it[KEY_RETENTION] = days.coerceIn(7, 365) }
    }

    suspend fun setPrivacyMode(enabled: Boolean) {
        dataStore.edit { it[KEY_PRIVACY] = enabled }
    }
}
