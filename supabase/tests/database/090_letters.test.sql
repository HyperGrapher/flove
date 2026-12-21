-- M12: Open When letters (docs/plan/M12-letters.md, docs/design/02-backend.md 4.8). The sender writes; the text and the
-- photo stay sealed on the server until the letter is delivered (a date, a feeling the receiver shares, or at once for
-- "anytime"). Covers: drafts and visibility, the body and the photo hidden until delivery (also in storage), the free
-- limit of three waiting letters, delivery by date and by mood (one per share, the right moods), opening (receiver only,
-- once), edits after sealing, photos (premium only, folder and object checks), letter threads, the events and pushes,
-- other couples, and the Test partner's send_letter action.
begin;
select plan(84);

select tests.create_user('let-a@example.test', 'Ada') as a \gset
select tests.create_user('let-b@example.test', 'Ben') as b \gset
select tests.create_user('let-x@example.test', 'Xena') as x \gset
select tests.create_user('let-c@example.test', 'Cem') as c \gset
select tests.create_user('let-d@example.test', 'Dora') as d \gset
select tests.create_user('let-e@example.test', 'Eve') as e \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset
update public.profiles set timezone = 'UTC' where id in (:'a', :'b', :'c', :'d');
update public.profiles set is_tester = true where id = :'e';

-- Drafts: only the sender sees them ---------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.create_letter_draft('cant_sleep', 'Can''t sleep, first', 'Count the ceiling tiles, then the stars.') as l1 \gset
select is((select count(*)::int from public.letters), 1, 'Ada sees her own draft');
select is((select status from public.letters where id = :'l1'), 'draft', 'a new letter is a draft');
select is((select count(*)::int from public.letter_bodies where letter_id = :'l1'), 1, 'Ada reads her own body');
select throws_ok($$select public.create_letter_draft('nope', 'Title', 'Body')$$, 'P0001', 'FLOVE:INVALID:occasion', 'an unknown occasion is refused');
select throws_ok($$select public.create_letter_draft('cant_sleep', '   ', 'Body')$$, 'P0001', 'FLOVE:INVALID:title', 'a blank title is refused');
select throws_ok($$select public.create_letter_draft('cant_sleep', repeat('t', 81), 'Body')$$, 'P0001', 'FLOVE:INVALID:title', 'a title over 80 characters is refused');
select throws_ok($$select public.create_letter_draft('cant_sleep', 'Title', '   ')$$, 'P0001', 'FLOVE:INVALID:body', 'a blank body is refused');
select throws_ok($$select public.create_letter_draft('cant_sleep', 'Title', repeat('b', 5001))$$, 'P0001', 'FLOVE:INVALID:body', 'a body over 5000 characters is refused');
select throws_ok($$select public.create_letter_draft('date', 'Later', 'Body')$$, 'P0001', 'FLOVE:INVALID:open_at', 'a date letter needs a time');
select throws_ok($$select public.create_letter_draft('date', 'Past', 'Body', now() - interval '1 minute')$$, 'P0001', 'FLOVE:INVALID:open_at', 'a date letter cannot be due in the past');
select throws_ok($$select public.create_letter_draft('date', 'Past', 'Body', now() - interval '1 minute')$$, 'P0001', 'FLOVE:INVALID:open_at', 'a date letter cannot be due in the past (again)');
select public.update_letter_draft(:'l1', 'Can''t sleep, first', 'Count the ceiling tiles, then the stars.', null, null);
select throws_ok($$select public.update_letter_draft((select id from public.letters where title = 'Can''t sleep, first'), 'Can''t sleep, first', 'Body', null, 'nope/letters/x.webp')$$,
  'P0001', 'FLOVE:PREMIUM_REQUIRED', 'a photo needs premium');

select tests.authenticate_as(:'b');
select is((select count(*)::int from public.letters), 0, 'Ben cannot see a draft');
select is(jsonb_array_length(public.letter_list()), 0, 'the list leaves drafts out for Ben');
select is((select count(*)::int from public.letter_bodies), 0, 'Ben cannot read a draft body');
select throws_ok($$select public.update_letter_draft((select id from public.letters where title = 'Can''t sleep, first'), 'Mine', 'Mine')$$,
  'P0001', 'FLOVE:NOT_FOUND', 'Ben cannot edit Ada''s draft');
select throws_ok($$select public.seal_letter((select id from public.letters where title = 'Can''t sleep, first'))$$,
  'P0001', 'FLOVE:NOT_FOUND', 'Ben cannot seal Ada''s draft');

