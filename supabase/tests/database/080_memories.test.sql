-- M11: memories (docs/plan/M11-memories.md, docs/design/02-backend.md 4.7). Clients read memories and write only through
-- functions: the creator edits a memory and its photos, each partner writes only their own side. Covers RLS per role,
-- the photo limits (free 10, premium 30), the storage rules by folder and by uploader, on_this_day across years and
-- 29 February, the events and pushes, and the Test partner's memory actions.
begin;
select plan(80);

select tests.create_user('mem-a@example.test', 'Ada') as a \gset
select tests.create_user('mem-b@example.test', 'Ben') as b \gset
select tests.create_user('mem-x@example.test', 'Xena') as x \gset
select tests.create_user('mem-c@example.test', 'Cem') as c \gset
select tests.create_user('mem-d@example.test', 'Dora') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset
update public.profiles set timezone = 'UTC' where id in (:'a', :'b', :'c', :'d');

-- Ada writes the memory; her side comes with it.
select tests.authenticate_as(:'a');
select public.create_memory('First trip to Kaş', date '2024-12-01', 'Kaş', 'The boat stopped and you jumped in.') as mem \gset
select is((select count(*)::int from public.memories), 1, 'Ada sees the memory she created');
select is((select body from public.memory_sides where memory_id = :'mem' and user_id = :'a'), 'The boat stopped and you jumped in.',
  'the creator''s side is written with the memory');
select throws_ok($$select public.create_memory('   ')$$, 'FLOVE:INVALID:title', 'a blank title is refused');
select throws_ok($$select public.create_memory(repeat('t', 81))$$, 'FLOVE:INVALID:title', 'a title over 80 characters is refused');
select throws_ok($$select public.create_memory('Later', current_date + 2)$$, 'FLOVE:INVALID:happened_on', 'a day in the future is refused');
select throws_ok($$select public.create_memory('Long side', null, null, repeat('s', 2001))$$, 'FLOVE:INVALID:side_body',
  'a side over 2000 characters is refused');
select throws_ok($$select public.create_memory('Far place', null, repeat('p', 81))$$, 'FLOVE:INVALID:place_name',
  'a place name over 80 characters is refused');
select throws_ok($$update public.memories set title = 'Hacked'$$, '42501', null, 'clients cannot update memories directly');
select throws_ok($$insert into public.memory_sides (memory_id, couple_id, user_id, body) values (gen_random_uuid(), gen_random_uuid(), auth.uid(), 'x')$$,
  '42501', null, 'clients cannot write sides directly');
select tests.clear_auth();

-- Storage objects for the photos (uploaded by the phone before add_memory_photo; created here as the database owner).
insert into storage.objects (bucket_id, name, owner)
select 'couple-media', :'cpl' || '/memories/' || :'mem' || '/p' || g || '.webp', :'a'::uuid
from generate_series(1, 31) g;
insert into storage.objects (bucket_id, name, owner)
values ('couple-media', :'other' || '/memories/' || :'mem' || '/foreign.webp', :'c'::uuid);

-- Ben, my partner, reads the same memory; Xena (no couple) and Cem (another couple) read nothing.
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.memories), 1, 'Ben sees the memory (both partners read everything)');
select is(jsonb_array_length(public.list_memories()), 1, 'Ben lists one memory');
select throws_ok($$select public.update_memory((select id from public.memories), 'Mine now', date '2024-12-01', null)$$,
  'FLOVE:FORBIDDEN', 'Ben cannot edit Ada''s memory');
select throws_ok($$select public.delete_memory((select id from public.memories))$$, 'FLOVE:FORBIDDEN', 'Ben cannot delete Ada''s memory');
select throws_ok($$select public.set_memory_side((select id from public.memories), '   ')$$, 'FLOVE:INVALID:body',
  'a blank side is refused');
select lives_ok(format('select public.set_memory_side(%L::uuid, %L)', :'mem', 'The sea was freezing.'), 'Ben writes his side');
select lives_ok(format('select public.set_memory_side(%L::uuid, %L)', :'mem', 'The sea was freezing, and loud.'),
  'Ben edits his side');
select throws_ok($$update public.memory_sides set body = 'Rewritten by Ben'$$, '42501', null,
  'Ben cannot write sides directly, so he cannot touch Ada''s side');
select is(jsonb_array_length(public.list_memories() -> 0 -> 'sides'), 2, 'both sides are visible to both partners');
select is((select body from public.memory_sides where memory_id = :'mem' and user_id = :'a'), 'The boat stopped and you jumped in.',
  'Ada''s side is unchanged');
