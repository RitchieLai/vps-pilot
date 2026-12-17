package com.vpspilot.core.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 手机扩展键盘栏。
 *
 * 需求要求：在系统软键盘上方提供可配置扩展键栏。
 * 包含 ESC、TAB、CTRL、ALT、上下左右、HOME、END、PGUP、PGDN、
 * 斜杠、管道符、连字符等。
 *
 * 交互：
 * - 点普通键 → 立即发送对应字节序列
 * - 点 CTRL/ALT → 进入修饰状态（高亮），下次输入时组合生效
 */
@Composable
fun TerminalExtraKeys(
    modifier: Modifier = Modifier,
    keys: List<TerminalKey> = TerminalKey.DEFAULT,
    ctrlActive: Boolean = false,
    altActive: Boolean = false,
    onKey: (TerminalKey) -> Unit = {},
    onToggleCtrl: () -> Unit = {},
    onToggleAlt: () -> Unit = {}
) {
    val bg = MaterialTheme.colorScheme.surface
    val keyBg = MaterialTheme.colorScheme.surfaceVariant
    val keyFg = MaterialTheme.colorScheme.onSurface
    val activeBg = MaterialTheme.colorScheme.primary
    val activeFg = MaterialTheme.colorScheme.onPrimary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(bg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        keys.forEach { key ->
            val isActive = (key.kind == TerminalKey.Kind.CTRL && ctrlActive) ||
                (key.kind == TerminalKey.Kind.ALT && altActive)

            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isActive) activeBg else keyBg)
                    .border(
                        1.dp,
                        if (isActive) activeBg
                        else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        when (key.kind) {
                            TerminalKey.Kind.CTRL -> onToggleCtrl()
                            TerminalKey.Kind.ALT -> onToggleAlt()
                            else -> onKey(key)
                        }
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = key.label,
                    color = if (isActive) activeFg else keyFg,
                    fontSize = 12.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}
