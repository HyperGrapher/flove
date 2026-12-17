# M05: Daily questions

**Goal:** the core habit works: each couple gets the same 4 questions per couple day, each answer stays hidden until both answered, the reveal screen shows both answers with a thread, and Home's Today card shows progress.

**Depends on:** M04. **Branch:** `m05-daily-questions`.

**Read first:** mockups `04-home.html` (Today card), `05-questions.html`, `06-reveal.html`; `02-backend.md` §4.2–4.3; `04-screens.md` §3; `05-feed.md` (types `question_answered`, `questions_completed`, `thread_message`); `12-content.md` §6.

## Scope

**In:** question tables, a **starter set of 40 questions EN/DE** inserted by a hand-written migration (the full content pipeline comes in M06), `get_today_set`, `submit_answer`, reveal RLS, threads + reads, feed events, `feature/questions` (Questions, Reveal, Thread), Home Today card, realtime refresh when the partner answers, couple-day header and countdown.

**Out:** premium packs and the content pipeline (M06), push (M07), "Make it a date"/"Save as memory" actions (hidden until M11/M13), question history (M06 premium).

## Backend

1. Migration with tables from §4.2 and §4.3, RLS, indexes (`answers(set_id, question_id)`, `thread_messages(couple_id, subject_type, subject_id, created_at)`).
2. `get_today_set()` exactly as specified (creation race-safe; selection rules; fallback locale). Returns set id, day, and 4 items with prompt/options in the caller's locale plus `{partner}` already left as a placeholder (the app substitutes).
3. `submit_answer(...)`, `post_thread_message(subject_type, subject_id, body)`, `mark_read(subject_type, subject_id)`.
4. Reveal helper `private.has_answered(set_id, question_id)` and policies; thread select policy for questions requires `has_answered`.
5. Feed events via `private.emit`: `question_answered` (payload: question key, kind, set id, count), `questions_completed`, `thread_message` (payload: subject type/id, no body).
6. Add `thread_messages` to the Realtime publication.
7. pgTAP `030_questions.test.sql`: same set for both partners; no repeats until exhausted; kind mix; locale fallback; answer validation per kind; cannot answer twice; cannot edit after partner answered; partner answer hidden before / visible after; thread hidden before answering; non-member gets nothing; feed payload contains no answer values.

## Android

1. `feature/questions` module + `QuestionsRepository` (Room entities for set, items, answers, thread messages, reads).
2. **Questions screen**: progress ring, "Day changes at 00:00" from couple settings, 4 cards with kind tones and three states; one expanded at a time; Guess/Pick one with `OptionRow`s; Yes/No as two big options; Write with `FloveTextArea` (1–1000). Submit is optimistic; on error the card returns to editing with the message.
3. **Reveal screen** per question: match header, two answer cards (flip-in), heart burst once on match (remember shown state in DataStore per question), thread chat with input, auto-scroll, read marker on open.
4. **Home Today card**: progress dots for me and partner (partner progress = count of partner answers, which the server can expose as a count without values: add `today_progress()` RPC returning my count and partner count), button label by state, card art (`home-game-card-asset-1..3`).
5. **Live updates**: `SyncDispatcher` maps `question_answered`, `questions_completed`, `thread_message` to refreshes; Realtime keeps Questions, Reveal and Home live while in foreground.
6. `{partner}` substitution with the partner's display name; German grammar safe (name only, no articles).
7. The couple day: when the day rolls over while the app is open, Home and Questions refresh (timer to `couple_next_day_start`).

## Strings

Kind names, card states, headers ("You matched", "Now you know"), thread hints, Home card labels: EN/DE. The 40 starter questions in both languages inside the migration.

## Tests

- Unit: card state machine, Home card label logic, `{partner}` substitution, match computation per kind, day rollover timer.
- Screenshot: Questions (all open, mixed states, all answered waiting, all revealed), Reveal (match, no match, write answers, long German text, thread with messages), Home Today card in each state. modern-en + small-de.

## Acceptance criteria

- Two paired phones see the same 4 questions in their own language.
- Partner's answer stays hidden until I answer; appears live after I answer.
- Thread messages appear live on the other phone.
- Day rollover gives a new set at the couple's day start.

## Phone test script

1. Both phones: Home shows "Today's questions" with 0 of 4 for both.
2. Burak answers question 1 → girlfriend's Home shows Burak's dot filled within a few seconds; her Questions card for it says she can answer to see his.
3. Girlfriend answers question 1 → both can open "See answers"; matching answers show "You matched" with hearts.
4. Write a message in the thread on one phone → it appears on the other while open.
5. Set one phone to German: the same questions appear in German.
6. Next day (or after the day start time): a new set of 4.

## Setup by Burak

None.

## Test partner bot (from M04A)

Extend the bot (`docs/plan/M04a-solo-testing.md`): answer the daily questions (`answer_daily`, all pending kinds) and reply in a thread. Register the handler in `dev_partner_act` and `dev_partner_do_everything`, add the button to the Test partner screen (enable the one marked "available from M05"), add a pgTAP case, and mention it in the PR.
