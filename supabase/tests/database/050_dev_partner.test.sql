-- M04A: test partner bot (docs/plan/M04a-solo-testing.md).
begin;
select plan(46);

select tests.create_user('tester@example.test', 'Tess') as t \gset
select tests.create_user('plain@example.test', 'Pat') as p \gset
select tests.create_user('other@example.test', 'Otto') as o \gset
select tests.create_user('friend@example.test', 'Fay') as f \gset
update public.profiles set is_tester = true where id in (:'t', :'o');
select tests.make_couple(:'o', :'f') as other_couple \gset

-- Gate: only testers ------------------------------------------------------------------------------
select tests.authenticate_as(:'p');
select throws_ok($$select public.dev_create_partner()$$, 'P0001', 'FLOVE:FORBIDDEN', 'non-tester cannot create a partner');
select throws_ok($$select public.dev_remove_partner()$$, 'P0001', 'FLOVE:FORBIDDEN', 'non-tester cannot remove');
select throws_ok($$select public.dev_partner_status()$$, 'P0001', 'FLOVE:FORBIDDEN', 'non-tester cannot read status');
select throws_ok($$select public.dev_partner_act('ping')$$, 'P0001', 'FLOVE:FORBIDDEN', 'non-tester cannot act');
select throws_ok($$select public.dev_partner_do_everything()$$, 'P0001', 'FLOVE:FORBIDDEN', 'non-tester cannot do everything');
select tests.clear_auth();

select tests.authenticate_anon();
select throws_ok($$select public.dev_create_partner()$$, '42501', null, 'anon cannot call the bot functions');
select tests.clear_auth();

select tests.authenticate_as(:'t');
select throws_ok($$select private.as_user(gen_random_uuid())$$, '42501', null, 'identity switching is not callable by users');
select throws_ok($$select * from private.dev_bots$$, '42501', null, 'dev_bots is not readable through the API');

-- Nothing yet
select is((public.dev_partner_status() ->> 'exists')::boolean, false, 'no bot at first');
select throws_ok($$select public.dev_partner_act('ping')$$, 'P0001', 'FLOVE:NOT_FOUND', 'cannot act without a bot');
select throws_ok($$select public.dev_remove_partner()$$, 'P0001', 'FLOVE:NOT_FOUND', 'cannot remove a bot that does not exist');

-- Create and pair ---------------------------------------------------------------------------------
select public.dev_create_partner() ->> 'bot_id' as bot \gset
select public.dev_partner_status() ->> 'paired' as paired \gset
select is(:'paired'::text, 'true', 'the bot is paired with me');
select is((select count(*)::int from public.couple_members where user_id in (:'t', :'bot') and left_at is null), 2,
          'both are members of an active couple');
select is((select display_name from public.profiles where id = :'bot'), 'Test Partner', 'the bot is called Test Partner');
select is(private.my_couple_id() is not null, true, 'my couple exists');
select is((select count(*)::int from public.feed_events where type = 'paired' and actor_id = :'bot'), 1,
          'pairing emitted the normal paired event');
select throws_ok($$select public.dev_create_partner()$$, 'P0001', 'FLOVE:ALREADY_PAIRED', 'a second create is refused while paired');
select tests.clear_auth();

select is((select encrypted_password is null from auth.users where id = :'bot'::uuid), true, 'the bot has no password');
select is((select count(*)::int from auth.identities where user_id = :'bot'::uuid), 0, 'the bot has no identities');
select is((select is_tester from public.profiles where id = :'bot'::uuid), false, 'the bot is not a tester');
select is((select email like '%@bot.invalid' from auth.users where id = :'bot'::uuid), true, 'the bot email cannot receive mail');

