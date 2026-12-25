# Music

Songs in Flove: pick today's song for each other, show the song of this moment, keep them all, guess them, and listen at the same time in two countries. Built in seven milestones, **M21A** to **M21G** (§2).

**The idea (Burak, 2026-12-24): Spotify is the player and the main source, Flove is the remote.** The sound always comes from the Spotify app. Flove shows songs, reads what is playing and tells Spotify what to play; it never plays a song itself. Songs from YouTube Music are welcome as links: they open in YouTube Music, and from M21C they play in Spotify when Spotify has the same song.

**Mockups:** `docs/mockups/music/index.html`, one page to click through, or all screens at once (`#all`). They follow the app as it is on `master` on 2026-12-24 and are the visual target for every screen named here. `#name` below opens a screen directly. Where this file and a mockup disagree, this file wins.

**Decisions:** `D-S01` to `D-S13` in `docs/progress/decisions.md`. **What each API can do:** §9, read in the services' documentation on 2026-12-24.

---

## 1. Terms

| Term | Meaning |
|---|---|
| **Song** | One row in `songs`: who shared it, which track, a line for the partner. Belongs to the couple and stays until its sharer removes it. |
| **Track** | One row in `music_tracks`: title, artist, cover address, length. One per service and id, shared by all songs that use it. |
| **Today's song** | The song a person picked for the current couple day. One per person and day. |
| **Song of the moment** | What a person wants the other to hear right now. One per person, replaced by the next one. |
| **Current song** | What Spotify is playing on this phone (§5.7). |
| **Our songs** | Every song of the couple, by month. |
| **Our song** | The one song both call theirs (M21C). On Us and on the anniversary. |
| **Own words** | Title and artist as the person typed them. They win over the track's. |
| **Flove cover** | A picture drawn in code from the song's id. Used when a track has no cover, and for hums. |
| **Lookup** | Asking a service what a shared link is. |
| **Match** | The Spotify version of a song that was shared from YouTube Music (M21C). |
| **Round** | One turn of a guessing game: a hum (M21D) or a clip of a real song (M21E). |

"Spotify Premium" is Spotify's own subscription. "Flove Premium" is ours. Never write just "Premium" on a music screen.

