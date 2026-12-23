package com.hypergrapher.flove.feature.questions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.HistoryAnswer
import com.hypergrapher.flove.core.model.HistoryDay
import com.hypergrapher.flove.core.model.HistoryItem
import com.hypergrapher.flove.core.model.PremiumSource
import com.hypergrapher.flove.core.model.PremiumState
import com.hypergrapher.flove.core.model.QuestionKind
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class QuestionHistoryScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val premium = PremiumState(true, PremiumSource.Test, null)

    private val days =
        listOf(
            HistoryDay(
                "s1",
                LocalDate.of(2026, 12, 17),
                listOf(
                    HistoryItem(
                        "i1",
                        "q1",
                        "k1",
                        QuestionKind.PickOne,
                        "Which trip should we take next?",
                        listOf("A city break", "A beach", "The mountains"),
                        HistoryAnswer(2, null),
                        HistoryAnswer(2, null),
                    ),
                    HistoryItem(
                        "i2",
                        "q2",
                        "k2",
                        QuestionKind.Write,
                        "What is a small thing that made you smile this week?",
                        emptyList(),
                        HistoryAnswer(null, "The coffee you left on my desk."),
                        HistoryAnswer(null, "Our walk home in the rain."),
                    ),
                ),
            ),
            HistoryDay(
                "s2",
                LocalDate.of(2026, 12, 16),
                listOf(
                    HistoryItem(
                        "i3",
                        "q3",
                        "k3",
                        QuestionKind.YesNo,
                        "Wollen wir dieses Jahr zusammen verreisen, auch wenn es nur ein Wochenende ist?",
                        emptyList(),
                        HistoryAnswer(1, null),
                        HistoryAnswer(0, null),
                    ),
                ),
            ),
        )

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        state: QuestionHistoryUiState,
    ) = rule.captureScreen(name, device, locale) {
        Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
            QuestionHistoryContent(state, QuestionHistoryActions())
        }
    }

    private val listed = QuestionHistoryUiState(premium, "Deniz", days, loading = false, canLoadMore = true)

    @Test fun premium_modern_en() = shoot("QuestionHistory_Premium", FloveDevice.Modern, FloveLocale.En, listed)

    @Test fun premium_small_de() = shoot("QuestionHistory_Premium", FloveDevice.Small, FloveLocale.De, listed)

    @Test fun gated_modern_en() =
        shoot("QuestionHistory_Gated", FloveDevice.Modern, FloveLocale.En, QuestionHistoryUiState(loading = false))

    @Test fun gated_small_de() =
        shoot("QuestionHistory_Gated", FloveDevice.Small, FloveLocale.De, QuestionHistoryUiState(loading = false))

    // review M19 L8: the history's own loading shape
    @Test fun loading_small_de() =
        shoot(
            "QuestionHistory_Loading",
            FloveDevice.Small,
            FloveLocale.De,
            QuestionHistoryUiState(premium, "Deniz", loading = true),
        )

    @Test fun empty_small_de() =
        shoot(
            "QuestionHistory_Empty",
            FloveDevice.Small,
            FloveLocale.De,
            QuestionHistoryUiState(premium, "Deniz", loading = false),
        )
}