-- Act ---------------------------------------------------------------------------------------------
select tests.authenticate_as(:'t');
select is((public.dev_partner_act('ping') ->> 'result'), 'ok', 'ping works');
select throws_ok($$select public.dev_partner_act('does_not_exist')$$, 'P0001', 'FLOVE:INVALID:action', 'unknown actions are refused');
select is(public.dev_partner_status() -> 'pending', '["answer_daily", "send_feeling", "share_feeling", "send_letter", "share_song", "set_moment_song"]'::jsonb, 'answering, the bot''s Tonight, its feeling, its letter and its songs are pending');
select is(jsonb_array_length(public.dev_partner_do_everything() -> 'done'), 6, 'do everything runs all of them (a letter too, M12; songs, M21A)');
select is(public.dev_partner_status() -> 'pending', '[]'::jsonb, 'and nothing is pending afterwards');
select tests.clear_auth();
select tests.authenticate_as(:'t');
select public.get_today_set() as day_set \gset
select :'day_set'::jsonb ->> 'set_id' as sid, :'day_set'::jsonb -> 'items' -> 0 ->> 'question_id' as q1 \gset
select public.submit_answer(:'sid'::uuid, :'q1'::uuid, 1, null);
select is(public.dev_partner_status() -> 'pending', '["react"]'::jsonb, 'a revealed thread without the partner is pending');
select is(public.dev_partner_act('react') ->> 'result', 'ok', 'the partner replies in the thread');
select is((select count(*)::int from public.thread_messages where body = 'Test partner reply'), 1, 'with one message');
select is(public.dev_partner_act('react') ->> 'result', 'nothing_pending', 'and only once');
select is((select count(*)::int from jsonb_array_elements(public.get_today_set() -> 'items') i where (i ->> 'theirs')::boolean), 4, 'the partner answered all four questions');
select is(public.dev_partner_act('answer_daily') ->> 'result', 'nothing_pending', 'answering twice does nothing');
select is((select auth.uid()), :'t'::uuid, 'the caller identity is restored after acting');
select tests.clear_auth();

-- A tester cannot touch somebody else's bot or couple -------------------------------------------------
select tests.authenticate_as(:'o');
select throws_ok($$select public.dev_partner_act('ping')$$, 'P0001', 'FLOVE:NOT_FOUND', 'another tester has no access to my bot');
select throws_ok($$select public.dev_remove_partner()$$, 'P0001', 'FLOVE:NOT_FOUND', 'another tester cannot remove my bot');
select tests.clear_auth();

-- Remove -------------------------------------------------------------------------------------------
select tests.authenticate_as(:'t');
select lives_ok($$select public.dev_remove_partner()$$, 'remove works');
select tests.clear_auth();
select is((select count(*)::int from public.profiles where id = :'bot'::uuid)
          + (select count(*)::int from auth.users where id = :'bot'::uuid)
          + (select count(*)::int from public.couple_members where user_id = :'bot'::uuid)
          + (select count(*)::int from private.dev_bots), 0, 'no profile, user, member or bot row is left');
select is((select count(*)::int from public.couples where id = :'other_couple'::uuid), 1, 'other couples are untouched');

-- A bot that was unpaired by hand is paired again, not duplicated
select tests.authenticate_as(:'t');
select public.dev_create_partner() ->> 'bot_id' as bot2 \gset
select public.unpair();
select public.dev_create_partner() ->> 'bot_id' as bot3 \gset
select is(:'bot3'::text, :'bot2'::text, 'an unpaired bot is paired again');
select tests.clear_auth();

-- Two real tester accounts paired with each other act on each other (no bot involved) ----------------
select tests.create_user('real-a@example.test', 'Ann') as ra \gset
select tests.create_user('real-b@example.test', 'Ben') as rb \gset
update public.profiles set is_tester = true where id in (:'ra', :'rb');
select tests.make_couple(:'ra', :'rb') as real_couple \gset

select tests.authenticate_as(:'ra');
select is((public.dev_partner_status() ->> 'paired')::boolean, true, 'a paired tester partner counts as the test partner');
select is((public.dev_partner_status() ->> 'real')::boolean, true, 'and is marked as a real account');
select is(public.dev_partner_act('ping') ->> 'result', 'ok', 'actions run on the real partner');
select throws_ok($$select public.dev_create_partner()$$, 'P0001', 'FLOVE:ALREADY_PAIRED', 'no bot is created while paired');
select tests.clear_auth();

select tests.authenticate_as(:'rb');
select is((public.dev_partner_status() ->> 'real')::boolean, true, 'it works the other way round too');
select tests.clear_auth();

-- Remove only unpairs; both accounts stay
select tests.authenticate_as(:'ra');
select public.dev_remove_partner();
select is((public.dev_partner_status() ->> 'paired')::boolean, false, 'and they are no longer paired');
select tests.clear_auth();
select is((select count(*)::int from auth.users where id in (:'ra', :'rb')), 2, 'both real accounts still exist');

select * from finish();
rollback;
