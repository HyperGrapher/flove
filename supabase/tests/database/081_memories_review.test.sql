-- M11 review fixes (docs/reviews/review-M11-2026-12-20.md): L1 storage rules, L2 photo positions, M6 one feed row per
-- photo batch, M2 ask_memory_side, M4 the 500 cap of list_memories.
begin;
select plan(27);

select tests.create_user('memr-a@example.test', 'Ada') as a \gset
select tests.create_user('memr-b@example.test', 'Ben') as b \gset
select tests.create_user('memr-c@example.test', 'Cem') as c \gset
select tests.create_user('memr-d@example.test', 'Dora') as d \gset
select tests.create_user('memr-x@example.test', 'Xena') as x \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset
update public.profiles set timezone = 'UTC' where id in (:'a', :'b', :'c', :'d');

select tests.authenticate_as(:'a');
select public.create_memory('Kaş trip', date '2024-12-01', 'Kaş', 'My side.') as mem \gset
select tests.clear_auth();
insert into storage.objects (bucket_id, name, owner)
select 'couple-media', :'cpl' || '/memories/' || :'mem' || '/p' || g || '.webp', :'a'::uuid
from generate_series(1, 8) g;

-- L2 + M6: positions stay unique after a removal; photos right after the creation make no feed row of their own.
select tests.authenticate_as(:'a');
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p1.webp', 800, 600) as p1 \gset
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p2.webp', 800, 600) as p2 \gset
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p3.webp', 800, 600) as p3 \gset
select is((select count(*)::int from public.feed_events where type = 'memory_photo_added' and subject_id = :'mem'), 0,
  'M6: three photos right after the creation add no photo rows');
select public.remove_memory_photo(:'p2'::uuid);
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p4.webp', 800, 600) as p4 \gset
select is((select position from public.memory_photos where id = :'p4'), 3, 'L2: the next photo goes after the highest position');
select is((select count(distinct position)::int from public.memory_photos where memory_id = :'mem'), 3,
  'L2: the positions are all different after a removal');
select tests.clear_auth();

-- An hour later a new batch: one row for the first photo, none for the next ones.
update public.feed_events set created_at = created_at - interval '1 hour' where subject_id = :'mem';
select tests.authenticate_as(:'a');
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p5.webp', 800, 600);
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p6.webp', 800, 600);
select public.add_memory_photo(:'mem'::uuid, :'cpl' || '/memories/' || :'mem' || '/p7.webp', 800, 600);
select tests.clear_auth();
select is((select count(*)::int from public.feed_events where type = 'memory_photo_added' and subject_id = :'mem'), 1,
  'M6: a later batch of three photos gives one feed row');
select is((select count(*)::int from public.notification_outbox where kind = 'memory_photo_added'), 0, 'photo rows never push');

-- Counts the rows an update of one object touches (a data-modifying WITH cannot sit inside select is()).
create function public.test_touch_object(p_name text) returns int language plpgsql as $$
declare n int;
begin
  update storage.objects set metadata = '{}'::jsonb where bucket_id = 'couple-media' and name = p_name;
  get diagnostics n = row_count;
  return n;
end $$;

-- L1: storage. Only the uploader updates an object; a memory's folder takes files only from its creator.
select tests.authenticate_as(:'b');
select is(public.test_touch_object(:'cpl' || '/memories/' || :'mem' || '/p1.webp'), 0, 'L1: Ben cannot overwrite Ada''s photo object');
select throws_ok(format('insert into storage.objects (bucket_id, name, owner) values (%L, %L, %L::uuid)', 'couple-media',
  :'cpl' || '/memories/' || :'mem' || '/ben.webp', :'b'), '42501', null, 'L1: Ben cannot add a file to Ada''s memory folder');
select lives_ok(format('insert into storage.objects (bucket_id, name, owner) values (%L, %L, %L::uuid)', 'couple-media',
  :'cpl' || '/other/ben.webp', :'b'), 'L1: Ben still writes elsewhere in the couple folder');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select is(public.test_touch_object(:'cpl' || '/memories/' || :'mem' || '/p1.webp'), 1, 'L1: Ada updates her own object');