German: Song des Tages (today's song), Unsere Songs (our songs), Unser Song (our song), Summ was vor (hum it), Errate den Song (guess the song), Hört gerade (listening now), Zusammen hören (listen together), Verbinden (connect), Hinweis (hint).

## 2. What is built when

| Milestone | What works afterwards | Needs from Burak |
|---|---|---|
| **M21A** Songs | Share a link from Spotify or YouTube Music, or paste it; name and cover fill in by themselves. Today's song and Song of the moment on Home, "Add current Spotify song" with Spotify's own broadcast, reactions, feed, push, Our songs as a list or as covers. | Nothing |
| **M21B** Spotify as the player | Connect Spotify once. The current song without any setting, play, pause, next and queue from Flove, a mini player, Play all. | Spotify dashboard: package names, redirect addresses, two users |
| **M21C** Search and moments | Search Spotify inside Flove, YouTube Music as a second step. YouTube Music songs play in Spotify. A song on a memory, in a letter, and as "Our song", started by Spotify if you like. | Spotify keys as repository secrets; YouTube key if you want its search |
| **M21D** Hum it | The guessing game with own recordings, saved to Our songs. | Nothing |
| **M21E** Guess the song | The same game with a few seconds of the real song, and "Who sent it?" from Our songs. | Nothing new |
| **M21F** Spotify account | Listening now, recently played, songs you both play, an "Our songs" playlist in Spotify. | Nothing new |
| **M21G** Listen together | Both hear the same song at the same moment, each in their own Spotify. | Nothing new |

**Order:** A, then B, because everything with sound rests on it. C and D each need A (C uses B for sound), E needs B and D, F needs C, G needs B and C. One milestone PR is open at a time, because CI deploys migrations to the shared dev database. All of them come before M22.

## 3. What is switched on

A part works as soon as what it needs is there. There is no difference between test builds and other builds.

| Part | Needs |
|---|---|
| Share, paste, Today's song, Song of the moment, Our songs, Hum it | nothing |
| Name and cover from a link | nothing (the services' open oEmbed addresses, §4.4) |
| "Add current Spotify song" | the Spotify app, and "Device Broadcast Status" on in Spotify (M21A) or Spotify connected (M21B); no Spotify Premium |
| Play, pause, next, queue from Flove | the Spotify app, connected, Spotify Premium (§5.8 says what happens without) |
| Artist and length of a Spotify track, search, matches | `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET` |
| YouTube search | `YOUTUBE_API_KEY` |
| Listening now, recently played, playlists | the person's yes in Spotify (M21F) |

The Edge Function `music` answers `config` with what is on, one boolean each: `spotify_search`, `youtube_search`, `spotify_play`, `spotify_account`, `listen_together`; the app keeps the answer for a day. A part is on when its key exists and `app_config` has no row `music_<name>` = false. That row is a plain off switch for the day something breaks, read by `private.music_on(name)`. The app hides what is off. No screen shows an empty tab, a disabled switch or "coming soon".

## 4. Data (`02-backend.md` §4.13)

### 4.1 Tables

```
music_tracks      service ('spotify','youtube'), external_id (spotify: 22 letters and digits, youtube: 11 characters),
                  title, artist null, cover_url null, cover_w, cover_h, duration_ms null,
                  spotify_id null, matched_at null (M21C, YouTube rows only), fetched_at      -- pk (service, external_id)
songs             id, couple_id, shared_by, service ('spotify','youtube'; 'hum' from M21D), external_id null (null for a hum),
                  own_title (1..80) null, own_artist (1..80) null, note (1..280) null, day date null,
                  letter_id null (M21C), round_id null (M21D), created_at
                  -- unique (couple_id, shared_by, day) where day is not null
moment_songs      user_id pk, couple_id, service, external_id, own_title null, own_artist null, note (1..280) null,
                  source ('spotify_now','picked'), set_at                          -- one row per person, no history
music_people      user_id pk, can_play bool, checked_at                             -- M21B: can this person's Spotify start a chosen song
song_reactions    song_id, user_id, reaction ('love','feels','fire'), created_at   -- pk (song_id, user_id)
music_usage       service, day date (Pacific time for YouTube), searches int       -- M21C, private schema
music_accounts    user_id pk, secret_id (the refresh token in Vault), scopes, connected_at, broken_at, show_now bool,
                  show_recent bool, share_taste bool, playlist_id null and what Flove put in it                                                  -- M21F, private schema
listen_sessions   couple_id pk, track, started_by, started_at, position_ms, state   -- M21G
```

- All writes go through functions. Members read `songs`, `song_reactions`, `moment_songs` and `music_people` of their couple. `music_tracks` is readable only for a song the caller can see, so a sealed letter's song can't be found there. Only the Edge Function (service role) writes tracks.
- A Song of the moment is not in `songs`: it can change ten times a day, and Our songs should hold what somebody chose to keep. The heart on it keeps it.
- `day` moves when a person picks another song on the same day; the earlier one stays in Our songs.

### 4.2 Which name and cover show

- **Title:** `own_title`, else the track's title, else "A song from Spotify" / "A song from YouTube Music". The same for the artist. The sharer can name a song later ("Give it a name").
- When the lookup found nothing, `own_title` is required (`FLOVE:INVALID:title`).
- **Cover:** the track's cover, loaded from the service's address by Coil and kept in its disk cache; while it loads, offline or without one, the Flove cover.
- YouTube titles often carry extras such as "(Official Video)". `cleanTitle` in the Edge Function removes a short list of them, splits "Artist - Title", and drops " - Topic" from the channel name.
- A track is looked up again when it is older than 30 days and somebody opens the song. An answer that fails changes nothing.

### 4.3 Functions

| Function | What |
|---|---|
| `share_song(p_service, p_external_id, p_title, p_artist, p_note, p_today)` | Checks service and id shape, needs a title or a track row, at most 50 songs a day per person (`LIMIT_REACHED:songs`, against mistakes). With `p_today`: sets `day = couple_today`, moves an earlier pick to null. Emits `song_shared`. Returns the id. |
| `edit_song(p_id, p_title, p_artist, p_note)` | Sharer only. Silent `songs_changed`. |
| `delete_song(p_id)` | Sharer only. Deletes the reactions with it; memories, letters and "Our song" lose the link. Silent `songs_changed`. |
| `react_song(p_id, p_reaction)` | Only the partner's song (`FLOVE:FORBIDDEN`). Null takes it back. The first reaction to a song emits `song_reacted`; a change does not. |
| `today_songs()` | Both picks of the couple day, with track, reactions and the next day start. |
| `set_moment_song(p_service, p_external_id, p_title, p_artist, p_note, p_source)` | Replaces my row. Same checks as `share_song`, at most 100 a day per person. Silent `songs_changed`: the partner's Home changes while it is open, and is right on the next open. |
| `clear_moment_song()` | Takes mine off. Silent. |
| `keep_moment_song(p_user)` | Either partner. Puts that person's moment into Our songs under their name, once; no push. |
| `moment_songs()` | Both rows with their tracks. |
| `song_list(p_before, p_limit)` | Newest first, with track and reactions. |

### 4.4 Edge Function `music`

One function with an `action`: `resolve` and `config` (M21A), `search` and `match` (M21C), the account actions (M21F, §7). It checks the user's token itself, like `export-data`.

**`resolve`** takes the shared text (at most 2,000 characters) and answers `{service, external_id, lookup, title?, artist?, cover_url?}` with `lookup` one of `ok`, `not_found`, `unavailable`.

1. Take the first `https://` address in the text. Accept only these hosts: `open.spotify.com`, `spotify.link`, `music.youtube.com`, `www.youtube.com`, `youtube.com`, `m.youtube.com`, `youtu.be`.
2. Read the id with a pattern: `/track/{id}` (also after `/intl-xx/`), `watch?v={id}`, `/{id}` on `youtu.be`. Everything else in the address is thrown away, so no tracking parameter is stored. Albums, playlists, artists and Shorts answer `FLOVE:INVALID:link`.
3. `spotify.link` hides the id. Ask that host once without following redirects, 3 seconds, and accept the answer only when it points to `open.spotify.com/track/`. No other address from a user is ever fetched.
4. **Without a key:** `https://open.spotify.com/oembed?url=…` (title and cover; it has no artist field) or `https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v={id}` (title, channel name, picture). Always built from the id, never from the user's text.
5. **With the key, first:** Spotify `GET /v1/tracks/{id}` with a client-credentials token kept in memory (adds artist, album cover, length); YouTube `videos.list` with `part=snippet,contentDetails` (adds length; 1 unit). If that fails, step 4.
6. Write `music_tracks`. For the current song the phone sends `https://open.spotify.com/track/{id}` the same way.
7. A service that is slow (4 seconds) or refuses answers `unavailable`, and the song can be sent with own words.

The phone reads the id with the same rules (`SongLink` in `core:model`) to show the sheet at once and to work offline. Both use one shared list of example links in their tests.

### 4.5 Feed and push (`05-feed.md`)

| `type` | In feed | Push | Opens | Milestone |
|---|---|---|---|---|
| `song_shared` (payload `today`) | yes | yes, at most one per person and couple day; later ones are silent | Song | M21A |
| `song_reacted` (payload `reaction`) | yes | no | Song | M21A |
| `songs_changed` (silent; also for Song of the moment) | no | no | none | M21A |
| `our_song_set` | yes | yes | Song | M21C |
| `round_sent` (payload `kind`) | yes | yes | Round | M21D |
| `round_guessed` (payload `kind`) | yes | yes | Round | M21D |
| `round_judged` (payload `kind`, `verdict`) | yes | yes | Round | M21D |
| `who_started` (payload `round_id`) | yes | yes | Who sent it? | M21E |
| `who_answered` (payload `round_id`) | yes | yes | Who sent it? | M21E |
| `listen_invite` | yes | yes, one per 15 minutes | Listen together | M21G |
| `listen_joined` | yes | yes | Listen together | M21G |
| `listen_changed` (silent; the session or its list changed) | no | no | none | M21G |

Payloads never hold a title, like every hidden value in the feed. The row reads title and cover from Room. Push texts: "Deniz picked today's song" / "Tap to see which one"; for a hum "Deniz hummed something for you" / "Can you guess it?"; for an invite "Deniz wants to listen with you" / "Tap to join". A row of a deleted song disappears like a row of a deleted memory. Channel `partner`.

## 5. Screens

### 5.0 Look

- Built from what `core:designsystem` has: `FloveCard` with `accent` and `edge`, `CardEdge` (rose from the partner, violet from me), `SpaceTile`, `BeyondTile`, `GameHero` with `StepList` and `KindNote`, `ListGroup`, `FloveSheetSurface`, `headerGlow`, the big button at the bottom.
- Music's colour is `ActivityType.Music` (`#4ADE80`). It lights the music cards, the feed icon, "in step" and the clip window. Buttons stay in the love gradient.
- One new scene, the **record player** (`Turntable`), belongs to all music cards, like the moon to Tonight and the cups to What fills your cup. With a question mark on its label it is the mark of Guess the song. Hum it and Who sent it? get their own marks in the same style.
- Hearts that fly (`#hum-yes`, `#together`) use `HeartBurst` and stay still with animations off.

### 5.1 Share to Flove (`#share`, `#share-typed`, `#share-pick`, `#share-bad`; M21A)

- **Share target:** `ShareSongActivity` with `ACTION_SEND`, `text/plain`. It has no content of its own; it hands the text to `MainActivity` in Flove's own task and finishes. Sharing from inside Spotify must not open a second Flove inside Spotify's task.
- Signed out, in set-up or unpaired: keep the link (like an invite code) and open the sheet once there is a partner.
- **Pick a song** (Home, Our songs): how to share from the music app, buttons that open Spotify or YouTube Music, and "Or paste a link". Read the clipboard only when the person taps the field's paste button. From M21C it starts with search.
- **The sheet:** the song with its cover (or typed), "Today's song for Deniz", "Song of the moment" or "Only to Our songs", a line (280), Send. If I already picked today, "Song of the moment" is chosen and the first line reads "Make it today's song instead".
- Without a Spotify key the artist is not known: the row shows the title and "Add the artist".
- Some music apps send the song's name in the share itself (`EXTRA_SUBJECT`, `EXTRA_TITLE`). When the lookup is unavailable, fill the title field with it. **Not verified:** what the two apps send today; the phone test looks at it.
- Offline: the sheet works with typed words, Send waits like other writes (error with Retry, input kept).

### 5.2 Today's song on Home (`#home`, `#home-partner`, `#home-none`, `#push`; M21A)

After Tonight; Song of the moment follows right below, then Thinking of you. States: nobody, only mine, only the partner's, both. The partner's song is visible at once (no reveal rule). Each pick has its cover, the arrow opens Spotify or YouTube Music (from M21B a play button), reactions sit under the partner's. "Next pick in 11 h" counts to the couple's day start. Yesterday's picks leave the card at the new day.

**Two countries:** the day is the couple's day; every time is shown in the reader's own zone, and the song's page shows both.

### 5.2.1 Song of the moment on Home (`#moment`, `#moment-added`, `#moment-new`, `#moment-none`, `#moment-idle`, `#moment-setup`; M21A)

Right below Today's song, as a card of its own. Today's song is one choice a day; this one changes as often as you like.

- **Deniz's latest** is the big one: cover, title, artist, line, "2 h ago" ("just now" in the first minute), the play or open button, and a heart that keeps it in Our songs. It stays until Deniz changes it or takes it off.
- **Mine** is one line below: "Deniz sees Paper Lanterns", tap to change it, add a line or take it off.
- **"Add current Spotify song"** is the button of the card, with the name of the song under it as soon as Flove knows it. One tap and it is up, with "Undo" for a few seconds. No sheet, no second question. Nothing is sent before the tap.
- **"Pick another"** opens the picker (§5.1) for everything that isn't playing in Spotify on this phone.
- **Just changed** while my Home is open: the new cover slides in and the card glows once (still with animations off).
- **Nothing is playing:** the tap opens a small sheet: "Spotify is quiet right now", the last song Spotify played if it is known ("Add it anyway"), "Open Spotify", "Pick another".
- **Flove can't see Spotify yet:** the sheet explains the one step (§5.7). In M21A that is Spotify's setting, from M21B "Connect Spotify".
- **No Spotify on the phone:** the button is "Pick a song".
- No push and no feed row: a song that changes often must not ring often. Whoever wants to be noticed picks today's song or sends a "Thinking of you".

### 5.3 Our songs and one song (`#us`, `#our-songs`, `#our-songs-covers`, `#our-songs-empty`, `#song`, `#song-plain`, `#feed`; M21A)

- Us gets a wide card "Our songs" on top of Our space ("23 songs", the last four covers, the record player). The six tiles below stay as they are; a seventh would leave a hole in the three columns. By month, chips All / From Deniz / From me, and a switch between **list** and **covers** (three in a row, a small avatar shows who sent it). The choice is kept on the phone.
- Song page: large cover, the page's glow takes its colour from it (`androidx.palette`, or the Flove gradient), title, artist, who and when, the line, reactions, "Open Spotify" / "Open YouTube Music", menu (Give it a name, Remove).
- Opening: `https://open.spotify.com/track/{id}` with package `com.spotify.music`, `https://music.youtube.com/watch?v={id}` with `com.google.android.apps.youtube.music`; without the app the same address in the browser ("Open in browser"). The manifest names both packages in `<queries>`: without that, Android 11 and later say that no app is installed. The old Expo app had this bug.
- **Flove covers:** eight drawings in our gradients (`SongCover(seed)`, seed = a stable hash of service and id), like the mockups. In `core:designsystem` and the gallery, together with `Turntable` (still with animations off and off screen).

### 5.4 Search and the Spotify version (`#search`, `#search-both`, `#search-limit`, `#search-same`; M21C)

- **Search is Spotify's.** It answers while typing (from 2 letters, 400 ms after the last key, 10 results, more with `offset`). Each result has its cover, artist and length. Tap one to send it; the play button starts it in Spotify.
- **"Not there? Search YouTube Music"** under the list, only when `YOUTUBE_API_KEY` exists (`type=video`, `videoCategoryId=10`, 10 results, then one `videos.list` for the lengths, 1 unit). Equal songs (same cleaned title and artist, length within 5 seconds) stay one row, Spotify's.
- **YouTube's budget:** `search.list` can be called 100 times a day per Google Cloud project, reset at midnight Pacific time; everything else shares 10,000 units. The server counts calls. At 100 the button says "YouTube search is back at 9 AM" in the reader's zone. Answers are kept for 24 hours per search text.
- **The Spotify version (`match`):** when a YouTube Music song is shared, the server searches Spotify once for artist and title and keeps the answer in `music_tracks`. A sure match plays in Spotify like any other song, and the row still says "from YouTube Music". An unsure one asks "Is this the same song?" the first time somebody taps Play. No match: the song opens in YouTube Music. Spotify's search has no daily number, only a rate limit (429 with `Retry-After`).

### 5.5 Songs on moments (`#memory`, `#memory-edit`, `#letter-write`, `#letter`, `#our-song`; M21C)

- **Memory:** `memories.song_id`. The creator adds, changes or removes it in the editor. Attaching a new song puts it in Our songs without a push of its own.
- **Letter:** the song belongs to the sealed content. `letter_bodies.song_id` plus `songs.letter_id`: until the letter is delivered, the row policy shows the song to its sharer only, and no list, count, feed row or track read gives it away. On delivery it becomes a normal song. Deleting a draft deletes its song.
- **Our song:** `couples.our_song_id`, set by either partner from a song's page (`set_our_song`). On Us under the names, and on the anniversary in Coming up and its event page.
- The picker is the same everywhere: the current song first, then search, Our songs or a link; from M21F also recently played.
- **With sound:** with "Play songs with memories and letters" on (Settings → Music, off by default), Spotify starts a memory's song when its page opens and pauses when it closes, and a letter's song starts when the envelope opens. It never interrupts music that is already playing, and never starts in the feed, on Home, with the phone on silent or with TalkBack on. Without the switch the song has a play button. Needs Spotify Premium.

### 5.6 Spotify as the player (`#connect` and `-ask`, `-on`, `-free`, `-missing`; `#play`, `#play-free`, `#mini`, `#play-all`; M21B)

Flove talks to the Spotify app on the same phone through Spotify's App Remote kit. Spotify plays, Flove shows and steers.

**Connect Spotify** (Settings → Music, and the first time a button needs it):
1. The switch shows only when `SpotifyAppRemote.isSpotifyInstalled(context)` is true; otherwise "Get Spotify free".
2. Turning it on connects with the client id, the redirect address `flove-spotify://callback` (Flove B: `flove-b-spotify://callback`) and `showAuthView(true)`: the person says yes in Spotify, once. Later connections never open that view by themselves.
3. `getUserApi().getCapabilities()` says whether this Spotify can start a chosen song. The answer goes into `music_people`, so the partner's app knows it too (Guess the song, Listen together).
4. Connected while Home, a page with a player or the mini player is in the foreground: connect in `onStart`, disconnect in `onStop`. Spotify plays on by itself, with its own notification and lock screen controls.
5. The switch is kept on this phone per account (DataStore). Turning it off forgets it here; the person can also remove Flove in their Spotify account.
6. Every failure has a plain sentence: Spotify is not installed, not signed in, offline, said no, or this Spotify account is not in the dashboard's user list yet.

**Play** on any song: `play(uri)`. The song's page then shows position, pause, next and seek from `subscribeToPlayerState`, and "Playing in Spotify". Whatever is changed in Spotify shows in Flove at once, because both show the same player.

**Mini player:** a bar above the tab bar (cover, title, play or pause, close) while Spotify plays a song that Flove started. Tap: the song's page. Close hides the bar and leaves the music alone.

**Play all:** Our songs, a month, or a filter, in order or shuffled. Flove starts the first song and puts the next ones into Spotify's queue (`queue(uri)`, five at a time, more while Flove is open), so it goes on with Flove closed. YouTube Music songs without a Spotify version are left out: "21 of 23 songs". With the playlist of M21F, a phone that can't start songs gets "Play all in Spotify", which opens the playlist there (D-381).

### 5.7 The current song

Two ways, the best one that works is used. Neither needs Spotify Premium.

| Way | From | How | Setup for the person | Good to know |
|---|---|---|---|---|
| **The kit** (main way) | M21B | `getPlayerState()` and `subscribeToPlayerState`: track, artist, playing or paused, position | "Connect Spotify", once | Exact and at once. Works without internet too, once connected |
| **Spotify's broadcast** (the start, later the fallback) | M21A | `com.spotify.music.metadatachanged` (`id`, `track`, `artist`, `album`, `length`) and `playbackstatechanged` (`playing`, `playbackPosition`), each with `timeSent` | In Spotify: Settings → Playback → **Device Broadcast Status** on. Off by default, and no app can turn it on | Spotify calls it a beta. People report that it is missing on some phones |

From M21F a connected account also answers for music that plays on another device, like a computer (`GET /me/player/currently-playing`, `user-read-currently-playing`); the button then says "Playing on another device".

**The broadcast on the phone:**
- Registered in code while Home or the picker is visible (`RECEIVER_EXPORTED` from Android 13 on). Android 8 and later don't hand it to receivers in the manifest. No service, nothing in the background.
- Spotify's page calls it sticky: registering should give the last value at once. **Not verified; first thing to try in M21A, on both phones.** If it isn't, Flove learns the song at the next change of song, and the sheet says "Skip or restart the song in Spotify".
- "Playing now" is a song with `playing = true`, or one whose start (`timeSent`) is less than its length ago. Older: "last played".
- Only `spotify:track:` ids count. Podcasts, adverts and files from the phone give no button text.
- Any app could send this broadcast, so Flove takes the id only when it has the right shape, and the server looks the song up. Title and artist from the phone show on the button, and are stored as own words only when the lookup has no answer.

What Flove sees stays on the phone until the tap. It is not stored, not logged and not sent.

### 5.8 Without Spotify Premium, and without Spotify

Flove asks nobody what they pay for: the kit answers it. Always "Spotify Premium" in full.

| Part | Spotify Premium | Spotify free | No Spotify |
|---|---|---|---|
| Today's song, Song of the moment, Our songs, songs on moments, search | all of it | the same | the same |
| Add current Spotify song | one tap | the same | picks or shares a song instead |
| Play | starts from Flove | "Open Spotify": the song's page there, and Spotify decides how it plays | the song's page in the browser, or YouTube Music |
| Mini player, Play all | yes | the mini player shows the song and can pause; Play all opens the playlist of M21F in Spotify | no |
| Memories and letters with sound | start by themselves if you like | a button that opens Spotify | the same as Play |
| Hum it | yes | yes | yes |
| Guess the song | yes | Flove offers Hum it for this song instead | the same |
| Who sent it? | with sound | with covers, no sound | the same |
| Listening now, recently played, songs you both play, playlist | yes | yes | no |
| Listen together | in step | sees the song and sends hearts, opens it in Spotify, not in step | the same, in the browser |

## 6. The guessing games

Entry: tiles under **Beyond games** on Explore (`#explore`), and "Hum a song" in Our songs. Module `feature:songgames`. They follow the twelve rules of `13-explore-games.md` §2: team only, kind, no winner.

### 6.1 Hum it (`#hum` to `#hum-judge`, M21D)

**A round:** hum up to 10 seconds → type title, artist (optional), hint (optional) → the partner gets a push, listens as often as they like, may open the hint, and guesses once or says "I have no idea" → the title appears → a guess that equals the title counts at once, otherwise the hummer says **Yes, that counts / So close / Not this time** → "Your turn to hum". From M21C the title can be picked from search.

- **Equal** means the same letters after lower-casing, dropping accents, punctuation and a leading "the" or "der/die/das". No other automatic judging, no AI.
- The words of the result: "You got it" (heart burst), "So close", "Now you know" (sparkle). Never "wrong".
- Rounds don't block each other. A round without a guess stays open until its sender takes it back.
- Works across time zones: nobody has to be there at the same time.
- Sending a round or a guess counts for the streak like a finished game turn.

### 6.2 Guess the song (`#guess` to `#guess-reveal`, `#guess-free`, `#who`, `#who-covers`, `#who-result`; M21E)

**A round:** pick a Spotify song (current song, Our songs, search, from M21F recently played) → choose where the clip starts and how long it is (**5, 10 or 20 seconds**), listen to it once → hint (optional) → the partner taps Play, their Spotify plays the clip, they guess once. Longer clip: "5 more seconds", twice, and the sender sees that it was used. Reveal, "Does it count?", saving and swapping roles are the same as in Hum it.

**How the clip plays:** `play(uri)`, `seekTo(start)`, `pause()` when the player's position reaches the end. The clip is timed from the player's own position, not from the tap. Both sides need Spotify Premium: the sender to choose the seconds, the guesser to hear them. When one of them can't (`music_people`), the song's page of the game says "Deniz's Spotify can't start songs from here" and offers **Hum it** with the title already filled in.

**The title.** Spotify is the player, so it shows the song in its notification and on the lock screen. Flove does what it can and says the rest:
- The round runs full screen: status bar and notifications are hidden while the clip plays and while the guess is typed (`WindowInsetsController`), and the screen stays on, so the lock screen doesn't appear.
- The clip starts only after Flove is full screen, and Spotify is paused right after it. After the reveal the song may play on.
- Flove's own pages, mini player, feed and pushes hold no title before the guess. `play_clip` gives the phone the track's id only.
- One line says it: "No peeking at Spotify". Between two people that is enough; whoever wants a round that can't be seen plays Hum it.

**Who sent it?** Five songs from Our songs, one after the other, each played for 10 seconds with its cover and title in full view. The question is another one: who sent it, you or Deniz, and in which month (three choices)? So Spotify gives nothing away, and it works without sound too: then the covers alone are the question. Both play the same five whenever they like, and the result shows both answers side by side with the lines you wrote back then. Needs 12 songs in Our songs. Rounds are drawn on the server so that both get the same.

### 6.3 Data

```
guess_rounds   id, couple_id, kind ('hum','clip'), sender, guesser, status ('draft','sent','guessed','done'),
               path null, duration_ms null (500..10500), peaks smallint[] null (up to 40)                        -- hum
               spotify_id null, start_ms null, clip_ms null, extra_used smallint default 0                       -- clip (M21E)
               hint_opened_at null, guess (1..80) null, gave_up bool, guessed_at null,
               verdict ('yes','close','no') null, judged_at null, audio_deleted_at null, created_at
guess_secrets  round_id pk, title (1..80), artist (1..80) null, hint (1..80) null
who_rounds     id, couple_id, started_by, song_ids uuid[5], created_at;  who_answers  round_id, user_id, answers jsonb   -- M21E
```

- `guess_secrets` is readable by the sender always and by the guesser only after the guess (like `letter_bodies`). The hint comes from `open_hint(id)` alone, which records that it was used.
- The guesser can't read `spotify_id` from the table before the guess; `play_clip(id)` returns it for one play and counts it.
- Functions: `create_round`, `send_round`, `open_hint`, `play_clip` (M21E), `guess_round(id, guess or null)`, `judge_round(id, verdict)`, `save_round(id)`, `delete_round(id)`, `round_list()`.
- M21E: `send_clip(id, spotify_id, title, artist, start_ms, clip_ms, hint)`, `more_seconds(id)` (`LIMIT_REACHED:seconds` after two), `who_list()`, `start_who_round()` (`NOT_ENOUGH:songs`, `LIMIT_REACHED:who`), `answer_who_round(id, answers)`. `round_list()` also says whether the partner's Spotify can start songs, and gives a settled round its cover (`card`). The three months of a question are drawn with the round and stored, so both choose from the same.
- `save_round` by either partner puts it in Our songs: a hum as `service = 'hum'` with `round_id`, titled with the hummer's words; a clip as the real song.

### 6.4 Recordings and privacy

- **Microphone:** `RECORD_AUDIO` is asked for on the first tap on Record, after one line that says why. Denied: a line with "Open settings"; guessing works without it. Recording stops after 10 seconds, on Stop, on a phone call, and when the page leaves the foreground. No service, no background recording.
- **Format:** `MediaRecorder`, AAC in an `.m4a`, mono, 44.1 kHz, 64 kbit/s, about 80 KB. Works on Android 8. Played with `MediaPlayer`. No new library.
- **Storage:** a new private bucket `couple-audio` (`audio/mp4`, 1 MB per file), path `{couple}/hums/{round_id}.m4a`. Insert: only the hummer, only for their own draft. Read: both partners, once sent. No update. Upload by WorkManager like memory photos; the file on the phone is deleted after the upload.
- **How long:** deleted 30 days after the round is done, unless one of them saved it. The round itself (title, guess, verdict) stays.
- **The hummer decides about their voice:** `delete_round` removes the recording at once, everywhere, also when the partner saved it. The saved song then stays as a title without sound.
- **Account, unpairing, export:** `account_files`, `purge_orphans` and the export learn the new bucket. Deleting an account deletes its recordings. After unpairing nobody can open them. The export holds the recordings I made and my guesses, never the partner's voice.
- **Nobody listens in:** no speech recognition, no analysis, no AI, no logging of titles or guesses. The insights planned for later never read hums.
- Play's data safety form (M23) names voice recordings as collected, not shared, deletable.

## 7. The Spotify account (`#now`, `#now-same`, `#recent`, `#both-play`, `#account`, `#account-off`, `#account-again`; M21F)

Optional, per person, apart from "Connect Spotify" of M21B: that one is between two apps on one phone, this one lets Flove's server ask Spotify for this person.

**Connect:** Authorization Code with PKCE in a browser tab, redirect `flove-spotify://account`. The phone sends the code and its verifier to `music` (`connect`), which exchanges them (no client secret needed) and keeps the refresh token in Vault. An access token lives one hour. A refresh token lives 180 days from the person's yes, so Flove shows "Connect Spotify again" from day 170. When a refresh returns a new token, it replaces the old one.

| Scope | For |
|---|---|
| `user-read-currently-playing` | Listening now |
| `user-read-recently-played` | Recently played |
| `user-top-read` | Songs you both play |
| `playlist-modify-private`, `playlist-read-private` | The Our songs playlist. Reading is only for noticing that it was deleted in Spotify |

Each is asked for when its feature is turned on, not all at once. The page then asks for what was allowed before as well, so a new yes never takes an old one back (D-376).

Who may see what stands in one place, `music_access(user, need)`: the Edge Function asks it whose token it may use before every call to Spotify (D-375).

- **Listening now** is part of the Song of the moment card, not a second card (and a small sound mark on Deniz's face in the hero). The song Deniz **chose** stays the big one; what is **playing** is a live line on top of it: "Now playing: Blue Kitchen", a moving mark, "Listen too" (starts at the same position, §5.6). When both are the same song there is one row, with the mark and the bar on it. The difference: a Song of the moment is a tap, stays, and may have a line; Listening now is a switch, shows only while something plays, and leaves nothing behind. Flove asks when my Home opens and every 30 seconds while it is visible (`GET /me/player/currently-playing`, one answer shared for 20 seconds), so nothing runs in the background and no push is sent. Nothing playing: no line.
- **Recently played.** The picker's first tab: my last 50 plays (`GET /me/player/recently-played`), equal songs once with a count: "4 times this week". The quickest way to pick today's song. Only I see my list.
- **Songs you both play.** Spotify gives each person's top 50 tracks for about 4 weeks, 6 months and a year (`GET /me/top/tracks`). Flove shows only what is on both lists, and "Deniz plays this a lot, you don't know it yet" for up to three songs that Deniz agreed to show. Computed on the server, kept for one day.
- **The Our songs playlist.** "Put Our songs in Spotify" creates a private playlist in my own Spotify (`POST /me/playlists`) and adds every Spotify song and every certain match, 100 at a time (`POST /playlists/{id}/items`). New songs follow by themselves, removed ones go. A person can add songs of their own: Flove only takes out what it put in (D-378). Changes arrive within about 10 minutes (D-379). Each person has their own copy, because Spotify returns a playlist's songs only to its owner.

**Privacy.** Every part is its own switch, off at first, and says what the partner will see. "Show Deniz what I'm listening to" is mine alone; while it is on, my own Home says so. Nothing I listened to is stored: listening now lives 20 seconds in memory, recently played goes only to my phone. Disconnecting deletes the token, the playlist stays in Spotify. Unpairing turns both sharing switches off. Account deletion deletes the row and the Vault secret. The export names the switches, never a token.

## 8. Listen together (`#invite`, `#wait`, `#together`, `#together-free`, `#queue`, `#left`; M21G)

Both hear the same song at the same moment, each from their own Spotify. Flove sends no sound, only where the song should be. Made for two countries.

1. "Listen together" on a song's page, on Deniz's live line, or in Play all. The partner gets a push, or a banner when Flove is open. The invitation is good for 15 minutes.
2. Both see the cover, both avatars, and hearts that fly over on a tap (a broadcast, not stored).
3. **In step:** the server keeps the track, the position and the server time of the last change (`listen_sessions`). Each phone measures its clock against the server (five calls, the fastest counts), works out where the song should be, tells its Spotify `seekTo`, and corrects when it is more than 1.5 seconds off, at most every 10 seconds.
4. Either can pause, seek, choose the next song or leave, in Flove or in Spotify itself: the kit reports it, and the other side follows. The last change wins.
5. Changes travel on a private Realtime channel per couple (`listen:<couple_id>`), with the same policy as `games:<couple_id>` (`13-explore-games.md`). After a lost connection the phone reads the row again.
6. Both phones need Flove open; the page keeps the screen on. Closing the page (X) stays in the session, and the small bar over the tabs leads back. Leaving Flove leaves the session after a minute. Whoever leaves ends it for both, and so does a phone that says nothing for 90 seconds. Spotify plays on everywhere.
7. **Without Spotify Premium** on one side (known before the invitation): that person sees the song, the bar and the hearts, and "Open Spotify" to put it on by hand. The page says that it isn't in step, and the other side plays as always.
8. A call or another app that takes the sound holds only my side. Afterwards my phone joins at the right place.

**How it is built.** `ListenTogether` (core:data) holds the session, `ServerClock` the time, `InStep` steers Spotify. A new song starts one second ahead of the server's time, so both phones have loaded it by then. The server says who is there from the phones' own reports every 30 seconds (`private.listen_people`), which only the functions read. A change sends `again` on the channel, and the other phone reads `my_listen_session()`; the silent feed event `listen_changed` does the same for a phone that isn't in the channel.

## 9. What the APIs can do

Read on 2026-12-24. Live answers could not be tried from the planning session: each milestone checks its own calls first and writes differences into `decisions.md`.

**Spotify**

| Fact | Source |
|---|---|
| One dashboard app, its owner has Spotify Premium, up to five users in its list | access tiers |
| Search returns at most 10 results per call; several tracks in one call is gone, so one call per track | February 2026 guide |
| `GET /me/player/currently-playing` answers with track, position and whether it plays; `user-read-currently-playing` is enough, and the page names no need for Spotify Premium | API reference |
| `GET /tracks/{id}`, `/me/player/*`, `/me/top/{type}`, `/me/playlists`, `/playlists/{id}/items` work | February 2026 guide |
| A profile no longer says who has Spotify Premium; the Android kit does | February 2026 guide, App Remote |
| Not available to new apps: recommendations, audio features and analysis (tempo, mood), related artists, Spotify's own playlists | changes of 2024-11-27 |
| No lyrics in any API | API reference |
| oEmbed gives title and cover without a key, no artist | oEmbed reference |
| App Remote: `play`, `queue`, `seekTo`, `skipNext`, `getPlayerState`, `subscribeToPlayerState`, `getCapabilities`. Reading the player needs only the person's yes; starting one chosen track needs Spotify Premium. The Spotify app must be installed, and connecting needs internet | App Remote reference |
| The app on the phone broadcasts song, artist, length and play state when "Device Broadcast Status" is on in its settings (off by default, beta) | Android media notifications |
| Redirect addresses: an own scheme is fine, one that the app uses for nothing else | redirect URIs |
| Access token 1 hour, refresh token 180 days | refresh tokens |

**YouTube.** YouTube Music has no API of its own; its songs are YouTube videos with the same id.

| Fact | Source |
|---|---|
| 100 `search.list` calls a day, and 10,000 units for the rest; `videos.list` costs 1, adding to a playlist 50 | quota page |
| No "listening now" and no history in the API | API reference |
| oEmbed gives title, channel and picture without a key | oEmbed |

**Keys and sound:** only the official APIs and the Spotify kit. Songs sound in the Spotify app; Flove plays and stores no audio except our own hums. The Spotify secret and the YouTube key stay on the server.

**Sources:** <https://developer.spotify.com/personal/documentation/web-api/concepts/access-tiers>, <https://developer.spotify.com/documentation/web-api/tutorials/february-2026-migration-guide>, <https://developer.spotify.com/blog/2024-11-27-changes-to-the-web-api>, <https://developer.spotify.com/documentation/web-api/concepts/scopes>, <https://developer.spotify.com/documentation/web-api/concepts/redirect_uri>, <https://developer.spotify.com/documentation/web-api/tutorials/code-pkce-flow>, <https://developer.spotify.com/personal/documentation/web-api/concepts/refresh-tokens>, <https://developer.spotify.com/documentation/web-api/reference/create-playlist>, <https://developer.spotify.com/documentation/embeds/reference/oembed>, <https://developer.spotify.com/personal/documentation/web-api/reference/get-the-users-currently-playing-track>, <https://developer.spotify.com/personal/documentation/android/tutorials/android-media-notifications>, <https://spotify.github.io/android-sdk/app-remote-lib/>, <https://spotify.github.io/android-sdk/app-remote-lib/docs/com/spotify/android/appremote/api/PlayerApi.html>, <https://developers.google.com/youtube/data/determine_quota_cost>, <https://oembed.com/>.

## 10. Free and Flove Premium

| Part | Free | Flove Premium |
|---|---|---|
| Songs, Song of the moment, search, moments, playing, Guess the song, Spotify account, Listen together | Everything | Same |
| Hum it | 3 hums a week per person, guessing always, saved hums stay | No weekly limit |

The Hum it limit is a proposal (D-S07): Burak can change it until M21D is built. It is one number in `private.hum_week_limit()`; a week starts on Monday in the couple's time zone (`LIMIT_REACHED:hums`). Test premium lifts it. The final split is settled with Play billing (M24).

## 11. Texts

All in English and German (du-form). Service names are never translated. "Open Spotify" / "Spotify öffnen", "Get Spotify free" / "Spotify gratis holen", "Play" / "Abspielen", "Song of the moment" / "Song des Moments", "Add current Spotify song" / "Aktuellen Spotify-Song zeigen".

## 12. What the old Expo app did

One song or album per person and day, searched on Spotify, with three reactions (love, feels, fire). We keep the daily pick and the reactions. Changed: title, link and artwork came from the phone unchecked; there was no push, no history and no delete; only Spotify; points and streak counted songs. Songs do not count for the streak here.

## 13. Ideas for later

- **A player inside Flove** (YouTube's or Spotify's embedded one), for a partner without Spotify Premium. Left out on purpose: Spotify is the player.
- **Opening Spotify songs in YouTube Music**, for a partner who uses only that: one YouTube search per song.
- **The current song of YouTube Music:** Android's `MediaSessionManager` gives title and artist of whatever plays in any app. It needs notification access, which lets an app read every notification, so it is an own decision.
- **An Our songs playlist in YouTube Music:** possible with a Google sign-in for YouTube and 50 units per song, about 200 songs a day.
- A widget for today's song, threads on songs, albums and playlists as shares, other music services, a yearly "Our year in songs".
