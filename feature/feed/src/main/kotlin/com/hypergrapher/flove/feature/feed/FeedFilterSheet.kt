package com.hypergrapher.flove.feature.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveChip
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SegmentedControl
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedRange

/**
 * The filter sheet: activity types (multi-select) and a time range.
 * Changes apply at once (docs/design/05-feed.md §3).
 */
@Composable
fun FeedFilterSheet(
    filters: FeedFilters,
    onToggleActivity: (ActivityType) -> Unit,
    onSelectRange: (FeedRange) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    FloveBottomSheet(onDismiss = onDismiss) {
        val s = FloveTheme.spacing
        Column(Modifier.padding(horizontal = s.s4, vertical = s.s3)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.feed_filters),
                    style = FloveTheme.type.section,
                    color = FloveTheme.colors.text,
                    modifier = Modifier.weight(1f),
                )
                if (filters.isActive) {
                    FloveButton(
                        text = stringResource(R.string.feed_sheet_clear),
                        onClick = onClear,
                        variant = FloveButtonVariant.Ghost,
                        size = FloveButtonSize.Small,
                    )
                }
            }
            Spacer(Modifier.size(s.s3))
            SectionLabel(stringResource(R.string.feed_filter_activities))
            Spacer(Modifier.size(s.s2))
            ActivityChips(filters, onToggleActivity)
            Spacer(Modifier.size(s.s4))
            SectionLabel(stringResource(R.string.feed_filter_time))
            Spacer(Modifier.size(s.s2))
            SegmentedControl(
                options =
                    listOf(
                        stringResource(R.string.feed_range_today),
                        stringResource(R.string.feed_range_week),
                        stringResource(R.string.feed_range_month),
                        stringResource(R.string.feed_range_all),
                    ),
                selectedIndex = FeedRange.entries.indexOf(filters.range),
                onSelect = { onSelectRange(FeedRange.entries[it]) },
            )
            Spacer(Modifier.size(s.s4))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = FloveTheme.type.caption, color = FloveTheme.colors.text3)
}

@Composable
private fun ActivityChips(
    filters: FeedFilters,
    onToggle: (ActivityType) -> Unit,
) {
    val s = FloveTheme.spacing
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(s.s2),
        verticalArrangement = Arrangement.spacedBy(s.s2),
    ) {
        ActivityType.entries.forEach { activity ->
            FloveChip(
                text = stringResource(activityLabel(activity)),
                selected = activity in filters.activities,
                onClick = { onToggle(activity) },
            )
        }
    }
}

private fun activityLabel(activity: ActivityType): Int =
    when (activity) {
        ActivityType.Question -> R.string.feed_activity_question
        ActivityType.Ritual -> R.string.feed_activity_ritual
        ActivityType.Mood -> R.string.feed_activity_mood
        ActivityType.Appreciation -> R.string.feed_activity_appreciation
        ActivityType.Memory -> R.string.feed_activity_memory
        ActivityType.Letter -> R.string.feed_activity_letter
        ActivityType.Game -> R.string.feed_activity_game
        ActivityType.Calendar -> R.string.feed_activity_calendar
        ActivityType.Location -> R.string.feed_activity_location
        ActivityType.Music -> R.string.feed_activity_music
        ActivityType.Nudge -> R.string.feed_activity_nudge
    }
