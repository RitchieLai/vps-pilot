package com.vpspilot.data.db.di

import com.vpspilot.core.model.NodeRepository
import com.vpspilot.core.model.ServerRepository
import com.vpspilot.data.db.repo.RoomNodeRepository
import com.vpspilot.data.db.repo.RoomServerRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 仓库实现绑定。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindServerRepository(impl: RoomServerRepository): ServerRepository

    @Binds
    @Singleton
    abstract fun bindNodeRepository(impl: RoomNodeRepository): NodeRepository

    @Binds
    @Singleton
    abstract fun bindMonitorTaskHandler(
        impl: com.vpspilot.data.db.work.DefaultMonitorTaskHandler
    ): com.vpspilot.data.db.work.MonitorTaskHandler
}
