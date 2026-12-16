begin;
select plan(12);

select tests.create_user('a@example.test') as a \gset
select tests.create_user('b@example.test') as b \gset
select tests.create_user('c@example.test') as c \gset
select tests.make_couple(:'a', :'b') as cpl \gset

select tests.authenticate_as(:'a');
select ok(not public.is_premium(:'cpl'), 'new couples are not premium');
select tests.clear_auth();

update public.couples set premium_source = 'test' where id = :'cpl';
select tests.authenticate_as(:'a');
select ok(public.is_premium(:'cpl'), 'test premium counts');
select tests.clear_auth();

update public.couples set premium_source = 'play', premium_until = now() - interval '1 day' where id = :'cpl';
select tests.authenticate_as(:'a');
select ok(not public.is_premium(:'cpl'), 'expired play premium does not count');
select tests.clear_auth();

update public.couples set premium_until = now() + interval '1 day' where id = :'cpl';
select tests.authenticate_as(:'a');
select ok(public.is_premium(:'cpl'), 'active play premium counts');
select tests.clear_auth();

select tests.authenticate_as(:'c');
select ok(not public.is_premium(:'cpl'), 'strangers cannot learn the premium state');
select tests.clear_auth();

-- feed events
select private.emit(:'cpl', :'a', 'paired', null, null, '{"x":1}'::jsonb) as ev \gset
select is((select day from public.feed_events where id = :'ev'), (select private.couple_day_at(:'cpl', now())), 'event gets the couple day');

select tests.authenticate_as(:'b');
select is((select count(*)::int from public.feed_events), 1, 'partner reads the couple feed');
select lives_ok(format($$insert into public.feed_reads (user_id, event_id) values (%L, %L)$$, :'b', :'ev'), 'partner can mark an event read');
select throws_ok($$insert into public.feed_events (couple_id, type, day) values (private.my_couple_id(), 'x', current_date)$$, '42501', null, 'clients cannot insert feed events');
select tests.clear_auth();

select tests.authenticate_as(:'c');
select is((select count(*)::int from public.feed_events), 0, 'strangers see no events');
select throws_ok(format($$insert into public.feed_reads (user_id, event_id) values (%L, %L)$$, :'c', :'ev'), '42501', null, 'strangers cannot mark foreign events read');
select tests.clear_auth();

select is((select count(*)::int from pg_publication_tables where pubname = 'supabase_realtime' and tablename in ('feed_events', 'couples')), 2, 'realtime publication has feed_events and couples');

select * from finish();
rollback;
