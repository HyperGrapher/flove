# Music

Songs in Flove: share one, pick today's song for each other, keep them all, play them, guess them, and listen at the same time in two countries. Built in seven milestones, **M21A** to **M21G** (§2).

**Mockups:** `docs/mockups/music/` (open `index.html`). They are the visual target for every screen named here. Where this file and a mockup disagree, this file wins.

**Decisions:** `D-S01` to `D-S11` in `docs/progress/decisions.md`. **What each API can do:** §9, read in the services' documentation on 2026-12-24.

---

## 1. Terms

| Term | Meaning |
|---|---|
| **Song** | One row in `songs`: who shared it, which track, a line for the partner. Belongs to the couple and stays until its sharer removes it. |
| **Track** | One row in `music_tracks`: title, artist, cover address, length. One per service and id, shared by all songs that use it. |
| **Today's song** | The song a person picked for the current couple day. One per person and day. |
| **Our songs** | Every song of the couple, by month. |
| **Our song** | The one song both call theirs (M21B). On Us and on the anniversary. |
| **Own words** | Title and artist as the person typed them. They win over the track's. |
| **Flove cover** | A picture drawn in code from the song's id. Used when a track has no cover, and for hums. |
| **Lookup** | Asking a service what a shared link is. |
| **Match** | The same song in the other service (M21B). |
| **Round** | One turn of a guessing game: a hum (M21D) or a clip of a real song (M21E). |

"Spotify Premium" is Spotify's own subscription. "Flove Premium" is ours. Never write just "Premium" on a music screen.

