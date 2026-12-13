package com.vpspilot.data.db.di

import android.content.Context
import androidx.room.Room
import com.vpspilot.data.db.VpsPilotDatabase
import com.vpspilot.data.db.dao.IpHistoryDao
import com.vpspilot.data.db.dao.NodeDao
import com.vpspilot.data.db.dao.ServerDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 数据库依赖注入。
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context
    ): VpsPilotDatabase =
        Room.databaseBuilder(
            context,
            VpsPilotDatabase::class.java,
            VpsPilotDatabase.DB_NAME
        )
            // 迁移策略：待结构变更时在此追加 .addMigrations(MIGRATION_1_2)
            // 严禁 fallbackToDestructiveMigration
            .build()

    @Provides
    fun provideServerDao(db: VpsPilotDatabase): ServerDao = db.serverDao()

    @Provides
    fun provideNodeDao(db: VpsPilotDatabase): NodeDao = db.nodeDao()

    @Provides
    fun provideIpHistoryDao(db: VpsPilotDatabase): IpHistoryDao = db.ipHistoryDao()
}
