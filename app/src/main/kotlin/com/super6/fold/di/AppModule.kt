package com.super6.fold.di

import android.content.Context
import com.super6.fold.BuildConfig
import com.super6.fold.core.data.parser.OneUiCapabilityProber
import com.super6.fold.core.data.repository.RollbackRepository
import com.super6.fold.core.data.repository.SnapshotStore
import com.super6.fold.core.shizuku.PrivilegeState
import com.super6.fold.core.shizuku.ReplaySystemBridge
import com.super6.fold.core.shizuku.ShizukuSystemBridge
import com.super6.fold.core.shizuku.SystemBridge
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideSystemBridge(@ApplicationContext context: Context): SystemBridge {
        val shizukuBridge = ShizukuSystemBridge(
            context = context,
            appVersionCode = BuildConfig.VERSION_CODE,
            debuggable = BuildConfig.DEBUG,
        )
        // In debug builds when Shizuku is not installed (e.g. emulator), fall back to ReplaySystemBridge
        // so all Fold 6 screens, parsers, and rollback flows can be tested immediately.
        return if (BuildConfig.DEBUG && shizukuBridge.privilegeState.value == PrivilegeState.ShizukuNotInstalled) {
            ReplaySystemBridge()
        } else {
            shizukuBridge
        }
    }

    @Provides
    @Singleton
    fun provideCapabilityProber(bridge: SystemBridge): OneUiCapabilityProber =
        OneUiCapabilityProber(bridge)

    @Provides
    @Singleton
    fun provideRollbackRepository(
        bridge: SystemBridge,
        store: SnapshotStore,
    ): RollbackRepository = RollbackRepository(bridge, store)
}
