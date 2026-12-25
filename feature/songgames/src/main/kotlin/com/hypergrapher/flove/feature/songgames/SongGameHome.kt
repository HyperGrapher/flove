package com.hypergrapher.flove.feature.songgames

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.SectionHeader
import com.hypergrapher.flove.core.designsystem.cardIn
import com.hypergrapher.flove.core.designsystem.games.MyFace
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.designsystem.games.RoundRow
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.music.ClipRules
import com.hypergrapher.flove.core.model.music.GuessRound
import com.hypergrapher.flove.core.model.music.RoundStage
import com.hypergrapher.flove.core.model.music.RoundVerdict
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.games.partner

/** The first page of a song game: its hero, what scrolls under it, and the way to start at the bottom. */
@Composable
internal fun SongGameHome(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    hero: @Composable () -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize().background(FloveTheme.colors.bg)) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.verticalScroll(scroll).padding(bottom = spacing.s4)) {
                hero()
                Column(
                    Modifier.padding(horizontal = spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(spacing.s3),
                    content = content,
                )
            }
            FloveTopBar("", onBack = onBack, scrolled = scroll.value > 0)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s2, bottom = spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
            content = footer,
        )
    }
}

@Composable
internal fun OfflineLine() =
    Text(
        stringResource(R.string.hum_offline),
        style = FloveTheme.type.small,
        color = FloveTheme.colors.text2,
    )

@Composable
internal fun WaitingRounds(
    people: GamePeople,
    rounds: List<GuessRound>,
    onRound: (String) -> Unit,
) {
    if (rounds.isEmpty()) return
    SectionHeader(stringResource(R.string.hum_waiting))
    rounds.forEachIndexed { i, round -> RoundRow(people, round, Modifier.cardIn(i)) { onRound(round.id) } }
}

@Composable
internal fun PastRounds(
    people: GamePeople,
    rounds: List<GuessRound>,
    onRound: (String) -> Unit,
) {
    if (rounds.isEmpty()) return
    SectionHeader(stringResource(R.string.hum_rounds), Modifier.padding(top = FloveTheme.spacing.s3))
    rounds.forEach { round -> RoundRow(people, round) { onRound(round.id) } }
}

@Composable
internal fun GuessRound.gameTitle(): String = stringResource(if (isClip) R.string.clip_title else R.string.hum_title)

@Composable
internal fun GuessRound.fromPartner(partner: String): String =
    stringResource(if (isClip) R.string.clip_from_partner else R.string.round_from_partner, partner)

/** "You hummed", "You picked". */
internal fun GuessRound.youMade(): Int = if (isClip) R.string.clip_you_picked else R.string.guess_you_hummed

internal val GuessRound.extraSeconds: Int get() = extraUsed * (ClipRules.EXTRA_MS / SECOND).toInt()

private const val SECOND = 1000

/** One round in the list: whose it is, and what it is waiting for or how it ended. */
@Composable
internal fun RoundRow(
    people: GamePeople,
    round: GuessRound,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = FloveTheme.colors
    val mine = round.sender == people.myId
    val waits = round.waitsFor(people.myId)
    FloveCard(
        modifier.fillMaxWidth(),
        onClick = onClick,
        accent = if (mine) c.violet2 else c.rose,
        edge = waits,
        padding = FloveTheme.spacing.s3,
    ) {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            if (mine) MyFace(people.faces, AvatarSize.Md) else PartnerFace(people.faces, AvatarSize.Md)
            Column(Modifier.weight(1f)) {
                Text(
                    round.title ?: round.fromPartner(people.partner),
                    style = FloveTheme.type.body.copy(fontWeight = FontWeight.Bold),
                    color = c.text,
                )
                Text(
                    round.line(people),
                    style = FloveTheme.type.small,
                    color = if (waits) c.roseText else c.text2,
                )
            }
            Icon(FloveIcons.ChevronRight, null, Modifier.size(FloveTheme.sizes.chevron), tint = c.text3)
        }
    }
}

@Composable
internal fun GuessRound.line(people: GamePeople): String {
    val partner = people.partner
    return when (stage(people.myId)) {
        RoundStage.Guess -> stringResource(R.string.round_line_guess)
        RoundStage.Judge -> stringResource(R.string.round_line_judge, partner)
        RoundStage.Wait -> stringResource(R.string.round_line_wait, partner)
        RoundStage.Asked -> stringResource(R.string.round_line_asked, partner)
        RoundStage.Result -> resultLine(sender == people.myId, partner)
    }
}

@Composable
private fun GuessRound.resultLine(
    mine: Boolean,
    partner: String,
): String =
    when (verdict) {
        RoundVerdict.Yes -> {
            if (mine) {
                stringResource(R.string.round_line_they_got_it, partner)
            } else {
                stringResource(R.string.round_line_you_got_it)
            }
        }

        RoundVerdict.Close -> {
            stringResource(R.string.round_line_close)
        }

        else -> {
            if (mine) {
                stringResource(R.string.round_line_they_know, partner)
            } else {
                stringResource(R.string.round_line_known)
            }
        }
    }
