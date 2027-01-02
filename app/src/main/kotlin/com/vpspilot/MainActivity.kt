package com.vpspilot

import android.os.Bundle
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.*
import com.vpspilot.core.model.uiText
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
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

    @javax.inject.Inject lateinit var preferences: com.vpspilot.core.datastore.SettingsRepository
    @javax.inject.Inject lateinit var servers: com.vpspilot.data.db.dao.ServerDao
    @javax.inject.Inject lateinit var keys: com.vpspilot.data.ssh.security.HostKeyStore
    private var prompt: CancellationSignal? = null
    private var unlocked by mutableStateOf(false)
    private var stoppedAt: Long? = null
    private var protection by mutableStateOf<Boolean?>(null)

    override fun onStop() {
        stoppedAt = SystemClock.elapsedRealtime()
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        if (stoppedAt?.let { SystemClock.elapsedRealtime() - it >= 30_000L } == true) {
            unlocked = false
            prompt?.cancel()
            prompt = null
        }
        stoppedAt = null
    }

    override fun onDestroy() {
        prompt?.cancel()
        prompt = null
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    internal fun verify(action: () -> Unit) {
        if (prompt != null) return
        val signal = CancellationSignal()
        prompt = signal
        try {
            val builder = BiometricPrompt.Builder(this).setTitle(uiText("验证身份 · VPS Pilot", "Verify identity · VPS Pilot"))
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                builder.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            } else builder.setDeviceCredentialAllowed(true)
            builder.build().authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (prompt !== signal || signal.isCanceled || isDestroyed) return
                    prompt = null
                    action()
                }
                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    if (prompt !== signal || isDestroyed) return
                    prompt = null
                    android.widget.Toast.makeText(this@MainActivity, message, android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        } catch (_: Exception) {
            prompt = null
            android.widget.Toast.makeText(this, uiText("请先设置系统锁屏或指纹", "Set up a screen lock or fingerprint first"), android.widget.Toast.LENGTH_LONG).show()
        }
    }

    internal fun changeProtection(enabled: Boolean) {
        verify {
            lifecycleScope.launch {
                try {
                    unlocked = true
                    preferences.setBiometricEnabled(enabled)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    android.widget.Toast.makeText(this@MainActivity, uiText("保存失败", "Could not save"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.vpspilot.core.model.AppLanguage.english = resources.configuration.locales[0].language == "en"
        if (BuildConfig.DEBUG && StartupReport.showPrevious(this)) return
        enableEdgeToEdge()

        lifecycleScope.launch {
            preferences.settings.collect {
                val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
                if (it.biometricEnabled) window.addFlags(flag) else window.clearFlags(flag)
                protection = it.biometricEnabled
            }
        }
        setContent {
            val enabled = protection ?: return@setContent
            if (enabled && !unlocked) {
                LaunchedEffect(Unit) { verify { unlocked = true } }
                VpsPilotTheme {
                    Surface(Modifier.fillMaxSize()) {
                        androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                            androidx.compose.material3.Button(onClick = { verify { unlocked = true } }) {
                                androidx.compose.material3.Text(uiText("解锁 VPS Pilot", "Unlock VPS Pilot"))
                            }
                        }
                    }
                }
            } else VpsPilotApp(this@MainActivity, enabled)
        }
    }
}

/**
 * 应用根 Composable。
 */
@Composable
private fun VpsPilotApp(activity: MainActivity, lockedSetting: Boolean) {
    val settings: SettingsViewModel = hiltViewModel()
    val mode = settings.themeMode.collectAsStateWithLifecycle()
    VpsPilotTheme(themeMode = mode.value, dynamicColor = false) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            // 各页面通过 hiltViewModel() 获取真实 ViewModel
            VpsPilotMainScreen(activity = activity, lockedSetting = lockedSetting, appSettings = settings)
        }
    }
}
