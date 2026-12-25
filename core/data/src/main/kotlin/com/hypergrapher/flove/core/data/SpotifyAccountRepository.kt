package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.datastore.SpotifyAsk
import com.hypergrapher.flove.core.datastore.UserPreferences
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.model.music.AccountProblem
import com.hypergrapher.flove.core.model.music.CommonSongs
import com.hypergrapher.flove.core.model.music.Listening
import com.hypergrapher.flove.core.model.music.MusicAccount
import com.hypergrapher.flove.core.model.music.RecentSong
import com.hypergrapher.flove.core.model.music.SpotifyPart
import com.hypergrapher.flove.core.network.AccountAnswer
import com.hypergrapher.flove.core.network.AccountState
import com.hypergrapher.flove.core.network.MusicAccountDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/** Spotify's page came back, or a switch is on its way. */
data class AccountWork(
    val busy: Boolean = false,
    /** What is being switched; null for "Connect Spotify again". */
    val part: SpotifyPart? = null,
    /** Which way the switch goes. */
    val on: Boolean = true,
    val problem: AccountProblem? = null,
)

/**
 * My Spotify account at Flove's server (docs/design/14-music.md 7): signing in through the browser, my switches, and
 * what Spotify says in our names. Nothing somebody listened to is stored on the phone, and none of it is logged.
 */
