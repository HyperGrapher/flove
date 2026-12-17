package com.hypergrapher.flove

import com.hypergrapher.flove.core.ui.DevToolsEntry
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

/** Declares the (possibly empty) set of dev-only entries; `feature:devtools` adds its own when it is in the build. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DevToolsModule {
    @Multibinds
    abstract fun devToolsEntries(): Set<DevToolsEntry>
}
