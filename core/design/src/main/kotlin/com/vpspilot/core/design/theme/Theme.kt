package com.vpspilot.core.design.theme

import android.app.Activity
import androidx.compose.ui.graphics.luminance
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * 主题模式。
 */
enum class ThemeMode {
    /** 跟随系统 */
    SYSTEM,

    /** 浅色 */
    LIGHT,

    /** 深色（默认） */
    DARK;

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.name == key } ?: DARK
    }
}

/**
 * 深色配色方案。
 *
 * 背景为深灰黑，主色为科技蓝，符合运维工具的长时间使用场景。
 */
private val DarkColors = darkColorScheme(
    primary = BrandBlue,
    onPrimary = Color(0xFF001D39),
    primaryContainer = BrandBlueDark,
    onPrimaryContainer = Color.White,
    secondary = BrandCyan,
    onSecondary = Color(0xFF00363D),
    secondaryContainer = BrandCyanDark,
    onSecondaryContainer = Color.White,

    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceElevated,
    surfaceContainerHighest = DarkSurfaceElevated,

    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,

    error = Color(0xFFFF8984),
    onError = Color(0xFF380007),
    errorContainer = StatusBadDark,
    onErrorContainer = Color.White
)

/**
 * 浅色配色方案。
 */
private val LightColors = lightColorScheme(
    primary = BrandBlueDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E4FF),
    onPrimaryContainer = Color(0xFF001C3A),
    secondary = BrandCyanDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB7EBED),
    onSecondaryContainer = Color(0xFF002022),

    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceElevated,
    surfaceContainerHighest = LightSurfaceElevated,

    outline = LightOutline,
    outlineVariant = LightOutlineVariant,

    error = Color(0xFFAB202C),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

/**
 * 排版规范。
 *
 * 原则：
 * - 标题用半粗体，正文常规
 * - 数值统一走等宽字体（[MonoNumber] 系列）
 * - 行高略宽松，保证信息密度适中
 */
val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp
    )
)

/**
 * 应用主题入口。
 *
 * @param themeMode 主题模式，**默认深色**（运维场景为主）
 * @param dynamicColor 是否启用系统动态颜色（Android 12+ Material You）
 * @param content 内容
 */
@Composable
fun VpsPilotTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current

    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        // 系统动态颜色：仅 Android 12+ 支持
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view)
                .apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}

/** Text and symbol colors follow the app's selected appearance, including manual overrides. */
val PilotSuccess: Color
    @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() < .5f) Color(0xFF60DE93) else Color(0xFF096332)

val PilotWarning: Color
    @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() < .5f) Color(0xFFFFC66B) else Color(0xFF804500)

@Composable
fun pilotLatency(ms: Int?): Color = when {
    ms == null -> MaterialTheme.colorScheme.onSurfaceVariant
    ms < 200 -> PilotSuccess
    ms <= 500 -> PilotWarning
    else -> MaterialTheme.colorScheme.error
}
