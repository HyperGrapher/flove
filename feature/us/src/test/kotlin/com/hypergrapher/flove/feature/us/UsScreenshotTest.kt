package com.hypergrapher.flove.feature.us

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.music.Song
import com.hypergrapher.flove.core.model.music.SongRef
import com.hypergrapher.flove.core.model.music.SongService
import com.hypergrapher.flove.core.model.rituals.Appreciation
import com.hypergrapher.flove.core.model.streak.CoupleStats
import com.hypergrapher.flove.core.model.streak.StreakDay
import com.hypergrapher.flove.core.model.streak.StreakDayStatus
import com.hypergrapher.flove.core.model.streak.StreakState
import com.hypergrapher.flove.core.model.streak.StreakToday
import com.hypergrapher.flove.core.testing.ExtrasFixtures
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.ui.songs.LocalSongBook
import com.hypergrapher.flove.core.ui.songs.SongBook
import com.hypergrapher.flove.feature.music.OurSongsCardContent
import com.hypergrapher.flove.feature.music.OurSongsUi
import com.hypergrapher.flove.feature.music.SongPeople
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class UsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    /** A fixed couple day, so the week strip and "since" read the same whenever the test runs. */
    private val today = LocalDate.of(2026, 12, 20)

    /** Seven couple days, oldest first; a null status is an open day (only today may be open). */
    private fun streak(
        current: Int,
        statuses: List<StreakDayStatus?>,
        freezesLeft: Int,
        freezesMax: Int,
        meDone: Boolean = false,
        partnerDone: Boolean = false,
    ) = StreakState(
        current = current,
        longest = maxOf(current, 18),
        freezesLeft = freezesLeft,
        freezesMax = freezesMax,
        days = statuses.mapIndexed { i, status -> StreakDay(today.minusDays(6L - i), status) },
        today = StreakToday(today, meDone = meDone, partnerDone = partnerDone, done = false),
    )

    private val counts =
        CoupleStats(
            questionsRevealed = 34,
            answersCompared = 28,
            answersMatched = 19,
            daysRatedTogether = 12,
            notesInJar = 9,
        )

    private val note =
        Appreciation(
            id = "n1",
            fromUser = "partner",
            toUser = "me",
            body = "Thank you for the long walk home and for the tea.",
            day = today.minusDays(1),
            heartedAt = null,
            createdAt = Instant.parse("2026-12-19T20:00:00Z"),
        )

    private fun us(
        streak: StreakState?,
        stats: CoupleStats? = counts,
        latestNote: Appreciation? = null,
        premium: Boolean = false,
    ) = UsUiState(
        myId = "me",
        myName = "Ada",
        partnerName = "Deniz",
        togetherSince = LocalDate.of(2025, 10, 30),
        daysTogether = 416,
        today = today,
        streak = streak,
        stats = stats,
        latestNote = latestNote,
        premium = premium,
    )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: UsUiState,
        end: Boolean = false,
    ) = rule.captureScreen(name, device, locale, scrollToEnd = end) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { UsContent(state) }
    }

    /** A new couple: nothing counted yet, one freeze for the week. */
    private val fresh =
        us(
            streak(0, List(6) { StreakDayStatus.Missed } + null, freezesLeft = 1, freezesMax = 1),
            stats = CoupleStats(0, 0, 0, 0, 0),
        )

    /** An active streak: one day kept with a freeze, no freezes left for the free plan. */
    private val active =
        us(
            streak(
                18,
                listOf(
                    StreakDayStatus.Done,
                    StreakDayStatus.Frozen,
                    StreakDayStatus.Done,
                    StreakDayStatus.Done,
                    StreakDayStatus.Done,
                    StreakDayStatus.Done,
                    null,
                ),
                freezesLeft = 0,
                freezesMax = 1,
                meDone = true,
            ),
            latestNote = note,
        )

    /** Premium: two freezes a week, one of them still left. */
    private val premium =
        us(
            streak(
                18,
                listOf(
                    StreakDayStatus.Done,
                    StreakDayStatus.Frozen,
                    StreakDayStatus.Done,
                    StreakDayStatus.Done,
                    StreakDayStatus.Done,
                    StreakDayStatus.Done,
                    null,
                ),
                freezesLeft = 1,
                freezesMax = 2,
                meDone = true,
            ),
            latestNote = note,
            premium = true,
        )

    // review design polish L5
    @Test fun theStreakCardSaysThatItIsTheSharedStreak() {
        rule.setContent { FloveTheme { UsContent(active) } }
        rule.onNodeWithContentDescription("Shared streak").assertExists()
    }

    @Test fun fresh_modern_en() = shoot("Us_Fresh", FloveDevice.Modern, FloveLocale.En, fresh)

    @Test fun fresh_small_de() = shoot("Us_Fresh", FloveDevice.Small, FloveLocale.De, fresh)

    @Test fun active_modern_en() = shoot("Us_Active", FloveDevice.Modern, FloveLocale.En, active)

    @Test fun active_small_de() = shoot("Us_Active", FloveDevice.Small, FloveLocale.De, active)

    @Test fun premium_modern_en() = shoot("Us_Premium", FloveDevice.Modern, FloveLocale.En, premium)

    private val cups = active.copy(extras = ExtrasFixtures.full)
    private val noCups = active.copy(extras = ExtrasFixtures.empty)

    @Test fun cups_modern_en() = shoot("Us_Cups", FloveDevice.Modern, FloveLocale.En, cups, end = true)

    @Test fun cups_small_de() = shoot("Us_Cups", FloveDevice.Small, FloveLocale.De, cups, end = true)

    @Test fun noCups_modern_en() = shoot("Us_NoCups", FloveDevice.Modern, FloveLocale.En, noCups, end = true)

    @Test fun noCups_small_de() = shoot("Us_NoCups", FloveDevice.Small, FloveLocale.De, noCups, end = true)

    // M21A: the wide card on top of Our space, the six tiles below it unchanged
    private fun songs(
        device: FloveDevice,
        locale: FloveLocale,
    ) = rule.captureScreen("Us_Songs", device, locale) {
        val songs =
            listOf("ferry", "lanterns", "kitchen").map {
                val ref = SongRef(SongService.Spotify, it.padEnd(SPOTIFY_ID, 'a'))
                Song(it, "me", ref, ownTitle = it, createdAt = Instant.EPOCH)
            }
        val card =
            OurSongsUi(
                loaded = true,
                people = SongPeople("me", "Ada", "Deniz"),
                count = songs.size,
                months = listOf(YearMonth.of(2026, 12) to songs),
            )
        val ours = songs.first().copy(ownTitle = "Second Sunday")
        CompositionLocalProvider(LocalSongBook provides SongBook(mapOf(ours.id to ours), ours.id)) {
            Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
                UsContent(fresh, songs = { OurSongsCardContent(card, onOpen = {}) })
            }
        }
    }

    @Test fun songs_modern_en() = songs(FloveDevice.Modern, FloveLocale.En)

    @Test fun songs_small_de() = songs(FloveDevice.Small, FloveLocale.De)

    private companion object {
        const val SPOTIFY_ID = 22
    }
}
