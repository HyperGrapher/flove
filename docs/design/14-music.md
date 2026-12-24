# Music

Songs in Flove: share one, pick today's song for each other, keep them all, play them, and hum one to be guessed. Built in four milestones, **M21A** to **M21D** (§2).

**Mockups:** `docs/mockups/music/` (open `index.html`). They are the visual target for every screen named here. Where this file and a mockup disagree, this file wins.

**Decisions:** `D-S01` to `D-S08` in `docs/progress/decisions.md`. **Service rules:** §9, read at the source on 2026-12-24. They change; read them again before the release (M23).

---

## 1. Terms

| Term | Meaning |
|---|---|
| **Song** | One row in `songs`: who shared it, which service and id, own words, a line for the partner. Belongs to the couple and stays until its sharer removes it. |
| **Today's song** | The song a person picked for the current couple day. One per person and day. |
| **Our songs** | Every song of the couple, by month. |
| **Our song** | The one song both call theirs (M21B). On Us and on the anniversary. |
| **Own words** | Title and artist as the person typed them. Flove may keep them for good. |
| **Service data** | Title, artist, artwork address and length that Spotify or YouTube answered. Kept apart from the song, and only for a while (§4.2). |
| **Flove cover** | A picture drawn in code from the song's id. Used everywhere except on the song's own page. |
| **Lookup, search, player** | Asking a service what a shared link is; finding a song by text; hearing it inside Flove. |
| **Hum** | A recording of up to 10 seconds in the partner's own voice (M21D). |

"Spotify Premium" is Spotify's own subscription. "Flove Premium" is ours. Never write just "Premium" on a music screen.

