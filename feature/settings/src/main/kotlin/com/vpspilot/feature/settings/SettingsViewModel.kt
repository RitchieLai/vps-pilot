package com.vpspilot.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.datastore.AppSettings
import com.vpspilot.core.datastore.SettingsRepository
import com.vpspilot.core.design.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 设置页 ViewModel。
 *
 * 读写 DataStore，让设置项真正生效。
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> =
        repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    /** 当前主题（由 settings.themeMode 派生，随设置变化自动更新） */
    val themeMode: StateFlow<ThemeMode> = settings
        .map { ThemeMode.fromKey(it.themeMode) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK)

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode.name) }
    }

    fun setBiometric(enabled: Boolean) {
        viewModelScope.launch { repository.setBiometricEnabled(enabled) }
    }

    fun setNotifications(enabled: Boolean) {
        viewModelScope.launch { repository.setNotificationsEnabled(enabled) }
    }

    fun setLanguage(lang: String) {
        viewModelScope.launch {
            repository.setLanguage(lang)
            // 同步应用到系统（AppCompatDelegate 支持返回 SYSTEM 时清除覆盖）
            runCatching {
                val locales = when (lang) {
                    "SYSTEM" -> androidx.core.os.LocaleListCompat.getEmptyLocaleList()
                    "zh-CN" -> androidx.core.os.LocaleListCompat.forLanguageTags("zh-CN")
                    "en" -> androidx.core.os.LocaleListCompat.forLanguageTags("en")
                    else -> androidx.core.os.LocaleListCompat.getEmptyLocaleList()
                }
                androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(locales)
            }
        }
    }

    fun setMonitorInterval(minutes: Int) {
        viewModelScope.launch { repository.setMonitorInterval(minutes) }
    }

    fun setCpuThreshold(percent: Int) {
        viewModelScope.launch { repository.setCpuAlertThreshold(percent) }
    }

    fun setMemoryThreshold(percent: Int) {
        viewModelScope.launch { repository.setMemoryAlertThreshold(percent) }
    }

    fun setDiskThreshold(percent: Int) {
        viewModelScope.launch { repository.setDiskAlertThreshold(percent) }
    }

    fun setRetentionDays(days: Int) {
        viewModelScope.launch { repository.setRetentionDays(days) }
    }

    fun setPrivacyMode(enabled: Boolean) {
        viewModelScope.launch { repository.setPrivacyMode(enabled) }
    }
}
