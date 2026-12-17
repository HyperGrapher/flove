# M11: Memories

**Goal:** a shared album where each memory has photos and **both partners' sides**, with a timeline, a grid, "On this day", and reliable photo uploads.

**Depends on:** M10. **Branch:** `m11-memories`.

**Read first:** mockups `11-memories.html`, `12-memory.html`; `02-backend.md` §4.7; `01-architecture.md` §7 (images); `04-screens.md` (Memories, Memory detail, editor); `05-feed.md` (memory rows).

## Scope

**In:** memory tables, storage policies for `couple-media/{couple_id}/memories/`, functions, events, `feature/memories` (Memories tab timeline + grid, Memory detail, Memory editor, full-screen photo viewer), `UploadWorker` generalized for memory photos with progress, `on_this_day()`, Home "On this day" card, Reveal's "Save as memory" action, feed rows and the Needs you rule for `memory_created` (until I add my side).

**Out:** Places view (M19), sharing memories outside the app.

## Backend

1. Migration from §4.7, RLS (both read; creator edits memory and photos; each edits own side), storage policies, indexes (`memories(couple_id, happened_on desc)`).
2. Functions: `create_memory(title, happened_on, place_name, side_body)`, `add_memory_photo(memory_id, path, width, height)` (limit 10 free / 30 premium, `LIMIT_REACHED:photos`), `set_memory_side(memory_id, body)`, `delete_memory(id)` (also deletes storage objects via a queued cleanup row processed by the daily job, since SQL cannot delete storage files directly; or the app deletes files first; pick one and document), `on_this_day()`.
3. Events: `memory_created`, `memory_side_added`, `memory_photo_added`.
4. pgTAP `080_memories.test.sql`: RLS per role, side editing only own, photo limits free/premium, storage policy by folder, on_this_day across years and Feb 29.

## Android

1. **Memories tab**: On this day card (if any), `SegmentedControl` Timeline / Grid (Places hidden until M19), month sticky headers, memory cards with cover, title, date, sides indicator, "Add yours" rose pill when my side is missing; 56 dp gradient add button above the tab bar; empty state.
2. **Editor**: title, date (default today), place name (text), photos (Photo Picker multiple, up to the limit; reorder by drag is optional), my side. Save creates the memory first, then uploads photos in the background (WorkManager, `setExpedited`, retry with backoff, notification while uploading > 5 s). Resize to max 2048 px, WebP q80, strip EXIF (re-encode), keep width/height.
3. **Detail**: full-bleed cover, thumbnails strip, sides (mine violet edge, partner rose edge), empty side dashed card with "Write your side" / "Ask {partner}" (sends a nudge with context), creator menu (edit, delete with confirm).
4. **Photo viewer**: full screen pager, pinch-zoom (simple `transformable`), signed URLs via Coil with path cache keys, larger signed URL size only on demand.
5. Home "On this day" card; Reveal quick action "Save as memory" (prefills title from the question).

## Strings

All memory texts EN/DE (plurals for photo counts), upload notifications, limit texts.

## Tests

- Unit: upload pipeline (resize math, EXIF stripped by re-encode check on a fixture), editor validation, month grouping, sides state.
- Screenshot: Memories (empty, timeline, grid, with On this day), Detail (both sides, missing side), Editor (with photos, at limit). modern-en + small-de.

## Acceptance criteria

- A memory with 5 photos created on the S7 Edge appears on the partner's phone with all photos; partner adds a side; both see both sides.
- Uploads survive leaving the app and a network drop (resume on reconnect).

## Phone test script

1. Burak: Memories → + → title, pick 5 photos, write your side → Save. The memory shows immediately; photos fill in as they upload.
2. Girlfriend: Feed shows "Burak added a memory" as Needs you → open → "Write your side" → save. Burak sees both sides.
3. Turn on airplane mode during an upload, then off → the upload finishes.
4. Try to add an 11th photo without test premium → limit message; with test premium it works.
5. Open a photo full screen and swipe between photos.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): add a memory (with a sample photo) and react to a memory. Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M11"), add a pgTAP case, and mention it in the PR.