select tests.clear_auth();

-- Xena (no couple) and Cem (another couple) read nothing of this couple.
select tests.authenticate_as(:'x');
select is((select count(*)::int from public.memories), 0, 'a user without a couple sees no memories');
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.memories), 0, 'a user of another couple sees no memories');
select is(jsonb_array_length(public.list_memories()), 0, 'and lists none');
select tests.clear_auth();
select tests.authenticate_as(:'x');
select throws_ok($$select public.list_memories()$$, 'FLOVE:NOT_PAIRED', 'Xena is not paired: list_memories refuses');
select tests.clear_auth();

-- Photos: the creator adds them, the path must name this memory, the object must exist, the limit counts.
select tests.authenticate_as(:'a');
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p1.webp', 800, 600) as p1 \gset
select is((select count(*)::int from public.memory_photos where memory_id = :'mem'), 1, 'the first photo is saved');
select is((select cover_photo_id from public.memories where id = :'mem'), :'p1'::uuid, 'the first photo becomes the cover');
select is(public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p1.webp', 800, 600), :'p1'::uuid,
  'the same path again returns the same photo (a retried upload)');
select throws_ok(format('select public.add_memory_photo(%L::uuid, %L, 800, 600)', :'mem', :'other' || '/memories/' || :'mem' || '/p2.webp'),
  'FLOVE:INVALID:path', 'a photo from another couple''s folder is refused');
select throws_ok(format('select public.add_memory_photo(%L::uuid, %L, 800, 600)', :'mem', :'cpl' || '/p2.webp'),
  'FLOVE:INVALID:path', 'a photo outside the memories folder is refused');
select throws_ok(format('select public.add_memory_photo(%L::uuid, %L, 0, 600)', :'mem', :'cpl' || '/memories/' || :'mem' || '/p3.webp'),
  'FLOVE:INVALID:size', 'a width of zero is refused');
select throws_ok(format('select public.add_memory_photo(%L::uuid, %L, 800, 600)', :'mem', :'cpl' || '/memories/' || :'mem' || '/missing.webp'),
  'FLOVE:INVALID:photo', 'a photo that was not uploaded is refused');
select tests.clear_auth();
select tests.authenticate_as(:'b');
select throws_ok(format('select public.add_memory_photo(%L::uuid, %L, 800, 600)', :'mem', :'cpl' || '/memories/' || :'mem' || '/p4.webp'),
  'FLOVE:FORBIDDEN', 'Ben cannot add a photo to Ada''s memory');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p' || g || '.webp', 800, 600)
from generate_series(2, 10) g;
select is((select count(*)::int from public.memory_photos where memory_id = :'mem'), 10, 'ten photos fit the free limit');
select throws_ok(format('select public.add_memory_photo(%L::uuid, %L, 800, 600)', :'mem', :'cpl' || '/memories/' || :'mem' || '/p11.webp'),
  'FLOVE:LIMIT_REACHED:photos', 'the eleventh photo is refused for a free couple');
select tests.clear_auth();
update public.couples set premium_source = 'test' where id = :'cpl';
select tests.authenticate_as(:'a');
select lives_ok(format('select public.add_memory_photo(%L::uuid, %L, 800, 600)', :'mem', :'cpl' || '/memories/' || :'mem' || '/p11.webp'),
  'with premium the eleventh photo is accepted');
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p' || g || '.webp', 800, 600)
from generate_series(12, 30) g;
select is((select count(*)::int from public.memory_photos where memory_id = :'mem'), 30, 'thirty photos fit the premium limit');
select throws_ok(format('select public.add_memory_photo(%L::uuid, %L, 800, 600)', :'mem', :'cpl' || '/memories/' || :'mem' || '/p31.webp'),
  'FLOVE:LIMIT_REACHED:photos', 'the thirty-first photo is refused even with premium');
select tests.clear_auth();

-- Storage: members read the couple's folder, only the uploader deletes an object, outsiders cannot write there.
select tests.authenticate_as(:'b');
select is((select count(*)::int from storage.objects where name = :'cpl' || '/memories/' || :'mem' || '/p1.webp'), 1,
  'Ben can read Ada''s photo object in the couple folder');
select tests.clear_auth();
-- Supabase blocks DELETE on storage.objects from SQL (the Storage API does it), so the delete rule is checked in the policy.
select is((select count(*)::int from pg_policies where schemaname = 'storage' and tablename = 'objects'
           and policyname = 'couple_media_delete_member'), 0, 'the old rule that let any member delete is gone');
