package com.hypergrapher.flove.feature.music

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.ListenLink

/** How long it was, and what stays of it (mockup `left`). */
@Composable
internal fun WeListened(
    ui: ListenUi,
    actions: ListenActions,
    animate: Boolean,
) {
    val session = ui.session ?: return
    val mine = session.endedBy == ui.people.myId
    BothOfUs(ui, ListenLink.Apart, animate)
    val songs = pluralStringResource(R.plurals.listen_songs, session.played, session.played)
    val length =
        if (session.minutes > 0) {
            val minutes = pluralStringResource(R.plurals.listen_minutes, session.minutes, session.minutes)
            stringResource(R.string.listen_time_and_songs, minutes, songs)
        } else {
            stringResource(R.string.listen_only_songs, songs)
        }
    Headline(
        if (mine) {
            stringResource(
                R.string.listen_i_left,
            )
        } else {
            stringResource(R.string.listen_they_left, ui.people.partnerName)
        },
        stringResource(R.string.listen_plays_on, length),
    )
    if (ui.heartSent) {
        Done(stringResource(R.string.listen_heart_sent, ui.people.partnerName))
    } else {
        WideButton(
            R.string.live_heart,
            actions.onLastHeart,
            FloveIcons.Heart,
            FloveButtonVariant.Soft,
            top = FloveTheme.spacing.s5,
        )
    }
    val kept = ui.kept
    if (kept == null) {
        WideButton(R.string.listen_keep, actions.onKeep, FloveIcons.Music, FloveButtonVariant.Tonal, loading = ui.busy)
    } else {
        Done(
            if (kept > 0) {
                pluralStringResource(R.plurals.listen_kept, kept, kept)
            } else {
                stringResource(R.string.listen_kept_none)
            },
        )
    }
}

@Composable
private fun Done(text: String) =
    FlovePill(text, Modifier.padding(top = FloveTheme.spacing.s4), tone = FlovePillTone.Mint, icon = FloveIcons.Check)
