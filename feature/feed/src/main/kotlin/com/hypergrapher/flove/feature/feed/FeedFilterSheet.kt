package com.hypergrapher.flove.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hypergrapher.flove.core.designsystem.FloveBottomSheet
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.SegmentedControl
import com.hypergrapher.flove.core.designsystem.SelectTile
import com.hypergrapher.flove.core.designsystem.color
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.model.ActivityType
import com.hypergrapher.flove.core.model.feed.FeedFilters
import com.hypergrapher.flove.core.model.feed.FeedRange

private const val GRID_COLUMNS = 2

/**
 * The filter sheet "Filter the feed" (mockup 08-feed.html): activity types as a two-column grid of colour tiles with
 * checkboxes, the time range, and "Show results". Changes apply at once (docs/design/05-feed.md §3), so the button
 * only closes the sheet.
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
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = s.s1)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.feed_filter_title),
                    style = FloveTheme.type.heading,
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
            TypeGrid(filters, onToggleActivity)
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
            Spacer(Modifier.size(s.s5))
            FloveButton(
                text = stringResource(R.string.feed_filter_show_results),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = FloveTheme.type.eyebrow, color = FloveTheme.colors.text3)
}

@Composable
private fun TypeGrid(
    filters: FeedFilters,
    onToggle: (ActivityType) -> Unit,
) {
    val s = FloveTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(s.s2)) {
        ActivityType.entries.chunked(GRID_COLUMNS).forEach { rowTypes ->
            Row(horizontalArrangement = Arrangement.spacedBy(s.s2)) {
                rowTypes.forEach { activity ->
                    SelectTile(
                        label = stringResource(activityLabel(activity)),
                        icon = activity.icon,
                        tint = activity.color,
                        selected = activity in filters.activities,
                        onClick = { onToggle(activity) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowTypes.size < GRID_COLUMNS) Spacer(Modifier.weight(1f))
            }
        }
    }
}
