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
val BrandBlue = Color(0xFF69B1FF)

/** 主色深阶：用于按下态、容器背景 */
val BrandBlueDark = Color(0xFF163F72)

/** 主色浅阶：浅色主题的 primary */
val BrandBlueDeep = Color(0xFF005CC8)

/** 辅色：青蓝，用于数据可视化强调 */
val BrandCyan = Color(0xFF39D2E3)

/** 青蓝深阶 */
val BrandCyanDark = Color(0xFF006770)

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
val DarkBackground = Color(0xFF0B0B0E)

/** 卡片表面 */
val DarkSurface = Color(0xFF1C1C1E)

/** 表面变体：输入框、次级卡片 */
val DarkSurfaceVariant = Color(0xFF2C2C2E)

/** 表面抬高（嵌套卡片） */
val DarkSurfaceElevated = Color(0xFF38383A)

/** 轻量边框 */
val DarkOutline = Color(0xFF89898F)

/** 边框弱化 */
val DarkOutlineVariant = Color(0xFF414146)

val DarkTextPrimary = Color(0xFFF7F7FA)
val DarkTextSecondary = Color(0xFFBDBDC7)
val DarkTextTertiary = Color(0xFFAAAAAF)

// ─────────────────────────────────────────────
// 浅色主题
// ─────────────────────────────────────────────

val LightBackground = Color(0xFFF2F2F7)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF2F2F7)
val LightSurfaceElevated = Color(0xFFE5E5EA)
val LightOutline = Color(0xFF797980)
val LightOutlineVariant = Color(0xFFDADAE0)

val LightTextPrimary = Color(0xFF16161B)
val LightTextSecondary = Color(0xFF575760)
val LightTextTertiary = Color(0xFF686870)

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
