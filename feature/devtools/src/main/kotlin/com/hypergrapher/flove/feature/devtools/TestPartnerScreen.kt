package com.hypergrapher.flove.feature.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.designsystem.FloveButton
import com.hypergrapher.flove.core.designsystem.FloveButtonSize
import com.hypergrapher.flove.core.designsystem.FloveButtonVariant
import com.hypergrapher.flove.core.designsystem.FloveCard
import com.hypergrapher.flove.core.designsystem.FlovePill
import com.hypergrapher.flove.core.designsystem.FlovePillTone
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.FloveTopBar
import com.hypergrapher.flove.core.designsystem.isScrolledPastTopBarThreshold
import com.hypergrapher.flove.core.model.DevPartnerActions
import com.hypergrapher.flove.core.designsystem.R as DesignR

/** What the Test partner screen can ask for; the overlay wires it to the view model, previews and tests to nothing. */
data class TestPartnerActions(
    val onCreate: () -> Unit = {},
    val onAct: (String) -> Unit = {},
    val onDoEverything: () -> Unit = {},
    val onNewDayPush: () -> Unit = {},
    val onAskRemove: () -> Unit = {},
    val onConfirmRemove: () -> Unit = {},
    val onCancelRemove: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onClose: () -> Unit = {},
)

/** The Test partner screen (dev builds, testers): create and pair a fake partner, make it act, delete it. */
@Composable
fun TestPartnerContent(
    state: TestPartnerUiState,
    actions: TestPartnerActions,
    modifier: Modifier = Modifier,
) {
    val spacing = FloveTheme.spacing
    val scroll = rememberScrollState()
    val status = state.status
    val paired = status?.paired == true
    Column(modifier.fillMaxSize().navigationBarsPadding()) {
        FloveTopBar(
            title = stringResource(R.string.test_partner_title),
            scrolled = scroll.isScrolledPastTopBarThreshold(),
            onBack = actions.onClose,
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = spacing.screen, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Text(
                stringResource(R.string.test_partner_intro),
                style = FloveTheme.type.body,
                color = FloveTheme.colors.text2,
            )
            val unavailable = state.unavailable.takeIf { status == null }
            if (unavailable != null) Unavailable(unavailable, actions.onRetry) else StatusCard(state)
            if (!paired && unavailable == null) {
                FloveButton(
                    text =
                        stringResource(
                            if (status?.exists == true) R.string.test_partner_pair_again else R.string.test_partner_create,
                        ),
                    onClick = actions.onCreate,
                    modifier = Modifier.fillMaxWidth(),
                    loading = state.busy,
                    enabled = status != null,
                )
            } else if (paired) {
                ActionList(state, actions)
            }
            state.message?.let { MessageLine(it) }
            if (status?.exists == true) RemoveSection(state, actions)
        }
    }
}

/** Review M2: the server could not be asked, and the page says why. */
@Composable
private fun Unavailable(
    error: FloveError,
    onRetry: () -> Unit,
) {
    FloveCard(Modifier.fillMaxWidth()) {
        Text(
            stringResource(
                if (error == FloveError.Forbidden) {
                    R.string.test_partner_not_allowed
                } else {
                    R.string.test_partner_offline
                },
            ),
            style = FloveTheme.type.body,
            color = FloveTheme.colors.text,
        )
    }
    FloveButton(
        text = stringResource(DesignR.string.action_retry),
        onClick = onRetry,
        modifier = Modifier.fillMaxWidth(),
        variant = FloveButtonVariant.Tonal,
    )
}

@Composable
private fun StatusCard(state: TestPartnerUiState) {
    val status = state.status
    FloveCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s3)) {
            val (text, tone) =
                when {
                    status == null -> stringResource(R.string.test_partner_status_checking) to FlovePillTone.Neutral
                    status.paired && status.real -> stringResource(R.string.test_partner_status_real) to FlovePillTone.Mint
                    status.paired -> stringResource(R.string.test_partner_status_paired) to FlovePillTone.Mint
                    status.exists -> stringResource(R.string.test_partner_status_unpaired) to FlovePillTone.Amber
                    else -> stringResource(R.string.test_partner_status_none) to FlovePillTone.Neutral
                }
            FlovePill(text = text, tone = tone)
        }
    }
}

