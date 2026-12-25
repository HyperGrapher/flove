package com.hypergrapher.flove.core.notifications

import android.content.Context
import android.content.res.Resources
import androidx.core.content.ContextCompat
import com.hypergrapher.flove.core.designsystem.moodOfKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Turns a push's keys and arguments into this phone's language. The server sends `notif_*` keys only: any other key
 * (or a key this app has no text for) falls back to a generic line, so an old app never shows a raw key.
 */
class NotificationText(
    private val currentResources: () -> Resources,
) {
    constructor(resources: Resources) : this({ resources })

    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this({ ContextCompat.getContextForLanguage(context).resources })

    /** Looked up each time: below Android 13 the app's own context does not follow the language setting (M17). */
    private val resources: Resources get() = currentResources()

    /**
     * A feeling's title is the sentence for its mood ("Deniz is feeling tired"); a push without a known mood keeps the
     * generic title.
     */
    fun title(message: PushMessage): String {
        val mood = if (message.titleKey == MOOD_SET_TITLE) moodOfKey(message.args["mood"]) else null
        return mood?.let { resources.getString(it.sentence, message.args["name"].orEmpty()) }
            ?: resolve(message.titleKey, FALLBACK_TITLE, message.args)
    }

    fun body(message: PushMessage): String = resolve(message.bodyKey, FALLBACK_BODY, message.args)

    private fun resolve(
        key: String,
        fallbackKey: String,
        args: Map<String, String>,
    ): String {
        val id = TEXTS[key] ?: TEXTS[fallbackKey] ?: return ""
        // every text takes the partner's name as %1$s and, where it names one, the memory's title as %2$s; texts
        // without them ignore the arguments
        return resources.getString(id, args["name"].orEmpty(), titleArgument(args))
    }

    /** A birthday or the anniversary is worded in this phone's language; the server sends the name only. */
    private fun titleArgument(args: Map<String, String>): String {
        val title = args["title"].orEmpty()
        return when (args["kind"]) {
            "birthday" -> {
                if (args["own"] == "true") {
                    resources.getString(R.string.notif_event_own_birthday)
                } else {
                    resources.getString(R.string.notif_event_birthday, title)
                }
            }

            "anniversary" -> {
                resources.getString(R.string.notif_event_anniversary)
            }

            else -> {
                title
            }
        }
    }

    companion object {
        private const val MOOD_SET_TITLE = "notif_mood_set_title"
        const val FALLBACK_TITLE = "notif_fallback_title"
        const val FALLBACK_BODY = "notif_fallback_body"

        /**
         * Every text the server can name. A static map rather than a lookup by name: the same code finds its strings in
         * the app and in unit tests, and a key without a string fails to compile here rather than showing nothing.
         */
        private val TEXTS: Map<String, Int> =
            mapOf(
                "notif_paired_title" to R.string.notif_paired_title,
                "notif_paired_body" to R.string.notif_paired_body,
                "notif_question_answered_title" to R.string.notif_question_answered_title,
                "notif_question_answered_body" to R.string.notif_question_answered_body,
                "notif_questions_completed_title" to R.string.notif_questions_completed_title,
                "notif_questions_completed_body" to R.string.notif_questions_completed_body,
                "notif_thread_message_title" to R.string.notif_thread_message_title,
                "notif_thread_message_body" to R.string.notif_thread_message_body,
                "notif_new_day_title" to R.string.notif_new_day_title,
                "notif_new_day_body" to R.string.notif_new_day_body,
                "notif_premium_changed_title" to R.string.notif_premium_changed_title,
                "notif_premium_changed_body" to R.string.notif_premium_changed_body,
                "notif_mood_set_title" to R.string.notif_mood_set_title,
                "notif_mood_set_body" to R.string.notif_mood_set_body,
                "notif_feeling_asked_title" to R.string.notif_feeling_asked_title,
                "notif_feeling_asked_body" to R.string.notif_feeling_asked_body,
                "notif_streak_milestone_title" to R.string.notif_streak_milestone_title,
                "notif_streak_milestone_body" to R.string.notif_streak_milestone_body,
                "notif_day_rated_title" to R.string.notif_day_rated_title,
                "notif_day_rated_body" to R.string.notif_day_rated_body,
                "notif_appreciation_sent_title" to R.string.notif_appreciation_sent_title,
                "notif_appreciation_sent_body" to R.string.notif_appreciation_sent_body,
                "notif_nudge_sent_title" to R.string.notif_nudge_sent_title,
                "notif_nudge_sent_body" to R.string.notif_nudge_sent_body,
                "notif_memory_created_title" to R.string.notif_memory_created_title,
                "notif_memory_created_body" to R.string.notif_memory_created_body,
                "notif_memory_side_added_title" to R.string.notif_memory_side_added_title,
                "notif_memory_side_added_body" to R.string.notif_memory_side_added_body,
                "notif_memory_side_asked_title" to R.string.notif_memory_side_asked_title,
                "notif_memory_side_asked_body" to R.string.notif_memory_side_asked_body,
                "notif_song_today_title" to R.string.notif_song_today_title,
                "notif_song_shared_title" to R.string.notif_song_shared_title,
                "notif_song_shared_body" to R.string.notif_song_shared_body,
                "notif_our_song_set_title" to R.string.notif_our_song_set_title,
                "notif_our_song_set_body" to R.string.notif_our_song_set_body,
                "notif_round_sent_hum_title" to R.string.notif_round_sent_hum_title,
                "notif_round_sent_hum_body" to R.string.notif_round_sent_hum_body,
                "notif_round_guessed_hum_title" to R.string.notif_round_guessed_hum_title,
                "notif_round_guessed_hum_body" to R.string.notif_round_guessed_hum_body,
                "notif_round_guessed_yes_body" to R.string.notif_round_guessed_yes_body,
                "notif_round_guessed_gave_up_body" to R.string.notif_round_guessed_gave_up_body,
                "notif_round_sent_clip_title" to R.string.notif_round_sent_clip_title,
                "notif_round_sent_clip_body" to R.string.notif_round_sent_clip_body,
                "notif_round_guessed_clip_title" to R.string.notif_round_guessed_clip_title,
                "notif_round_guessed_clip_body" to R.string.notif_round_guessed_clip_body,
                "notif_listen_invite_title" to R.string.notif_listen_invite_title,
                "notif_listen_invite_body" to R.string.notif_listen_invite_body,
                "notif_listen_joined_title" to R.string.notif_listen_joined_title,
                "notif_listen_joined_body" to R.string.notif_listen_joined_body,
                "notif_who_started_title" to R.string.notif_who_started_title,
                "notif_who_started_body" to R.string.notif_who_started_body,
                "notif_who_answered_title" to R.string.notif_who_answered_title,
                "notif_who_answered_body" to R.string.notif_who_answered_body,
                "notif_round_judged_title" to R.string.notif_round_judged_title,
                "notif_round_judged_yes_body" to R.string.notif_round_judged_yes_body,
                "notif_round_judged_close_body" to R.string.notif_round_judged_close_body,
                "notif_round_judged_no_body" to R.string.notif_round_judged_no_body,
                "notif_letter_sealed_title" to R.string.notif_letter_sealed_title,
                "notif_letter_sealed_body" to R.string.notif_letter_sealed_body,
                "notif_letter_delivered_title" to R.string.notif_letter_delivered_title,
                "notif_letter_delivered_body" to R.string.notif_letter_delivered_body,
                "notif_event_created_title" to R.string.notif_event_created_title,
                "notif_event_created_body" to R.string.notif_event_created_body,
                "notif_event_added_title" to R.string.notif_event_added_title,
                "notif_event_updated_title" to R.string.notif_event_updated_title,
                "notif_event_updated_body" to R.string.notif_event_updated_body,
                "notif_event_reminder_title" to R.string.notif_event_reminder_title,
                "notif_event_reminder_body" to R.string.notif_event_reminder_body,
                "notif_event_reminder_now_title" to R.string.notif_event_reminder_now_title,
                "notif_event_reminder_10m_title" to R.string.notif_event_reminder_10m_title,
                "notif_event_reminder_30m_title" to R.string.notif_event_reminder_30m_title,
                "notif_event_reminder_1h_title" to R.string.notif_event_reminder_1h_title,
                "notif_event_reminder_2h_title" to R.string.notif_event_reminder_2h_title,
                "notif_event_reminder_today_title" to R.string.notif_event_reminder_today_title,
                "notif_event_reminder_tomorrow_title" to R.string.notif_event_reminder_tomorrow_title,
                "notif_event_updated_reanswer_body" to R.string.notif_event_updated_reanswer_body,
                "notif_game_turn_title" to R.string.notif_game_turn_title,
                "notif_game_turn_body" to R.string.notif_game_turn_body,
                "notif_game_finished_title" to R.string.notif_game_finished_title,
                "notif_game_finished_body" to R.string.notif_game_finished_body,
                "notif_game_nudge_title" to R.string.notif_game_nudge_title,
                "notif_game_nudge_body" to R.string.notif_game_nudge_body,
                "notif_checkin_done_title" to R.string.notif_checkin_done_title,
                "notif_checkin_done_body" to R.string.notif_checkin_done_body,
                "notif_checkin_open_body" to R.string.notif_checkin_open_body,
                "notif_date_match_title" to R.string.notif_date_match_title,
                "notif_date_match_body" to R.string.notif_date_match_body,
                "notif_location_asked_title" to R.string.notif_location_asked_title,
                "notif_location_asked_body" to R.string.notif_location_asked_body,
                "notif_location_on_title" to R.string.notif_location_on_title,
                "notif_location_on_body" to R.string.notif_location_on_body,
                "notif_location_changed_title" to R.string.notif_location_changed_title,
                "notif_location_changed_body" to R.string.notif_location_changed_body,
                "notif_place_arrive_title" to R.string.notif_place_arrive_title,
                "notif_place_arrive_body" to R.string.notif_place_arrive_body,
                "notif_place_leave_title" to R.string.notif_place_leave_title,
                "notif_place_leave_body" to R.string.notif_place_leave_body,
                "notif_trip_started_title" to R.string.notif_trip_started_title,
                "notif_trip_started_body" to R.string.notif_trip_started_body,
                "notif_trip_near_title" to R.string.notif_trip_near_title,
                "notif_trip_near_body" to R.string.notif_trip_near_body,
                "notif_trip_arrived_title" to R.string.notif_trip_arrived_title,
                "notif_trip_arrived_body" to R.string.notif_trip_arrived_body,
                "notif_ritual_reminder_title" to R.string.notif_ritual_reminder_title,
                "notif_ritual_reminder_body" to R.string.notif_ritual_reminder_body,
                "notif_ritual_reminder_partner_body" to R.string.notif_ritual_reminder_partner_body,
                "notif_unpaired_title" to R.string.notif_unpaired_title,
                "notif_unpaired_body" to R.string.notif_unpaired_body,
                "notif_test_title" to R.string.notif_test_title,
                "notif_test_body" to R.string.notif_test_body,
                FALLBACK_TITLE to R.string.notif_fallback_title,
                FALLBACK_BODY to R.string.notif_fallback_body,
            )
    }
}
