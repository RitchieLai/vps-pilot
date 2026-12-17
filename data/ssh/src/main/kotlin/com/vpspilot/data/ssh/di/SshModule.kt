package com.vpspilot.data.ssh.di

import com.vpspilot.data.ssh.JschSshClient
import com.vpspilot.data.ssh.SshClient
import com.vpspilot.data.ssh.SshHostKeyVerifier
import com.vpspilot.data.ssh.security.DefaultHostKeyVerifier
import com.vpspilot.data.ssh.security.PrefsHostKeyStore
import com.vpspilot.data.ssh.security.HostKeyStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * SSH 模块的依赖注入绑定。
 */
@Module
@InstallIn(SingletonComponent::class)
object SshModule {

    /**
     * 提供 SSH 客户端。
     *
     * ⚠️ 主机密钥校验器必须是「会拒绝」的实现 ——
     * 需求明确禁止「自动接受所有主机密钥」。
     */
    @Provides
    @Singleton
    fun provideSshClient(verifier: SshHostKeyVerifier): SshClient =
        JschSshClient(verifier)

    @Provides
    @Singleton
    fun provideHostKeyStore(
        @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context
    ): HostKeyStore = PrefsHostKeyStore(context)

    @Provides
    @Singleton
    fun provideHostKeyVerifier(store: HostKeyStore): SshHostKeyVerifier =
        DefaultHostKeyVerifier(store)
}
