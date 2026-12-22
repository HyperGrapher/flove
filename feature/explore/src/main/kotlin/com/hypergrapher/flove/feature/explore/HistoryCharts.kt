package com.hypergrapher.flove.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.ChartCard
import com.hypergrapher.flove.core.designsystem.games.ChartPoint
import com.hypergrapher.flove.core.designsystem.games.TrendChart
import com.hypergrapher.flove.core.designsystem.games.TypeBars
import com.hypergrapher.flove.core.designsystem.games.TypeCount
import com.hypergrapher.flove.core.model.games.GameTimeline
import com.hypergrapher.flove.core.model.games.TrendPoint
import com.hypergrapher.flove.core.ui.games.PlayableTypes
import com.hypergrapher.flove.core.ui.games.dayText
import com.hypergrapher.flove.core.ui.games.nameRes
import java.time.Instant

private const val CHART_STEP = 4

/** How our rounds spread over the types, and Know Me over time (docs/design/13-explore-games.md §10). Premium. */
@Composable
internal fun HistoryCharts(
    timeline: GameTimeline,
    now: Instant,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    val played = timeline.byType.values.sum()
    if (played > 0) {
        ChartCard(
            stringResource(R.string.explore_chart_types),
            pluralStringResource(R.plurals.explore_chart_types_note, played, played),
        ) {
            TypeBars(
                PlayableTypes.map { TypeCount(it, stringResource(it.nameRes), timeline.byType[it.key] ?: 0) },
            )
        }
    }
    KnowMeChart(timeline.knowMe.filter { it.total > 0 }, now)
}

/** All guesses that landed so far, added up: a round with fewer of them still takes the line up, never down. */
@Composable
private fun KnowMeChart(
    rounds: List<TrendPoint>,
    now: Instant,
) {
    if (rounds.size < 2) return
    val sums = rounds.runningFold(0) { sum, r -> sum + r.count }.drop(1)
    val top = ((sums.last() + CHART_STEP - 1) / CHART_STEP * CHART_STEP).coerceAtLeast(CHART_STEP)
    ChartCard(
        stringResource(R.string.explore_chart_know),
        stringResource(R.string.explore_chart_know_note),
    ) {
        TrendChart(
            rounds.mapIndexed { i, r ->
                ChartPoint(
                    sums[i].toFloat() / top,
                    stringResource(R.string.explore_chart_know_point, dayText(r.at, now), sums[i], r.count, r.total),
                )
            },
            stringResource(R.string.explore_chart_know_cd, sums.last(), rounds.size),
            top.toString(),
            (top / 2).toString(),
            "0",
            dayText(rounds.first().at, now),
            dayText(rounds.last().at, now),
        )
    }
}
