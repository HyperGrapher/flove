-- M21G: the Test partner listens along (docs/plan/M04a-solo-testing.md).
begin;
select plan(8);
select tests.create_user('bot-listen@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
create function tests.unseen() returns void language sql security definer as $$
  update private.listen_people p set seen_at = now() - interval '10 minutes' where exists (select 1 from private.dev_bots b where b.bot_id = p.user_id) $$;
grant execute on all functions in schema tests to authenticated;
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select is(public.dev_partner_act('listen_pause', '{}') ->> 'result', 'nothing_pending', 'nothing to pause');
select public.dev_partner_act('listen_invite', '{}');
select is(public.my_listen_session() ->> 'state', 'invited', 'the bot invites');
select public.join_listen();
select is(public.my_listen_session(true) ->> 'state', 'on', 'my yes is enough, its phone is always ready');
select tests.unseen();
select public.dev_partner_act('listen_pause', '{}');
select is(public.my_listen_session(true) ->> 'playing', 'false', 'it pauses, and stays although it has no phone');
select public.dev_partner_act('listen_leave', '{}');
select is(public.my_listen_session() ->> 'state', 'over', 'it leaves');
select public.invite_listen('spotify', repeat('a', 22), 'Slow Ferry');
select ok(public.dev_partner_status() -> 'pending' ? 'listen_join', 'my invitation waits for it');
select is(public.dev_partner_act('listen_join', '{}') ->> 'result', 'ok', 'it joins');
select is(public.my_listen_session(true) ->> 'state', 'on', 'and we listen');
select * from finish();
rollback;
