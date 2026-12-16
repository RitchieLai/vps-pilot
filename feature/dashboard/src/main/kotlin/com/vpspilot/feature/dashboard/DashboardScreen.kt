package com.vpspilot.feature.dashboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.VpsPilotTheme
import com.vpspilot.core.ui.component.EmptyState
import com.vpspilot.feature.dashboard.R

/**
 * Dashboard 首页看板。
 *
 * 当前阶段：空状态展示。
 * 实际指标采集将在阶段 3 接入 SSH 数据后实现。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dashboard_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            EmptyState(
                title = stringResource(R.string.dashboard_empty_title),
                description = stringResource(R.string.dashboard_empty_desc)
            )
        }
    }
}

@Preview(name = "Dashboard - Dark", showBackground = true)
@Composable
private fun DashboardScreenPreview() {
    VpsPilotTheme(themeMode = com.vpspilot.core.design.theme.ThemeMode.DARK) {
        DashboardScreen()
    }
}

@Preview(name = "Dashboard - Light", showBackground = true)
@Composable
private fun DashboardScreenLightPreview() {
    VpsPilotTheme(themeMode = com.vpspilot.core.design.theme.ThemeMode.LIGHT) {
        DashboardScreen()
    }
}
