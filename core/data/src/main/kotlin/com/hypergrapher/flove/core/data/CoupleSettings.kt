package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.model.CoupleSnapshot
import com.hypergrapher.flove.core.network.CoupleSettingsPatch
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import javax.inject.Inject
import javax.inject.Singleton

/** The start date, the day start and the time zone of the couple, and what on the phone depends on them (M17). */
@Singleton
class CoupleSettings
    @Inject
    constructor(
        private val couples: CoupleRepository,
        private val questions: QuestionsRepository,
        private val calendar: CalendarRepository,
    ) {
        suspend fun save(patch: CoupleSettingsPatch): Outcome<CoupleSnapshot?> {
            val saved = couples.updateSettings(patch)
            if (saved is Outcome.Success) refreshDependents()
            return saved
        }

        /** Today's set knows when the next day starts, and the anniversary follows the start date. */
        internal suspend fun refreshDependents() {
            questions.refreshToday()
            calendar.refresh()
        }
    }

/** My partner changed the couple's settings. */
class CoupleSettingsSyncAction
    @Inject
    constructor(
        private val couples: CoupleRepository,
        private val settings: CoupleSettings,
    ) : SyncAction {
        override suspend fun refresh(coupleId: String) {
            couples.refresh()
            settings.refreshDependents()
        }

        /** The couple, the questions and the calendar catch up on their own. */
        override suspend fun catchUp(coupleId: String) = Unit
    }

/** My partner has a new name or photo, or ended the couple: `get_my_couple` answers both. */
class PartnerChangedSyncAction
    @Inject
    constructor(
        private val couples: CoupleRepository,
    ) : CoupleSyncAction {
        override suspend fun refresh(coupleId: String) {
            couples.refresh()
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class CoupleSettingsSyncModule {
    @Binds
    @IntoMap
    @StringKey("couple_settings_changed")
    abstract fun settings(impl: CoupleSettingsSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("profile_changed")
    abstract fun profile(impl: PartnerChangedSyncAction): SyncAction

    @Binds
    @IntoMap
    @StringKey("unpaired")
    abstract fun unpaired(impl: PartnerChangedSyncAction): SyncAction
}