@Singleton
@Suppress("TooManyFunctions") // one per thing a person can do with the account
class SpotifyAccountRepository
    @Inject
    constructor(
        private val source: MusicAccountDataSource,
        private val songs: SongsRepository,
        private val app: SpotifyApp,
        private val preferences: UserPreferences,
        private val session: SessionRepository,
        private val device: DeviceSettings,
        secrets: SecretSongs,
        private val clock: Clock,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val redirect = "${app.redirect.substringBefore("://")}://$HOST"

        /** The server has the part switched on, and this build knows Flove's name at Spotify. */
        val available: Flow<Boolean> = songs.parts.map { app.configured && PART in it }.distinctUntilChanged()

        private val accountState = MutableStateFlow<MusicAccount?>(null)

        /** Null until the server was asked. */
        val account: StateFlow<MusicAccount?> = accountState.asStateFlow()

        private val workState = MutableStateFlow(AccountWork())
        val work: StateFlow<AccountWork> = workState.asStateFlow()

        private val commonState = MutableStateFlow<CommonSongs?>(null)

        /** Songs we both play; null until they are known. */
        val common: StateFlow<CommonSongs?> = commonState.asStateFlow()

        init {
            scope.launch {
                session.state
                    .map { (it as? SessionState.SignedIn)?.userId }
                    .distinctUntilChanged()
                    .collect {
                        accountState.value = null
                        commonState.value = null
                        workState.value = AccountWork()
                    }
            }
        }

        /**
         * What my partner listens to. Spotify is only asked while somebody looks at this: Home does while it is
         * visible, so nothing runs in the background.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        val partnerNow: StateFlow<Listening?> =
            combine(available, accountState) { on, account -> on && account?.partnerShowsNow == true }
                .distinctUntilChanged()
                .flatMapLatest { on -> if (on) looking(mine = false) else flowOf(null) }
                // a song one of us is guessing right now is not named
                .combine(secrets.refs) { now, hidden -> now?.takeIf { it.song.ref !in hidden } }
                .stateIn(scope, SharingStarted.WhileSubscribed(), null)

        /** What I listen to on any device, for as long as somebody collects it. */
        @OptIn(ExperimentalCoroutinesApi::class)
        val myNow: Flow<Listening?> =
            combine(available, accountState) { on, account -> on && account?.may(SpotifyPart.Now) == true }
                .distinctUntilChanged()
                .flatMapLatest { on -> if (on) looking(mine = true) else flowOf(null) }

        /** One look every 30 seconds. Without an answer the last one stays; it ends by its own length. */
        private fun looking(mine: Boolean): Flow<Listening?> =
            flow {
                while (true) {
                    val answer = (runCatchingFlove { source.now(mine) } as? Outcome.Success)?.value
                    if (answer != null && answer.state != AccountState.Unavailable) emit(answer.value)
                    delay(LOOK_MS)
                }
            }

        suspend fun refresh(): Outcome<Unit> {
            if (songs.parts.value.isEmpty()) songs.refreshParts()
            if (!available.first()) return Outcome.Success(Unit)
            return take(runCatchingFlove { source.account() })
        }

        private fun take(answer: Outcome<MusicAccount>): Outcome<Unit> =
            when (answer) {
                is Outcome.Failure -> {
                    Outcome.Failure(answer.error)
                }

                is Outcome.Success -> {
                    val before = accountState.value
                    accountState.value = answer.value
                    val shared = answer.value.shareTaste && answer.value.partnerSharesTaste
                    val was = before?.shareTaste == true && before.partnerSharesTaste
                    if (shared != was) commonState.value = null
                    Outcome.Success(Unit)
                }
            }

        /**
         * Where the browser has to go for [part], or for what was allowed before when it is null. Spotify is asked for
         * everything in use together, so a new yes never takes an old one back.
         */
        suspend fun signInPage(part: SpotifyPart?): String {
            val ask = SpotifyAsk(random(STATE_BYTES), random(VERIFIER_BYTES), part?.name, clock.now().toEpochMilli())
            preferences.setSpotifyAsk(ask)
            workState.value = AccountWork()
            val known = accountState.value?.scopes.orEmpty()
            val scopes = (known + part?.scopes.orEmpty()).ifEmpty { SpotifyPart.Now.scopes.toSet() }
            val hash = MessageDigest.getInstance("SHA-256").digest(ask.verifier.toByteArray(Charsets.US_ASCII))
            val query =
                listOf(
                    "client_id" to app.clientId,
                    "response_type" to "code",
                    "redirect_uri" to redirect,
                    "state" to ask.state,
                    "scope" to scopes.sorted().joinToString(" "),
                    "code_challenge_method" to "S256",
                    "code_challenge" to encode(hash),
                )
            return "$PAGE?" + query.joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, "UTF-8")}" }
        }

        /**
         * The browser is back with a [code] or an [error]. Any app could open that address, so only the answer to the
         * question this phone asked in the last minutes counts, and only once.
         */
        fun answer(
            state: String?,
            code: String?,
            error: String?,
        ) = scope.launch { onAnswer(state, code, error) }

        private suspend fun onAnswer(
            state: String?,
            code: String?,
            error: String?,
        ) {
            val ask = preferences.spotifyAsk.first()
            if (ask == null || ask.state != state) return
            preferences.setSpotifyAsk(null)
            if (clock.now().toEpochMilli() - ask.atMs > ASK_LASTS.toMillis()) return
            val part = SpotifyPart.entries.firstOrNull { it.name == ask.part }
            if (code == null) {
                val problem = if (error == "access_denied") AccountProblem.SaidNo else AccountProblem.Failed
                workState.value = AccountWork(part = part, problem = problem)
                return
            }
            working(part) {
                // the process may have started for this answer, with the session still on its way
                withTimeoutOrNull(SESSION_WAIT_MS) { session.state.first { it is SessionState.SignedIn } }
                val answer = runCatchingFlove { source.connect(code, ask.verifier, redirect) }
                problemOf(answer) ?: refresh().problem() ?: part?.let { switch(it, on = true) }
            }
        }

        /** True when the browser is not needed for it. */
        fun canTurnOn(part: SpotifyPart): Boolean = account.value?.let { it.may(part) } == true

        suspend fun turn(
            part: SpotifyPart,
            on: Boolean,
        ) = working(part, on) { switch(part, on) }

        private suspend fun switch(
            part: SpotifyPart,
            on: Boolean,
        ): AccountProblem? =
            when (part) {
                SpotifyPart.Now -> take(runCatchingFlove { source.setSharing(now = on) }).problem()
                SpotifyPart.Recent -> take(runCatchingFlove { source.setSharing(recent = on) }).problem()
                SpotifyPart.Taste -> take(runCatchingFlove { source.setSharing(taste = on) }).problem()
                SpotifyPart.Playlist -> createPlaylist()
            }

        private suspend fun createPlaylist(): AccountProblem? {
            val answer = runCatchingFlove { source.createPlaylist(german = device.language == "de") }
            return problemOf(answer).also { refresh() }
        }

        /** Flove's server forgets the account; the playlist stays in Spotify. */
        suspend fun disconnect() =
            working(null) {
                runCatchingFlove { source.disconnect() }.problem() ?: refresh().problem()
            }

        fun clearProblem() = workState.update { it.copy(problem = null) }

        private suspend fun working(
            part: SpotifyPart?,
            on: Boolean = true,
            what: suspend () -> AccountProblem?,
        ) {
            if (workState.value.busy) return
            workState.value = AccountWork(busy = true, part = part, on = on)
            workState.value = AccountWork(part = part, problem = what())
        }

        /** My last plays; null when they are switched off or can't be had. */
        suspend fun recent(): List<RecentSong>? {
            if (!available.first() || account.value?.showRecent != true) return null
            return value(runCatchingFlove { source.recent() })
        }

        suspend fun refreshCommon() {
            val now = account.value
            val both = now?.shareTaste == true && now.partnerSharesTaste
            if (!both || !available.first()) return
            value(runCatchingFlove { source.common() })?.let { commonState.value = it }
        }

        private fun <T> value(answer: Outcome<AccountAnswer<T>>): T? =
            (answer as? Outcome.Success)?.value?.takeIf { it.state == AccountState.Ok }?.value

        private fun Outcome<*>.problem(): AccountProblem? =
            (this as? Outcome.Failure)?.let {
                if (it.error is FloveError.Network) AccountProblem.Offline else AccountProblem.Failed
            }

        private fun problemOf(answer: Outcome<AccountState>): AccountProblem? =
            when (answer) {
                is Outcome.Failure -> {
                    answer.problem()
                }

                is Outcome.Success -> {
                    when (answer.value) {
                        AccountState.Ok -> null
                        AccountState.Again -> AccountProblem.Again
                        AccountState.NotListed -> AccountProblem.NotListed
                        else -> AccountProblem.Failed
                    }
                }
            }

        companion object {
            /** What the server calls this part of the music. */
            const val PART = "spotify_account"

            /** `flove-spotify://account`; the kit of the player answers at another host of the same scheme. */
            const val HOST = "account"
            private const val PAGE = "https://accounts.spotify.com/authorize"
            private const val LOOK_MS = 30_000L
            private const val SESSION_WAIT_MS = 10_000L
            private const val STATE_BYTES = 16
            private const val VERIFIER_BYTES = 48
            private val ASK_LASTS = Duration.ofMinutes(15)

            private fun random(bytes: Int) = encode(ByteArray(bytes).also { SecureRandom().nextBytes(it) })

            private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }
    }
