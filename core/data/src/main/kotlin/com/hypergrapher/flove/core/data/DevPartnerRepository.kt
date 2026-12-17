package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.DevActionResult
import com.hypergrapher.flove.core.model.DevPartnerStatus
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.network.DevPartnerDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The test partner bot (dev builds only, docs/plan/M04a-solo-testing.md). The server refuses everybody who is not
 * on the tester allowlist, so [status] doubles as "may this account see the Test partner screen".
 */
@Singleton
class DevPartnerRepository
    @Inject
    constructor(
        private val session: SessionRepository,
        private val couples: CoupleRepository,
        private val profiles: ProfileRepository,
        private val source: DevPartnerDataSource,
    ) {
        /** Whether the signed-in account is a tester; false when signed out, offline or not allowed. */
        suspend fun isTester(): Boolean = session.state.value is SessionState.SignedIn && status() is Outcome.Success

        suspend fun status(): Outcome<DevPartnerStatus> = runCatchingFlove { source.status() }

        /** Creates the fake partner and pairs us; my couple and my partner's profile are fetched afterwards. */
        suspend fun create(): Outcome<Unit> = runCatchingFlove { source.create() }.alsoRefresh()

        /** Unpairs and deletes the fake partner; the app goes back to the pairing screen. */
        suspend fun remove(): Outcome<Unit> = runCatchingFlove { source.remove() }.alsoRefresh()

        suspend fun act(action: String): Outcome<DevActionResult> =
            runCatchingFlove { source.act(action) }.also { if (it is Outcome.Success) refreshAll() }

        suspend fun doEverything(): Outcome<List<DevActionResult>> =
            runCatchingFlove { source.doEverything() }.also { if (it is Outcome.Success) refreshAll() }

        private suspend fun <T> Outcome<T>.alsoRefresh(): Outcome<T> {
            if (this is Outcome.Success) refreshAll()
            return this
        }

        private suspend fun refreshAll() {
            profiles.refreshMe()
            couples.refresh()
        }
    }
