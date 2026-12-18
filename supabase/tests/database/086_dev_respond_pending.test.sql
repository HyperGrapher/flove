-- M08: the Test partner bot answers what is waiting for it (respond_pending, docs/plan/M08-feed.md).
begin;
select plan(9);

select tests.create_user('resp-t@example.test', 'Tess') as t \gset
update public.profiles set is_tester = true where id = :'t';

select tests.authenticate_as(:'t');
select public.dev_create_partner() ->> 'bot_id' as bot \gset
select tests.clear_auth();

select couple_id as cpl from public.couple_members where user_id = :'t' and left_at is null \gset

-- Today's daily set with two questions.
select private.couple_day_at(:'cpl', now()) as today \gset
insert into public.daily_sets (couple_id, day) values (:'cpl', :'today') returning id as set_id \gset
insert into public.daily_set_items (set_id, position, question_id)
  select :'set_id', n, q.id from (
    select id, row_number() over (order by key) as n from public.questions where active order by key limit 2
  ) q;
select id as item1 from public.daily_set_items where set_id = :'set_id' and position = 1 \gset

select tests.authenticate_as(:'t');
select ok((public.dev_partner_status() -> 'pending') ? 'answer_daily', 'the bot has open questions to answer');
select is((public.dev_partner_act('respond_pending') ->> 'answered')::int, 2, 'the bot answers both open questions');
select is((select count(*)::int from public.answers where set_id = :'set_id' and user_id = :'bot'), 2,
          'the bot has two answers in the set');
select is((public.dev_partner_act('respond_pending') ->> 'answered')::int, 0, 'a second run answers nothing new');
select ok(not ((public.dev_partner_status() -> 'pending') ? 'answer_daily'), 'nothing is left to answer');
select is((public.dev_partner_act('respond_pending') ->> 'replied')::int, 0,
          'the bot does not reply before I have answered too');
select tests.clear_auth();

-- I answer both questions too (as the database owner: the answer rows are what the app writes).
insert into public.answers (couple_id, set_id, question_id, user_id, choice, text_value)
  select :'cpl', :'set_id', i.question_id, :'t',
         case when q.kind = 'write' then null else 0 end,
         case when q.kind = 'write' then 'Meine Antwort' else null end
  from public.daily_set_items i join public.questions q on q.id = i.question_id where i.set_id = :'set_id';

select tests.authenticate_as(:'t');
select is((public.dev_partner_act('respond_pending') ->> 'replied')::int, 2, 'the bot replies in both question threads');
select is((select author_id from public.thread_messages where subject_id = :'item1' order by created_at desc, id desc limit 1),
          :'bot', 'the bot is the last writer in the first thread');
select is((public.dev_partner_act('respond_pending') ->> 'replied')::int, 0, 'the bot does not reply twice');
select tests.clear_auth();

select * from finish();
rollback;
