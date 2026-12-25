package com.hypergrapher.flove.feature.songgames

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.hypergrapher.flove.core.data.HumPlayback
import com.hypergrapher.flove.core.designsystem.AvatarSize
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FloveMotion
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.games.MyFace
import com.hypergrapher.flove.core.designsystem.games.PartnerFace
import com.hypergrapher.flove.core.designsystem.headerGlow
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.ui.games.faces
import com.hypergrapher.flove.core.ui.songs.HumSounding

/** What the player says about the hum [id]. */
internal fun HumPlayback.of(id: String) =
    if (this.id == id) HumSounding(isOn(id), loading, progress, failed) else HumSounding()

/** The frame of every page of the song games: the bar, light from above, what scrolls, and a footer over the keys. */
@Composable
internal fun SongGamePage(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    glow: Color? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = FloveTheme.spacing
    val c = FloveTheme.colors
    val scroll = rememberScrollState()
    // the light changes slowly, like a lamp, when the answer is there
    val light by animateColorAsState(glow ?: Color.Transparent, tween(FloveMotion.SLOW * 2), label = "light")
    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .then(if (light.alpha > 0f) Modifier.headerGlow(light, light) { scroll.value } else Modifier),
    ) {
        FloveTopBar(title, subtitle = subtitle, onBack = onBack, scrolled = scroll.value > 0)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (footer == null) Modifier.navigationBarsPadding().imePadding() else Modifier)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen)
                .padding(top = spacing.s2, bottom = spacing.s5),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        footer?.let {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = spacing.screen)
                    .padding(top = spacing.s2, bottom = spacing.s4),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = it,
            )
        }
    }
}

/** What one of us said, beside their face and with their light at the edge (mockup `hum-reveal`). */
@Composable
internal fun SaidCard(
    people: GamePeople,
    mine: Boolean,
    label: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    val c = FloveTheme.colors
    FloveCard(modifier.fillMaxWidth(), accent = if (mine) c.violet2 else c.rose, edge = true) {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3),
        ) {
            if (mine) MyFace(people.faces, AvatarSize.Sm) else PartnerFace(people.faces, AvatarSize.Sm)
            Column(Modifier.weight(1f)) {
                Text(label, style = FloveTheme.type.caption, color = c.text2)
                Text(text, style = FloveTheme.type.body.copy(fontWeight = FontWeight.Bold), color = c.text)
            }
        }
    }
}

/** What went wrong with the last tap; read out when it appears. */
@Composable
internal fun ProblemText(text: String) =
    Text(
        text,
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = FloveTheme.type.small,
        color = FloveTheme.colors.error,
    )

/** A question before something is gone: the dangerous answer first, the way back below. */
@Composable
internal fun AskFirst(
    title: String,
    body: String,
    yes: String,
    no: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    busy: Boolean = false,
    problem: String? = null,
) = Column(verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
    Text(title, style = FloveTheme.type.heading, color = FloveTheme.colors.text)
    Text(body, style = FloveTheme.type.body, color = FloveTheme.colors.text2)
    problem?.let { ProblemText(it) }
    FloveButton(yes, onYes, Modifier.fillMaxWidth(), variant = FloveButtonVariant.Danger, loading = busy)
    FloveButton(no, onNo, Modifier.fillMaxWidth(), variant = FloveButtonVariant.Ghost, enabled = !busy)
}
