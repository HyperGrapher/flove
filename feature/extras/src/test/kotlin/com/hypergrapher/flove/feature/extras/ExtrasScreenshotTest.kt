package com.hypergrapher.flove.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.model.games.CheckIn
import com.hypergrapher.flove.core.model.games.CheckInValue
import com.hypergrapher.flove.core.model.games.CupState
import com.hypergrapher.flove.core.model.games.DateIdeas
import com.hypergrapher.flove.core.testing.ExtrasFixtures
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.GameFixtures
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.ui.games.ThreadActions
import com.hypergrapher.flove.core.ui.games.ThreadUi
import com.hypergrapher.flove.core.ui.games.partner
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Explore's extras in every state, on the modern phone in English and the small one in German. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ExtrasScreenshotTest(
    @Suppress("UNUSED_PARAMETER") name: String,
    private val device: FloveDevice,
    private val locale: FloveLocale,
) {
    @get:Rule val rule = createComposeRule()

    private val people = GameFixtures.people

    private fun shoot(
        name: String,
        scrollToEnd: Boolean = false,
        content: @Composable BoxScope.() -> Unit,
    ) = rule.captureScreen(name, device, locale, scrollToEnd = scrollToEnd, settleMillis = SETTLE_MILLIS) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg), content = content)
    }

    private fun checkIn(
        name: String,
        page: CheckInPage,
        checkIn: CheckIn?,
        scrollToEnd: Boolean = false,
        answers: Map<String, CheckInValue> = emptyMap(),
        experiment: Boolean = false,
    ) = shoot("CheckIn_$name", scrollToEnd) {
        CheckInContent(CheckInUiState(people, page, checkIn, answers, experiment), CheckInActions())
    }

    @Test fun intro() = checkIn("Intro", CheckInPage.Intro, null)

    @Test fun introPartnerFirst() =
        checkIn(
            "IntroPartner",
            CheckInPage.Intro,
            ExtrasFixtures.fresh.copy(partnerDoneAt = GameFixtures.now),
            experiment = true,
        )

    @Test fun answer() =
        checkIn(
            "Answer",
            CheckInPage.Answer,
            ExtrasFixtures.plain,
            answers = ExtrasFixtures.answers.filterKeys { it == "connected" },
        )

    @Test fun answerEnd() =
        checkIn(
            "Answer",
            CheckInPage.Answer,
            ExtrasFixtures.fresh,
            true,
            ExtrasFixtures.answers,
            true,
        )

    @Test fun waiting() = checkIn("Waiting", CheckInPage.Waiting, ExtrasFixtures.waiting)

    // review M16 H1: last week's, on both phones
    @Test fun introLate() =
        checkIn(
            "IntroLate",
            CheckInPage.Intro,
            ExtrasFixtures.plain.copy(partnerDoneAt = GameFixtures.now, lateUntil = ExtrasFixtures.lateUntil),
        )

    @Test fun waitingLate() =
        checkIn("WaitingLate", CheckInPage.Waiting, ExtrasFixtures.waiting.copy(lateUntil = ExtrasFixtures.lateUntil))

    @Test fun bothDone() = checkIn("BothDone", CheckInPage.Opened, ExtrasFixtures.open)

    @Test fun reveal() = checkIn("Reveal", CheckInPage.Reveal, ExtrasFixtures.open)

    @Test fun revealEnd() = checkIn("Reveal", CheckInPage.Reveal, ExtrasFixtures.open, true)

    @Test fun thread() =
        shoot("CheckIn_Thread") {
            FloveSheetSurface(Modifier.align(Alignment.BottomCenter)) {
                CheckInThreadSheet(
                    CheckInThread(
                        "k2",
                        ThreadUi(
                            listOf(
                                ThreadMessage(
                                    "m1",
                                    "k2",
                                    "partner",
                                    "The bad connection was the best part.",
                                    GameFixtures.now,
                                ),
                                ThreadMessage("m2", "k2", "me", "Frozen faces every two minutes!", GameFixtures.now),
                            ),
                        ),
                    ),
                    ExtrasFixtures.open.cards[1],
                    CheckInUiState(people),
                    ThreadActions(),
                )
            }
        }

    private val dates =
        DateIdeasUiState(
            people,
            DateIdeas(ExtrasFixtures.ideas, apart = true, locked = 40),
            matches = ExtrasFixtures.full.matches,
            extras = ExtrasFixtures.full,
        )

    @Test fun deck() = shoot("Dates_Deck") { DateIdeasContent(dates, DateIdeasActions()) }

    @Test fun deckDone() =
        shoot("Dates_Done") {
            DateIdeasContent(dates.copy(deck = DateIdeas(locked = 40)), DateIdeasActions())
        }

    @Test fun match() =
        shoot("Dates_Match") {
            DateIdeasContent(dates.copy(match = ExtrasFixtures.ideas[1]), DateIdeasActions(), frame = MATCH_FRAME)
        }

    @Test fun matches() =
        shoot(
            "Dates_Matches",
        ) { DateIdeasContent(dates.copy(showMatches = true), DateIdeasActions()) }

    @Test fun noMatches() =
        shoot("Dates_NoMatches") {
            DateIdeasContent(dates.copy(showMatches = true, matches = emptyList()), DateIdeasActions())
        }

    private val cups = CupUiState(people, ExtrasFixtures.ways, ExtrasFixtures.cup)

    @Test fun cupRating() =
        shoot("Cup_Rating") {
            CupContent(
                cups.copy(cup = CupState(), scores = mapOf("time_together" to 5, "kind_words" to 0)),
                CupActions(),
            )
        }

    @Test fun cupResults() = shoot("Cup_Results") { CupContent(cups, CupActions()) }

    @Test fun cupResultsEnd() = shoot("Cup_Results", true) { CupContent(cups, CupActions()) }

    @Test fun cupAlone() =
        shoot("Cup_Alone") {
            CupContent(cups.copy(cup = ExtrasFixtures.cup.copy(partner = null, earlier = emptyList())), CupActions())
        }

    private val bucket = BucketUiState(people, ExtrasFixtures.bucket)

    @Test fun bucketList() = shoot("Bucket_List") { BucketListContent(bucket, BucketActions()) }

    @Test fun bucketListEnd() = shoot("Bucket_List", true) { BucketListContent(bucket, BucketActions()) }

    @Test fun bucketEmpty() =
        shoot(
            "Bucket_Empty",
        ) { BucketListContent(bucket.copy(items = emptyList()), BucketActions()) }

    @Test fun bucketDelete() =
        shoot("Bucket_Delete") {
            FloveSheetSurface(Modifier.align(Alignment.BottomCenter)) {
                DeleteItemSheet(ExtrasFixtures.bucket[0], {}) {}
            }
        }

    private val repair = RepairUiState(ExtrasFixtures.steps, "pistachio")

    @Test fun repairGuide() =
        shoot("Repair_Step1") { RepairGuideContent(repair.copy(pauseWord = null), {}, {}, phase = BREATH) }

    @Test fun repairGuideLast() =
        shoot(
            "Repair_Step5",
        ) { RepairGuideContent(repair, {}, {}, startAt = 4, phase = BREATH) }

    @Test fun repairGuideEnd() = shoot("Repair_Step1", true) { RepairGuideContent(repair, {}, {}, phase = BREATH) }

    @Test fun offline() =
        shoot(
            "Extras_Offline",
        ) { BucketListContent(BucketUiState(people, failed = true), BucketActions()) }

    companion object {
        /** The cards have come in and the burst is over. */
        private const val SETTLE_MILLIS = 3_000L
        private const val MATCH_FRAME = 0.35f
        private const val BREATH = 0.8f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens() =
            listOf(
                arrayOf<Any>("modern_en", FloveDevice.Modern, FloveLocale.En),
                arrayOf<Any>("small_de", FloveDevice.Small, FloveLocale.De),
            )
    }
}
