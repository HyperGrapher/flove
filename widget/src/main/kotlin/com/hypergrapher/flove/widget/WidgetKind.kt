package com.hypergrapher.flove.widget

import androidx.annotation.StringRes
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.model.widget.WidgetBoard

/** The four home-screen widgets (docs/design/04-screens.md section 6). */
enum class WidgetKind(
    val receiver: Class<out FloveWidgetReceiver>,
    @StringRes val title: Int,
    @StringRes val text: Int,
    /** Its size in a preview: what two or four cells of a common launcher measure. */
    val preview: DpSize,
) {
    Days(DaysWidgetReceiver::class.java, R.string.widget_kind_days, R.string.widget_kind_days_text, SQUARE),
    Countdown(
        CountdownWidgetReceiver::class.java,
        R.string.widget_kind_countdown,
        R.string.widget_kind_countdown_text,
        SQUARE,
    ),
    Feeling(FeelingWidgetReceiver::class.java, R.string.widget_kind_feeling, R.string.widget_kind_feeling_text, STRIP),
    Questions(
        QuestionsWidgetReceiver::class.java,
        R.string.widget_kind_questions,
        R.string.widget_kind_questions_text,
        STRIP,
    ),
    ;

    fun widget(): FloveWidget =
        when (this) {
            Days -> DaysWidget()
            Countdown -> CountdownWidget()
            Feeling -> FeelingWidget()
            Questions -> QuestionsWidget()
        }

    /** The deep link a tap opens, or null to just open the app (there is nothing to show yet). */
    fun link(board: WidgetBoard): String? {
        val together = board as? WidgetBoard.Together ?: return null
        val target =
            when (this) {
                Days -> "us"
                Countdown -> together.next?.let { "event/${it.eventId}" } ?: "calendar"
                Feeling -> "home"
                Questions -> "questions"
            }
        return "flove://open/$target"
    }
}

private val SQUARE = DpSize(168.dp, 168.dp)
private val STRIP = DpSize(344.dp, 84.dp)
