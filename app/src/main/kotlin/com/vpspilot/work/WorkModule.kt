package com.vpspilot.work

import com.vpspilot.data.db.work.MonitorTaskHandler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 后台任务的依赖绑定。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class WorkModule {

    @Binds
    @Singleton
    abstract fun bindMonitorTaskHandler(
        impl: DefaultMonitorTaskHandler
    ): MonitorTaskHandler
}
