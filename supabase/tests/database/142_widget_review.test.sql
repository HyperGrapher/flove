-- M18 review M1: silent refreshes only where a widget is placed (20261231220000_widget_review_m18.sql).
begin;
select plan(10);

select tests.create_user('wv-a@example.test', 'Ada') as a \gset
select tests.create_user('wv-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b') as cpl \gset
insert into public.push_tokens (user_id, token) values (:'b', 'token-of-ben-0001'), (:'b', 'token-of-ben-0002');

create function pg_temp.refreshes(p_user uuid) returns int language sql as $$
  select count(*)::int from public.notification_outbox where user_id = p_user and kind = 'refresh' $$;

select is((select count(*)::int from public.push_tokens where widgets), 0, 'a new token has no widget');
select private.emit(:'cpl', :'a', 'mood_cleared', null, null, '{}'::jsonb, true);
select is(pg_temp.refreshes(:'b'), 0, 'no widget on any phone: nobody is woken');

-- Only the owner can say so.
select tests.authenticate_as(:'a');
select public.set_push_token_widgets('token-of-ben-0001', true);
select tests.clear_auth();
select is((select count(*)::int from public.push_tokens where widgets), 0, 'another user''s token stays as it was');

select tests.authenticate_as(:'b');
select public.set_push_token_widgets('token-of-ben-0001', true);
select tests.clear_auth();
select is((select widgets from public.push_tokens where token = 'token-of-ben-0001'), true, 'my own is set');
select private.emit(:'cpl', :'a', 'mood_cleared', null, null, '{}'::jsonb, true);
select is(pg_temp.refreshes(:'b'), 1, 'one phone with a widget: one message');

select tests.authenticate_as(:'b');
select public.set_push_token_widgets('token-of-ben-0001', false);
select tests.clear_auth();
select private.emit(:'cpl', :'a', 'mood_cleared', null, null, '{}'::jsonb, true);
select is(pg_temp.refreshes(:'b'), 1, 'removed again: quiet');

select ok(has_function_privilege('authenticated', 'public.set_push_token_widgets(text, boolean)', 'execute'),
  'signed-in users may call it');
select ok(not has_function_privilege('anon', 'public.set_push_token_widgets(text, boolean)', 'execute'), 'others may not');
select ok(not has_function_privilege('authenticated', 'private.enqueue_widget_refresh()', 'execute'), 'the trigger stays private');
select throws_ok($$ select public.set_push_token_widgets('token-of-ben-0001', true) $$, null, null, 'nor without a user');

select * from finish();
rollback;
