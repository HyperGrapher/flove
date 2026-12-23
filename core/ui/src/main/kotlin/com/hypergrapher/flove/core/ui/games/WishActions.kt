package com.hypergrapher.flove.core.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.games.SmallPill
import com.hypergrapher.flove.core.designsystem.icon
import com.hypergrapher.flove.core.model.games.WishState
import com.hypergrapher.flove.core.ui.R

/**
 * What can happen to something we both want: a day in the calendar and a place on the bucket list. Once it is planned,
 * on the list or done it says so (D-228).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WishActions(
    state: WishState,
    onPlan: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        when (state) {
            WishState.Done -> SmallPill(stringResource(R.string.wish_done), icon = FloveIcons.Check)
            WishState.Planned -> SmallPill(stringResource(R.string.wish_planned), icon = FloveIcons.CalendarHeart)
            WishState.OnList -> SmallPill(stringResource(R.string.wish_on_list), icon = FloveIcons.ListChecks)
            WishState.Open -> Unit
        }
        if (state == WishState.Open || state == WishState.OnList) {
            FloveButton(
                stringResource(R.string.wish_plan),
                onPlan,
                Modifier.minimumInteractiveComponentSize(),
                variant = FloveButtonVariant.Soft,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.CalendarPlus,
            )
        }
        if (state == WishState.Open || state == WishState.Planned) {
            FloveButton(
                stringResource(R.string.wish_add),
                onAdd,
                Modifier.minimumInteractiveComponentSize(),
                variant = FloveButtonVariant.Tonal,
                size = FloveButtonSize.Small,
                leadingIcon = FloveIcons.ListChecks,
            )
        }
    }
}
