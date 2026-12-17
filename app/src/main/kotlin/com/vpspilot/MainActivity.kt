package com.vpspilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vpspilot.core.design.theme.ThemeMode
import com.vpspilot.core.design.theme.VpsPilotTheme
import com.vpspilot.ui.DebugDemoDataProvider
import com.vpspilot.ui.ReleaseDemoDataProvider
import com.vpspilot.ui.VpsPilotMainScreen
import dagger.hilt.android.AndroidEntryPoint

/**
 * 唯一 Activity。
 *
 * 采用单 Activity + Compose Navigation 架构。
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            VpsPilotApp()
        }
    }
}

/**
 * 应用根 Composable。
 *
 * 阶段一：Debug 构建注入演示数据以展示完整 UI；
 * Release 构建不注入任何演示数据（走空状态）。
 */
@Composable
private fun VpsPilotApp() {
    VpsPilotTheme(themeMode = ThemeMode.DARK) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            // 仅 Debug 构建注入演示数据；Release 走空状态
            val demoProvider = if (BuildConfig.DEBUG) DebugDemoDataProvider
            else ReleaseDemoDataProvider
            VpsPilotMainScreen(demo = demoProvider)
        }
    }
}