German: Song des Tages (today's song), Unsere Songs (our songs), Unser Song (our song), Summ was vor (hum it), Errate den Song (guess the song), Hört gerade (listening now), Zusammen hören (listen together), Verbinden (connect), Hinweis (hint).

## 2. What is built when

| Milestone | What works afterwards | Needs from Burak |
|---|---|---|
| **M21A** Songs | Share a link from Spotify or YouTube Music, or paste it; name and cover fill in by themselves. Today's song on Home, reactions, feed, push, Our songs as a list or as covers, delete. | Nothing |
| **M21B** Search and moments | One search over both services. The same song in the partner's app. A song on a memory, in a letter, and as "Our song". | Spotify keys, YouTube key |
| **M21C** Play in Flove | Connect Spotify and play through it, YouTube's player, a mini player, Play all, memories and letters with sound. | Spotify dashboard: package names, redirect addresses, two users |
| **M21D** Hum it | The guessing game with own recordings, saved to Our songs. | Nothing |
| **M21E** Guess the song | The same game with a clip of the real song, and "Who sent it?" from Our songs. | Nothing new |
| **M21F** Spotify account | Listening now, recently played, songs you both play, an "Our songs" playlist in Spotify. | Nothing new |
| **M21G** Listen together | Both hear the same song at the same moment, each in their own app. | Nothing new |

**Order:** B, C and D each need only A. E needs C and D. F needs B. G needs B and C. One milestone PR is open at a time, because CI deploys migrations to the shared dev database. All of them come before M22.

## 3. What is switched on

A part works as soon as what it needs is there. There is no difference between test builds and other builds.

| Part | Needs |
|---|---|
| Share, paste, Today's song, Our songs, moments, Hum it | nothing |
| Name and cover from a link | nothing (the services' open oEmbed addresses, §4.4) |
| Artist and length of a Spotify track, Spotify search, matches | `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET` |
| Length and "can it be embedded" of a YouTube video, YouTube search | `YOUTUBE_API_KEY` |
| Playing a chosen song through the Spotify app | the Spotify app, Spotify Premium, the person's yes |
| Playing in Spotify's or YouTube's embedded player | nothing |
| Listening now, recently played, playlists | the person's yes in Spotify (M21F) |

The Edge Function `music` answers `config` with what is on, one boolean each: `spotify_search`, `youtube_search`, `spotify_play`, `spotify_account`, `listen_together`; the app keeps the answer for a day. A part is on when its key exists and `app_config` has no row `music_<name>` = false. That row is a plain off switch for the day something breaks, read by `private.music_on(name)`. The app hides what is off. No screen shows an empty tab, a disabled switch or "coming soon".

## 4. Data (`02-backend.md` §4.13)

### 4.1 Tables

```
music_tracks      service ('spotify','youtube'), external_id (spotify: 22 letters and digits, youtube: 11 characters),
                  title, artist null, cover_url null, cover_w, cover_h, duration_ms null, embeddable bool null,
                  match_service null, match_id null, matched_at null (M21B), fetched_at      -- pk (service, external_id)
songs             id, couple_id, shared_by, service ('spotify','youtube'; 'hum' from M21D), external_id null (null for a hum),
                  own_title (1..80) null, own_artist (1..80) null, note (1..280) null, day date null,
                  letter_id null (M21B), round_id null (M21D), created_at
                  -- unique (couple_id, shared_by, day) where day is not null
song_reactions    song_id, user_id, reaction ('love','feels','fire'), created_at   -- pk (song_id, user_id)
music_usage       service, day date (Pacific time for YouTube), searches int       -- M21B, private schema
music_accounts    user_id pk, refresh_token (Vault), scopes, connected_at, expires_at, show_now bool, share_taste bool,
                  playlist_id null                                                  -- M21F, private schema
listen_sessions   couple_id pk, track, started_by, started_at, position_ms, state   -- M21G
```

- All writes go through functions. Members read `songs` and `song_reactions` of their couple. `music_tracks` is readable only for a song the caller can see, so a sealed letter's song can't be found there. Only the Edge Function (service role) writes tracks.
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
| `song_list(p_before, p_limit)` | Newest first, with track and reactions. |

### 4.4 Edge Function `music`

One function with an `action`: `resolve` and `config` (M21A), `search` and `match` (M21B), the account actions (M21F, §7). It checks the user's token itself, like `export-data`.

**`resolve`** takes the shared text (at most 2,000 characters) and answers `{service, external_id, lookup, title?, artist?, cover_url?}` with `lookup` one of `ok`, `not_found`, `unavailable`.

1. Take the first `https://` address in the text. Accept only these hosts: `open.spotify.com`, `spotify.link`, `music.youtube.com`, `www.youtube.com`, `youtube.com`, `m.youtube.com`, `youtu.be`.
2. Read the id with a pattern: `/track/{id}` (also after `/intl-xx/`), `watch?v={id}`, `/{id}` on `youtu.be`. Everything else in the address is thrown away, so no tracking parameter is stored. Albums, playlists, artists and Shorts answer `FLOVE:INVALID:link`.
3. `spotify.link` hides the id. Ask that host once without following redirects, 3 seconds, and accept the answer only when it points to `open.spotify.com/track/`. No other address from a user is ever fetched.
4. **Without a key:** `https://open.spotify.com/oembed?url=…` (title and cover; it has no artist field) or `https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v={id}` (title, channel name, picture). Always built from the id, never from the user's text.
5. **With the key, first:** Spotify `GET /v1/tracks/{id}` with a client-credentials token kept in memory (adds artist, album cover, length); YouTube `videos.list` with `part=snippet,contentDetails,status` (adds length and `embeddable`; 1 unit). If that fails, step 4.
6. Write `music_tracks`. A service that is slow (4 seconds) or refuses answers `unavailable`, and the song can be sent with own words.

The phone reads the id with the same rules (`SongLink` in `core:model`) to show the sheet at once and to work offline. Both use one shared list of example links in their tests.

### 4.5 Feed and push (`05-feed.md`)

| `type` | In feed | Push | Opens | Milestone |
|---|---|---|---|---|
| `song_shared` (payload `today`) | yes | yes, at most one per person and couple day; later ones are silent | Song | M21A |
| `song_reacted` (payload `reaction`) | yes | no | Song | M21A |
| `songs_changed` (silent) | no | no | none | M21A |
| `our_song_set` | yes | yes | Song | M21B |
| `round_sent` (payload `kind`) | yes | yes | Round | M21D |
| `round_guessed` (payload `kind`) | yes | yes | Round | M21D |
| `round_judged` (payload `kind`, `verdict`) | yes | yes | Round | M21D |
| `listen_invite` | yes | yes | Listen together | M21G |

Payloads never hold a title, like every hidden value in the feed. The row reads title and cover from Room. Push texts: "Deniz picked today's song" / "Tap to see which one"; for a hum "Deniz hummed something for you" / "Can you guess it?"; for an invite "Deniz wants to listen with you" / "Tap to join". A row of a deleted song disappears like a row of a deleted memory. Channel `partner`.

## 5. Screens

### 5.1 Share to Flove (`share.html`, M21A)

- **Share target:** `ShareSongActivity` with `ACTION_SEND`, `text/plain`. It has no content of its own; it hands the text to `MainActivity` in Flove's own task and finishes. Sharing from inside Spotify must not open a second Flove inside Spotify's task.
- Signed out, in set-up or unpaired: keep the link (like an invite code) and open the sheet once there is a partner.
- **Pick a song** (Home, Our songs): how to share from the music app, buttons that open Spotify or YouTube Music, and "Or paste a link". Read the clipboard only when the person taps the field's paste button. From M21B it starts with search.
- **The sheet:** the song with its cover (or typed), "Today's song for Deniz" or "Only to Our songs", a line (280), Send. If I already picked today, "Only to Our songs" is chosen and the first line reads "Make it today's song instead".
- Without a Spotify key the artist is not known: the row shows the title and "Add the artist".
- Some music apps send the song's name in the share itself (`EXTRA_SUBJECT`, `EXTRA_TITLE`). When the lookup is unavailable, fill the title field with it. **Not verified:** what the two apps send today; the phone test looks at it.
- Offline: the sheet works with typed words, Send waits like other writes (error with Retry, input kept).

### 5.2 Today's song on Home (`home.html`, M21A)

After Tonight, before Thinking of you. States: nobody, only mine, only the partner's, both. The partner's song is visible at once (no reveal rule). Each pick has its cover, the arrow opens the music app (from M21C a play button), reactions sit under the partner's. "Next pick in 11 h" counts to the couple's day start. Yesterday's picks leave the card at the new day.

**Two countries:** the day is the couple's day; every time is shown in the reader's own zone, and the song's page shows both.

### 5.3 Our songs and one song (`our-songs.html`, `song.html`, M21A)

- Us gets a tile "Our songs" (music colour, "23 songs"). By month, chips All / From Deniz / From me, and a switch between **list** and **covers** (three in a row, a small avatar shows who sent it). The choice is kept on the phone.
- Song page: large cover, the page's glow takes its colour from it (`androidx.palette`, or the Flove gradient), title, artist, who and when, the line, reactions, "Open Spotify" / "Open YouTube Music", menu (Give it a name, Remove).
- Opening: `https://open.spotify.com/track/{id}` with package `com.spotify.music`, `https://music.youtube.com/watch?v={id}` with `com.google.android.apps.youtube.music`; without the app the same address in the browser ("Open in browser"). The manifest names both packages in `<queries>`: without that, Android 11 and later say that no app is installed. The old Expo app had this bug.
- **Flove covers:** eight drawings in our gradients (`SongCover(seed)`, seed = a stable hash of service and id), like the mockups. In `core:designsystem` and the gallery, together with `Turntable` (still with animations off and off screen).

### 5.4 Search and the same song in your app (`search.html`, M21B)

- **One field, one list.** Spotify answers while typing (from 2 letters, 400 ms after the last key, 10 results, more with `offset`). YouTube answers on the keyboard's search key or "Search YouTube too" (`type=video`, `videoCategoryId=10`, 10 results). Each result has its cover, artist, length and a small service name. `search.list` gives no length, so one `videos.list` call for all ten ids follows (1 unit). Equal songs (same cleaned title and artist, length within 5 seconds) become one row with both names.
- **YouTube's budget:** `search.list` can be called 100 times a day per Google Cloud project, reset at midnight Pacific time; everything else shares 10,000 units. The server counts calls. At 100 the button says "YouTube search is back at 9 AM" in the reader's zone, and links and Spotify go on working. Answers are kept for 24 hours per search text, so the same search costs nothing twice.
- **The same song in your app:** when Deniz shares from YouTube Music and I listen with Spotify, the song's page offers "Open Spotify" too. `match` searches the other service for artist and title once per track and keeps the answer in `music_tracks`: Spotify has no daily number, only a rate limit (429 with `Retry-After`); YouTube costs one of the 100 searches, so it is asked only when somebody taps. A match that is not certain asks "Is this the same song?" first.
- **My music app:** Settings → Music, "Open songs in" Spotify / YouTube Music / where they came from.

### 5.5 Songs on moments (`moments.html`, M21B)

- **Memory:** `memories.song_id`. The creator adds, changes or removes it in the editor. Attaching a new song puts it in Our songs without a push of its own.
- **Letter:** the song belongs to the sealed content. `letter_bodies.song_id` plus `songs.letter_id`: until the letter is delivered, the row policy shows the song to its sharer only, and no list, count, feed row or track read gives it away. On delivery it becomes a normal song. Deleting a draft deletes its song.
- **Our song:** `couples.our_song_id`, set by either partner from a song's page (`set_our_song`). On Us under the names, and on the anniversary in Coming up and its event page.
- The picker is the same everywhere: from Our songs, search, or a link; from M21F also recently played.

### 5.6 Playing (`connect.html`, `play.html`, M21C)

**Three ways to play, best first.** The app picks one; the person only sees "Play".

| Way | Who | What it can do |
|---|---|---|
| Spotify app (App Remote kit) | Spotify installed, connected, Spotify Premium | Play, pause, seek, next, queue, position, cover. Sound goes on when Flove closes |
| Spotify's embedded player | everybody else, for Spotify songs | Play, pause, seek. A clip of up to 30 seconds, or the whole song where the web view supports Spotify's encrypted sound and the person is signed in there |
| YouTube's embedded player | everybody, for YouTube songs | Play, pause, seek, start and end time, a list of videos. Whole song with its video |

A song whose match is playable in a better way uses the match: a YouTube song plays through Spotify for somebody with Spotify Premium.

**Settings → Music.** Spotify: not installed ("Get Spotify free"), off, connected with Spotify Premium ("Songs play from Flove"), connected without it ("Songs play as a clip, or open in Spotify"). "Open songs in" from M21B. "Play songs with memories and letters".

**Connect Spotify:**
1. The switch shows only when `SpotifyAppRemote.isSpotifyInstalled(context)` is true.
2. Turning it on connects with the client id, the redirect address `flove-spotify://callback` (Flove B: `flove-b-spotify://callback`) and `showAuthView(true)`: the person says yes in Spotify, once. Later connections never open that view by themselves.
3. `getUserApi().getCapabilities()` says whether the person can play on demand. The Web API no longer returns this.
4. Connected while a page with a player or the mini player is in the foreground: connect in `onStart`, disconnect in `onStop`. Spotify goes on playing on its own; that is its own notification's business.
5. The switch is kept on this phone per account (DataStore). Turning it off forgets it here; the person can also remove Flove in their Spotify account.
6. Every failure has a plain sentence: Spotify is not installed, not signed in, offline, said no, or this Spotify account is not in the dashboard's user list yet.

**Embedded players** are web views with JavaScript, one at a time, created on "Play".
- YouTube: the IFrame player, at least 200 × 200 dp and full width on the song's page. The page is loaded with `https://com.hypergrapher.flove` as its base address, because the player answers error 153 when it gets no `Referer`. `embeddable = false` or error 101/150: use the match, else "This one only plays on YouTube" and the open button.
- Spotify: the iFrame API, `loadEntity`, 152 dp high.
- No bridge into the app except the player events; every other address opens in the browser.
- A web view stops when Android puts the app to sleep, so sound with the screen off needs the Spotify app or the music app itself.

**Mini player:** a bar above the tab bar (cover, title, play or pause, close) while something plays through Flove. For a YouTube song it holds the small video. Tap: the song's page.

**Play all:** Our songs, a month, or a filter, in order or shuffled. Flove starts the next song when the player says that one ended (`subscribeToPlayerState`, `onStateChange`). Songs that can't be played are skipped. When everything left plays through the Spotify app, the next five are put in Spotify's queue (`queue(uri)`), so it goes on with Flove closed.

**Moments with sound:** with "Play songs with memories and letters" on, a memory's song starts softly when its page opens and stops when it closes, and a letter's song starts when the envelope opens. Off by default; without it the song has a play button. Never in the feed or on Home. Silent when the phone is on silent, when other sound is playing, or with TalkBack on.

## 6. The guessing games

Entry: cards under **Beyond games** on Explore, and "Hum a song" in Our songs. Module `feature:songgames`. They follow the twelve rules of `13-explore-games.md` §2: team only, kind, no winner.

### 6.1 Hum it (`hum.html`, M21D)

**A round:** hum up to 10 seconds → type title, artist (optional), hint (optional) → the partner gets a push, listens as often as they like, may open the hint, and guesses once or says "I have no idea" → the title appears → a guess that equals the title counts at once, otherwise the hummer says **Yes, that counts / So close / Not this time** → "Your turn to hum". From M21B the title can be picked from search.

- **Equal** means the same letters after lower-casing, dropping accents, punctuation and a leading "the" or "der/die/das". No other automatic judging, no AI.
- The words of the result: "You got it" (heart burst), "So close", "Now you know" (sparkle). Never "wrong".
- Rounds don't block each other. A round without a guess stays open until its sender takes it back.
- Works across time zones: nobody has to be there at the same time.
- Sending a round or a guess counts for the streak like a finished game turn.

### 6.2 Guess the song (`guess.html`, M21E)

**A round:** pick a real song (Our songs, search, a link, from M21F recently played) → choose where the clip starts and how long it is (**5, 10 or 20 seconds**), listen to it once → hint (optional) → the partner taps Play, hears the clip, guesses once. Longer clip: "Give me 5 more seconds", twice, and the sender sees that it was used. Reveal, "Does it count?", saving and swapping roles are the same as in Hum it.

**How the clip plays:** the way of §5.6 that the listener has.
- Spotify app: `play(uri)`, `seekTo(start)`, `pause()` when the player's position reaches the end. The clip is timed from the player's own position, not from the tap.
- YouTube: `loadVideoById({videoId, startSeconds, endSeconds})`. The player starts at the nearest key frame, up to about two seconds early.
- Spotify's embedded player: `loadEntity(uri, false, startAt)`, then `pause()`. Where only a clip of up to 30 seconds is available, the start time is counted inside it, so the sender chooses with the same limit ("Deniz hears up to 30 seconds of this one"). **Not verified:** whether the start time works inside such a clip; try it first.

**Keeping the title hidden.** Flove's own screen shows the record player instead of the cover, and the embedded player sits behind it until the reveal. The function that starts the clip gives the phone the track's id only, no title. **What can't be hidden:** the Spotify app shows the song in its own notification and on the lock screen while it plays. The page says "No peeking at the notification", and with a match on YouTube the sender can choose "Play it through YouTube" for a round that gives nothing away.

**Who sent it?** Five songs from Our songs, one after the other, played as 10-second clips. For each: who sent it, you or Deniz, and in which month (three choices)? Both play the same five whenever they like, and the result shows both answers side by side with the lines you wrote back then. Needs 12 songs in Our songs. Rounds are drawn on the server so that both get the same.

### 6.3 Data

```
guess_rounds   id, couple_id, kind ('hum','clip'), sender, guesser, status ('draft','sent','guessed','done'),
               path null, duration_ms null (500..10500), peaks smallint[] null (up to 40)                        -- hum
               service null, external_id null, start_ms null, clip_ms null, extra_used smallint default 0        -- clip (M21E)
               hint_opened_at null, guess (1..80) null, gave_up bool, guessed_at null,
               verdict ('yes','close','no') null, judged_at null, audio_deleted_at null, created_at
guess_secrets  round_id pk, title (1..80), artist (1..80) null, hint (1..80) null
who_rounds     id, couple_id, started_by, song_ids uuid[5], created_at;  who_answers  round_id, user_id, answers jsonb   -- M21E
```

- `guess_secrets` is readable by the sender always and by the guesser only after the guess (like `letter_bodies`). The hint comes from `open_hint(id)` alone, which records that it was used.
- The guesser can't read `service` and `external_id` from the table before the guess; `play_clip(id)` returns them for one play and counts it.
- Functions: `create_round`, `send_round`, `open_hint`, `play_clip` (M21E), `guess_round(id, guess or null)`, `judge_round(id, verdict)`, `save_round(id)`, `delete_round(id)`, `round_list()`.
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

## 7. The Spotify account (`account.html`, M21F)

Optional, per person, apart from "Connect Spotify" of M21C: that one is between two apps on one phone, this one lets Flove's server ask Spotify for this person.

**Connect:** Authorization Code with PKCE in a browser tab, redirect `flove-spotify://account`. The phone sends the code and its verifier to `music` (`connect`), which exchanges them (no client secret needed) and keeps the refresh token in Vault. An access token lives one hour. A refresh token lives 180 days from the person's yes, so Flove shows "Connect Spotify again" from day 170. When a refresh returns a new token, it replaces the old one.

| Scope | For |
|---|---|
| `user-read-currently-playing` | Listening now |
| `user-read-recently-played` | Recently played |
| `user-top-read` | Songs you both play |
| `playlist-modify-private` | The Our songs playlist |

Each is asked for when its feature is turned on, not all at once.

- **Listening now.** On Home, above Today's song: "Deniz is listening to Slow Ferry", cover, a moving bar, "Listen too" (plays from the same position, §5.6), "Send a heart". Flove asks when my Home opens and every 30 seconds while it is visible (`GET /me/player/currently-playing`, one answer shared for 20 seconds), so nothing runs in the background and no push is sent. Nothing playing: no card.
- **Recently played.** The picker's first tab: my last 50 plays (`GET /me/player/recently-played`), equal songs once with a count: "4 times this week". The quickest way to pick today's song. Only I see my list.
- **Songs you both play.** Spotify gives each person's top 50 tracks for about 4 weeks, 6 months and a year (`GET /me/top/tracks`). Flove shows only what is on both lists, and "Deniz plays this a lot, you don't know it yet" for up to three songs that Deniz agreed to show. Computed on the server, kept for one day.
- **The Our songs playlist.** "Put Our songs in Spotify" creates a private playlist in my own Spotify (`POST /me/playlists`) and adds every Spotify song and every certain match, 100 at a time (`POST /playlists/{id}/items`). New songs follow by themselves, removed ones go. Each person has their own copy, because Spotify returns a playlist's songs only to its owner.

**Privacy.** Every part is its own switch, off at first, and says what the partner will see. "Show Deniz what I'm listening to" is mine alone; while it is on, my own Home says so. Nothing I listened to is stored: listening now lives 20 seconds in memory, recently played goes only to my phone. Disconnecting deletes the token, the playlist stays in Spotify. Unpairing turns both sharing switches off. Account deletion deletes the row and the Vault secret. The export names the switches, never a token.

## 8. Listen together (`together.html`, M21G)

Both hear the same song at the same moment, each through their own way of §5.6 and in their own service (match). Made for two countries.

1. "Listen together" on a song's page or in Play all. The partner gets a push, or a banner when Flove is open. The invitation is good for 15 minutes.
2. Both see the cover, both avatars, and hearts that fly over on a tap (a broadcast, not stored).
3. **In step:** the server keeps the track, the position and the server time of the last change (`listen_sessions`). Each phone measures its clock against the server (five calls, the fastest counts), works out where the song should be, starts there with `seekTo`, and corrects when it is more than 1.5 seconds off, at most every 10 seconds. YouTube seeks to key frames, so expect about a second of difference; nobody hears it from another country.
4. Either can pause, seek, choose the next song or leave. The last change wins.
5. Changes travel on a private Realtime channel per couple (`listen:<couple_id>`), with the same policy as `games:<couple_id>` (`13-explore-games.md`). After a lost connection the phone reads the row again.
6. Both phones need Flove open. Leaving Flove leaves the session after a minute; a song in the Spotify app plays on.
7. Somebody whose way is a clip of up to 30 seconds is told before joining, and offered the YouTube match, which plays whole.

## 9. What the APIs can do

Read on 2026-12-24. Live answers could not be tried from the planning session: each milestone checks its own calls first and writes differences into `decisions.md`.

**Spotify**

| Fact | Source |
|---|---|
| One dashboard app, its owner has Spotify Premium, up to five users in its list | access tiers |
| Search returns at most 10 results per call; several tracks in one call is gone, so one call per track | February 2026 guide |
| `GET /tracks/{id}`, `/me/player/*`, `/me/top/{type}`, `/me/playlists`, `/playlists/{id}/items` work | February 2026 guide |
| A profile no longer says who has Spotify Premium; the Android kit does | February 2026 guide, App Remote |
| Not available to new apps: recommendations, audio features and analysis (tempo, mood), related artists, Spotify's own playlists | changes of 2024-11-27 |
| No lyrics in any API | API reference |
| oEmbed gives title and cover without a key, no artist | oEmbed reference |
| App Remote: `play`, `queue`, `seekTo`, `skipNext`, `subscribeToPlayerState`, `getCapabilities`; one track on demand needs Spotify Premium | App Remote reference |
| The embedded player plays a clip of less than 30 seconds where the browser can't play encrypted sound | embeds, troubleshooting |
| Redirect addresses: an own scheme is fine, one that the app uses for nothing else | redirect URIs |
| Access token 1 hour, refresh token 180 days | refresh tokens |

**YouTube.** YouTube Music has no API of its own; its songs are YouTube videos with the same id.

| Fact | Source |
|---|---|
| 100 `search.list` calls a day, and 10,000 units for the rest; `videos.list` costs 1, adding to a playlist 50 | quota page |
| The IFrame player starts and ends where asked, plays lists, reports time and state | IFrame reference |
| At least 200 × 200 px; error 153 without a `Referer`; errors 101 and 150 when the owner allows no embedding | IFrame reference |
| No "listening now" and no history in the API | API reference |
| oEmbed gives title, channel and picture without a key | oEmbed |

**Keys and sound:** only the official APIs, kits and players. No audio is downloaded or stored, except our own hums. The Spotify secret and the YouTube key stay on the server.

**Sources:** <https://developer.spotify.com/personal/documentation/web-api/concepts/access-tiers>, <https://developer.spotify.com/documentation/web-api/tutorials/february-2026-migration-guide>, <https://developer.spotify.com/blog/2024-11-27-changes-to-the-web-api>, <https://developer.spotify.com/documentation/web-api/concepts/scopes>, <https://developer.spotify.com/documentation/web-api/concepts/redirect_uri>, <https://developer.spotify.com/documentation/web-api/tutorials/code-pkce-flow>, <https://developer.spotify.com/personal/documentation/web-api/concepts/refresh-tokens>, <https://developer.spotify.com/documentation/web-api/reference/create-playlist>, <https://developer.spotify.com/documentation/embeds/reference/oembed>, <https://developer.spotify.com/documentation/embeds/references/iframe-api>, <https://developer.spotify.com/documentation/embeds/tutorials/troubleshooting>, <https://spotify.github.io/android-sdk/app-remote-lib/docs/com/spotify/android/appremote/api/PlayerApi.html>, <https://developers.google.com/youtube/iframe_api_reference>, <https://developers.google.com/youtube/player_parameters>, <https://developers.google.com/youtube/data/determine_quota_cost>, <https://oembed.com/>.

## 10. Free and Flove Premium

| Part | Free | Flove Premium |
|---|---|---|
| Songs, search, moments, playing, Guess the song, Spotify account, Listen together | Everything | Same |
| Hum it | 3 hums a week per person, guessing always, saved hums stay | No weekly limit |

The Hum it limit is a proposal (D-S07): Burak can change it until M21D is built. It is one number in `private.hum_week_limit()`; a week starts on Monday in the couple's time zone (`LIMIT_REACHED:hums`). Test premium lifts it. The final split is settled with Play billing (M24).

## 11. Texts

All in English and German (du-form). Service names are never translated. "Open Spotify" / "Spotify öffnen", "Get Spotify free" / "Spotify gratis holen", "Play" / "Abspielen".

## 12. What the old Expo app did

One song or album per person and day, searched on Spotify, with three reactions (love, feels, fire). We keep the daily pick and the reactions. Changed: title, link and artwork came from the phone unchecked; there was no push, no history and no delete; only Spotify; points and streak counted songs. Songs do not count for the streak here.

## 13. Ideas for later

- **Listening now for YouTube Music:** Android's `MediaSessionManager` gives title and artist of whatever plays in any app. It needs notification access, which lets an app read every notification, so it is an own decision.
- **An Our songs playlist in YouTube Music:** possible with a Google sign-in for YouTube and 50 units per song, about 200 songs a day.
- A widget for today's song, threads on songs, albums and playlists as shares, other music services, a yearly "Our year in songs".
