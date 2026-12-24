# M21C: Search, and songs on moments

**Goal:** find any song inside Flove, play a YouTube Music song in Spotify, and put songs where they belong: on a memory, in a letter, and as "Our song", started by Spotify if you like.

**Depends on:** M21A and M21B (playing). **Branch:** `m21c-search-moments`. PR title `M21C: Search and songs on moments`.

**Read first:** `docs/design/14-music.md` §3, §4, §5.4, §5.5, §5.8, §9, mockups `docs/mockups/music/index.html`, group M21C, `02-backend.md` §4.7 and §4.8, D-S03, D-S05.

## Scope

**In:** `music` actions `search` and `match`; Spotify first, YouTube Music as a second step; the search count and a day's cache; the Spotify version of a YouTube Music song; one song picker for the whole app (current song, search, Our songs, link); a song on a memory, in a letter, and `our_song_id` for the couple; feed and push for "Our song"; memories and letters that start their song.

**Out:** albums, suggestions, songs on calendar events other than the anniversary, opening Spotify songs in YouTube Music.

## Backend

1. Migration: `memories.song_id` and `couples.our_song_id` (both `on delete set null`), `letter_bodies.song_id`, `songs.letter_id` (`on delete cascade`), the match columns of `music_tracks`, `private.music_usage`, `private.music_searches` (service, text, results, until; 24 hours). A song must belong to the same couple as what it is attached to (checked in the functions).
2. **Letters:** the row policies of `songs`, `song_reactions` and `music_tracks`, and `song_list`, `today_songs` and every count, leave out a song whose letter is not delivered yet, for everybody but the sender. `deliver-letters` and the mood trigger clear `letter_id` in the same statement that delivers.
3. New optional arguments on `create_memory`, `update_memory`, `create_letter_draft` and `update_letter_draft` (drop and recreate them with their grants; older APKs call them without the argument). `update_letter_draft` needs its own way to take a song off, like `p_clear_photo`.
4. `set_our_song(p_song or null)`: either partner. Emits `our_song_set` (feed and push), a removal is silent.
5. `music` action `search`: Spotify `GET /v1/search?type=track&limit=10&offset=…`; only on the second button YouTube `search.list` (`part=snippet`, `type=video`, `videoCategoryId=10`, `maxResults=10`) and one `videos.list` for the lengths. The count of §5.4 before the call, the cache before the count. Picking a result writes its `music_tracks` row on the server from the cached answer.
6. `music` action `match` (§5.4): only from YouTube Music to Spotify, on sharing and for older songs on first play. Kept in `music_tracks`, "no match" too, for 30 days.
7. Export: which song I put where. pgTAP `151_song_moments.test.sql`: a sealed song is invisible to the receiver by direct select, list, count, feed, `music_tracks` and storage of any kind, and visible after delivery by date and by mood; a foreign couple's song refused; "Our song" by both; the count and its reset at midnight Pacific time. Deno tests for `search` (joining equal songs, one service down, 429) and `match`.

## Android

1. `SongPicker` in `core:ui`, a sheet with the current song on top, Search, Our songs and "Paste a link"; used by Home, Our songs, the memory editor and the letter writer.
2. Search page as the mockup. Without the Spotify key the picker leaves Search out; without the YouTube key the second button is missing.
3. Play uses the Spotify version of a YouTube Music song; "Is this the same song?" once when the match is unsure.
4. Memory editor and detail, letter writer and opened letter, Us pill, Coming up and event page of the anniversary, "Our song" on top of Our songs, "Make it our song" on the song's page.
5. "Play songs with memories and letters" in Settings → Music and its rules (§5.5), on M21B's `PlaybackController`.
6. Room 16 to 17.

## Strings

EN and DE for the picker, search, the used-up hint, the match question, moments and "Our song".

## Tests

- Unit: debounce, joined results, the letter writer keeps its song after process death, the used-up message in the reader's time zone, which version plays, moments off by default, stopped on leaving, and never over music that is already playing.
- Screenshots, modern-en and small-de: search (typing, both services, used up), match question, memory with a song, letter writer with a song, opened letter with a song, Us with "Our song", anniversary card.

## Acceptance criteria

- A song in Spotify is found and sent in seconds; one that only YouTube Music has is one more tap away.
- A YouTube Music song from one phone plays in Spotify on the other when Spotify has it.
- The receiver of a sealed letter finds no trace of its song anywhere before it opens, also not in the number on the Us tile.
- With both keys missing, the picker still offers Our songs and links.

## Phone test script

1. Our songs → Add a song → Search → type two words: Spotify's songs appear. Play one, pick one, send. "Search YouTube Music": more songs follow.
2. Share a song from YouTube Music. Partner's phone: Play starts the same song in Spotify.
3. Add a song to an old memory; the partner sees it under the title and opens it.
4. Write a letter "Open when you can't sleep" with a song. On the partner's phone: Our songs and its number don't change. Share the feeling "Can't sleep", open the letter: the song is there, and now also in Our songs.
5. Turn on "Play songs with memories and letters", open a memory with a song, leave it, open one while music is already playing.
6. Make a song "Our song". Us on both phones shows it. Change it from the other phone.

## Setup by Burak

Section I1 (Spotify keys as repository secrets) and, if you want YouTube Music's search, I2 of `docs/setup/before-you-start.md`. The owner of the Spotify dashboard app needs Spotify Premium.

## Test partner bot (from M04A)

"Send a letter with a song" (sealed, so the hiding can be tested) and "Choose our song". pgTAP cases.
