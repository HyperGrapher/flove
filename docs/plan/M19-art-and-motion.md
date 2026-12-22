# M19: Art and motion

**Goal:** replace every image placeholder with final art, finish the app icon and notification icon, and polish motion and empty states so the app feels lively and finished.

**Depends on:** M18. **Branch:** `m19-art-motion`.

**Read first:** `art/README.md` (the generated images, names, prompts; the Explore backgrounds were handled in M14 to M16), `03-design-system.md` §6–7, every mockup's "Image to generate" note.

## Scope

**In:** the generated images converted and placed (WebP, `drawable-nodpi`, sized for xxhdpi and capped to keep the APK lean), any Explore and games backgrounds still missing (same `tools/art/convert.py` from M14), empty states everywhere using the empty-state set, onboarding/pairing hearts art, moon, polaroids, envelopes, jar, map pins, crown, streak flame, countdown calendar; final adaptive icon review incl. themed (monochrome) icon; splash polish; motion review (stagger, reveal flips, celebrations, floaty art) incl. "remove animations" setting; `ImagePlaceholder` usage removed (a test fails if any screen still uses it).

**Out:** new features.

## Where the images come from

Claude Code cannot generate images. Burak generates them with the prompts in `art/README.md` (any image generator), exports transparent PNGs at least 1024 px, and drops them into `art/generated/` with the listed file names (commit to the branch or attach to the PR and Claude Code commits them). If some are missing, Claude Code keeps placeholders for those, lists them in the PR, and finishes the rest.

## Tasks

1. `tools/art/convert.py` (Pillow, created in M14 for the backgrounds; extend it): trim, resize to the target dp size × 3 (xxhdpi) with a cap of 600 px, WebP lossless for flat art or q90 for glossy art, write to `core/designsystem/src/main/res/drawable-nodpi/art_<name>.webp`. Check APK size stays under 25 MB.
2. Replace placeholders screen by screen; re-record screenshots and look at each.
3. Motion review on every screen; reduce or remove anything that stutters on the S7 Edge.
4. Empty states: every list has art + one line + one action.

## Tests

- Screenshot: all affected screens re-recorded (modern-en, small-de).
- Unit: a test scans composable sources or a registry to ensure `ImagePlaceholder` is not referenced outside `core/designsystem` and tests.

## Acceptance criteria

- No placeholder boxes left (or the missing images are listed in the PR).
- APK size within budget; scrolling remains smooth on the S7 Edge.

## Phone test script

1. Walk through Welcome, onboarding (on a test account), Home, Questions, Tonight, Feed, Explore, Memories (empty test account), Us, Letters, Calendar, Premium: every image looks sharp and fits.
2. Turn on Developer options → Animator duration scale → Off: celebrations are skipped, nothing breaks.
3. Launcher icon on Android 13+ with themed icons on: the monochrome heart shows.

## Setup by Burak

Generate the images listed in `art/README.md` (or tell Claude Code to proceed with what exists).
