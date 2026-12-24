# M21B: Search, and songs on moments

**Goal:** find a song inside Flove, and put one where it belongs: on a memory, in a letter, and as "Our song".

**Depends on:** M21A. **Branch:** `m21b-search-moments`. PR title `M21B: Search and songs on moments`.

**Read first:** `docs/design/14-music.md` §3, §4, §5.4, §5.5, §9, mockups `music/search.html`, `music/moments.html`, `02-backend.md` §4.7 and §4.8, D-S02, D-S04, D-S05.

## Scope

**In:** `music` action `search`, one service at a time; the search budget; one song picker for the whole app (from Our songs, search, link); a song on a memory, in a letter, and `our_song_id` for the couple; feed and push for "Our song".

**Out:** mixed results, albums, suggestions, songs on calendar events other than the anniversary, any sound.

## Backend

1. Migration: `memories.song_id` and `couples.our_song_id` (both `on delete set null`), `letter_bodies.song_id`, `songs.letter_id` (`on delete cascade`), `private.music_usage`. A song must belong to the same couple as what it is attached to (checked in the functions).
2. **Letters:** the row policies of `songs`, `song_reactions` and `song_meta`, and `song_list`, `today_songs` and every count, leave out a song whose letter is not delivered yet, for everybody but the sender. `deliver-letters` and the mood trigger clear `letter_id` in the same statement that delivers.
3. New optional arguments on `create_memory`, `update_memory`, `create_letter_draft` and `update_letter_draft` (drop and recreate them with their grants; older APKs call them without the argument). `update_letter_draft` needs its own way to take a song off, like `p_clear_photo`.
4. `set_our_song(p_song or null)`: either partner. Emits `our_song_set` (feed and push), a removal is silent.
5. `music` action `search`: Spotify `GET /v1/search?type=track&limit=10`, YouTube `search.list` (`type=video`, `videoCategoryId=10`, `maxResults=10`, `safeSearch=moderate`). The budget of §5.4 is counted before the call. Results are not stored.
6. Export: which song I put where. pgTAP `151_song_moments.test.sql`: a sealed song is invisible to the receiver by direct select, list, count, feed, `song_meta` and storage of any kind, and visible after delivery by date and by mood; a foreign couple's song refused; "Our song" by both; the budget. Deno tests for `search`.

## Android

1. `SongPicker` in `core:ui`, a sheet with Our songs, Search and "Paste a link"; used by Home, Our songs, the memory editor and the letter writer.
2. Search page as the mockup. The segmented control shows only services that are switched on and have a key; with one, no control; with none, the picker leaves Search out.
3. Memory editor and detail, letter writer and opened letter, Us pill, Coming up and event page of the anniversary, "Our song" on top of Our songs, "Make it our song" on the song's page.
4. Room 16 to 17.
5. Nothing plays by itself, and the envelope animation has no sound.

## Strings

EN and DE for the picker, search, the used-up hint, moments and "Our song".

## Tests

- Unit: debounce for Spotify and none for YouTube, which services show, the letter writer keeps its song after process death, budget message.
- Screenshots, modern-en and small-de: search (Spotify, YouTube, used up), memory with a song, letter writer with a song, opened letter with a song, Us with "Our song", anniversary card.

## Acceptance criteria

- The receiver of a sealed letter finds no trace of its song anywhere before it opens, also not in the number on the Us tile.
- Spotify and YouTube results never appear on the same page.
- With both services off, the picker still offers Our songs and links.

## Phone test script

1. Our songs → Add a song → Search → Spotify → type two words → pick one → send.
2. Switch to YouTube Music, search with the button.
3. Add a song to an old memory; the partner sees it under the title and opens it.
4. Write a letter "Open when you can't sleep" with a song. On the partner's phone: Our songs and its number don't change. Share the feeling "Can't sleep", open the letter: the song is there, and now also in Our songs.
5. Make a song "Our song". Us on both phones shows it. Change it from the other phone.

## Setup by Burak

Sections I1 and I2 of `docs/setup/before-you-start.md`. For Spotify the owner of the dashboard app needs Spotify Premium.

## Test partner bot (from M04A)

"Send a letter with a song" (sealed, so the hiding can be tested) and "Choose our song". pgTAP cases.
