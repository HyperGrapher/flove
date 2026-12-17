package com.hypergrapher.flove.core.data

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Qualifier
import javax.inject.Singleton

/** Lives as long as the process; for work that must outlive any screen (session state, realtime). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** Whether the app is in the foreground (any activity started). The realtime channel only runs then. */
interface ForegroundState {
    val isForeground: Flow<Boolean>
}

@Singleton
class ProcessForegroundState
    @javax.inject.Inject
    constructor() : ForegroundState {
        private val state = MutableStateFlow(false)
        override val isForeground: StateFlow<Boolean> = state

        init {
            // Observers must be added on the main thread; the first injection happens there (MainActivity).
            ProcessLifecycleOwner.get().lifecycle.addObserver(
                object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) {
                        state.value = true
                    }

                    override fun onStop(owner: LifecycleOwner) {
                        state.value = false
                    }
                },
            )
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindingsModule {
    @Binds
    abstract fun localCache(impl: RoomLocalCache): LocalCache

    @Binds
    abstract fun avatarPhotos(impl: AvatarUploads): AvatarPhotos

    @Binds
    abstract fun foreground(impl: ProcessForegroundState): ForegroundState

    companion object {
        @Provides
        @Singleton
        @ApplicationScope
        fun applicationScope(): CoroutineScope =
            CoroutineScope(
                SupervisorJob() + Dispatchers.Default +
                    // L21: a stray failure in background work is logged (class name only), never kills the app
                    kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
                        android.util.Log.w("Flove", "background failure: ${e.javaClass.simpleName}")
                    },
            )
    }
}

@Module
@InstallIn(SingletonComponent::class)
object WorkModule {
    @Provides
    fun workManager(
        @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
    ): androidx.work.WorkManager = androidx.work.WorkManager.getInstance(context)

    @Provides
    @Singleton
    fun clock(): com.hypergrapher.flove.core.common.Clock = com.hypergrapher.flove.core.common.SystemClock
}
