-- M08: partner feed read marks and RLS (docs/plan/M08-feed.md, docs/design/05-feed.md).
begin;
select plan(10);

select tests.create_user('feed-a@example.test', 'Ada') as a \gset
select tests.create_user('feed-b@example.test', 'Ben') as b \gset
select tests.create_user('feed-c@example.test', 'Cem') as c \gset
select tests.create_user('feed-e@example.test', 'Eve') as e \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', tests.create_user('feed-d@example.test', 'Dora')) as other \gset

insert into public.feed_events (id, couple_id, actor_id, type, day, payload) values
  ('00000000-0000-0000-0000-00000000f001', :'cpl', :'b', 'question_answered', current_date, '{}'),
  ('00000000-0000-0000-0000-00000000f002', :'cpl', :'b', 'thread_message', current_date, '{}'),
  ('00000000-0000-0000-0000-00000000f003', :'other', :'c', 'question_answered', current_date, '{}');

-- Ada sees her couple's events only.
select tests.authenticate_as(:'a');
select is((select count(*)::int from public.feed_events), 2, 'Ada sees only her couple''s events');
select is(public.mark_feed_read(array['00000000-0000-0000-0000-00000000f001'::uuid, '00000000-0000-0000-0000-00000000f003']), 1,
  'mark_feed_read ignores events of other couples');
select is(public.mark_feed_read(array['00000000-0000-0000-0000-00000000f001'::uuid]), 0, 'marking twice writes nothing new');
select is((select count(*)::int from public.feed_reads where user_id = :'a'), 1, 'only Ada''s read row exists');
select is(public.mark_all_feed_read(), 1, 'mark_all_feed_read marks the remaining own-couple event');
select is(public.mark_all_feed_read(), 0, 'mark_all_feed_read is idempotent');
select is(public.mark_feed_read(null), 0, 'null id list is a no-op');
select tests.clear_auth();

-- Ben's reads are separate from Ada's.
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.feed_reads where user_id = :'b'), 0, 'Ben has no reads yet');
select tests.clear_auth();

-- Strangers (not paired with anyone) cannot read, mark or learn anything.
select tests.authenticate_as(:'e');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl'), 0, 'strangers see none of this couple''s events');
select throws_ok(format($$select public.mark_feed_read(array[%L]::uuid[])$$, '00000000-0000-0000-0000-00000000f001'), 'P0001', 'FLOVE:NOT_PAIRED',
  'an unpaired user cannot mark this couple''s events');
select tests.clear_auth();

select * from finish();
rollback;
