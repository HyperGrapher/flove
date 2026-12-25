package com.hypergrapher.flove.start

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hypergrapher.flove.BuildConfig
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.AuthRepository
import com.hypergrapher.flove.core.data.CalendarRepository
import com.hypergrapher.flove.core.data.CoupleRepository
import com.hypergrapher.flove.core.data.DeviceSettingsSync
import com.hypergrapher.flove.core.data.HumUploads
import com.hypergrapher.flove.core.data.MemoryUploads
import com.hypergrapher.flove.core.data.PairingRepository
import com.hypergrapher.flove.core.data.ProfileRepository
import com.hypergrapher.flove.core.data.QuestionsRepository
import com.hypergrapher.flove.core.data.RealtimeManager
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.data.SpotifyApp
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.model.OnboardingSteps
import com.hypergrapher.flove.core.model.Profile
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.FloveBackendConfig
import com.hypergrapher.flove.core.network.FloveErrorEvents
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Where the app starts (docs/design/01-architecture.md §5). */
sealed interface AppStartState {
    /** Reading the stored session or the profile: the splash stays on screen. */
    data object Loading : AppStartState

    data class NotConfigured(
        val missing: List<String>,
    ) : AppStartState

    data object SignedOut : AppStartState

    /** Signed in, but neither the cache nor the server could tell us who this is (offline on first start). */
    data object LoadFailed : AppStartState

    /** Profile set-up (name, photo, start date, then pairing). */
    data object Onboarding : AppStartState

    /** Set-up is done but there is no partner (yet, or any more): the pairing screen. */
    data object Pairing : AppStartState

    /** Paired: the five tabs. */
    data object Main : AppStartState
}

/** What the app knows about the signed-in person: the cache, and whether the first server check has finished. */
data class SignedInInfo(
    val profile: Profile? = null,
    val couple: CoupleSnapshot? = null,
    /** The first refresh of profile and couple has finished (successfully or not). */
    val refreshDone: Boolean = false,
    val coupleRefreshed: Boolean = false,
)

fun routeFor(
    config: FloveBackendConfig,
    session: SessionState,
    passwordResetInProgress: Boolean = false,
    info: SignedInInfo = SignedInInfo(),
): AppStartState =
    when {
        !config.isConfigured -> AppStartState.NotConfigured(config.missing)

        session is SessionState.Unknown -> AppStartState.Loading

        session is SessionState.SignedOut -> AppStartState.SignedOut

        // A verified recovery code signs the user in, but they still have to choose a new password.
        session is SessionState.SignedIn && passwordResetInProgress -> AppStartState.SignedOut

        session is SessionState.SignedIn -> routeSignedIn(info)

        else -> AppStartState.Loading
    }

/**
 * Once the five tabs are showing, a `Loading` never takes them away: going to the background never changes the route
 * (review C1). Every other change (signed out, unpaired) goes through.
 */
internal fun keepMain(
    previous: AppStartState,
    now: AppStartState,
): AppStartState = if (previous == AppStartState.Main && now == AppStartState.Loading) previous else now

/** Being paired beats everything else: a partner who joined while we were still setting up ends set-up. */
private fun routeSignedIn(info: SignedInInfo): AppStartState =
    when {
        info.profile == null -> if (info.refreshDone) AppStartState.LoadFailed else AppStartState.Loading

        info.couple != null -> AppStartState.Main

        info.profile.onboardingStep < OnboardingSteps.DONE -> AppStartState.Onboarding

        // Set-up is done, so "no couple" is only true once the server confirmed it.
        info.coupleRefreshed -> AppStartState.Pairing

        info.refreshDone -> AppStartState.LoadFailed

        else -> AppStartState.Loading
    }

