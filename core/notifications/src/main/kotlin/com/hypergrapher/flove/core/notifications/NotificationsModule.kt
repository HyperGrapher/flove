package com.hypergrapher.flove.core.notifications

import com.hypergrapher.flove.core.data.SignOutHook
import com.hypergrapher.flove.core.data.WidgetPlacementListener
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class NotificationsModule {
    @Binds
    @IntoSet
    abstract fun bindPushSignOut(hook: PushTokenSignOutHook): SignOutHook

    @Binds
    abstract fun bindTokenStatus(registrar: PushTokenRegistrar): PushTokenStatus

    @Binds
    abstract fun bindTokenRetry(retry: WorkManagerPushTokenRetry): PushTokenRetry

    @Binds
    @IntoSet
    abstract fun bindWidgetsChanged(listener: PushTokenWidgetsChanged): WidgetPlacementListener
}
