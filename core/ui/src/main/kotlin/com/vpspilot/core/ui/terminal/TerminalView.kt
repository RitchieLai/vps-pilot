package com.vpspilot.core.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 终端配色（ANSI 256 色近似）。
 *
 * 深色背景，前 16 色用标准 xterm 配色，
 * 16-231 是 6×6×6 立方体，232-255 是灰度渐变。
 */
object TerminalColors {

    val background = Color(0xFF0D1117)
    val foreground = Color(0xFFE6EDF3)

    /** 16 个标准色 */
    private val base16 = arrayOf(
        Color(0xFF000000), Color(0xFFCD3131), Color(0xFF0DBC79), Color(0xFFE5E510),
        Color(0xFF2472C8), Color(0xFFBC3FBC), Color(0xFF11A8CD), Color(0xFFE5E5E5),
        Color(0xFF666666), Color(0xFFF14C4C), Color(0xFF23D18B), Color(0xFFF5F543),
        Color(0xFF3B8EEA), Color(0xFFD670D6), Color(0xFF29B8DB), Color(0xFFFFFFFF)
    )

    /**
     * 把 ANSI 色号转成 Compose Color。
     *
     * @param idx -1 表示默认色
     */
    fun colorOf(idx: Int): Color? {
        if (idx < 0) return null
        return when {
            idx < 16 -> base16[idx]
            idx < 232 -> {
                // 6×6×6 色立方体
                val n = idx - 16
                val r = n / 36
                val g = (n % 36) / 6
                val b = n % 6
                fun level(v: Int) = if (v == 0) 0 else 55 + v * 40
                Color(level(r), level(g), level(b))
            }
            idx < 256 -> {
                // 灰度
                val v = 8 + (idx - 232) * 10
                Color(v, v, v)
            }
            else -> null
        }
    }
}

/**
 * 终端渲染组件。
 *
 * 把 [TerminalBuffer] 渲染成可显示的文本。
 *
 * 实现要点：
 * - 每行构建 AnnotatedString，逐字符套 SpanStyle（颜色/粗体/下划线）
 * - 等宽字体
 * - 光标位置用背景色高亮
 */
@Composable
fun TerminalView(
    buffer: TerminalBuffer,
    modifier: Modifier = Modifier,
    fontSize: Int = 12
) {
    // buffer 是可变状态，用版本号触发重绘由调用方控制
    val lines = buffer.visibleLines()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(TerminalColors.background)
            .padding(8.dp)
    ) {
        BasicText(
            text = buildTerminalText(
                lines = lines,
                cursorRow = buffer.cursorRow,
                cursorCol = buffer.cursorCol
            ),
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = fontSize.sp,
                lineHeight = (fontSize + 3).sp,
                color = TerminalColors.foreground
            )
        )
    }
}

/**
 * 把字符网格构建成 AnnotatedString。
 *
 * 逐行拼接，同一属性连续段合并减少 Span 数量。
 */
fun buildTerminalText(
    lines: List<List<TerminalBuffer.Cell>>,
    cursorRow: Int,
    cursorCol: Int
): AnnotatedString = buildAnnotatedString {

    lines.forEachIndexed { r, row ->
        // 找最后一个非空字符的位置，避免把整行空白都渲染
        val lastNonBlank = row.indexOfLast { it.ch != ' ' }
        val effectiveLen = if (r == cursorRow) maxOf(lastNonBlank, cursorCol) + 1
        else lastNonBlank + 1

        if (effectiveLen <= 0) {
            if (r < lines.size - 1) append("\n")
            return@forEachIndexed
        }

        var c = 0
        while (c < effectiveLen.coerceAtMost(row.size)) {
            val cell = row[c]

            // 光标位置：用一个反色块表示
            if (r == cursorRow && c == cursorCol) {
                withStyle(
                    SpanStyle(
                        background = TerminalColors.foreground,
                        color = TerminalColors.background
                    )
                ) { append(' ') }
                c++
                continue
            }

            val style = cellStyle(cell)
            withStyle(style) { append(cell.ch) }
            c++
        }

        if (r < lines.size - 1) append("\n")
    }
}

/**
 * 单个单元格的 SpanStyle。
 */
private fun cellStyle(cell: TerminalBuffer.Cell): SpanStyle {
    val fg = TerminalColors.colorOf(cell.fg) ?: TerminalColors.foreground
    val bg = TerminalColors.colorOf(cell.bg) ?: Color.Transparent

    val finalFg = if (cell.inverse) bg.takeIf { it != Color.Transparent } ?: fg else fg
    val finalBg = if (cell.inverse) fg else bg

    return SpanStyle(
        color = finalFg,
        background = finalBg,
        fontWeight = if (cell.bold) FontWeight.Bold else null,
        textDecoration = if (cell.underline) TextDecoration.Underline else null
    )
}
