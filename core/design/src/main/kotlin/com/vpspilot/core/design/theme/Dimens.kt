package com.vpspilot.core.design.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 尺寸与间距设计令牌。
 *
 * 统一使用 4dp 基准栅格，避免魔法数字散落在各处。
 */
object Spacing {
    /** 2dp — 极小间隙（图标与文字） */
    val xs = 2.dp

    /** 4dp — 极小 */
    val sm = 4.dp

    /** 8dp — 小 */
    val md = 8.dp

    /** 12dp — 中 */
    val lg = 12.dp

    /** 16dp — 页面水平边距 */
    val xl = 16.dp

    /** 20dp — 卡片内边距 */
    val xxl = 20.dp

    /** 24dp — 区块间距 */
    val section = 24.dp

    /** 32dp — 大区块间距 */
    val large = 32.dp
}

/**
 * 圆角规范。
 *
 * 设计原则：圆角卡片 + 轻量边框，避免过度装饰。
 */
object Corners {
    /** 8dp — 小元素（标签、chip） */
    val small = 8.dp

    /** 12dp — 控件（按钮、输入框） */
    val medium = 12.dp

    /** 18dp — 卡片 */
    val card = 18.dp

    /** 24dp — 大容器 / FAB */
    val large = 24.dp

    /** 全圆角（按钮胶囊） */
    val pill = 999.dp
}

/**
 * Material 3 形状系统。
 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(Corners.small),
    small = RoundedCornerShape(Corners.small),
    medium = RoundedCornerShape(Corners.medium),
    large = RoundedCornerShape(Corners.card),
    extraLarge = RoundedCornerShape(Corners.large)
)

/**
 * 等宽数字样式。
 *
 * 用于所有数值指标（CPU%、延迟、流量、时长），
 * 保证数字宽度一致、不跳动，提升可读性。
 */
val MonoNumber = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 20.sp,
    lineHeight = 24.sp
)

/** 大号等宽数字（KPI 主数值） */
val MonoNumberLarge = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.SemiBold,
    fontSize = 28.sp,
    lineHeight = 32.sp
)

/** 小号等宽数字（次要指标） */
val MonoNumberSmall = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 18.sp
)

/**
 * 等宽数字（表格对齐用），右对齐。
 */
val MonoNumberTable = MonoNumberSmall.copy(textAlign = TextAlign.End)