German: Song des Tages (today's song), Unsere Songs (our songs), Unser Song (our song), Summ was vor (hum it), Summen (hum), Verbinden (connect), Hinweis (hint).

## 2. What is built when

| Milestone | What works afterwards | Needs from Burak |
|---|---|---|
| **M21A** Songs | Share a link from Spotify or YouTube Music, or paste it. Today's song on Home, reactions, feed, push, Our songs, delete. | Nothing. With the keys, names fill in by themselves. |
| **M21B** Search and moments | Search in Flove. A song on a memory, in a letter, and as "Our song". | Spotify and YouTube keys, for search only |
| **M21C** Play in Flove | "Connect Spotify" and playing through the Spotify app. YouTube's player on the song's page. | Spotify dashboard: two apps, a redirect address, two users |
| **M21D** Hum it | The guessing game with own recordings, saved to Our songs. | Nothing |

M21B, M21C and M21D each need only M21A, so their order can change. One milestone PR is open at a time, because CI deploys migrations to the shared dev database. All four come before M22.

## 3. Test builds and the release

The same code runs everywhere. What differs is decided by the server, and for the Spotify kit by the build.

| Part | Dev APKs and `v0.1.n` (flove-dev) | Play release (flove-prod) | Why |
|---|---|---|---|
| Share or paste a link, Today's song, Our songs, moments, open in the music app | on | **on** | Uses the link and Flove's own words and covers only |
| Hum it | on | **on** | No music service involved |
| YouTube lookup | on with a key | **on** with a key | Allowed in a commercial app with attribution, a link to the terms and a 30-day refresh |
| YouTube player | on | **on** | The official player, visible, after a tap |
| YouTube search | on with a key | **off** until Google grants more quota | 100 searches a day for the whole app |
| Spotify lookup and search | on with keys | **off** until Spotify approves in writing | A personal key is for non-commercial projects with up to five users besides the owner |
| Connect Spotify and playing | on (kit in the build) | **not in the build** | Spotify does not let a streaming app be sold or carry paid features |

**What a release user notices without the Spotify parts:** sharing from Spotify asks for the song's name (filled in when the music app sent one along), the song shows a Flove cover, and a tap opens Spotify. No screen shows an empty tab, a disabled switch or "coming soon".

### 3.1 The switches

`public.music_config()` returns what is on for the caller, one boolean each: `youtube_lookup`, `youtube_search`, `youtube_player`, `spotify_lookup`, `spotify_search`, `spotify_play`.

- Each switch is a row in `app_config` (`music_<name>`). A missing row means the default.
- Defaults: `youtube_lookup` and `youtube_player` on. The other four are on only where `private.settings` says `environment = 'dev'` (the row that the tester functions already need), so a new production database starts with them off and nobody has to remember it.
- `private.music_on(name)` is the one place that decides. The Edge Function asks it before it calls a service; the app hides what is off. The server never trusts the app here.
- "On" still needs the key. A missing key answers `lookup: "off"`, exactly like a switch that is off.
- The Spotify kit is linked only with `FLOVE_DEV_TOOLS=true`, like `feature:devtools`. The Play build is built without it.

## 4. Data (`02-backend.md` §4.13)

### 4.1 Tables

```
songs             id, couple_id, shared_by, service ('spotify','youtube'; 'hum' from M21D),
                  external_id text null (spotify: 22 letters and digits, youtube: 11 characters; null for a hum),
                  own_title (1..80) null, own_artist (1..80) null, note (1..280) null, day date null,
                  letter_id null (M21B), hum_id null (M21D), created_at
                  -- unique (couple_id, shared_by, day) where day is not null
song_reactions    song_id, user_id, reaction ('love','feels','fire'), created_at   -- pk (song_id, user_id)
song_meta         service, external_id, title, artist, artwork_url, artwork_w, artwork_h, duration_ms,
                  embeddable bool null, fetched_at, expires_at   -- pk (service, external_id); service data
music_usage       service, day date (Pacific time for YouTube), user_id null, searches int   -- M21B, private schema
```

- All writes go through functions. Members read `songs` and `song_reactions` of their couple. `song_meta` is readable only for a song the caller can see. Only the Edge Function (service role) writes it.
- `day` moves when a person picks another song on the same day; the earlier one stays in Our songs.
- `expires_at` is 28 days after `fetched_at` for YouTube (its limit is 30) and 7 days for Spotify (it allows only temporary caching and names no number; 7 is our choice).

### 4.2 Own words and service data

The list has to outlive any key, any switch and any service. So:

- A song is complete with `service`, `external_id` and `own_title`. When the lookup found nothing, `own_title` is required (`FLOVE:INVALID:title`).
- Title shown = `own_title`, else `song_meta.title`, else "A song from Spotify" / "A song from YouTube Music". The sharer can name a song later ("Give it a name").
- `song_meta` is never copied into `songs`, `feed_events`, push arguments, the export or logs.
- The nightly job refreshes rows that a song still uses and deletes the rest. A row that could not be refreshed is deleted when it expires. The phone also drops its copy at `expires_at`.
- Artwork is loaded from the service's address by Coil and never uploaded to our storage.

### 4.3 Functions

| Function | What |
|---|---|
| `share_song(p_service, p_external_id, p_title, p_artist, p_note, p_today)` | Checks service and id shape, needs a title or a fresh `song_meta` row, at most 20 songs a day per person (`LIMIT_REACHED:songs`). With `p_today`: sets `day = couple_today`, moves an earlier pick to null. Emits `song_shared`. Returns the id. |
| `edit_song(p_id, p_title, p_artist, p_note)` | Sharer only. Silent `songs_changed`. |
| `delete_song(p_id)` | Sharer only. Deletes the reactions with it; memories, letters and "Our song" lose the link. Silent `songs_changed`. |
| `react_song(p_id, p_reaction)` | Only the partner's song (`FLOVE:FORBIDDEN`). Null takes it back. The first reaction to a song emits `song_reacted`; a change does not. |
| `today_songs()` | Both picks of the couple day, with reactions, service data and the next day start. |
| `song_list(p_before, p_limit)` | Newest first, with service data and reactions. |
| `music_config()` | §3.1. |

### 4.4 Edge Function `music`

One function with an `action`: `resolve` (M21A), `search` (M21B), `refresh` (nightly, shared hook secret like `send-push`). It checks the user's token itself, like `export-data`.

**`resolve`** takes the shared text (at most 2,000 characters) and answers `{service, external_id, lookup, title?, artist?, artwork_url?}` with `lookup` one of `ok`, `off`, `not_found`, `unavailable`.

1. Take the first `https://` address in the text. Accept only these hosts: `open.spotify.com`, `spotify.link`, `music.youtube.com`, `www.youtube.com`, `youtube.com`, `m.youtube.com`, `youtu.be`.
2. Read the id with a pattern: `/track/{id}` (also after `/intl-xx/`), `watch?v={id}`, `/{id}` on `youtu.be`. Everything else in the address is thrown away, so no tracking parameter is stored. Albums, playlists, artists and Shorts answer `FLOVE:INVALID:link`.
3. `spotify.link` hides the id. Ask that host once without following redirects, 3 seconds, and accept the answer only when it points to `open.spotify.com/track/`. No other address from a user is ever fetched.
4. With the switch and the key: Spotify `GET /v1/tracks/{id}` with a client-credentials token kept in memory; YouTube `videos.list` with `part=snippet,contentDetails,status`. Then write `song_meta`.
5. A service that is slow (4 seconds) or refuses answers `unavailable`. The song can still be sent with own words.

The phone reads the id with the same rules (`SongLink` in `core:model`) to show the sheet at once and to work offline. Both use one shared list of example links in their tests.

### 4.5 Feed and push (`05-feed.md`)

| `type` | In feed | Push | Opens | Milestone |
|---|---|---|---|---|
| `song_shared` (payload `today`) | yes | yes, at most one per person and couple day; later ones are silent | Song | M21A |
| `song_reacted` (payload `reaction`) | yes | no | Song | M21A |
| `songs_changed` (silent) | no | no | none | M21A |
| `our_song_set` | yes | yes | Song | M21B |
| `hum_sent` | yes | yes | Hum | M21D |
| `hum_guessed` | yes | yes | Hum | M21D |
| `hum_judged` (payload `verdict`) | yes | yes | Hum | M21D |

Payloads never hold a title. The row reads it from Room. Push texts: "Deniz picked today's song" / "Tap to see which one"; for a hum "Deniz hummed something for you" / "Can you guess it?". A row of a deleted song disappears like a row of a deleted memory. Channel `partner`.

## 5. Screens

### 5.1 Share to Flove (`share.html`, M21A)

- **Share target:** `ShareSongActivity` with `ACTION_SEND`, `text/plain`. It has no content of its own; it hands the text to `MainActivity` in Flove's own task and finishes. Sharing from inside Spotify must not open a second Flove inside Spotify's task.
- Signed out, in set-up or unpaired: keep the link (like an invite code) and open the sheet once there is a partner.
- **Pick a song** (Home, Our songs): how to share from the music app, buttons that open Spotify or YouTube Music, and "Or paste a link". Read the clipboard only when the person taps the field's paste button.
- **The sheet:** the song (found, or typed), "Today's song for Deniz" or "Only to Our songs", a line (280), Send. If I already picked today, "Only to Our songs" is chosen and the first line reads "Make it today's song instead".
- Some music apps send the song's name in the share itself (`EXTRA_SUBJECT`, `EXTRA_TITLE`). When it is there, fill the title field with it. **Not verified:** what Spotify and YouTube Music send today; the phone test looks at it.
- Offline: the sheet works with typed words, Send waits like other writes (error with Retry, input kept).

### 5.2 Today's song on Home (`home.html`, M21A)

After Tonight, before Thinking of you. States: nobody, only mine, only the partner's, both. The partner's song is visible at once (no reveal rule). Each pick is one full row; the arrow opens the music app; reactions sit under the partner's. "Next pick in 11 h" counts to the couple's day start. Yesterday's picks leave the card at the new day.

**Two countries:** the day is the couple's day; every time is shown in the reader's own zone, and the song's page shows both.

### 5.3 Our songs and one song (`our-songs.html`, `song.html`, M21A)

- Us gets a tile "Our songs" (music colour, "23 songs"). List by month, chips All / From Deniz / From me.
- **One song, one full row, one service.** No grid, no carousel, no collage of covers.
- Song page: cover, title, artist, who and when, the line, reactions, "Open Spotify" / "Open YouTube Music", menu (Give it a name, Remove).
- **Service artwork only here**, uncropped, corners 4 dp, no text, control or animation on it, with the service's official logo under it and a link back. Until the logo files are in the repo (`before-you-start.md` I3) the page keeps the Flove cover.
- Opening: `https://open.spotify.com/track/{id}` with package `com.spotify.music`, `https://music.youtube.com/watch?v={id}` with `com.google.android.apps.youtube.music`; without the app the same address in the browser ("Open in browser"). The manifest names both packages in `<queries>`: without that, Android 11 and later say that no app is installed. The old Expo app had this bug.
- **Flove covers:** eight drawings in our gradients (`SongCover(seed)`, seed = a stable hash of service and id), like the mockups. In `core:designsystem` and the gallery, together with `Turntable` (still with animations off and off screen).

### 5.4 Search (`search.html`, M21B)

One service at a time, never a mixed list. Spotify: from 2 letters, 400 ms after the last key, at most 10 results. YouTube: only on the button, `type=video`, `videoCategoryId=10`, 10 results. Results are shown and forgotten; only the picked song gets a `song_meta` row.

**Budget for YouTube:** 100 searches a day for the whole app, reset at midnight Pacific time. The server counts first: 10 a day per person, 90 in total, then `LIMIT_REACHED:search` and the hint to share from YouTube Music.

### 5.5 Songs on moments (`moments.html`, M21B)

- **Memory:** `memories.song_id`. The creator adds, changes or removes it in the editor. Attaching a new song puts it in Our songs without a push of its own.
- **Letter:** the song belongs to the sealed content. `letter_bodies.song_id` plus `songs.letter_id`: until the letter is delivered, the row policy shows the song to its sharer only, and no list, count, feed row or `song_meta` read gives it away. On delivery it becomes a normal song. Deleting a draft deletes its song.
- **Our song:** `couples.our_song_id`, set by either partner from a song's page (`set_our_song`). On Us under the names, and on the anniversary in Coming up and its event page.
- The picker is the same everywhere: from Our songs, search, or a link.
- **Nothing plays by itself.** No sound with photos, with the envelope animation or on any page that opens. Spotify forbids tying recordings to visual media.

### 5.6 Playing (`connect.html`, `play.html`, M21C)

**Settings → Music.** Spotify: not installed ("Get Spotify free"), off, connected with Spotify Premium ("Songs play from Flove"), connected without it ("Songs open in Spotify"). YouTube Music: nothing to connect.

**Connect Spotify** (Spotify's App Remote kit, test builds):
1. The switch shows only when `SpotifyAppRemote.isSpotifyInstalled(context)` is true.
2. Turning it on connects with the client id, the redirect address `flove://spotify` and `showAuthView(true)`: the person says yes in Spotify, once. Later connections never open that view by themselves.
3. `getUserApi().getCapabilities()` says whether the person can play on demand. Yes: "Play here". No: "Open Spotify".
4. Connected only while a song's page is in the foreground: connect in `onStart`, disconnect in `onStop`. Spotify goes on playing on its own; that is its own notification's business.
5. The switch is kept on this phone per account (DataStore). Nothing about the Spotify account is sent to our server. Turning it off forgets it here; the person can also remove Flove in their Spotify account.
6. Every failure has a plain sentence: Spotify is not installed, not signed in, offline, said no, or this Spotify account is not on the test list.

**YouTube player** (all builds): the official IFrame player in a WebView on the song's page.
- Nothing is loaded from YouTube before "Play here".
- At least 200 × 200 dp and full width, nothing drawn over it, no autoplay on opening a page, one player at a time.
- It pauses when the page leaves the foreground. No background or sound-only play.
- The page is loaded with `https://com.hypergrapher.flove` as its base address, because YouTube asks an app to identify itself in the `Referer` header.
- JavaScript only in this one WebView, no bridge into the app, every other address opens in the browser.
- `embeddable = false` or a player error: "This one only plays on YouTube" and the open button.

**Never:** listening together in sync, a queue, playlists, lyrics, downloads, sound without YouTube's picture.

## 6. Hum it (`hum.html`, M21D)

Entry: a card under **Beyond games** on Explore, and "Hum a song" in Our songs. Module `feature:hum`. It follows the twelve rules of `13-explore-games.md` §2: team only, kind, no winner.

**A round:** hum up to 10 seconds → type title, artist (optional), hint (optional) → the partner gets a push, listens as often as they like, may open the hint, and guesses once or says "I have no idea" → the title appears → a guess that equals the title counts at once, otherwise the hummer says **Yes, that counts / So close / Not this time** → "Your turn to hum".

- **Equal** means the same letters after lower-casing, dropping accents, punctuation and a leading "the" or "der/die/das". No other automatic judging, no AI.
- The words of the result: "You got it" (heart burst), "So close", "Now you know" (sparkle). Never "wrong".
- Rounds don't block each other. A hum without a guess stays open until the hummer takes it back.
- Works across time zones: nobody has to be there at the same time.
- Sending a hum or a guess counts for the streak like a finished game turn.

### 6.1 Data

```
hums          id, couple_id, hummer, guesser, status ('draft','sent','guessed','done'), path, duration_ms (500..10500),
              peaks smallint[] (up to 40, for the drawing), hint_opened_at null, guess (1..80) null, gave_up bool,
              guessed_at null, verdict ('yes','close','no') null, judged_at null, audio_deleted_at null, created_at
hum_secrets   hum_id pk, title (1..80), artist (1..80) null, hint (1..80) null
```

- `hum_secrets` is readable by the hummer always and by the guesser only after the guess (like `letter_bodies`). The hint comes from `open_hum_hint(id)` alone, which records that it was used.
- Functions: `create_hum`, `send_hum`, `open_hum_hint`, `guess_hum(id, guess or null)`, `judge_hum(id, verdict)`, `save_hum(id)`, `delete_hum(id)`, `hum_list()`.
- `save_hum` by either partner creates a song (`service = 'hum'`, `hum_id`) in Our songs, titled with the hummer's words.

### 6.2 Recordings and privacy

- **Microphone:** `RECORD_AUDIO` is asked for on the first tap on Record, after one line that says why. Denied: a line with "Open settings"; guessing works without it. Recording stops after 10 seconds, on Stop, on a phone call, and when the page leaves the foreground. No service, no background recording.
- **Format:** `MediaRecorder`, AAC in an `.m4a`, mono, 44.1 kHz, 64 kbit/s, about 80 KB. Works on Android 8. Played with `MediaPlayer`. No new library.
- **Storage:** a new private bucket `couple-audio` (`audio/mp4`, 1 MB per file), path `{couple}/hums/{hum_id}.m4a`. Insert: only the hummer, only for their own draft. Read: both partners, once sent. No update. Upload by WorkManager like memory photos; the file on the phone is deleted after the upload.
- **How long:** deleted 30 days after the round is done, unless one of them saved it. The round itself (title, guess, verdict) stays.
- **The hummer decides about their voice:** `delete_hum` removes the recording at once, everywhere, also when the partner saved it. The saved song then stays as a title without sound.
- **Account, unpairing, export:** `account_files`, `purge_orphans` and the export learn the new bucket. Deleting an account deletes its recordings. After unpairing nobody can open them. The export holds the recordings I made and my guesses, never the partner's voice.
- **Nobody listens in:** no speech recognition, no analysis, no AI, no logging of titles or guesses. The insights planned for later never read hums.
- Play's data safety form (M23) names voice recordings as collected, not shared, deletable.
- One line on the recording page asks to hum and not to record the original song.

## 7. Free and Flove Premium

| Part | Free | Flove Premium |
|---|---|---|
| Everything with Spotify and YouTube (sharing, search, playing), Today's song, Our songs, moments | Everything | Same |
| Hum it | 3 hums a week per person, guessing always, saved hums stay | No weekly limit |

Neither service lets us sell access to its parts, so nothing that touches them may ever be behind Flove Premium. The Hum it limit is a proposal (D-S07): Burak can change it until M21D is built. It is one number in `private.hum_week_limit()`; a week starts on Monday in the couple's time zone (`LIMIT_REACHED:hums`).

## 8. Texts

All in English and German (du-form). Service names are never translated. Buttons follow the services' own wording: "Open Spotify" / "Spotify öffnen", "Get Spotify free" / "Spotify gratis holen". Not "Play on Flove", nothing that sounds as if a service made or supports this.

## 9. The services' rules

Read on 2026-12-24. This is our reading, not legal advice.

| Rule | Source | What we do |
|---|---|---|
| No games, including trivia quizzes | Spotify policy III.2 | Hum it has no Spotify content, no link and no suggestion |
| No product integrated with streams or content of another service | Spotify policy III.5 | **The biggest open point**, see below |
| Content never seated next to similar services; own full row; logo always; artwork uncropped and untouched | Spotify design guidelines | One song per full row, Flove covers in lists, artwork only on the song's page |
| No sound synchronised with visual media | Spotify policy III.6 | Nothing plays by itself (§5.5) |
| No lasting copies or databases of Spotify content | Spotify terms IV.3 | Own words apart from service data, 7 days (§4.2) |
| Streaming apps may not be sold; no commercial use | Spotify policy IV.1, IV.2 | Playing only in test builds, never behind Flove Premium |
| Personal keys: non-commercial, owner has Spotify Premium, up to five more users | Spotify access tiers | Lookup and search only in test builds |
| Search gives at most 10 results; the profile no longer says who has Spotify Premium | Spotify February 2026 guide | 10 results; ask the kit instead |
| Stored data refreshed or deleted within 30 days | YouTube policies III.E.4 | 28 days and a nightly refresh |
| No background player, no sound without picture, nothing over the player | YouTube policies III.I | §5.6 |
| Results of other sources not mixed into YouTube results | YouTube policies III.C.5 | One service at a time |
| No selling access to YouTube parts | YouTube policies III.G.1 | Free for everybody |
| Links to YouTube's terms and Google's privacy policy | YouTube policies III.A | Settings → Music, and the privacy policy (M23) |
| Player at least 200 × 200, `Referer` in a WebView | YouTube required minimum functionality | §5.6 |
| 100 searches and 10,000 other units a day | YouTube quota page | §5.4 |

**Spotify and YouTube songs in one list.** Spotify's policy bans integrating its content with another service's, and its design guide bans seating them side by side. In the release a Spotify song is a plain link with the person's own words and our own cover, so there is no Spotify content to seat anywhere. In test builds Spotify's title does appear in a list that also holds YouTube songs. Separate full rows follow the design guide; whether they satisfy III.5 is not certain. It is one more reason why Spotify's lookup stays off in the release until Spotify has said yes to exactly this screen.

**A lookup by shared link follows the same rules as search.** The link itself is only an address. The moment we ask Spotify for its title and artwork, the answer is Spotify content: attribution, no lasting copy, personal keys only. Spotify's keyless oEmbed address is no way around it; its widget terms cover websites and forbid storing.

**Sources:** <https://developer.spotify.com/policy>, <https://developer.spotify.com/terms>, <https://developer.spotify.com/documentation/general/design-and-branding/>, <https://developer.spotify.com/personal/documentation/web-api/concepts/access-tiers>, <https://developer.spotify.com/documentation/web-api/tutorials/february-2026-migration-guide>, <https://developer.spotify.com/documentation/embeds/terms>, <https://spotify.github.io/android-sdk/app-remote-lib/>, <https://developers.google.com/youtube/terms/developer-policies>, <https://developers.google.com/youtube/terms/required-minimum-functionality>, <https://developers.google.com/youtube/data/determine_quota_cost>, <https://developers.google.com/youtube/terms/branding-guidelines>.

## 10. What the old Expo app did

One song or album per person and day, searched on Spotify, with three reactions (love, feels, fire). We keep the daily pick and the reactions. Changed: title, link and artwork came from the phone unchecked; there was no push, no history and no delete; only Spotify; points and streak counted songs. Songs do not count for the streak here.

## 11. Later, not in M21A to M21D

A widget for today's song, threads on songs, other music services, albums and playlists, listening together, a shared playlist in Spotify.