select ok((select qual from pg_policies where schemaname = 'storage' and tablename = 'objects'
           and policyname = 'couple_media_delete_uploader') like '%owner%', 'only the uploader may delete an object (the policy checks owner)');
select tests.authenticate_as(:'x');
select is((select count(*)::int from storage.objects where name = :'cpl' || '/memories/' || :'mem' || '/p1.webp'), 0,
  'a user without the couple cannot read the photo object');
select throws_ok(format('insert into storage.objects (bucket_id, name) values (%L, %L)', 'couple-media',
  :'cpl' || '/memories/' || :'mem' || '/xena.webp'), '42501', null, 'a user without the couple cannot upload into its folder');
select tests.clear_auth();

-- Removing a photo: the creator only; the cover moves to the next photo.
select tests.authenticate_as(:'b');
select throws_ok(format('select public.remove_memory_photo(%L::uuid)', :'p1'), 'FLOVE:FORBIDDEN', 'Ben cannot remove Ada''s photo');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select is(public.remove_memory_photo(:'p1'::uuid), :'cpl' || '/memories/' || :'mem' || '/p1.webp', 'removing a photo returns its storage path');
select isnt((select cover_photo_id from public.memories where id = :'mem'), null::uuid, 'the cover moves to another photo');
select isnt((select cover_photo_id from public.memories where id = :'mem'), :'p1'::uuid, 'and it is no longer the removed one');

-- Editing the memory: the creator changes title, day and place; a future day is refused.
select lives_ok($$select public.update_memory((select id from public.memories), 'First trip to Kaş and back', date '2024-12-02', 'Kaş, Antalya')$$,
  'the creator edits the memory');
select is((select title from public.memories where id = :'mem'), 'First trip to Kaş and back', 'the new title is saved');
select throws_ok($$select public.update_memory((select id from public.memories), 'Later', current_date + 3, null)$$,
  'FLOVE:INVALID:happened_on', 'a future day is refused on edit');
select tests.clear_auth();

-- Events and pushes: created, Ben's first side, and the photos (a feed row only for a later batch, see 081). Ben gets the push for the memory,
-- Ada the push for Ben's side; photos never push. Ben's second write of his side emits nothing.
select is((select count(*)::int from public.feed_events where type = 'memory_created' and subject_id = :'mem'), 1,
  'creating the memory emits one memory_created event');
select is((select payload ->> 'title' from public.feed_events where type = 'memory_created' and subject_id = :'mem'),
  'First trip to Kaş', 'the event carries the title as it was at creation');
select is((select count(*)::int from public.feed_events where type = 'memory_side_added' and subject_id = :'mem'), 1,
  'Ben''s first side emits one event, his edit none');
select is((select count(*)::int from public.feed_events where type = 'memory_photo_added' and subject_id = :'mem'), 0,
  'photos added right after the memory was created are covered by its created row (review M11 M6)');
select is((select count(*)::int from public.notification_outbox where kind = 'memory_created' and user_id = :'b'), 1,
  'Ben gets one push for the memory');
select is((select count(*)::int from public.notification_outbox where kind = 'memory_created' and user_id = :'a'), 0,
  'Ada gets none for her own memory');
select is((select open_link from public.notification_outbox where kind = 'memory_created' and user_id = :'b'),
  'flove://open/memory/' || :'mem', 'the push opens the memory');
select is((select count(*)::int from public.notification_outbox where kind = 'memory_side_added' and user_id = :'a'), 1,
  'Ada gets one push for Ben''s side');
select is((select count(*)::int from public.notification_outbox where kind = 'memory_photo_added'), 0,
  'photos never push');

-- Deleting: the creator only; it returns the photo paths for the app to delete from storage and removes the sides.
select tests.authenticate_as(:'b');
select throws_ok($$select public.delete_memory((select id from public.memories))$$, 'FLOVE:FORBIDDEN', 'Ben cannot delete the memory');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select is(jsonb_array_length(public.delete_memory(:'mem'::uuid)), 29, 'delete returns the 29 remaining storage paths');
select tests.clear_auth();
select is((select count(*)::int from public.memories where id = :'mem'), 0, 'the memory is gone');
select is((select count(*)::int from public.memory_sides where memory_id = :'mem'), 0, 'and its sides with it');
select is((select count(*)::int from public.memory_photos where memory_id = :'mem'), 0, 'and its photos');

