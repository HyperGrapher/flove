package com.hypergrapher.flove.widget

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import com.hypergrapher.flove.core.common.Clock
import com.hypergrapher.flove.core.common.FloveError
import com.hypergrapher.flove.core.common.Outcome
import com.hypergrapher.flove.core.data.RitualsRepository
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.model.rituals.NudgeRefusal
import com.hypergrapher.flove.widget.WidgetState.Companion.show
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Sends "thinking of you" from a widget, in a process the tap may just have started. */
class HeartSender
    @Inject
    constructor(
        private val session: SessionRepository,
        private val rituals: RitualsRepository,
        internal val clock: Clock,
    ) {
        /** Never longer than a broadcast may take. */
        suspend fun send(): NudgeNote =
            withTimeoutOrNull(LIMIT_MILLIS) {
                if (session.awaitSignedIn() == null) return@withTimeoutOrNull NudgeNote.Failed
                when (val result = rituals.sendNudge()) {
                    is Outcome.Success -> NudgeNote.Sent
                    is Outcome.Failure -> refused(result.error)
                }
            } ?: NudgeNote.Failed

        private fun refused(error: FloveError): NudgeNote =
            when ((error as? FloveError.LimitReached)?.kind?.let(NudgeRefusal::fromKind)) {
                NudgeRefusal.TooSoon -> NudgeNote.TooSoon
                NudgeRefusal.DailyLimit -> NudgeNote.DailyLimit
                null -> NudgeNote.Failed
            }

        private companion object {
            const val LIMIT_MILLIS = 8_000L
        }
    }

/**
 * One tap on the heart. Whether it sends is decided in the same edit that writes "Sending", so two taps at once send
 * one heart (review M18 L3).
 */
internal suspend fun tapHeart(
    sender: HeartSender,
    edit: suspend ((MutablePreferences) -> Unit) -> Unit,
    redraw: suspend () -> Unit,
) {
    var mine = false
    edit { prefs ->
        val now = sender.clock.now()
        mine = WidgetState.of(prefs).noteAt(now) != NudgeNote.Sending
        if (mine) prefs.show(NudgeNote.Sending, now)
    }
    if (!mine) return
    redraw()
    val result = sender.send()
    edit { it.show(result, sender.clock.now()) }
    redraw()
}

/** The heart on the feeling widget. A second tap while the first is on its way does nothing. */
class SendHeartAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val deps = widgetDeps(context)
        tapHeart(
            deps.hearts(),
            edit = { change -> updateAppWidgetState(context, glanceId) { change(it) } },
            redraw = {
                deps.source().touch()
                FeelingWidget().update(context, glanceId)
            },
        )
    }
}
