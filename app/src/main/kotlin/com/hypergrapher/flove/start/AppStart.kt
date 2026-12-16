package com.hypergrapher.flove.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.BuildConfig
import com.hypergrapher.flove.core.data.AuthRepository
import com.hypergrapher.flove.core.data.RealtimeManager
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.FloveBackendConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Where the app starts (docs/design/01-architecture.md §5). Pairing and onboarding routes arrive with M04. */
sealed interface AppStartState {
    /** Reading the stored session: the splash stays on screen. */
    data object Loading : AppStartState

    data class NotConfigured(
        val missing: List<String>,
    ) : AppStartState

    data object SignedOut : AppStartState

    data class SignedIn(
        val userId: String,
    ) : AppStartState
}

fun routeFor(
    config: FloveBackendConfig,
    session: SessionState,
    passwordResetInProgress: Boolean = false,
): AppStartState =
    when {
        !config.isConfigured -> AppStartState.NotConfigured(config.missing)

        session is SessionState.Unknown -> AppStartState.Loading

        session is SessionState.SignedOut -> AppStartState.SignedOut

        // A verified recovery code signs the user in, but they still have to choose a new password.
        session is SessionState.SignedIn && passwordResetInProgress -> AppStartState.SignedOut

        session is SessionState.SignedIn -> AppStartState.SignedIn(session.userId)

        else -> AppStartState.Loading
    }

@HiltViewModel
class AppStartViewModel
    @Inject
    constructor(
        config: FloveBackendConfig,
        session: SessionRepository,
        auth: AuthRepository,
        realtime: RealtimeManager,
    ) : ViewModel() {
        val state: StateFlow<AppStartState> =
            combine(session.state, auth.passwordResetInProgress) { sessionState, reset ->
                routeFor(config, sessionState, reset)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, routeFor(config, SessionState.Unknown))

        init {
            // Not in Application.onCreate: cold start stays fast. The manager only opens a channel when
            // signed in, paired and in the foreground, so starting it unconfigured is harmless.
            if (config.isConfigured) realtime.start()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
object AppConfigModule {
    @Provides
    @Singleton
    fun provideBackendConfig(): FloveBackendConfig =
        FloveBackendConfig(
            url = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
        )
}
