package com.vpspilot.data.vpn.di

import android.content.Context
import com.vpspilot.core.model.VpnEngine
import com.vpspilot.data.vpn.XrayVpnEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/**
 * VPN 模块的依赖注入绑定。
 */
@Module
@InstallIn(SingletonComponent::class)
object VpnModule {

    /**
     * 提供 Xray 引擎。
     *
     * 配置目录放在应用私有目录下（不对外暴露）。
     */
    @Provides
    @Singleton
    fun provideVpnEngine(
        @ApplicationContext context: Context
    ): VpnEngine {
        val dir = File(context.filesDir, "vpn").apply { mkdirs() }
        val domains by lazy {
            context.assets.open("gfw.txt").bufferedReader().use { it.readLines() }
        }
        return XrayVpnEngine(dir, context.applicationContext) { domains }
    }
}
