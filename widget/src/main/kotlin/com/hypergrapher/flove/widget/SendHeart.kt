package com.hypergrapher.flove.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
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

/** The heart on the feeling widget. A second tap while the first is on its way does nothing. */
class SendHeartAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val deps = widgetDeps(context)
        val sender = deps.hearts()
        val state = WidgetState.of(getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId))
        if (state.noteAt(sender.clock.now()) == NudgeNote.Sending) return

        suspend fun note(note: NudgeNote) {
            updateAppWidgetState(context, glanceId) { it.show(note, sender.clock.now()) }
            deps.source().touch()
            FeelingWidget().update(context, glanceId)
        }
        note(NudgeNote.Sending)
        note(sender.send())
    }
}
