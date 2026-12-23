package com.hypergrapher.flove.feature.questions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.height
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.model.Answer
import com.hypergrapher.flove.core.model.ThreadMessage
import com.hypergrapher.flove.core.testing.sampleDailySet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp")
class RevealScrollTest {
    @get:Rule val rule = createComposeRule()

    private fun message(n: Int) =
        ThreadMessage("m$n", "item1", "partner", "Message $n", Instant.parse("2026-12-18T10:0$n:00Z"))

    private fun state(
        messages: Int,
        openedWith: Int?,
    ) = RevealUiState(
        item = sampleDailySet().items[0].copy(mine = true, theirs = true),
        myId = "me",
        myName = "Ada",
        partnerName = "Deniz",
        mine = Answer("set1", "q", "me", 1, null),
        theirs = Answer("set1", "q", "partner", 1, null),
        matched = true,
        messages = (1..messages).map(::message),
        openedWith = openedWith,
    )

    private fun scrolled(): Pair<Float, Float> {
        val range =
            rule
                .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                .fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange]
        return range.value() to range.maxValue()
    }

    // review M19 M4
    @Test fun theConversationThereAlreadyDoesNotScrollAndANewMessageDoes() {
        var state by mutableStateOf(state(messages = 0, openedWith = null))
        rule.setContent { FloveTheme { RevealContent(state, RevealActions()) } }

        // the three that were there arrive from the server after the page has opened
        state = state(messages = 3, openedWith = 3)
        rule.waitForIdle()
        assertTrue("there is something to scroll", scrolled().second > 0f)
        assertEquals(0f, scrolled().first, 0f)

        state = state(messages = 4, openedWith = 3)
        rule.waitForIdle()
        val (at, end) = scrolled()
        assertEquals(end, at, 1f)
    }

    // review M19 L5
    @Test fun theMatchHeartSitsBetweenTheCardsWhateverTheirHeights() {
        rule.setContent {
            FloveTheme {
                RevealContent(
                    state(messages = 0, openedWith = 0).copy(partnerName = "Maximiliane-Charlotte von Hohenberg"),
                    RevealActions(),
                )
            }
        }
        val heart = rule.onNodeWithTag(MATCH_HEART_TAG, useUnmergedTree = true).getBoundsInRoot()
        val partner = rule.onNodeWithText("Answer from Maximiliane", substring = true).getBoundsInRoot()
        // the heart ends inside the top padding of the partner's card, above its first line
        assertTrue("$heart over $partner", heart.bottom < partner.top)
        assertTrue(heart.height > partner.height / 4)
    }
}
