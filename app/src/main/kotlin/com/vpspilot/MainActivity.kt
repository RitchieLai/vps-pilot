package com.vpspilot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.vpspilot.core.design.theme.ThemeMode
import com.vpspilot.core.design.theme.VpsPilotTheme
import com.vpspilot.ui.VpsPilotMainScreen
import dagger.hilt.android.AndroidEntryPoint

/**
 * 唯一 Activity。
 *
 * 采用单 Activity + Compose Navigation 架构，
 * 避免 Fragment 带来的状态管理复杂度。
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            // 主题模式暂用跟随系统；阶段 1 接入 DataStore 后改为读取用户偏好
            VpsPilotTheme(themeMode = ThemeMode.SYSTEM) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    VpsPilotMainScreen()
                }
            }
        }
    }
}
