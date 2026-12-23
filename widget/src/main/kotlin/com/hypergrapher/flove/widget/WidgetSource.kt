package com.hypergrapher.flove.widget

import android.content.Context
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.data.WidgetDataRepository
import com.hypergrapher.flove.core.model.rituals.Feeling
import com.hypergrapher.flove.core.model.widget.WidgetBoard
import com.hypergrapher.flove.core.model.widget.WidgetFacts
import com.hypergrapher.flove.core.model.widget.WidgetNext
import com.hypergrapher.flove.core.model.widget.WidgetPerson
import com.hypergrapher.flove.core.model.widget.WidgetQuestions
import com.hypergrapher.flove.core.model.widget.WidgetRules
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** The stored facts and the moment they are read at. */
data class WidgetMoment(
    val facts: WidgetFacts,
    val now: Instant,
)

/** Feeds every running widget. [touch] moves the clock on: a new day or an ended feeling shows without new data. */
@Singleton
class WidgetSource
    @Inject
    constructor(
        repository: WidgetDataRepository,
        private val clock: Clock,
    ) {
        private val tick = MutableStateFlow(clock.now())

        val moments: Flow<WidgetMoment> =
            combine(repository.facts, tick) { facts, _ -> WidgetMoment(facts, clock.now()) }

        fun touch() {
            tick.value = clock.now()
        }

        /** For previews: the couple as they are, with something to see where their widgets would be empty. */
        suspend fun previewBoard(context: Context): WidgetBoard = preview(context, moments.first())

        companion object {
            private const val SAMPLE_DAYS = 412L
            private const val SAMPLE_LEFT = 3
            private val SAMPLE_MOOD_AGE = Duration.ofMinutes(95)

            fun preview(
                context: Context,
                moment: WidgetMoment,
            ): WidgetBoard.Together {
                val now = moment.now
                val zone = ZoneId.systemDefault()
                val real = WidgetRules.board(moment.facts, now) as? WidgetBoard.Together
                val sample = sample(context, now, zone)
                if (real == null) return sample
                return real.copy(
                    days = real.days ?: sample.days,
                    since = real.since ?: sample.since,
                    next = real.next ?: sample.next,
                    feeling = real.feeling ?: sample.feeling,
                )
            }

            fun sample(
                context: Context,
                now: Instant,
                zone: ZoneId,
            ): WidgetBoard.Together {
                val today = now.atZone(zone).toLocalDate()
                val day = today.plusDays(SAMPLE_LEFT.toLong())
                val since = now.minus(SAMPLE_MOOD_AGE)
                return WidgetBoard.Together(
                    me = WidgetPerson("Alex", null),
                    partner = WidgetPerson("Deniz", null),
                    days = SAMPLE_DAYS,
                    since = today.minusDays(SAMPLE_DAYS),
                    next =
                        WidgetNext(
                            eventId = "",
                            title = context.getString(R.string.widget_sample_plan),
                            countdown = WidgetNext.Countdown.Days(SAMPLE_LEFT.toLong()),
                            day = day,
                            startsAt = day.atTime(DINNER_HOUR, 0).atZone(zone).toInstant(),
                            zone = zone,
                        ),
                    feeling = Feeling("excited", since, now.plus(Duration.ofHours(1))),
                    nudgedAt = null,
                    questions =
                        WidgetQuestions.PartnerWaits(
                            SAMPLE_LEFT,
                            List(SAMPLE_LEFT + 1) { WidgetQuestions.Card(mine = it == 0, theirs = true) },
                        ),
                    premium = false,
                )
            }

            private const val DINNER_HOUR = 19
        }
    }

/** What a widget needs; Glance creates widgets itself, so nothing can be injected into them. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDeps {
    fun source(): WidgetSource

    fun photos(): WidgetPhotos

    fun hearts(): HeartSender

    fun refresher(): WidgetRefresher
}

internal fun widgetDeps(context: Context): WidgetDeps =
    EntryPointAccessors.fromApplication(context.applicationContext, WidgetDeps::class.java)