-- Sealing and the free limit: three letters waiting at once -------------------------------------------------------
select tests.authenticate_as(:'a');
select is(public.seal_letter(:'l1') ->> 'status', 'sealed', 'a sealed letter waits');
select public.create_letter_draft('cant_sleep', 'Can''t sleep, second', 'Second one.') as l2 \gset
select public.create_letter_draft('cant_sleep', 'Can''t sleep, third', 'Third one.') as l3 \gset
select public.create_letter_draft('miss_me', 'Miss me, fourth', 'Fourth one.') as l4 \gset
select is(public.seal_letter(:'l2') ->> 'status', 'sealed', 'a second waiting letter');
select is(public.seal_letter(:'l3') ->> 'status', 'sealed', 'a third waiting letter');
select throws_ok($$select public.seal_letter((select id from public.letters where title = 'Miss me, fourth'))$$,
  'P0001', 'FLOVE:LIMIT_REACHED:sealed_letters', 'a fourth waiting letter is refused on the free tier');
select throws_ok($$select public.update_letter_draft((select id from public.letters where title = 'Can''t sleep, first'), 'Changed', 'Changed')$$,
  'P0001', 'FLOVE:CONFLICT', 'a sealed letter cannot be edited');
select throws_ok($$select public.seal_letter((select id from public.letters where title = 'Can''t sleep, first'))$$,
  'P0001', 'FLOVE:CONFLICT', 'a sealed letter cannot be sealed again');

-- The events and pushes of sealing (the sender's events, the receiver's pushes) -------------------------------------
select tests.clear_auth();
select is((select count(*)::int from public.feed_events where type = 'letter_sealed' and actor_id = :'a'), 3,
  'each sealing writes one letter_sealed event');
select is((select count(*)::int from public.notification_outbox where kind = 'letter_sealed' and user_id = :'b'), 3,
  'Ben gets one push per sealed letter');
select is((select count(*)::int from public.notification_outbox where kind = 'letter_sealed' and user_id = :'a'), 0,
  'Ada, the sender, gets no push');
select is((select open_link from public.notification_outbox where kind = 'letter_sealed' and user_id = :'b' limit 1),
  'flove://open/letters', 'the sealed push opens the Letters list');

-- The receiver sees the sealed letters: title and countdown, no text ---------------------------------------------
select tests.authenticate_as(:'b');
select is(jsonb_array_length(public.letter_list()), 3, 'Ben lists the three sealed letters');
select is((select count(*)::int from public.letter_bodies), 0, 'Ben cannot read the sealed bodies');
select is((select count(*)::int from public.letters where title like 'Can%'), 3, 'Ben sees the sealed titles');
select throws_ok($$select public.open_letter((select id from public.letters where title = 'Can''t sleep, second'))$$,
  'P0001', 'FLOVE:CONFLICT', 'Ben cannot open a letter that has not been delivered');
select throws_ok($$select public.post_thread_message('letter', (select id from public.letters where title = 'Can''t sleep, second'), 'Hi')$$,
  'P0001', 'FLOVE:NOT_FOUND', 'a thread on a sealed letter is not open yet');

-- Mood delivery: one letter per share, the oldest first, only when the mood matches ----------------------------
select public.set_mood('happy');
select is((select count(*)::int from public.letters where status = 'delivered'), 0, 'a feeling that matches no letter delivers nothing');
select public.set_mood('cant_sleep');
select is((select status from public.letters where id = :'l1'), 'delivered', 'sharing can''t sleep delivers the oldest waiting letter');
select is((select status from public.letters where id = :'l2'), 'sealed', 'the next one waits for the next share');
select is((select body from public.letter_bodies where letter_id = :'l1'), 'Count the ceiling tiles, then the stars.',
  'Ben reads the body once it is delivered');

-- Ben opens it once; the event is written once --------------------------------------------------------------------
select is(public.open_letter(:'l1') ->> 'status', 'opened', 'Ben opens the delivered letter');
select is(public.open_letter(:'l1') ->> 'status', 'opened', 'opening again changes nothing');
select tests.authenticate_as(:'a');
select throws_ok($$select public.open_letter((select id from public.letters where title = 'Can''t sleep, first'))$$,
  'P0001', 'FLOVE:FORBIDDEN', 'the sender cannot open their own letter');
select tests.clear_auth();
select is((select count(*)::int from public.feed_events where type = 'letter_opened' and subject_id = :'l1'), 1,
  'one letter_opened event for the open');
select is((select count(*)::int from public.feed_events where type = 'letter_delivered' and subject_id = :'l1'), 1,
  'one letter_delivered event for the share');
