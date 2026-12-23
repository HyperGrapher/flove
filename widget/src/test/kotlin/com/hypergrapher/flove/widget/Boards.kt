package com.hypergrapher.flove.widget

import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetNext
import com.hypergrapher.flove.core.model.widget.WidgetPerson
import com.hypergrapher.flove.core.model.widget.WidgetQuestions
import com.hypergrapher.flove.core.testing.FixedClock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/** Boards for the widget tests: 16 December 2026, six in the evening in Berlin. */
internal object Boards {
    val zone: ZoneId = ZoneId.of("Europe/Berlin")
    val now = FixedClock.instant
    private val day: LocalDate = LocalDate.of(2026, 12, 19)

    fun cards(
        mine: Int,
        theirs: Int,
    ) = List(4) { WidgetQuestions.Card(it < mine, it < theirs) }

    fun next(
        countdown: WidgetNext.Countdown = WidgetNext.Countdown.Days(3),
        title: String = "Dinner",
        on: LocalDate = day,
        allDay: Boolean = false,
    ) = WidgetNext(
        "e1",
        title,
        countdown,
        on,
        if (allDay) null else on.atTime(19, 0).atZone(zone).toInstant(),
        zone,
    )

    val together =
        WidgetBoard.Together(
            me = WidgetPerson("Ada", null),
            partner = WidgetPerson("Deniz", null),
            days = 959,
            since = LocalDate.of(2024, 5, 1),
            next = next(),
            feeling = Feeling("excited", now.minus(Duration.ofMinutes(95)), now.plus(Duration.ofHours(4))),
            nudgedAt = null,
            questions = WidgetQuestions.PartnerWaits(3, cards(1, 4)),
            premium = true,
        )
}
