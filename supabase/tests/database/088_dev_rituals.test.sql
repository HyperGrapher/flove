-- M09: the Test partner bot's Tonight, nudge and appreciation (docs/plan/M09-tonight-and-rituals.md, M04a bot rules).
begin;
select plan(7);

select tests.create_user('ritual-bot-t@example.test', 'Tess') as t \gset
update public.profiles set is_tester = true where id = :'t';

select tests.authenticate_as(:'t');
select public.dev_create_partner() ->> 'bot_id' as bot \gset
select tests.clear_auth();

select couple_id as cpl from public.couple_members where user_id = :'t' and left_at is null \gset

select tests.authenticate_as(:'t');
select is((public.dev_partner_act('send_feeling') ->> 'result'), 'ok', 'the bot rates its day');
select is((public.dev_partner_act('send_feeling') ->> 'result'), 'nothing_pending', 'a second run does nothing');
select is((public.tonight_state() ->> 'partner_rating'), null, 'I do not see the bot''s rating before I rate');
select is((public.rate_day(4, null, null) -> 'partner_rating' ->> 'rating'), '3', 'after I rate I see the bot''s rating');
select is((public.dev_partner_act('send_nudge') ->> 'result'), 'ok', 'the bot sends a nudge');
select is((public.dev_partner_act('send_appreciation') ->> 'result'), 'ok', 'the bot sends an appreciation');
select is((select count(*)::int from public.appreciations where from_user = :'bot'), 1, 'I can read the bot''s appreciation');
select tests.clear_auth();

select * from finish();
rollback;
