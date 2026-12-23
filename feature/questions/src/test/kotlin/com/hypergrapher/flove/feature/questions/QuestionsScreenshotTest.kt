package com.hypergrapher.flove.feature.questions

import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.DailySet
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import com.hypergrapher.flove.core.testing.sampleDailySet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class QuestionsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    /** `flags[i]` = (mine, theirs) of question i + 1. */
    private fun set(vararg flags: Pair<Boolean, Boolean>): DailySet {
        val base = sampleDailySet()
        return base.copy(
            items =
                base.items.mapIndexed {
                    i,
                    item,
                    ->
                    item.copy(mine = flags[i].first, theirs = flags[i].second)
                },
        )
    }

    private fun state(
        set: DailySet,
        expanded: Int?,
        drafts: QuestionDrafts = QuestionDrafts(),
        errors: Map<String, FloveError> = emptyMap(),
    ) = QuestionsUiState(
        set = set,
        myName = "Ada",
        partnerName = "Deniz",
        loading = false,
        expanded = expanded,
        drafts = drafts,
        errors = errors,
    )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: QuestionsUiState,
    ) = rule.captureScreen(name, device, locale) { QuestionsContent(state, QuestionsActions()) }

    private val allOpen =
        state(
            set(false to false, false to false, false to false, false to false),
            1,
            QuestionDrafts(
                choices =
                    mapOf("item1" to 1),
            ),
        )

    private val mixed =
        state(
            set(true to true, true to false, false to false, false to true),
            3,
            QuestionDrafts(choices = mapOf("item3" to 0)),
        )

    @Test fun open_modern_en() = shoot("Questions_Open", FloveDevice.Modern, FloveLocale.En, allOpen)

    @Test fun open_small_de() = shoot("Questions_Open", FloveDevice.Small, FloveLocale.De, allOpen)

    @Test fun mixed_modern_en() = shoot("Questions_Mixed", FloveDevice.Modern, FloveLocale.En, mixed)

    @Test fun mixed_small_de() = shoot("Questions_Mixed", FloveDevice.Small, FloveLocale.De, mixed)

    @Test fun write_small_de() =
        shoot(
            "Questions_Write",
            FloveDevice.Small,
            FloveLocale.De,
            state(
                set(true to true, true to true, true to true, false to true),
                4,
                QuestionDrafts(
                    texts =
                        mapOf("item4" to "Ein langer Spaziergang am Meer und danach etwas Warmes zu essen."),
                ),
                mapOf("item4" to FloveError.Network),
            ),
        )

    @Test fun waiting_modern_en() =
        shoot(
            "Questions_AllAnswered",
            FloveDevice.Modern,
            FloveLocale.En,
            state(
                set(
                    true to true,
                    true to false,
                    true to false,
                    true to false,
                ),
                null,
            ),
        )

    @Test fun waiting_small_de() =
        shoot(
            "Questions_AllAnswered",
            FloveDevice.Small,
            FloveLocale.De,
            state(
                set(
                    true to true,
                    true to false,
                    true to false,
                    true to false,
                ),
                null,
            ),
        )

    @Test fun revealed_modern_en() =
        shoot(
            "Questions_AllRevealed",
            FloveDevice.Modern,
            FloveLocale.En,
            state(
                set(
                    true to true,
                    true to true,
                    true to true,
                    true to true,
                ),
                null,
            ),
        )

    @Test fun loading_small_de() =
        shoot("Questions_Loading", FloveDevice.Small, FloveLocale.De, QuestionsUiState(loading = true))

    @Test fun failed_small_de() =
        shoot(
            "Questions_Failed",
            FloveDevice.Small,
            FloveLocale.De,
            QuestionsUiState(loading = false, loadError = FloveError.Network),
        )

    // Reveal ------------------------------------------------------------------------------------------------------

    private fun reveal(
        position: Int,
        mine: Answer?,
        theirs: Answer?,
        matched: Boolean?,
        messages: List<ThreadMessage> = emptyList(),
        partner: String = "Deniz",
    ) = RevealUiState(
        item = sampleDailySet().items[position - 1].copy(mine = mine != null, theirs = theirs != null),
        myId = "me",
        myName = "Ada",
        partnerName = partner,
        mine = mine,
        theirs = theirs,
        matched = matched,
        messages = messages,
    )

    private fun shootReveal(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: RevealUiState,
    ) = rule.captureScreen(name, device, locale) { RevealContent(state, RevealActions()) }

    private fun answer(
        choice: Int? = null,
        text: String? = null,
    ) = Answer("set1", "q", "u", choice, text)

    private fun message(
        n: Int,
        author: String,
        body: String,
    ) = ThreadMessage("m$n", "item1", author, body, Instant.parse("2026-12-18T10:0$n:00Z"))

    private val thread =
        listOf(
            message(1, "partner", "I knew you would pick that!"),
            message(2, "me", "Obviously, I know you."),
            message(3, "partner", "Then tonight you cook, and I choose the movie."),
        )

    @Test fun revealMatch_modern_en() =
        shootReveal("Reveal_Match", FloveDevice.Modern, FloveLocale.En, reveal(1, answer(1), answer(1), true, thread))

    @Test fun revealMatch_small_de() =
        shootReveal("Reveal_Match", FloveDevice.Small, FloveLocale.De, reveal(1, answer(1), answer(1), true, thread))

    // review M19 L5: a name that wraps makes the cards unequal; the heart stays in the gap
    @Test fun revealLongName_small_de() =
        shootReveal(
            "Reveal_LongName",
            FloveDevice.Small,
            FloveLocale.De,
            reveal(1, answer(1), answer(1), true, partner = "Maximiliane-Charlotte von Hohenberg"),
        )

    // Review M08 H3
    @Test fun revealUnavailable_modern_en() =
        shootReveal("Reveal_Unavailable", FloveDevice.Modern, FloveLocale.En, RevealUiState(unavailable = true))

    @Test fun revealUnavailable_small_de() =
        shootReveal("Reveal_Unavailable", FloveDevice.Small, FloveLocale.De, RevealUiState(unavailable = true))

    @Test fun revealNoMatch_modern_en() =
        shootReveal("Reveal_NoMatch", FloveDevice.Modern, FloveLocale.En, reveal(2, answer(0), answer(2), false))

    @Test fun revealYesNo_small_de() =
        shootReveal("Reveal_YesNo", FloveDevice.Small, FloveLocale.De, reveal(3, answer(0), answer(1), false))

    @Test fun revealWrite_small_de() =
        shootReveal(
            "Reveal_Write",
            FloveDevice.Small,
            FloveLocale.De,
            reveal(
                4,
                answer(
                    text =
                        "Heute Morgen hat mich der Kaffee mit dem Herz im Schaum zum Lächeln gebracht, " +
                            "und dann kam deine Nachricht.",
                ),
                answer(
                    text =
                        "Als du mir geschrieben hast, dass du früher nach Hause kommst, " +
                            "und wir zusammen kochen können.",
                ),
                null,
            ),
        )

    @Test fun revealWaiting_modern_en() =
        shootReveal("Reveal_PartnerMissing", FloveDevice.Modern, FloveLocale.En, reveal(1, answer(1), null, null))
}
