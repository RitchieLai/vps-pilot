package com.vpspilot.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.ui.graphics.vector.ImageVector
import com.vpspilot.R

/**
 * 底部导航的五个目的地。
 *
 * 使用字符串资源 id 而非硬编码文本，满足国际化要求。
 */
enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Outlined.Dashboard),
    SERVERS("servers", R.string.nav_servers, Icons.Outlined.Dns),
    VPN("vpn", R.string.nav_vpn, Icons.Outlined.Shield),
    NETTEST("nettest", R.string.nav_nettest, Icons.Outlined.NetworkCheck),
    SETTINGS("settings", R.string.nav_settings, Icons.Outlined.Settings)
}
