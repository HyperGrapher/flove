package com.hypergrapher.flove.feature.feed

import com.hypergrapher.flove.core.data.FeedFiltersRepository
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.feed.FeedChip
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedRange
import com.hypergrapher.flove.core.testing.FakeUserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FeedFiltersRepositoryTest {
    @Test
    fun savedFiltersComeBackOnTheNextRead() =
        runBlocking {
            val prefs = FakeUserPreferences()
            val repo = FeedFiltersRepository(prefs)
            val saved =
                FeedFilters(
                    chip = FeedChip.NeedsYou,
                    includeMine = true,
                    activities = setOf(ActivityType.Question),
                    range = FeedRange.ThisWeek,
                )

            repo.save(saved)

            assertEquals(saved, repo.filters.first())
        }

    @Test
    fun filtersSurviveANewRepositoryOnTheSamePreferences() =
        runBlocking {
            val prefs = FakeUserPreferences()
            FeedFiltersRepository(prefs).save(FeedFilters(chip = FeedChip.Unread))

            assertEquals(FeedChip.Unread, FeedFiltersRepository(prefs).filters.first().chip)
        }

    @Test
    fun clearingFiltersStoresTheDefaults() =
        runBlocking {
            val prefs = FakeUserPreferences()
            val repo = FeedFiltersRepository(prefs)
            repo.save(FeedFilters(chip = FeedChip.NeedsYou, includeMine = true))

            repo.save(FeedFilters())

            val stored = repo.filters.first()
            assertEquals(FeedFilters(), stored)
            assertFalse(stored.isActive)
        }
}
