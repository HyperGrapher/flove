# M04: Onboarding and pairing

**Goal:** after sign-in, people set up their profile in 4 steps and pair with their partner by code or invite link. Once paired, both land on Home together.

**Depends on:** M03. **Branch:** `m04-onboarding-pairing`.

**Read first:** mockups `02-onboarding.html`, `03-pairing.html`; `04-screens.md` §2; `02-backend.md` §4.1; `01-architecture.md` §5 and §7 (images).

## Scope

**In:** `feature/onboarding` (Name, Photo, Start date, Pair), `feature/pairing` UI (inside onboarding step 4 and as a standalone route), storage bucket `couple-media` + `avatars` policies, avatar upload pipeline (resize, WebP, strip EXIF, WorkManager retry), pairing functions, deep link `flove://invite/{code}`, realtime "partner joined", routing rules, `paired` feed event, Home placeholder that shows both avatars and names.

**Out:** unpair UI (M17; the function exists now and is tested), push for pairing (M07 adds it), the https invite link (M23).

## Backend

1. Storage: bucket `avatars` (private). Path `{user_id}/{uuid}.webp`. Policies: owner can insert/update/delete own folder; members of the same active couple can read. Bucket `couple-media` (private) created now for later: path `{couple_id}/...`, members read/write their couple folder.
2. Functions (`security definer`, `search_path = ''`): `create_invite()`, `preview_invite(code)`, `accept_invite(code)`, `unpair()`, `set_onboarding_step(step)`, `set_together_since(date)` (on profile before pairing, copied to the couple on accept; the joiner's date is used only if the inviter has none). Rate limit table `private.invite_attempts`. `paired` emitted via `private.emit`.
3. Realtime: add `couple_members` to the publication (filtered by `user_id` on the client).
4. pgTAP `020_pairing.test.sql`: code alphabet and length; expiry; own code rejected; already-paired rejected; one-time use; concurrency (second accept fails); attempts limit; `unpair` ends the couple and hides partner profile; storage policy checks via `storage.objects` inserts as different users.

## Android

1. **Onboarding** (4 steps, gradient progress, fixed Continue, Back): Name (1–30), Photo (Photo Picker `PickVisualMedia`, crop to circle preview with a simple centre crop; resize to max 1024 px, WebP q80, EXIF stripped by re-encoding; upload by `UploadWorker`), Start date (Material 3 DatePicker, "412 days together" answer-back, skippable), Pair (pairing content).
2. Resume from `profiles.onboarding_step`.
3. **Pairing**: my code in six tiles (copy, share link via `Intent.ACTION_SEND` with text + `flove://invite/ABC234`), enter code tiles, preview sheet "Pair with {name}?", accept, all error states from `04-screens.md`.
4. **Deep link**: manifest intent filter for `flove://invite/{code}`; if signed out, store the code in DataStore and continue after sign-in/onboarding.
5. **Partner joined**: subscribe to `couple_members` inserts for my user id while the pairing screen is visible; fallback poll every 10 s; on success go to Home with a small celebration.
6. Routing rules complete: SignedOut → Welcome; onboarding_step < 4 → Onboarding; no active couple → Pairing; else MainShell.
7. Home placeholder: avatar pair, both names, "Together since …" if set.
8. Avatars everywhere load via Coil 3 from signed URLs (`createSignedUrl`, 1 h, cached by path as the cache key).

## Strings

Onboarding and pairing texts EN/DE, including share text: "Join me on Flove: tap the link or enter code ABC234."

## Tests

- Unit: step validation, resume logic, code input normalization (uppercase, strip spaces and confusable letters), error mapping for each `FLOVE:` code, deep link parsing.
- Screenshot: each onboarding step, pairing (my code, entering, preview sheet, each error), Home placeholder paired. modern-en + small-de.

## Acceptance criteria

- Two accounts on two phones can pair by typed code and by link.
- Both land on Home without restarting; reopening keeps them paired.
- Avatar shows on the partner's phone.

## Phone test script

1. Burak signs up on the S7 Edge, goes through Name → Photo (pick a photo) → Start date → Pair.
2. Tap "Send invite link" and send it to your girlfriend (any messenger).
3. Girlfriend signs up on her phone, taps the link → Flove opens with the code filled → "Pair with Burak?" → Pair.
4. Both phones move to Home by themselves and show both photos and names.
5. Try the code again from a third account (or after pairing): it's rejected with a clear message.
6. Kill and reopen: still paired, onboarding not shown again.

## Setup by Burak

None (buckets are created by migrations).
