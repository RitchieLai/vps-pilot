package com.vpspilot

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.vpspilot.feature.settings.SettingsViewModel
import com.vpspilot.core.design.theme.VpsPilotTheme
import com.vpspilot.ui.VpsPilotMainScreen
import dagger.hilt.android.AndroidEntryPoint

/**
 * 唯一 Activity。
 *
 * 采用单 Activity + Compose Navigation 架构。
 *
 * 继承 AppCompatActivity 以使用 AppCompatDelegate.setApplicationLocales()
 * 实现应用内语言切换（不依赖系统语言设置）。
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.vpspilot.core.model.AppLanguage.english = resources.configuration.locales[0].language == "en"
        if (BuildConfig.DEBUG && StartupReport.showPrevious(this)) return
        enableEdgeToEdge()

        setContent {
            VpsPilotApp()
        }
    }
}

/**
 * 应用根 Composable。
 */
@Composable
private fun VpsPilotApp() {
    val settings: SettingsViewModel = hiltViewModel()
    val mode = settings.themeMode.collectAsStateWithLifecycle()
    VpsPilotTheme(themeMode = mode.value, dynamicColor = false) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            // 各页面通过 hiltViewModel() 获取真实 ViewModel
            VpsPilotMainScreen()
        }
    }
}
