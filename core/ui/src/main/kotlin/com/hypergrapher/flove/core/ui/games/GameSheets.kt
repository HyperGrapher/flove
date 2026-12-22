package com.hypergrapher.flove.core.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.IconTile
import com.hypergrapher.flove.core.designsystem.ListGroup
import com.hypergrapher.flove.core.designsystem.ListRow
import com.hypergrapher.flove.core.designsystem.games.CoupleFaces
import com.hypergrapher.flove.core.designsystem.games.KindNote
import com.hypergrapher.flove.core.designsystem.games.LevelRow
import com.hypergrapher.flove.core.designsystem.toAvatarImage
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.ui.R

val GamePeople.faces: CoupleFaces
    get() =
        CoupleFaces(
            myInitial = myName.take(1),
            partnerInitial = partnerName.take(1),
            myImage = myAvatar.toAvatarImage(),
            partnerImage = partnerAvatar.toAvatarImage(),
        )

/** The partner's name, or "Your partner" while it is unknown. */
val GamePeople.partner: String
    @Composable get() = partnerName.ifBlank { stringResource(R.string.game_partner_fallback) }

private const val LEVELS = 3

/** How deep games may go (docs/design/13-explore-games.md §9). Content of a bottom sheet. */
@Composable
fun ColumnScope.ComfortSheet(
    mine: Int,
    shared: Int,
    partner: String,
    failed: Boolean,
    onPick: (Int) -> Unit,
    onDone: () -> Unit,
) {
    val c = FloveTheme.colors
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.game_comfort_title), style = FloveTheme.type.heading, color = c.text)
        Text(
            stringResource(R.string.game_comfort_text, partner),
            Modifier.padding(top = FloveTheme.spacing.s1),
            style = FloveTheme.type.small,
            color = c.text2,
        )
        Column(
            Modifier.padding(top = FloveTheme.spacing.s4).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s2),
        ) {
            for (level in 1..LEVELS) {
                LevelRow(
                    level,
                    stringResource(depthRes(level)),
                    stringResource(depthTextRes(level)),
                    selected = level == mine,
                    onClick = { onPick(level) },
                )
            }
        }
        val level = stringResource(depthRes(shared))
        val note =
            stringResource(R.string.game_comfort_shared, level) + " " + stringResource(R.string.game_comfort_next)
        KindNote(
            buildAnnotatedString {
                val at = note.indexOf(level)
                append(note.take(at))
                withStyle(SpanStyle(color = c.text, fontWeight = FloveTheme.type.label.fontWeight)) { append(level) }
                append(note.drop(at + level.length))
            },
            FloveIcons.Users,
            Modifier.padding(top = FloveTheme.spacing.s3),
        )
        if (failed) {
            Text(
                stringResource(R.string.game_comfort_failed),
                Modifier.padding(top = FloveTheme.spacing.s2),
                style = FloveTheme.type.small,
                color = c.error,
            )
        }
    }
    FloveButton(
        stringResource(R.string.game_done),
        onDone,
        Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s5),
    )
}

/** What Premium adds to the games; a hint, not a paywall. [deck] is the crowned deck that was tapped. */
@Composable
fun ColumnScope.GamePremiumSheet(
    deck: String?,
    onSeePremium: () -> Unit,
    onNotNow: () -> Unit,
) {
    val c = FloveTheme.colors
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            IconTile(FloveIcons.Crown, tint = c.peach, large = true)
            Column(Modifier.weight(1f)) {
                Text(
                    deck?.let { stringResource(R.string.game_premium_title, it) }
                        ?: stringResource(R.string.game_premium_title_plain),
                    style = FloveTheme.type.heading,
                    color = c.text,
                )
                Text(stringResource(R.string.game_premium_both), style = FloveTheme.type.small, color = c.text2)
            }
        }
        ListGroup(Modifier.padding(top = FloveTheme.spacing.s4)) {
            ListRow(
                stringResource(R.string.game_premium_decks),
                icon = FloveIcons.Layers,
                subtitle = stringResource(R.string.game_premium_decks_text),
            )
            ListRow(
                stringResource(R.string.game_premium_check_up),
                icon = FloveIcons.CalendarCheck,
                subtitle = stringResource(R.string.game_premium_check_up_text),
            )
            ListRow(
                stringResource(R.string.game_premium_history),
                icon = FloveIcons.History,
                subtitle = stringResource(R.string.game_premium_history_text),
            )
            ListRow(
                stringResource(R.string.game_premium_keep),
                icon = FloveIcons.HeartHandshake,
                subtitle = stringResource(R.string.game_premium_keep_text),
                divider = false,
            )
        }
        FloveButton(
            stringResource(R.string.game_premium_see),
            onSeePremium,
            Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s4),
            variant = FloveButtonVariant.Premium,
            leadingIcon = FloveIcons.Crown,
        )
        FloveButton(
            stringResource(com.hypergrapher.flove.core.designsystem.R.string.action_not_now),
            onNotNow,
            Modifier.fillMaxWidth().padding(top = FloveTheme.spacing.s2),
            variant = FloveButtonVariant.Ghost,
        )
    }
}