select is((select open_link from public.notification_outbox where kind = 'letter_delivered' and user_id = :'b' limit 1),
  'flove://open/letter/' || :'l1', 'the delivered push opens the letter');
select is((select count(*)::int from public.notification_outbox where kind = 'letter_opened'), 0, 'opening a letter sends no push');

-- Threads on a delivered letter: both partners, pushed to the letter ---------------------------------------------
select tests.authenticate_as(:'a');
select is((public.post_thread_message('letter', :'l1', 'Did you sleep?') ->> 'id') is not null, true,
  'Ada writes in the thread of the delivered letter');
select tests.authenticate_as(:'b');
select public.post_thread_message('letter', :'l1', 'Not much, thanks for the stars.');
select is((select count(*)::int from public.thread_messages where subject_type = 'letter' and subject_id = :'l1'), 2,
  'Ben reads the whole thread of the letter');
select tests.clear_auth();
select is((select open_link from public.notification_outbox where kind = 'thread_message' and user_id = :'a' limit 1),
  'flove://open/letter/' || :'l1', 'a letter thread message opens the letter');

-- Anytime letters are delivered at once and count until the partner opens them -----------------------------------------------
select tests.authenticate_as(:'a');
select public.create_letter_draft('anytime', 'Whenever you like', 'Just a small note.') as l5 \gset
select is(public.seal_letter(:'l5') ->> 'status', 'delivered', 'an anytime letter is delivered when sealed');
-- D-157: a delivered letter the partner has not opened still counts, so the fourth one is refused until it is opened
select throws_ok(format('select public.seal_letter(%L::uuid)', :'l4'),
  'P0001', 'FLOVE:LIMIT_REACHED:sealed_letters', 'an unopened anytime letter holds one of the three free slots');
select tests.clear_auth();
update public.letters set status = 'opened', opened_at = now() where id = :'l5';
select tests.authenticate_as(:'a');
select is(public.seal_letter(:'l4') ->> 'status', 'sealed', 'the fourth letter fits once the partner opened one');

-- Premium for this couple from here on (no limits, photos allowed) ----------------------------------------------
select tests.clear_auth();
update public.couples set premium_source = 'test' where id = :'cpl';

-- Date letters: not readable before the time, delivered by the job, opened on time ----------------------------------
select tests.authenticate_as(:'a');
select public.create_letter_draft('date', 'Open on the day', 'See you soon.', now() + interval '1 hour') as l6 \gset
select public.create_letter_draft('anniversary', 'Our anniversary', 'Happy anniversary.', now() + interval '2 hours') as l7 \gset
select is(public.seal_letter(:'l6') ->> 'status', 'sealed', 'a date letter waits for its time');
select is(public.seal_letter(:'l7') ->> 'status', 'sealed', 'an anniversary letter waits for its time too');

select tests.authenticate_as(:'b');
select is((select count(*)::int from public.letter_bodies where letter_id = :'l6'), 0, 'Ben cannot read a date letter before its time');
select throws_ok($$select public.open_letter((select id from public.letters where title = 'Open on the day'))$$,
  'P0001', 'FLOVE:CONFLICT', 'Ben cannot open a date letter before its time');

select tests.clear_auth();
select is(private.deliver_due_letters(), 0, 'the job delivers nothing before the time');
update public.letters set open_at = now() - interval '1 minute' where id = :'l6';
select is(private.deliver_due_letters(), 1, 'the job delivers the date letter that is due');
select is((select status from public.letters where id = :'l6'), 'delivered', 'the due date letter is delivered');
select is(private.deliver_due_letters(), 0, 'the job does not deliver the same letter twice');

select tests.authenticate_as(:'b');
select is((select body from public.letter_bodies where letter_id = :'l6'), 'See you soon.', 'Ben reads the date letter after its time');
select is(public.open_letter(:'l6') ->> 'status', 'opened', 'Ben opens the date letter');

-- A date letter whose time has come opens even before the job ran (silent delivery, no second push)
select tests.clear_auth();
update public.letters set open_at = now() - interval '1 minute' where id = :'l7';
select tests.authenticate_as(:'b');
select is(public.open_letter(:'l7') ->> 'status', 'opened', 'a due letter opens before the job has run');
select tests.clear_auth();
select is((select silent from public.feed_events where type = 'letter_delivered' and subject_id = :'l7'), true,
  'that delivery is silent, so the receiver is not pushed for opening it');