@Composable
private fun ActionList(
    state: TestPartnerUiState,
    actions: TestPartnerActions,
) {
    val spacing = FloveTheme.spacing
    Text(
        stringResource(R.string.test_partner_actions),
        style = FloveTheme.type.heading,
        color = FloveTheme.colors.text,
    )
    val pending = state.status?.pending.orEmpty()
    if (pending.isNotEmpty()) {
        FlovePill(stringResource(R.string.test_partner_pending_count, pending.size), tone = FlovePillTone.Rose)
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        for (action in DevPartnerActions.entries) {
            ActionRow(action, enabled = action.ready && !state.busy, onClick = { actions.onAct(action.id) })
        }
    }
    FloveButton(
        text = stringResource(R.string.test_partner_everything),
        onClick = actions.onDoEverything,
        modifier = Modifier.fillMaxWidth(),
        loading = state.busy,
        enabled = pending.isNotEmpty(),
    )
    FloveButton(
        text = stringResource(R.string.test_partner_new_day),
        onClick = actions.onNewDayPush,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.busy,
    )
}

@Composable
private fun ActionRow(
    action: DevPartnerActions,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FloveTheme.spacing.s1)) {
        FloveButton(
            text = stringResource(actionLabel(action)),
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Tonal,
            size = FloveButtonSize.Small,
            enabled = enabled,
        )
        if (!action.ready) {
            Text(
                stringResource(R.string.test_partner_available_from, action.availableFrom),
                style = FloveTheme.type.caption,
                color = FloveTheme.colors.text3,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Suppress("CyclomaticComplexMethod") // one line per button
private fun actionLabel(action: DevPartnerActions): Int =
    when (action) {
        DevPartnerActions.Ping -> R.string.test_partner_action_ping
        DevPartnerActions.AnswerDaily -> R.string.test_partner_action_answer_daily
        DevPartnerActions.React -> R.string.test_partner_action_react
        DevPartnerActions.SendFeeling -> R.string.test_partner_action_send_feeling
        DevPartnerActions.SendNudge -> R.string.test_partner_action_send_nudge
        DevPartnerActions.SendAppreciation -> R.string.test_partner_action_send_appreciation
        DevPartnerActions.AddMemory -> R.string.test_partner_action_add_memory
        DevPartnerActions.ReactMemory -> R.string.test_partner_action_react_memory
        DevPartnerActions.SendLetter -> R.string.test_partner_action_send_letter
        DevPartnerActions.RespondPending -> R.string.test_partner_action_respond_pending
        DevPartnerActions.PlanEvent -> R.string.test_partner_action_plan_event
        DevPartnerActions.SetBirthday -> R.string.test_partner_action_set_birthday
        DevPartnerActions.RespondEvents -> R.string.test_partner_action_respond_events
        DevPartnerActions.Unpair -> R.string.test_partner_action_unpair
        DevPartnerActions.PlayRound -> R.string.test_partner_action_play_round
        DevPartnerActions.StartRound -> R.string.test_partner_action_start_round
        DevPartnerActions.DoCheckIn -> R.string.test_partner_action_do_checkin
        DevPartnerActions.LateCheckIn -> R.string.test_partner_action_late_checkin
        DevPartnerActions.SwipeDates -> R.string.test_partner_action_swipe_dates
        DevPartnerActions.FillCup -> R.string.test_partner_action_fill_cup
        DevPartnerActions.AddBucket -> R.string.test_partner_action_add_bucket
        DevPartnerActions.ShareLocation -> R.string.test_partner_action_share_location
        DevPartnerActions.PauseLocation -> R.string.test_partner_action_pause_location
        DevPartnerActions.StopLocation -> R.string.test_partner_action_stop_location
        DevPartnerActions.OnMyWay -> R.string.test_partner_action_on_my_way
        DevPartnerActions.PlaceEvent -> R.string.test_partner_action_place_event
        DevPartnerActions.ShareSong -> R.string.test_partner_action_share_song
        DevPartnerActions.SendSongLetter -> R.string.test_partner_action_song_letter
        DevPartnerActions.SetOurSong -> R.string.test_partner_action_our_song
        DevPartnerActions.SetMomentSong -> R.string.test_partner_action_set_moment_song
        DevPartnerActions.ReactSong -> R.string.test_partner_action_react_song
        DevPartnerActions.HumSomething -> R.string.test_partner_action_hum
        DevPartnerActions.GuessHum -> R.string.test_partner_action_guess_hum
        DevPartnerActions.GuessHumRight -> R.string.test_partner_action_guess_hum_right
        DevPartnerActions.JudgeGuess -> R.string.test_partner_action_judge_guess
        DevPartnerActions.SendClip -> R.string.test_partner_action_send_clip
        DevPartnerActions.PlayWho -> R.string.test_partner_action_play_who
        DevPartnerActions.SpotifyPlay -> R.string.test_partner_action_spotify_play
        DevPartnerActions.ShareTopSongs -> R.string.test_partner_action_top_songs
        DevPartnerActions.ListenInvite -> R.string.test_partner_action_listen_invite
        DevPartnerActions.ListenJoin -> R.string.test_partner_action_listen_join
        DevPartnerActions.ListenPause -> R.string.test_partner_action_listen_pause
        DevPartnerActions.ListenNext -> R.string.test_partner_action_listen_next
        DevPartnerActions.ListenLeave -> R.string.test_partner_action_listen_leave
        DevPartnerActions.ToggleCanPlay -> R.string.test_partner_action_toggle_can_play
    }

@Composable
private fun MessageLine(message: TestPartnerMessage) {
    val c = FloveTheme.colors
    val (text, color) =
        when (message) {
            TestPartnerMessage.Created -> {
                stringResource(R.string.test_partner_created) to c.mint
            }

            TestPartnerMessage.Removed -> {
                stringResource(R.string.test_partner_removed) to c.mint
            }

            is TestPartnerMessage.Acted -> {
                resultText(message.result) to c.mint
            }

            is TestPartnerMessage.Everything -> {
                (
                    if (message.count == 0) {
                        stringResource(R.string.test_partner_nothing_pending)
                    } else {
                        stringResource(R.string.test_partner_everything_done, message.count)
                    }
                ) to c.mint
            }

            TestPartnerMessage.NewDaySent -> {
                stringResource(R.string.test_partner_new_day_sent) to c.mint
            }

            TestPartnerMessage.NewDayAlreadySent -> {
                stringResource(R.string.test_partner_new_day_already) to c.mint
            }

            is TestPartnerMessage.Failed -> {
                stringResource(errorText(message.error)) to c.error
            }
        }
    Text(text, style = FloveTheme.type.body, color = color)
}

@Composable
private fun resultText(result: String): String =
    when (result) {
        "ok" -> stringResource(R.string.test_partner_done)
        "nothing_pending" -> stringResource(R.string.test_partner_nothing_pending)
        else -> result
    }

private fun errorText(error: FloveError): Int =
    when (error) {
        FloveError.Forbidden -> R.string.test_partner_error_forbidden
        FloveError.AlreadyPaired -> R.string.test_partner_error_paired
        FloveError.NotFound -> R.string.test_partner_error_missing
        FloveError.Network -> DesignR.string.error_network
        else -> DesignR.string.error_generic
    }

@Composable
private fun RemoveSection(
    state: TestPartnerUiState,
    actions: TestPartnerActions,
) {
    val spacing = FloveTheme.spacing
    val real = state.status?.real == true
    if (state.confirmRemove) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
            Text(
                stringResource(if (real) R.string.test_partner_remove_confirm_real else R.string.test_partner_remove_confirm),
                style = FloveTheme.type.body,
                color = FloveTheme.colors.text,
            )
            FloveButton(
                text = stringResource(if (real) R.string.test_partner_remove_yes_real else R.string.test_partner_remove_yes),
                onClick = actions.onConfirmRemove,
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Danger,
            )
            FloveButton(
                text = stringResource(R.string.test_partner_cancel),
                onClick = actions.onCancelRemove,
                modifier = Modifier.fillMaxWidth(),
                variant = FloveButtonVariant.Ghost,
            )
        }
    } else {
        FloveButton(
            text = stringResource(if (real) R.string.test_partner_remove_real else R.string.test_partner_remove),
            onClick = actions.onAskRemove,
            modifier = Modifier.fillMaxWidth(),
            variant = FloveButtonVariant.Danger,
            enabled = !state.busy,
        )
    }
}