select lives_ok(format('insert into storage.objects (bucket_id, name, owner) values (%L, %L, %L::uuid)', 'couple-media',
  :'cpl' || '/memories/' || :'mem' || '/p8-small.webp', :'a'), 'L1: Ada adds a file to her memory folder');
select tests.clear_auth();
update public.profiles set is_tester = true where id = :'b';
select tests.authenticate_as(:'b');
select lives_ok(format('insert into storage.objects (bucket_id, name, owner) values (%L, %L, %L::uuid)', 'couple-media',
  :'cpl' || '/memories/' || :'mem' || '/tester.webp', :'b'), 'L1: a tester may upload for the Test partner''s memories');
select tests.clear_auth();
update public.profiles set is_tester = false where id = :'b';

-- M2: ask the partner for their side.
select tests.authenticate_as(:'x');
select throws_ok(format('select public.ask_memory_side(%L::uuid)', :'mem'), 'FLOVE:NOT_PAIRED', 'M2: a user without a couple cannot ask');
select tests.clear_auth();
select tests.authenticate_as(:'c');
select throws_ok(format('select public.ask_memory_side(%L::uuid)', :'mem'), 'FLOVE:NOT_FOUND',
  'M2: a memory of another couple is not found');
select tests.clear_auth();
select tests.authenticate_as(:'b');
select throws_ok(format('select public.ask_memory_side(%L::uuid)', :'mem'), 'FLOVE:CONFLICT',
  'M2: Ben cannot ask while Ada''s side exists');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select ok(public.ask_memory_side(:'mem'::uuid), 'M2: Ada asks Ben for his side');
select is((select count(*)::int from public.feed_events where type = 'memory_side_asked' and subject_id = :'mem' and actor_id = :'a'), 1,
  'M2: the ask is one feed event about the memory');
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where kind = 'memory_side_asked' and user_id = :'b'), 1,
  'M2: Ben gets one push');
select is((select count(*)::int from public.notification_outbox where kind = 'memory_side_asked' and user_id = :'a'), 0,
  'M2: Ada gets none');
select is((select open_link from public.notification_outbox where kind = 'memory_side_asked' and user_id = :'b'),
  'flove://open/memory/' || :'mem', 'M2: the push opens the memory');
select is((select body_args ->> 'title' from public.notification_outbox where kind = 'memory_side_asked' and user_id = :'b'),
  'Kaş trip', 'M2: the push names the memory');
select tests.authenticate_as(:'a');
select is((select count(*)::int from public.nudges), 0, 'M2: the ask is outside the nudge quota');
select throws_ok(format('select public.ask_memory_side(%L::uuid)', :'mem'), 'FLOVE:LIMIT_REACHED:ask_pace',
  'M2: a second ask within 12 hours is refused');
select is((select count(*)::int from public.feed_events where type = 'memory_side_asked' and subject_id = :'mem'), 1,
  'M2: and it emits nothing');
select tests.clear_auth();
update public.feed_events set created_at = created_at - interval '13 hours' where type = 'memory_side_asked';
select tests.authenticate_as(:'a');
select ok(public.ask_memory_side(:'mem'::uuid), 'M2: after 12 hours Ada may ask again');
select tests.clear_auth();
select tests.authenticate_as(:'b');
select public.set_memory_side(:'mem'::uuid, 'The sea.');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select throws_ok(format('select public.ask_memory_side(%L::uuid)', :'mem'), 'FLOVE:CONFLICT',
  'M2: once Ben has written his side, asking is refused');
select tests.clear_auth();

-- M4: list_memories answers at most 500 memories, newest first (paging comes with M21).
insert into public.memories (couple_id, created_by, title, happened_on)
select :'other', :'c', 'Memory ' || g, date '2000-01-01' + g from generate_series(1, 501) g;
select tests.authenticate_as(:'c');
select is(jsonb_array_length(public.list_memories()), 500, 'M4: list_memories is capped at 500');
select is(public.list_memories() -> 0 ->> 'title', 'Memory 501', 'M4: the cap keeps the newest days');
select tests.clear_auth();

select * from finish();
rollback;
