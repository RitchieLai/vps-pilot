package com.vpspilot.core.design.theme

import androidx.compose.ui.graphics.Color

/**
 * VPS Pilot 配色方案。
 *
 * 设计原则：
 * - 深色为默认（运维场景夜间使用为主）
 * - 语义色保持高对比度，确保状态一眼可辨
 * - 色彩参考 Material Design 3 的 tonal palette 思路
 */

// ---- 品牌主色 ----
val BrandBlue = Color(0xFF4A9EFF)
val BrandBlueDark = Color(0xFF1A6FD4)
val BrandCyan = Color(0xFF39D2E3)

// ---- 语义色（状态指示）----
/** 正常 / 在线 / 低负载 */
val StatusGood = Color(0xFF3FB950)
/** 警告 / 中等负载 */
val StatusWarn = Color(0xFFD29922)
/** 危险 / 离线 / 高负载 */
val StatusBad = Color(0xFFF85149)
/** 中性 / 未知 */
val StatusNeutral = Color(0xFF8B949E)

// ---- 深色主题 ----
val DarkBackground = Color(0xFF0D1117)
val DarkSurface = Color(0xFF161B22)
val DarkSurfaceVariant = Color(0xFF1C2128)
val DarkOutline = Color(0xFF30363D)

val DarkTextPrimary = Color(0xFFE6EDF3)
val DarkTextSecondary = Color(0xFF9BA7B4)
val DarkTextTertiary = Color(0xFF8892A0)

// ---- 浅色主题 ----
val LightBackground = Color(0xFFF6F8FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF0F3F6)
val LightOutline = Color(0xFFD0D7DE)

val LightTextPrimary = Color(0xFF1F2328)
val LightTextSecondary = Color(0xFF59636E)
val LightTextTertiary = Color(0xFF818B98)

/**
 * 根据百分比返回语义色。
 *
 * @param percent 0..100 的使用率
 * @param warnAt 超过此值显示警告色，默认 70
 * @param badAt 超过此值显示危险色，默认 90
 */
fun usageColor(percent: Float, warnAt: Float = 70f, badAt: Float = 90f): Color = when {
    percent >= badAt -> StatusBad
    percent >= warnAt -> StatusWarn
    else -> StatusGood
}
