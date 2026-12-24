# M21B: Search, and songs on moments

**Goal:** find any song inside Flove, open it in your own music app whichever one it came from, and put it where it belongs: on a memory, in a letter, and as "Our song".

**Depends on:** M21A. **Branch:** `m21b-search-moments`. PR title `M21B: Search and songs on moments`.

**Read first:** `docs/design/14-music.md` §3, §4, §5.4, §5.5, §9, mockups `music/search.html`, `music/moments.html`, `02-backend.md` §4.7 and §4.8, D-S03, D-S05.

## Scope

**In:** `music` actions `search` and `match`; one list over both services; the search count and a day's cache; "Open songs in"; one song picker for the whole app (from Our songs, search, link); a song on a memory, in a letter, and `our_song_id` for the couple; feed and push for "Our song".

**Out:** albums, suggestions, songs on calendar events other than the anniversary, any sound (M21C).

## Backend

1. Migration: `memories.song_id` and `couples.our_song_id` (both `on delete set null`), `letter_bodies.song_id`, `songs.letter_id` (`on delete cascade`), the match columns of `music_tracks`, `private.music_usage`, `private.music_searches` (service, text, results, until; 24 hours). A song must belong to the same couple as what it is attached to (checked in the functions).
2. **Letters:** the row policies of `songs`, `song_reactions` and `music_tracks`, and `song_list`, `today_songs` and every count, leave out a song whose letter is not delivered yet, for everybody but the sender. `deliver-letters` and the mood trigger clear `letter_id` in the same statement that delivers.
3. New optional arguments on `create_memory`, `update_memory`, `create_letter_draft` and `update_letter_draft` (drop and recreate them with their grants; older APKs call them without the argument). `update_letter_draft` needs its own way to take a song off, like `p_clear_photo`.
4. `set_our_song(p_song or null)`: either partner. Emits `our_song_set` (feed and push), a removal is silent.
5. `music` action `search`: Spotify `GET /v1/search?type=track&limit=10&offset=…`, YouTube `search.list` (`part=snippet`, `type=video`, `videoCategoryId=10`, `maxResults=10`) and one `videos.list` for the lengths. The count of §5.4 before the call, the cache before the count. Picking a result writes its `music_tracks` row on the server from the cached answer.
6. `music` action `match` (§5.4): kept in `music_tracks` in both directions, "no match" too, for 30 days.
7. Export: which song I put where. pgTAP `151_song_moments.test.sql`: a sealed song is invisible to the receiver by direct select, list, count, feed, `music_tracks` and storage of any kind, and visible after delivery by date and by mood; a foreign couple's song refused; "Our song" by both; the count and its reset at midnight Pacific time. Deno tests for `search` (joining equal songs, one service down, 429) and `match`.

## Android

1. `SongPicker` in `core:ui`, a sheet with Our songs, Search and "Paste a link"; used by Home, Our songs, the memory editor and the letter writer.
2. Search page as the mockup. A service without a key is left out of the list; with neither, the picker leaves Search out.
3. "Open songs in" in Settings → Music and the second button on the song's page, with "Is this the same song?".
4. Memory editor and detail, letter writer and opened letter, Us pill, Coming up and event page of the anniversary, "Our song" on top of Our songs, "Make it our song" on the song's page.
5. Room 16 to 17.

## Strings

EN and DE for the picker, search, the used-up hint, the match question, moments and "Our song".

## Tests

- Unit: debounce, joined results, the letter writer keeps its song after process death, the used-up message in the reader's time zone, which app opens.
- Screenshots, modern-en and small-de: search (typing, both services, used up), match question, memory with a song, letter writer with a song, opened letter with a song, Us with "Our song", anniversary card.

## Acceptance criteria

- One search shows songs of both services, and equal ones once.
- A YouTube Music song from one phone opens in Spotify on the other.
- The receiver of a sealed letter finds no trace of its song anywhere before it opens, also not in the number on the Us tile.
- With both keys missing, the picker still offers Our songs and links.

## Phone test script

1. Our songs → Add a song → Search → type two words: Spotify's songs appear. "Search YouTube too": the list grows. Pick one, send.
2. Partner's phone: Settings → Music → Open songs in the other app. Open the song: it is the same one there.
3. Add a song to an old memory; the partner sees it under the title and opens it.
4. Write a letter "Open when you can't sleep" with a song. On the partner's phone: Our songs and its number don't change. Share the feeling "Can't sleep", open the letter: the song is there, and now also in Our songs.
5. Make a song "Our song". Us on both phones shows it. Change it from the other phone.

## Setup by Burak

Sections I1 (Spotify keys) and I2 (YouTube key) of `docs/setup/before-you-start.md`. The owner of the Spotify dashboard app needs Spotify Premium.

## Test partner bot (from M04A)

"Send a letter with a song" (sealed, so the hiding can be tested) and "Choose our song". pgTAP cases.