-- on_this_day: earlier years only, on the same month and day; 29 February shows on 28 February in years without one.
select tests.authenticate_as(:'a');
select public.create_memory('Leap day walk', date '2024-02-29') as leap \gset
select public.create_memory('Old June', date '2023-06-10') as june \gset
select public.create_memory('This June', date '2025-06-10') as june_now \gset
select public.create_memory('March', date '2025-03-01') as march \gset
select tests.clear_auth();
select is(jsonb_array_length(private.memories_on_this_day(:'cpl'::uuid, date '2027-06-10')), 2,
  'on 10 June 2027 the 2023 and 2025 memories show');
select is(private.memories_on_this_day(:'cpl'::uuid, date '2027-06-10') -> 0 ->> 'title', 'This June',
  'newest first, with the years counted');
select is(private.memories_on_this_day(:'cpl'::uuid, date '2027-06-10') -> 1 ->> 'years_ago', '4',
  'the 2023 memory is four years ago');
select is(private.memories_on_this_day(:'cpl'::uuid, date '2025-03-01') -> 0 ->> 'title', null,
  'a memory of this year does not show on its own day');
select is(private.memories_on_this_day(:'cpl'::uuid, date '2027-02-28') -> 0 ->> 'title', 'Leap day walk',
  '29 February shows on 28 February in 2027 (not a leap year)');
select is(private.memories_on_this_day(:'cpl'::uuid, date '2028-02-28') -> 0 ->> 'title', null,
  'and not on 28 February in 2028, which has its own 29th');
select is(private.memories_on_this_day(:'cpl'::uuid, date '2028-02-29') -> 0 ->> 'years_ago', '4',
  'on 29 February 2028 it shows, four years ago');
select is(jsonb_array_length(private.memories_on_this_day(:'cpl'::uuid, date '2027-03-01')), 1,
  'on 1 March 2027 only the March memory shows, not the 29 February one');
select tests.authenticate_as(:'b');
select is(jsonb_typeof(public.on_this_day()), 'array', 'on_this_day answers for a paired user (empty or not)');
select tests.clear_auth();

-- The Test partner: a tester adds a memory with a photo; the bot answers a memory of mine with its side.
select tests.create_user('mem-t@example.test', 'Tess') as t \gset
update public.profiles set is_tester = true where id = :'t';
select tests.authenticate_as(:'t');
select public.dev_create_partner() ->> 'bot_id' as bot \gset
select tests.clear_auth();
select couple_id as tcpl from public.couple_members where user_id = :'t' and left_at is null \gset
select tests.authenticate_as(:'t');
select public.dev_partner_act('add_memory', jsonb_build_object('title', 'Bot memory')) ->> 'memory_id' as botmem \gset
select is((select body from public.memory_sides where memory_id = :'botmem' and user_id = :'bot'), 'Test partner side',
  'the bot adds a memory with its side');
select tests.clear_auth();
insert into storage.objects (bucket_id, name, owner)
values ('couple-media', :'tcpl' || '/memories/' || :'botmem' || '/bot.webp', :'t'::uuid);
select tests.authenticate_as(:'t');
select public.dev_partner_act('add_memory_photo', jsonb_build_object('memory_id', :'botmem', 'path', :'tcpl' || '/memories/' || :'botmem' || '/bot.webp', 'width', 640, 'height', 480)) ->> 'result' as photo_result \gset
select is(:'photo_result'::text, 'ok', 'the bot attaches the photo the phone uploaded for its memory');
select is((select count(*)::int from public.memory_photos where memory_id = :'botmem'), 1, 'the bot memory has its photo');
select public.create_memory('Tess memory', null, null, 'Tess side') as tessmem \gset
select ok((public.dev_partner_status() -> 'pending') ? 'react_memory', 'the bot has a memory of mine to answer');
select is((select count(*)::int from jsonb_array_elements(public.dev_partner_do_everything() -> 'done') e
           where e ->> 'action' = 'react_memory' and e ->> 'result' = 'ok'), 1, 'do everything writes the bot''s side on it');
select is((select count(*)::int from public.memory_sides where memory_id = :'tessmem' and user_id = :'bot'), 1,
  'the bot''s side is on my memory now');
select is((select count(*)::int from public.feed_events where type = 'memory_side_added' and subject_id = :'tessmem' and actor_id = :'bot'), 1,
  'and the bot''s side is a feed event from the bot');
select is((select count(*)::int from jsonb_array_elements(public.dev_partner_do_everything() -> 'done') e
           where e ->> 'action' = 'react_memory'), 0, 'a second run has nothing to answer for that memory');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select throws_ok($$select public.dev_partner_act('add_memory', '{}'::jsonb)$$, 'FLOVE:FORBIDDEN', 'a non-tester cannot use the bot to add a memory');
select tests.clear_auth();

select * from finish();
rollback;
