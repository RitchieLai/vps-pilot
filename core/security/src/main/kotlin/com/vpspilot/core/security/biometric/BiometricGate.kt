package com.vpspilot.core.security.biometric

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * 生物识别可用性。
 */
enum class BiometricAvailability {
    /** 可用（指纹/面容已录入） */
    AVAILABLE,

    /** 设备硬件支持但没有录入生物特征 */
    NONE_ENROLLED,

    /** 设备不支持或系统版本过低 */
    UNSUPPORTED,

    /** 未设置锁屏（生物识别依赖安全锁屏） */
    NO_DEVICE_CREDENTIAL;

    val canUse: Boolean get() = this == AVAILABLE
}

/**
 * 生物识别认证结果。
 */
sealed interface BiometricResult {
    data object Success : BiometricResult
    data object Cancelled : BiometricResult
    data object Failed : BiometricResult

    /** 用户选择回退到设备密码 */
    data object FallbackRequested : BiometricResult

    data class Error(val message: String) : BiometricResult
}

/**
 * 生物识别门禁。
 *
 * 用于保护敏感页面（凭据查看、二维码导出、配置备份）。
 *
 * 使用方式：
 * ```kotlin
 * val result = gate.authenticate(activity, title = "验证身份", subtitle = "查看 SSH 凭据")
 * if (result is BiometricResult.Success) { ... }
 * ```
 */
@Singleton
class BiometricGate @Inject constructor(
    @ApplicationContext private val context: Context
) {

    /**
     * 检查生物识别可用性。
     *
     * 使用 BIOMETRIC_STRONG | DEVICE_CREDENTIAL 组合：
     * - 优先生物识别
     * - 未录入时可回退到锁屏密码
     */
    fun availability(): BiometricAvailability {
        // 先用仅生物识别检查是否真的录入了指纹/面容
        val biometricOnly = BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        )

        return when (biometricOnly) {
            BiometricManager.BIOMETRIC_SUCCESS ->
                BiometricAvailability.AVAILABLE

            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                // 检查是否有设备凭据可回退
                val withCredential = BiometricManager.from(context).canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                if (withCredential == BiometricManager.BIOMETRIC_SUCCESS) {
                    BiometricAvailability.NO_DEVICE_CREDENTIAL
                } else {
                    BiometricAvailability.NONE_ENROLLED
                }
            }

            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED ->
                BiometricAvailability.UNSUPPORTED

            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED ->
                BiometricAvailability.UNSUPPORTED

            else -> BiometricAvailability.UNSUPPORTED
        }
    }

    /**
     * 发起生物识别认证。
     *
     * 必须在主线程调用，且 [activity] 需为 AppCompat/FragmentActivity 子类。
     *
     * @param activity 宿主 Activity
     * @param title 对话框标题
     * @param subtitle 说明文字
     * @param allowDeviceCredential 生物识别不可用时是否允许回退到锁屏密码
     */
    suspend fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        allowDeviceCredential: Boolean = true
    ): BiometricResult {
        val availability = availability()
        if (availability == BiometricAvailability.UNSUPPORTED) {
            return BiometricResult.Error("此设备不支持生物识别")
        }

        val authenticators = if (allowDeviceCredential) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }

        val canAuth = BiometricManager.from(context).canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            return BiometricResult.Error(
                when (canAuth) {
                    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "尚未录入指纹或面容"
                    BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "设备无生物识别硬件"
                    BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "生物识别硬件暂时不可用"
                    else -> "生物识别不可用"
                }
            )
        }

        return suspendCancellableCoroutine { continuation ->
            val executor = ContextCompat.getMainExecutor(context)

            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult
                    ) {
                        if (continuation.isActive) continuation.resume(BiometricResult.Success)
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence
                    ) {
                        if (!continuation.isActive) return
                        val mapped = when (errorCode) {
                            BiometricPrompt.ERROR_USER_CANCELED,
                            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                            BiometricPrompt.ERROR_CANCELED ->
                                BiometricResult.Cancelled

                            BiometricPrompt.ERROR_LOCKOUT,
                            BiometricPrompt.ERROR_LOCKOUT_PERMANENT ->
                                BiometricResult.Error("尝试次数过多，请稍后再试")

                            else -> BiometricResult.Error(errString.toString())
                        }
                        continuation.resume(mapped)
                    }

                    override fun onAuthenticationFailed() {
                        // 单次识别失败（如手指未对准），系统会自动重试，
                        // 此处不结束协程，等待后续 success 或 error
                    }
                }
            )

            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(authenticators)
                .build()

            continuation.invokeOnCancellation { prompt.cancelAuthentication() }

            try {
                prompt.authenticate(info)
            } catch (e: Exception) {
                if (continuation.isActive) {
                    continuation.resume(
                        BiometricResult.Error("无法启动认证: ${e.javaClass.simpleName}")
                    )
                }
            }
        }
    }
}
