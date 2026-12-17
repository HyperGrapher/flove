package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.PremiumState
import com.hypergrapher.flove.core.model.premiumState
import com.hypergrapher.flove.core.network.PremiumDataSource
import com.hypergrapher.flove.core.network.runCatchingFlove
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Premium for my couple (docs/design/07-premium.md). The entitlement is the couple row in Room, which the realtime
 * `couples` UPDATE and the `premium_changed` event keep fresh; the server stays the only judge of every premium rule.
 */
@Singleton
class PremiumRepository
    @Inject
    constructor(
        private val couples: CoupleRepository,
        private val source: PremiumDataSource,
        private val devPartner: DevPartnerRepository,
        private val clock: Clock,
    ) {
        /** Free while unpaired. Expiry of a Play subscription shows at the next couple refresh (start, realtime). */
        val state: Flow<PremiumState> =
            couples
                .observe()
                .map { snapshot -> snapshot?.couple?.premiumState(clock.now()) ?: PremiumState.Free }
                .distinctUntilChanged()

        /** Whether this account may use the test premium switch (the server answers; false when offline). */
        suspend fun canUseTestPremium(): Boolean = devPartner.isTester()

        /** Tester accounts only; the partner's app hears about it through `premium_changed`. */
        suspend fun setTestPremium(enabled: Boolean): Outcome<PremiumSource> {
            val result = runCatchingFlove { source.setTestPremium(enabled) }
            FloveLog.i("premium", "set_test_premium $enabled -> ${if (result is Outcome.Success) "ok" else "failed"}")
            if (result is Outcome.Success) couples.refresh()
            return result
        }
    }

/** `premium_changed` (from `set_test_premium`, later from Play): refetch the couple row so the app reads the new state. */
class PremiumSyncAction
    @Inject
    constructor(
        private val couples: CoupleRepository,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            couples.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class PremiumSyncModule {
    @Binds
    @IntoMap
    @StringKey("premium_changed")
    abstract fun premiumChanged(impl: PremiumSyncAction): SyncAction
}
