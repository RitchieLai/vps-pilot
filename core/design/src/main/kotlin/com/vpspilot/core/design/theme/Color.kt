package com.vpspilot.core.design.theme

import androidx.compose.ui.graphics.Color

/**
 * VPS Pilot 调色板。
 *
 * 设计定位：专业、简洁、现代、信息密度适中的运维工具。
 * 默认深色主题，背景为深灰黑，主色为科技蓝/青蓝。
 *
 * 语义约定（全应用统一）：
 * - [StatusGood]  绿色 — 正常 / 在线 / 健康
 * - [StatusWarn]  黄色 — 性能下降 / 警告
 * - [StatusBad]   红色 — 离线 / 异常 / 错误
 * - [StatusNeutral] 灰色 — 未知 / 空闲
 */

// ─────────────────────────────────────────────
// 品牌色
// ─────────────────────────────────────────────

/** 主色：科技蓝 */
val BrandBlue = Color(0xFF4A9EFF)

/** 主色深阶：用于按下态、容器背景 */
val BrandBlueDark = Color(0xFF1A6FD4)

/** 主色浅阶：浅色主题的 primary */
val BrandBlueDeep = Color(0xFF0B5CD5)

/** 辅色：青蓝，用于数据可视化强调 */
val BrandCyan = Color(0xFF39D2E3)

/** 青蓝深阶 */
val BrandCyanDark = Color(0xFF00838F)

// ─────────────────────────────────────────────
// 语义状态色
// ─────────────────────────────────────────────

/** 正常 / 在线 */
val StatusGood = Color(0xFF3FB950)
val StatusGoodDark = Color(0xFF1A7F37)

/** 警告 / 性能下降 */
val StatusWarn = Color(0xFFD29922)
val StatusWarnDark = Color(0xFF9A6700)

/** 异常 / 离线 */
val StatusBad = Color(0xFFF85149)
val StatusBadDark = Color(0xFFCF222E)

/** 未知 / 空闲 */
val StatusNeutral = Color(0xFF8B949E)

// ─────────────────────────────────────────────
// 深色主题（默认）
// ─────────────────────────────────────────────

/** 背景：深灰黑 */
val DarkBackground = Color(0xFF0D1117)

/** 卡片表面 */
val DarkSurface = Color(0xFF161B22)

/** 表面变体：输入框、次级卡片 */
val DarkSurfaceVariant = Color(0xFF1C2128)

/** 表面抬高（嵌套卡片） */
val DarkSurfaceElevated = Color(0xFF21262D)

/** 轻量边框 */
val DarkOutline = Color(0xFF30363D)

/** 边框弱化 */
val DarkOutlineVariant = Color(0xFF21262D)

val DarkTextPrimary = Color(0xFFE6EDF3)
val DarkTextSecondary = Color(0xFF9BA7B4)
val DarkTextTertiary = Color(0xFF8892A0)

// ─────────────────────────────────────────────
// 浅色主题
// ─────────────────────────────────────────────

val LightBackground = Color(0xFFF6F8FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF0F3F6)
val LightSurfaceElevated = Color(0xFFE8EDF2)
val LightOutline = Color(0xFFD0D7DE)
val LightOutlineVariant = Color(0xFFE4E9EF)

val LightTextPrimary = Color(0xFF1F2328)
val LightTextSecondary = Color(0xFF59636E)
val LightTextTertiary = Color(0xFF818B98)

// ─────────────────────────────────────────────
// 语义映射
// ─────────────────────────────────────────────

/**
 * 根据百分比使用率返回语义色。
 *
 * @param percent 0..100
 * @param warnAt 警告阈值，默认 70
 * @param badAt 危险阈值，默认 90
 */
fun usageColor(percent: Float, warnAt: Float = 70f, badAt: Float = 90f): Color = when {
    percent >= badAt -> StatusBad
    percent >= warnAt -> StatusWarn
    else -> StatusGood
}

/**
 * 根据延迟（毫秒）返回语义色。
 *
 * @param ms 延迟，null 表示未测到
 */
fun latencyColor(ms: Int?): Color = when {
    ms == null -> StatusNeutral
    ms < 200 -> StatusGood
    ms < 500 -> StatusWarn
    else -> StatusBad
}

/** 在线状态对应颜色 */
fun statusColor(online: Boolean?): Color = when (online) {
    true -> StatusGood
    false -> StatusBad
    null -> StatusNeutral
}
