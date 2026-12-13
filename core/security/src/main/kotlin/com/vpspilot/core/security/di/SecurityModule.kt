package com.vpspilot.core.security.di

import com.vpspilot.core.security.CredentialStore
import com.vpspilot.core.security.keystore.KeystoreCredentialStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 安全模块依赖绑定。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SecurityModule {

    /**
     * 将 [CredentialStore] 接口绑定到 Keystore 实现。
     *
     * 测试时可通过 @TestInstallIn 替换为内存实现。
     */
    @Binds
    @Singleton
    abstract fun bindCredentialStore(
        impl: KeystoreCredentialStore
    ): CredentialStore
}
