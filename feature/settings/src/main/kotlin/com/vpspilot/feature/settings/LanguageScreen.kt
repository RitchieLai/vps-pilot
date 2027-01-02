package com.vpspilot.feature.settings

import com.vpspilot.core.model.uiText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.ui.component.VpsCard

/**
 * 语言设置页。
 *
 * 语言选项：跟随系统 / 简体中文 / English
 */
@Composable
fun LanguageScreen(
    modifier: Modifier = Modifier,
    current: String = "SYSTEM",
    onSelect: (String) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val options = listOf(
        "SYSTEM" to uiText("跟随系统", "System default"),
        "zh-CN" to "简体中文",
        "en" to "English"
    )

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = uiText("语言", "Language"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onBack) { Text(uiText("返回", "Back")) }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                VpsCard(contentPadding = PaddingValues(Spacing.md)) {
                    Column {
                        options.forEach { (key, label) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(key) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = current == key,
                                    onClick = { onSelect(key) }
                                )
                                Column(modifier = Modifier.padding(start = 8.dp)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
