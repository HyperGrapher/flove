# M21: Our soundtrack (optional)

**Goal:** partners can share a song with a note and keep a list of "our songs". **Optional:** only build it if Burak says so in the chat or the PR; otherwise skip to M22 and mark M21 "skipped" in `PROGRESS.md`.

**Depends on:** M20. **Branch:** `m21-soundtrack`.

## Scope

**In:** `songs` table (couple_id, shared_by, title, artist, spotify_id, artwork_url, note, created_at), `spotify-search` Edge Function (client-credentials flow, search tracks, cache results briefly), `feature/music` (search, share sheet, list, open in Spotify via `https://open.spotify.com/track/{id}` intent), feed row `song_shared` (music colour), push.

**Out:** playback, Spotify account linking, other music services.

## Backend

- Migration, RLS, `share_song(...)`, pgTAP.
- `spotify-search`: requires user JWT; secrets `SPOTIFY_CLIENT_ID`, `SPOTIFY_CLIENT_SECRET` (set by `supabase.yml` if present; add them to the workflow's secret step in this milestone).

## Android

- Us tile "Our songs"; search screen with debounced query; result rows with artwork; share with a note; list with "Open in Spotify".

## Tests

- Deno test for the function (mocked Spotify), unit tests for search debounce, screenshots of search and list.

## Phone test script

1. Us → Our songs → search a song → share with a note → partner gets a notification and sees it in the list.
2. Tap a song → opens Spotify (or the browser).

## Setup by Burak

Section I: a Spotify developer app (client id and secret) as GitHub secrets.