-- Photos: premium only, in the letters folder, and invisible to the receiver until delivery -----------------------
insert into storage.objects (bucket_id, name, owner) values ('couple-media', :'cpl' || '/letters/photo-1.webp', :'a'::uuid);
insert into storage.objects (bucket_id, name, owner) values ('couple-media', :'cpl' || '/memories/other.webp', :'a'::uuid);
select tests.authenticate_as(:'a');
select public.create_letter_draft('date', 'With a photo', 'A photo for you.', now() + interval '3 hours') as l8 \gset
select throws_ok($$select public.update_letter_draft((select id from public.letters where title = 'With a photo'), 'With a photo', 'A photo for you.', now() + interval '3 hours', 'nope/letters/x.webp')$$,
  'P0001', 'FLOVE:INVALID:path', 'a photo outside the letters folder is refused');
select throws_ok($$select public.update_letter_draft((select id from public.letters where title = 'With a photo'), 'With a photo', 'A photo for you.', now() + interval '3 hours', 'nope/x.webp')$$,
  'P0001', 'FLOVE:INVALID:path', 'a photo path must name this couple''s letters folder');
select throws_ok($$select public.update_letter_draft((select id from public.letters where title = 'With a photo'), 'With a photo', 'A photo for you.', now() + interval '3 hours', (select private.my_couple_id())::text || '/letters/missing.webp')$$,
  'P0001', 'FLOVE:INVALID:photo', 'a photo must have been uploaded');
select public.update_letter_draft(:'l8', 'With a photo', 'A photo for you.', now() + interval '3 hours', :'cpl' || '/letters/photo-1.webp');
select is((select photo_path from public.letter_bodies where letter_id = :'l8'), :'cpl' || '/letters/photo-1.webp', 'the photo path is kept on the draft');
select is(public.seal_letter(:'l8') ->> 'status', 'sealed', 'a letter with a photo is sealed');
select is((select count(*)::int from storage.objects where name = :'cpl' || '/letters/photo-1.webp'), 1,
  'Ada, the sender, sees her photo object');

select tests.authenticate_as(:'b');
select is((select count(*)::int from storage.objects where name = :'cpl' || '/letters/photo-1.webp'), 0,
  'Ben cannot list the photo of a sealed letter');
select is((select count(*)::int from public.letter_bodies where letter_id = :'l8'), 0, 'Ben cannot read the photo path before delivery');
select is((select count(*)::int from storage.objects where name = :'cpl' || '/memories/other.webp'), 1,
  'other objects of the couple keep the old rule');
select tests.clear_auth();
update public.letters set open_at = now() - interval '1 minute' where id = :'l8';
select is(private.deliver_due_letters(), 1, 'the photo letter is delivered when due');
select tests.authenticate_as(:'b');
select is((select count(*)::int from storage.objects where name = :'cpl' || '/letters/photo-1.webp'), 1,
  'Ben sees the photo once the letter is delivered');
select is((select photo_path from public.letter_bodies where letter_id = :'l8'), :'cpl' || '/letters/photo-1.webp',
  'Ben reads the photo path once the letter is delivered');

-- Other couples and people without a couple see nothing -------------------------------------------------------------
select tests.authenticate_as(:'c');
select is(jsonb_array_length(public.letter_list()), 0, 'another couple lists no letters');
select is((select count(*)::int from public.letter_bodies), 0, 'another couple reads no bodies');
select tests.authenticate_as(:'x');
select throws_ok($$select public.letter_list()$$, 'P0001', 'FLOVE:NOT_PAIRED', 'a person without a couple has no letters');
select is((select count(*)::int from public.letters), 0, 'a person without a couple sees no letter rows');
select tests.clear_auth();

-- Feed rows: a sealed letter and its delivery are in the feed; the job's delivery is not silent -----------------
select is((select count(*)::int from public.feed_events where type = 'letter_sealed' and subject_id = :'l6'), 1,
  'the date letter has its letter_sealed event');
select is((select silent from public.feed_events where type = 'letter_delivered' and subject_id = :'l6'), false,
  'a delivery by the job is listed in the feed');

-- The Test partner writes letters (docs/plan/M04a-solo-testing.md) -----------------------------------------------
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select is((public.dev_partner_act('send_letter', '{"occasion":"date","minutes":10}') ->> 'status'), 'sealed',
  'the Test partner seals a timed letter to me');
select is((select count(*)::int from public.letter_bodies), 0, 'I cannot read the Test partner''s letter yet');
select is(jsonb_array_length(public.letter_list()), 1, 'the Test partner''s letter is in my list');
select is((public.dev_partner_status() -> 'pending') ? 'send_letter', false, 'no letter is pending while one waits unopened');
select tests.clear_auth();
select is((select count(*)::int from public.letters where to_user = :'e'::uuid and trigger_kind = 'date'), 1,
  'the bot letter is a date letter with a time');
