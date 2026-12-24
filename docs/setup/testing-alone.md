# Testing alone

You have one phone. Flove is for two. Three tools cover most of it. Added in M04A (`docs/plan/M04a-solo-testing.md`).

## 1. Flove B: be partner B on the same phone

Every dev PR has two APKs on its `dev-pr-N` release page: **Flove** (`Flove-dev-pr-N.apk`) and **Flove B** (`Flove-B-dev-pr-N.apk`). They install side by side, have different icons (B has a rose "B" badge) and keep separate sign-ins. Sign in as account A in Flove and as account B in Flove B (two different email addresses; Gmail `you+b@gmail.com` works, the code arrives in the same inbox), pair them with an invite code, and switch between the apps like two partners.

Good for: onboarding, pairing, answers and the reveal, feed, letters, memories, calendar, games, settings. Everything that is only data.

Limits: Google sign-in and push in Flove B need the extra setup below. Both apps are on the same phone, so you cannot test "partner is far away".

If a tapped invite link offers both apps, pick Flove B. You can always type the code.

## 2. The test partner bot: a fake partner who acts for you

In the dev APK: **Us → Settings → Developer → Test partner** (while you have no partner: the gear on the Pairing screen or on set-up's last step, then **Developer**) (needs section E of `before-you-start.md`, so your account is a tester). **Create and pair test partner** makes a fake account and pairs it with you. Then one button per action makes it answer the daily question, react, send a letter, add a memory, send a feeling, or respond to anything waiting (**Do everything pending**). **Unpair and delete** removes it. It runs on the server, only for tester accounts, and uses the same rules as a real partner. **Unpair (ends the couple)** makes the Test partner end the pairing, as a real partner would, to see the push and the way back to Pairing. Buttons appear as the milestones that add the features land.

For location (M20) it can share, pause, stop, come over ("on my way", from a made-up spot nearby) and arrive at or leave one of your places.

Good for: seeing what a partner's action does to your screen (reveal, feed, "Needs you", notifications you receive), without switching apps. You do not need a second email.

Limits: it only does what the app's features allow, with canned content; it is not a second device (no push to the partner's phone, no location from a different place).

## 3. A real second phone

Best, and sometimes the only way, for: **live location** (M20: two real positions, background updates, geofences), **push notifications** (M07: delivery, quiet hours, deep links), **widgets** (M18), and the first install from an invite link sent through a real messenger. Use your girlfriend's phone or any spare Android phone and sign in with account B.

## Which one when

| I want to check | Use |
|---|---|
| A screen or flow with two accounts | Flove B |
| What I see when my partner answers, reacts, writes | Bot |
| Many two-sided states quickly, no typing | Bot |
| Location: the screens, the map, the feed rows | Bot |
| Push, two real positions, places while walking, widgets, invite link in a messenger | Real second phone |
| Premium for the couple | Either (premium follows the couple) |

## Setup for Flove B (only when you need it)

Email sign-in works in Flove B with no setup. For the rest:

**Google sign-in in Flove B** (at the M03 section D setup, or any time later): in Google Cloud → Credentials create one more **Android OAuth client** for package `com.hypergrapher.flove.b` with the SHA-1 of the release key (same SHA-1 as for the main app, shown in the keystore secrets setup or by `keytool -list -v`). The web client ID and Supabase settings stay the same. Then set the repository **variable** (not secret) `FLOVE_B_GOOGLE` = `true` (Settings → Secrets and variables → Actions → Variables). Until then the Google button in Flove B is greyed out with a note.

**Push in Flove B** (at the M07 section F setup): in the Firebase console, add a second Android app with package `com.hypergrapher.flove.b` to the same project, download the new `google-services.json` (it now contains both apps) and replace the `GOOGLE_SERVICES_JSON` secret with it. Without that, push in Flove B shows "not configured".

## Two real accounts as each other's test partner

If you registered two accounts yourself, mark both as testers (section E), pair them normally with an invite code, then
open **Us → Settings → Developer → Test partner** in either app. The screen shows "Your tester partner is paired with you" and the actions
run as the other account. "Unpair" only ends the pairing; both accounts stay. You do not need "Create and pair test
partner" (it makes a fake account you cannot sign in to).
