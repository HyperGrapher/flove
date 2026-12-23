package com.hypergrapher.flove.feature.us

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.Scene
import com.hypergrapher.flove.core.designsystem.SceneArt
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.games.FillingCup
import com.hypergrapher.flove.core.designsystem.games.TopWay
import com.hypergrapher.flove.core.model.games.CupResult
import com.hypergrapher.flove.core.model.games.CupRules
import com.hypergrapher.flove.core.ui.games.partner

/** What fills our cups, for both of us (M16, D-G05): the last snapshot, or the invitation to take one. */
@Composable
internal fun CupsCard(
    state: UsUiState,
    onOpen: () -> Unit,
) {
    val extras = state.extras?.takeIf { it.ways.isNotEmpty() } ?: return
    val mine = extras.cup.mine
    SectionHeader(
        stringResource(R.string.us_cups_title),
        actionText = stringResource(if (mine == null) R.string.us_cups_fill else R.string.us_cups_open),
        onAction = onOpen,
    )
    FloveCard(Modifier.fillMaxWidth(), onClick = onOpen, accent = FloveTheme.colors.rose, art = "cup") {
        if (mine == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s4),
            ) {
                Text(
                    if (extras.cup.partnerDone) {
                        stringResource(R.string.us_cups_partner, state.partnerName)
                    } else {
                        stringResource(R.string.us_cups_empty)
                    },
                    Modifier.weight(1f),
                    style = FloveTheme.type.body,
                    color = FloveTheme.colors.text2,
                )
                SceneArt(Scene.Cup, size = FloveTheme.sizes.sceneSmall)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
                OneCup(mine, state.myName, true, state, Modifier.weight(1f))
                OneCup(extras.cup.partner, state.partnerName, false, state, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OneCup(
    result: CupResult?,
    name: String,
    mine: Boolean,
    state: UsUiState,
    modifier: Modifier,
) {
    val top = result?.top3.orEmpty().mapNotNull { state.extras?.way(it)?.title }
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
    ) {
        FillingCup(result?.let(CupRules::fill) ?: 0f, mine, "", size = FloveTheme.sizes.sceneSmall)
        Text(name, style = FloveTheme.type.label, color = FloveTheme.colors.text, maxLines = 1)
        top.forEachIndexed { i, title -> TopWay(i + 1, title, mine) }
        if (top.isEmpty()) {
            Text(
                stringResource(if (result == null) R.string.us_cups_waiting else R.string.us_cups_none),
                style = FloveTheme.type.small,
                color = FloveTheme.colors.text2,
                textAlign = TextAlign.Center,
            )
        }
    }
}
