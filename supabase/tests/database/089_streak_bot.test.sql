-- M10: the Test partner's "do everything" is the partner half of a streak day (docs/plan/M10-streak-and-us.md,
-- docs/plan/M04a-solo-testing.md). The bot needs no action of its own: its answers and its rating count like any partner's.
begin;
select plan(5);

select tests.create_user('streak-bot-t@example.test', 'Tess') as t \gset
update public.profiles set is_tester = true where id = :'t';

select tests.authenticate_as(:'t');
select public.dev_create_partner() ->> 'bot_id' as bot \gset
select tests.clear_auth();

select tests.authenticate_as(:'t');
select isnt(public.dev_partner_do_everything() -> 'done', null, 'the bot does its pending actions for the day');
select is((public.streak_state() -> 'today' ->> 'partner_done')::boolean, true,
  'the bot answered and rated, so the partner half of today is done');
select is((public.streak_state() -> 'today' ->> 'me_done')::boolean, false, 'I have not acted yet today');
select lives_ok($$select public.rate_day(4, null, null)$$, 'I rate my day');
select is((public.streak_state() ->> 'current')::int, 1, 'my rating completes the day, so the streak is one');
select tests.clear_auth();

select * from finish();
rollback;
