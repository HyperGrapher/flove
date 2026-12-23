package com.hypergrapher.flove.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.hasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.hasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.test.core.app.ApplicationProvider
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetNext
import com.hypergrapher.flove.core.model.widget.WidgetQuestions
import com.hypergrapher.flove.core.model.widget.WidgetStyle
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.LocalDate
import java.util.TimeZone
import kotlin.time.Duration.Companion.seconds

/** What each widget says and does in each state. The face is a picture, so its words are its description. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [26, 35], qualifiers = "en-rUS")
class WidgetContentTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val before = TimeZone.getDefault()

    @Before
    fun berlin() = TimeZone.setDefault(TimeZone.getTimeZone(Boards.zone))

    @After
    fun back() = TimeZone.setDefault(before)

    private fun show(
        kind: WidgetKind,
        board: WidgetBoard = Boards.together,
        note: NudgeNote? = null,
        size: DpSize = kind.preview,
        check: GlanceAppWidgetUnitTest.() -> Unit,
    ) = runGlanceAppWidgetUnitTest(timeout = 30.seconds) {
        // the first face takes its time on a busy machine
        setContext(context)
        setAppWidgetSize(size)
        provideComposable { WidgetLayer(context, kind, board, WidgetStyle.Love, FacePhotos(), note) }
        check()
    }

    private fun GlanceAppWidgetUnitTest.says(text: String) = onNode(hasContentDescriptionEqualTo(text)).assertExists()

    private fun GlanceAppWidgetUnitTest.opens(link: String?) =
        onNode(hasStartActivityClickAction(openIntent(context, link))).assertExists()

    @Test
    fun `days together`() =
        show(WidgetKind.Days) {
            says("959 days together, since May 1, 2024")
            opens("flove://open/us")
        }

    @Test
    fun `a start date that is missing is asked for`() =
        show(WidgetKind.Days, Boards.together.copy(days = null, since = null)) {
            onNode(hasContentDescription("When did it start?")).assertExists()
        }

    @Test
    fun `the countdown counts days and names the plan`() =
        show(WidgetKind.Countdown) {
            says("Next time together: in 3 days, Dinner")
            opens("flove://open/event/e1")
        }

    @Test
    fun `on the day the countdown says when`() {
        val today = Boards.next(WidgetNext.Countdown.Today, on = LocalDate.of(2026, 12, 16))
        show(WidgetKind.Countdown, Boards.together.copy(next = today)) {
            onNode(hasContentDescription("Next time together: Today, 7:00")).assertExists()
        }
        val allDay = Boards.next(WidgetNext.Countdown.Tomorrow, on = LocalDate.of(2026, 12, 17), allDay = true)
        show(WidgetKind.Countdown, Boards.together.copy(next = allDay)) {
            says("Next time together: Tomorrow, Dinner")
        }
    }

    @Test
    fun `without a plan the countdown opens the calendar`() =
        show(WidgetKind.Countdown, Boards.together.copy(next = null)) {
            onNode(hasContentDescription("Nothing planned yet")).assertExists()
            opens("flove://open/calendar")
        }

    @Test
    fun `the partner's feeling with the heart to send`() =
        show(WidgetKind.Feeling) {
            onNode(hasContentDescription("Deniz is feeling excited, since 4:25")).assertExists()
            onNode(hasContentDescriptionEqualTo("Send Deniz a heart")).assertExists()
            onNode(hasRunCallbackClickAction<SendHeartAction>()).assertExists()
            opens("flove://open/home")
        }

    @Test
    fun `no feeling leaves the heart`() =
        show(WidgetKind.Feeling, Boards.together.copy(feeling = null)) {
            onNode(hasContentDescription("Thinking of Deniz?")).assertExists()
            onNode(hasRunCallbackClickAction<SendHeartAction>()).assertExists()
        }

    @Test
    fun `a heart that arrived after the feeling comes first`() {
        val fresh = Boards.now.minus(Duration.ofMinutes(5))
        show(WidgetKind.Feeling, Boards.together.copy(nudgedAt = fresh)) {
            onNode(hasContentDescription("Deniz is thinking of you. at 5:55")).assertExists()
        }
        val older = Boards.now.minus(Duration.ofHours(2))
        show(WidgetKind.Feeling, Boards.together.copy(nudgedAt = older)) {
            onNode(hasContentDescription("Deniz is feeling excited")).assertExists()
        }
    }

    @Test
    fun `the tapped heart says what became of it`() {
        val says =
            mapOf(
                NudgeNote.Sending to "On its way…",
                NudgeNote.Sent to "Deniz will feel this",
                NudgeNote.TooSoon to "Give it a moment",
                NudgeNote.DailyLimit to "Today's 20 are used up",
                NudgeNote.Failed to "That didn't go through. Tap the heart to try again.",
            )
        says.forEach { (note, text) -> show(WidgetKind.Feeling, note = note) { says(text) } }
    }

    @Test
    fun `today's questions`() {
        val says =
            mapOf(
                WidgetQuestions.PartnerWaits(3, Boards.cards(1, 4)) to "Deniz is waiting for you. 3 questions left",
                WidgetQuestions.Open(1, true, Boards.cards(3, 0)) to "1 question left",
                WidgetQuestions.New(Boards.cards(0, 0)) to "New questions for you two",
                WidgetQuestions.WaitingForPartner(2, Boards.cards(4, 2)) to "You're done for today. Deniz has 2 to go",
                WidgetQuestions.AllOpen(Boards.cards(4, 4)) to "All your answers are open",
            )
        says.forEach { (questions, text) ->
            show(WidgetKind.Questions, Boards.together.copy(questions = questions)) {
                onNode(hasContentDescription("Today's questions. $text")).assertExists()
                opens("flove://open/questions")
            }
        }
    }

    @Test
    fun `signed out and without a partner every widget invites`() =
        WidgetKind.entries.forEach { kind ->
            show(kind, WidgetBoard.SignedOut) {
                onNode(hasContentDescription("Sign in to Flove")).assertExists()
                onNode(hasRunCallbackClickAction<SendHeartAction>()).assertDoesNotExist()
                opens(null)
            }
            show(kind, WidgetBoard.NotPaired) { onNode(hasContentDescription("Invite your partner")).assertExists() }
        }

    @Test
    fun `German`() {
        RuntimeEnvironment.setQualifiers("+de-rDE")
        show(WidgetKind.Feeling) { onNode(hasContentDescription("Deniz ein Herz senden")).assertExists() }
        show(WidgetKind.Days, Boards.together.copy(days = 1204)) {
            onNode(hasContentDescription("1.204 Tage zusammen")).assertExists()
        }
    }

    @Test
    fun `the smallest size a launcher allows`() =
        WidgetKind.entries.forEach { kind ->
            val size = if (kind.preview.width > 200.dp) DpSize(180.dp, 40.dp) else DpSize(90.dp, 90.dp)
            show(kind, size = size) {
                onNode(hasStartActivityClickAction(openIntent(context, kind.link(Boards.together)))).assertExists()
            }
        }
}
