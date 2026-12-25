package com.hypergrapher.flove.core.model

/** The test partner bot of the caller (dev builds, tester accounts only; docs/plan/M04a-solo-testing.md). */
data class DevPartnerStatus(
    val exists: Boolean,
    /** The bot is my partner right now. */
    val paired: Boolean,
    /** Actions the bot could do right now (names, see [DevPartnerActions]). */
    val pending: List<String>,
    /** The partner is a real tester account (not a bot): "remove" only unpairs it. */
    val real: Boolean = false,
)

/**
 * What one bot action did: its name and a short result word from the server (`ok`, `nothing_pending`, ...).
 * `add_memory` also returns the id of the memory it made, so the phone can upload the photo for it.
 */
data class DevActionResult(
    val action: String,
    val result: String,
    val memoryId: String? = null,
    /** `hum_draft`: where the tune of the bot goes. */
    val roundId: String? = null,
    val path: String? = null,
)

/** The actions the Test partner screen offers. [ready] flips to true in the milestone that adds the server side. */
enum class DevPartnerActions(
    val id: String,
    val availableFrom: String,
    val ready: Boolean,
) {
    Ping("ping", "M04A", true),
    Unpair("unpair", "M17", true),
    AnswerDaily("answer_daily", "M05", true),
    React("react", "M05", true),
    SendFeeling("send_feeling", "M09", true),
    SendNudge("send_nudge", "M09", true),
    SendAppreciation("send_appreciation", "M09", true),
    AddMemory("add_memory", "M11", true),
    ReactMemory("react_memory", "M11", true),
    SendLetter("send_letter", "M12", true),
    RespondPending("respond_pending", "M08", true),
    PlanEvent("plan_event", "M13", true),
    SetBirthday("set_birthday", "M13", true),
    RespondEvents("respond_events", "M13", true),
    PlayRound("play_round", "M14", true),
    StartRound("start_round", "M14", true),
    DoCheckIn("do_checkin", "M16", true),
    LateCheckIn("late_checkin", "M16", true),
    SwipeDates("swipe_dates", "M16", true),
    FillCup("fill_cup", "M16", true),
    AddBucket("add_bucket", "M16", true),
    ShareLocation("share_location", "M20", true),
    PauseLocation("pause_location", "M20", true),
    StopLocation("stop_location", "M20", true),
    OnMyWay("on_my_way", "M20", true),
    PlaceEvent("place_event", "M20", true),
    ShareSong("share_song", "M21A", true),
    SendSongLetter("send_song_letter", "M21C", true),
    SetOurSong("set_our_song", "M21C", true),

    /** The app makes a tune and uploads it for the bot, so this one is not a single call. */
    HumSomething("hum_draft", "M21D", true),
    GuessHum("guess_hum", "M21D", true),
    GuessHumRight("guess_hum_right", "M21D", true),
    JudgeGuess("judge_guess", "M21D", true),
    SendClip("send_clip", "M21E", true),
    PlayWho("play_who", "M21E", true),
    SpotifyPlay("spotify_play", "M21F", true),
    ShareTopSongs("share_top_songs", "M21F", true),
    ListenInvite("listen_invite", "M21G", true),
    ListenJoin("listen_join", "M21G", true),
    ListenPause("listen_pause", "M21G", true),
    ListenNext("listen_next", "M21G", true),
    ListenLeave("listen_leave", "M21G", true),
    SetMomentSong("set_moment_song", "M21A", true),
    ReactSong("react_song", "M21A", true),
    ToggleCanPlay("toggle_can_play", "M21B", true),
}
