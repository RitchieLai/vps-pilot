package com.vpspilot

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * 应用入口。
 *
 * 标注 [HiltAndroidApp] 后，Hilt 会生成应用级依赖容器。
 */
@HiltAndroidApp
class VpsPilotApplication : Application() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        com.vpspilot.core.model.AppLanguage.english = base.resources.configuration.locales[0].language == "en"
        if (BuildConfig.DEBUG) StartupReport.install(this)
    }
}