// The app's start touches every repository that has to be ready on it.
@Suppress("LongParameterList")
@HiltViewModel
class AppStartViewModel
    @Inject
    constructor(
        private val config: FloveBackendConfig,
        private val session: SessionRepository,
        auth: AuthRepository,
        private val profiles: ProfileRepository,
        private val couples: CoupleRepository,
        private val pairing: PairingRepository,
        private val deviceSync: DeviceSettingsSync,
        private val questions: QuestionsRepository,
        private val clock: com.hypergrapher.flove.core.common.Clock,
        private val memoryUploads: dagger.Lazy<MemoryUploads>,
        private val humUploads: dagger.Lazy<HumUploads>,
        private val calendar: CalendarRepository,
        realtime: RealtimeManager,
    ) : ViewModel() {
        private val refresh = MutableStateFlow(RefreshProgress())
        private var refreshJob: Job? = null

        /**
         * Which account the screens belong to: "user:{id}" while signed in, "out:{n}" while signed out (n counts the
         * sign-outs). Screens keep their view models per key, so the next account starts clean (review H3).
         */
        val sessionKey: StateFlow<String> =
            session.state
                .scan(SessionKey("out", 0)) { previous, now ->
                    when (now) {
                        is SessionState.SignedIn -> {
                            SessionKey("user:${now.userId}", previous.signOuts)
                        }

                        SessionState.SignedOut -> {
                            if (previous.id.startsWith(
                                    "user:",
                                )
                            ) {
                                previous.signedOut()
                            } else {
                                previous
                            }
                        }

                        SessionState.Unknown -> {
                            previous
                        }
                    }
                }.map { it.id + if (it.id == "out") ":${it.signOuts}" else "" }
                .stateIn(viewModelScope, SharingStarted.Eagerly, "out:0")

        val state: StateFlow<AppStartState> =
            combine(
                session.state,
                auth.passwordResetInProgress,
                profiles.observeMe(),
                couples.observe(),
                refresh,
            ) { sessionState, reset, profile, couple, progress ->
                routeFor(
                    config,
                    sessionState,
                    reset,
                    SignedInInfo(profile, couple, progress.done, progress.coupleOk),
                )
            }.scan(routeFor(config, SessionState.Unknown)) { previous, now -> keepMain(previous, now) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, routeFor(config, SessionState.Unknown))

        private var notPairedRefresh: Job? = null

        init {
            // M4: any "not paired" answer means the partner ended the couple while this phone was away.
            FloveErrorEvents.onNotPaired = {
                if (notPairedRefresh?.isActive != true) notPairedRefresh = viewModelScope.launch { couples.refresh() }
            }
            // Not in Application.onCreate: cold start stays fast. The manager only opens a channel when
            // signed in, paired and in the foreground, so starting it unconfigured is harmless.
            if (config.isConfigured) realtime.start()
            viewModelScope.launch {
                session.state.collect { sessionState ->
                    refresh.value = RefreshProgress()
                    if (sessionState is SessionState.SignedIn) refreshNow()
                }
            }
            viewModelScope.launch {
                // A tapped invite link is only for people without a partner.
                state.collect {
                    if (it == AppStartState.Main) {
                        pairing.forgetInviteCode()
                        // Photos of a memory whose upload ended for good are queued again (review M11 M1).
                        launch { runCatching { memoryUploads.get().recover() } }
                        launch { runCatching { humUploads.get().recover() } }
                    }
                }
            }
        }

        /** Asks the server who I am and whether I am paired; the cache answers meanwhile. */
        fun refreshNow() {
            // An older refresh must never finish last and overwrite a newer one (review L14).
            refreshJob?.cancel()
            refreshJob =
                viewModelScope.launch {
                    refresh.value = RefreshProgress()
                    val profile = async { profiles.refreshMe() }
                    val couple = async { couples.refresh() }
                    val coupleOk = couple.await() is Outcome.Success
                    profile.await()
                    refresh.value = RefreshProgress(done = true, coupleOk = coupleOk)
                    syncDeviceSettings()
                }
        }

        /** The app came to the foreground: the phone's language or time zone may have changed meanwhile (H1). */
        fun onAppStart() {
            viewModelScope.launch {
                if (session.state.value is SessionState.SignedIn && refresh.value.done) {
                    syncDeviceSettings()
                    questions.refreshIfDayEnded(clock)
                    // H2 (review M13): a "together" event may have ended while the app was away.
                    if (state.value == AppStartState.Main) calendar.refreshOnForeground()
                }
            }
        }

        /** Tells the server this phone's language and time zone; when it changed, today's questions follow. */
        private suspend fun syncDeviceSettings() {
            val changed = (deviceSync.sync() as? Outcome.Success)?.value == true
            if (changed) {
                couples.refresh()
                questions.refreshToday()
            }
        }

        fun signOut() {
            viewModelScope.launch { session.signOut() }
        }

        override fun onCleared() {
            FloveErrorEvents.onNotPaired = null
        }

        /** An `flove://invite/{code}` link was tapped: keep the code until the person can use it. */
        fun onInviteLink(code: String) {
            viewModelScope.launch { pairing.rememberInviteCode(code) }
        }
    }

private data class SessionKey(
    val id: String,
    val signOuts: Int,
) {
    fun signedOut() = SessionKey("out", signOuts + 1)
}

private data class RefreshProgress(
    val done: Boolean = false,
    val coupleOk: Boolean = false,
)

@Module
@InstallIn(SingletonComponent::class)
object AppConfigModule {
    @Provides
    @Singleton
    fun provideBackendConfig(): FloveBackendConfig =
        FloveBackendConfig(
            url = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            googleWebClientId = if (BuildConfig.GOOGLE_SIGN_IN_ENABLED) BuildConfig.GOOGLE_WEB_CLIENT_ID else "",
        )

    @Provides
    @Singleton
    fun provideSpotifyApp(): SpotifyApp = SpotifyApp(BuildConfig.SPOTIFY_CLIENT_ID, BuildConfig.SPOTIFY_REDIRECT)
}
