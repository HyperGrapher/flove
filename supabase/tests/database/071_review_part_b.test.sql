-- Review 2026-12-17, part B: invite housekeeping (L2), one call for my couple (M10), feed paging (M11).
begin;
select plan(16);

select tests.create_user('sa@example.test', 'Sia') as a \gset
select tests.create_user('sb@example.test', 'Sam') as b \gset
select tests.create_user('sc@example.test', 'Sue') as c \gset
select tests.create_user('sd@example.test', 'Sol') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset

-- L1: the duplicate index is gone, the unique constraint still serves the lookup
select is((select count(*)::int from pg_indexes where schemaname = 'public' and indexname = 'answers_set_question_idx'), 0,
          'L1: the duplicate answers index is dropped');

-- L2: housekeeping happens while somebody makes a code
select tests.create_user('se@example.test', 'Eve') as e \gset
insert into private.invite_attempts (user_id, attempted_at) values (:'e', now() - interval '2 days'), (:'e', now());
insert into public.pair_invites (code, created_by, expires_at, used_by, used_at)
  values ('OLDONE', :'e', now() - interval '3 days', :'a', now() - interval '3 days');
select tests.authenticate_as(:'e');
select public.create_invite();
select tests.clear_auth();
select is((select count(*)::int from private.invite_attempts where user_id = :'e'), 1, 'L2: attempts older than a day are pruned');
select is((select count(*)::int from public.pair_invites where code = 'OLDONE'), 0, 'L2: old finished invites are pruned');

-- M10: get_my_couple
select tests.authenticate_as(:'a');
select is((public.get_my_couple() -> 'couple' ->> 'id')::uuid, :'cpl'::uuid, 'M10: my couple');
select is((public.get_my_couple() ->> 'partner_id')::uuid, :'b'::uuid, 'M10: my partner''s id');
select is(public.get_my_couple() -> 'partner' ->> 'display_name', 'Sam', 'M10: and their profile');
select is(public.get_my_couple() -> 'couple' ? 'created_at', false, 'M10: no needless columns');
select tests.clear_auth();
select tests.authenticate_as(:'e');
select is(public.get_my_couple(), null, 'M10: unpaired gives null');
select tests.clear_auth();
select tests.authenticate_anon();
select throws_ok($$select public.get_my_couple()$$, '42501', null, 'M10: anon is refused');
select tests.clear_auth();

-- M11: feed paging by (created_at, id)
insert into public.feed_events (couple_id, actor_id, type, day, created_at)
select :'cpl', :'a', 'x', current_date, timestamptz '2026-12-17 10:00:00+00' + (i / 3) * interval '1 second' + (i % 3) * interval '1 microsecond'
from generate_series(1, 12) i;
-- the same moment for several events (one transaction emits two)
insert into public.feed_events (couple_id, actor_id, type, day, created_at)
select :'other', :'c', 'x', current_date, timestamptz '2026-12-17 10:00:00+00' from generate_series(1, 3);

select tests.authenticate_as(:'a');
select is((select count(*)::int from public.feed_page()), 12, 'M11: the first page has my couple''s events only');
select is((select count(*)::int from public.feed_page(page_size => 5)), 5, 'M11: page size is honoured');
select is((select count(*)::int from public.feed_page(page_size => 1000)), 12, 'M11: and capped');

-- walk the whole feed in pages of 5: every event exactly once
create temp table seen (id uuid, created_at timestamptz);
grant all on seen to authenticated;
do $$
declare
  v_ts timestamptz;
  v_id uuid;
  v_n int;
begin
  loop
    insert into seen select id, created_at from public.feed_page(v_ts, v_id, 5);
    get diagnostics v_n = row_count;
    exit when v_n < 5;
    select created_at, id into v_ts, v_id from seen order by created_at asc, id asc limit 1;
  end loop;
end
$$;
select is((select count(*)::int from seen), 12, 'M11: paging by (created_at, id) returns every event once (12 rows)');
select is((select count(distinct id)::int from seen), 12, 'M11: with no duplicates');
select is((select min(created_at) from seen) < (select max(created_at) from seen), true, 'M11: microseconds are kept');
select tests.clear_auth();

select tests.authenticate_as(:'c');
select is((select count(*)::int from public.feed_page()), 3, 'M11: another couple sees its own events');
select tests.clear_auth();

select * from finish();
rollback;
