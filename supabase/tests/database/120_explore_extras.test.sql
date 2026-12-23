-- M16: Explore's extras (docs/plan/M16-explore-extras.md): one check-in a week, opened together; matches only from two
-- yeses, and nothing else about votes; cups; the bucket list; and the Test partner bot in all of them.
begin;
select plan(75);

select tests.create_user('x-a@example.test', 'Ada') as a \gset
select tests.create_user('x-b@example.test', 'Ben') as b \gset
select tests.create_user('x-c@example.test', 'Cem') as c \gset
select tests.create_user('x-d@example.test', 'Dua') as d \gset
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset
select tests.make_couple(:'c', :'d', 'Europe/Berlin') as other \gset

create function tests.say_all(p_checkin jsonb, p_n int, p_tried text default 'yes') returns jsonb language sql as $$
  select jsonb_object_agg(k #>> '{question,key}', case k #>> '{question,kind}' when 'hearts' then jsonb_build_object('n', p_n)
    when 'experiment' then jsonb_build_object('tried', p_tried) else jsonb_build_object('text', 'words ' || p_n) end)
  from jsonb_array_elements(p_checkin -> 'cards') k
$$;
create function tests.events(p_type text) returns int language sql security definer as $$
  select count(*)::int from public.feed_events where type = p_type
$$;
grant execute on all functions in schema tests to authenticated;

-- The check-in ---------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select is(public.extras_state() -> 'checkin', 'null'::jsonb, 'nothing before the first visit');
select public.start_or_get_checkin() as ch \gset
select (:'ch'::jsonb ->> 'id') as cid \gset
select is(jsonb_array_length(:'ch'::jsonb -> 'cards'), 6, 'six questions, none about an experiment');
select is(public.start_or_get_checkin() ->> 'id', :'cid', 'the same one again');
select tests.authenticate_as(:'b');
select is(public.start_or_get_checkin() ->> 'id', :'cid', 'one per week for both of us');
select tests.authenticate_as(:'c');
select isnt(public.start_or_get_checkin() ->> 'id', :'cid', 'another couple has its own');
select throws_ok(format($$select public.get_checkin(%L)$$, :'cid'), 'P0001', 'FLOVE:NOT_FOUND', 'and not ours');
select throws_ok(format($$select public.answer_checkin(%L, '{}')$$, :'cid'), 'P0001', 'FLOVE:NOT_FOUND', 'nor answers in it');
select is((select count(*)::int from public.checkins where id = :'cid'), 0, 'RLS: another couple sees no row');

-- an experiment that is there when the check-in is made is asked about (one that comes later: 122)
reset role;
select private.seed_game_deck('x-check', 'grow_together', false, 95, 'checkup', null, '{}', true, 'X', 'd', 'h');
insert into public.game_rounds (couple_id, deck_id, type_key, mode, status, depth_cap, size, started_by)
  select :'cpl', id, 'grow_together', 'async', 'complete', 2, 8, :'a' from public.game_decks where key = 'x-check' returning id as round \gset
insert into public.game_experiments (couple_id, round_id, area, title, from_user_id, starts_on, ends_on)
  values (:'cpl', :'round', 'fun', 'had one evening with no plans', :'a', current_date - 2, current_date + 4) returning id as exp \gset
delete from public.checkins where id = :'cid';
select tests.authenticate_as(:'a');
select public.start_or_get_checkin() as ch \gset
select (:'ch'::jsonb ->> 'id') as cid \gset
select is(jsonb_array_length(:'ch'::jsonb -> 'cards'), 7, 'with an experiment there is a seventh question');
select is(:'ch'::jsonb #>> '{experiment,title}', 'had one evening with no plans', 'about its wish');
select is((public.extras_state() ->> 'experiment_week')::boolean, true, 'Explore knows it too');
select throws_ok(format($$select public.answer_checkin(%L, '{"connected": {"n": 6}}')$$, :'cid'), 'P0001', 'FLOVE:INVALID:value', 'one to five hearts');
select throws_ok(format($$select public.answer_checkin(%L, '{"nope": {"n": 2}}')$$, :'cid'), 'P0001', 'FLOVE:INVALID:question', 'only its questions');
select throws_ok(format($$select public.answer_checkin(%L, '{"moment": {"text": "  "}}')$$, :'cid'), 'P0001', 'FLOVE:INVALID:value', 'no empty words');
select lives_ok(format($$select public.answer_checkin(%L, '{"connected": {"n": 4}, "hard": {"text": "Deadlines"}}')$$, :'cid'), 'each answer is saved');
select throws_ok(format($$select public.answer_checkin(%L, '{}', true)$$, :'cid'), 'P0001', 'FLOVE:INVALID:unanswered', 'hearts need an answer to finish');
select is(public.answer_checkin(:'cid', '{"hard": null}') #> '{cards,3,mine}', 'null'::jsonb, 'words can be taken back');
select public.answer_checkin(:'cid', tests.say_all(:'ch', 4, 'not_yet') - 'hard', true) as mine \gset
select is((:'mine'::jsonb ->> 'open')::boolean, false, 'I am done, it stays closed');
select throws_ok(format($$select public.answer_checkin(%L, '{"connected": {"n": 1}}')$$, :'cid'), 'P0001', 'FLOVE:LOCKED', 'and my answers stand');

select tests.authenticate_as(:'b');
select is((select count(*)::int from public.checkin_answers), 0, 'RLS: the other''s answers are hidden before mine');
select is((select count(*)::int from jsonb_array_elements(public.get_checkin(:'cid') -> 'cards') k where k ->> 'theirs' is not null), 0, 'nor does the function tell');
select is((public.get_checkin(:'cid') ->> 'partner_done_at') is not null, true, 'only that there are some');
select is((select status from public.game_experiments where id = :'exp'), 'active', 'the experiment does not tell either');
select throws_ok(format($$select public.react_checkin(%L, 'love')$$, public.get_checkin(:'cid') #>> '{cards,0,id}'), 'P0001', 'FLOVE:NOT_FOUND', 'no reaction before it is open');
select throws_ok(format($$select public.mark_checkin_revealed(%L)$$, :'cid'), 'P0001', 'FLOVE:NOT_FOUND', 'nor a reveal');
select public.answer_checkin(:'cid', tests.say_all(public.get_checkin(:'cid'), 5, 'yes'), true) as open \gset
select is((:'open'::jsonb ->> 'open')::boolean, true, 'both done: it opens');
select is(:'open'::jsonb #>> '{cards,0,theirs,n}', '4', 'side by side');
select is((select status from public.game_experiments where id = :'exp'), 'tried', 'one Yes makes the experiment tried');
select is(public.learned_summary() #>> '{experiment,status}', 'tried', 'also on What we''ve learned');
select is((select count(*)::int from public.checkin_answers where user_id = :'a'), 6, 'RLS: now readable');
select lives_ok(format($$select public.react_checkin(%L, 'love')$$, :'open'::jsonb #>> '{cards,0,id}'), 'a reaction');
select lives_ok(format($$select public.post_thread_message('checkin', %L, 'Tell me more')$$, :'open'::jsonb #>> '{cards,0,id}'), 'and Tell me more');
select tests.authenticate_as(:'a');
select is((select (k ->> 'partner_reaction', k ->> 'messages')::text from (select public.get_checkin(:'cid') #> '{cards,0}' as k) x), '(love,1)', 'arrive');
select public.mark_checkin_revealed(:'cid');
select is((public.extras_state() #>> '{checkin,revealed}')::boolean, true, 'seen is remembered');
select lives_ok(format($$select public.extend_experiment(%L, %L)$$, :'exp', :'cid'), 'One more week');
select is((select (status, ends_on - starts_on)::text from public.game_experiments where id = :'exp'), '(active,6)', 'is seven new days');
select tests.authenticate_as(:'c');
select throws_ok(format($$select public.extend_experiment(%L, %L)$$, :'exp', :'cid'), 'P0001', 'FLOVE:NOT_FOUND', 'not for another couple');
select throws_ok(format($$select public.post_thread_message('checkin', %L, 'Hi')$$, :'open'::jsonb #>> '{cards,0,id}'), 'P0001', 'FLOVE:NOT_FOUND', 'nor its threads');
reset role;
select is(tests.events('checkin_done'), 2, 'each of us told once');
select is((select array_agg(body_key order by body_key) from public.notification_outbox where kind = 'checkin_done'), array['notif_checkin_done_body', 'notif_checkin_open_body'], 'the second push says it is open');
select is((select open_link from public.notification_outbox where kind = 'thread_message' limit 1), 'flove://open/checkin/' || :'cid' || '/' || (:'open'::jsonb #>> '{cards,0,id}'), 'a message opens its card');
select is((select count(*)::int from public.feed_events where payload::text ~ 'words|Deadlines|not_yet'), 0, 'no answer travels in the feed');
update public.checkins set week = '2020-W01', monday = '2019-12-30' where id = :'cid';
select tests.authenticate_as(:'a');
select isnt(public.start_or_get_checkin() ->> 'id', :'cid', 'a new week has a new one');
select is(public.extras_state() #>> '{last_checkin,id}', :'cid', 'and the last one stays in reach');

-- Date ideas -----------------------------------------------------------------------------------------------------------
select id as i1 from public.date_ideas where key = 'movie_in_sync' \gset
select id as i2 from public.date_ideas where key = 'sunrise_walk' \gset
select id as prem from public.date_ideas where key = 'same_recipe' \gset
select is((select count(*)::int from public.date_ideas), 120, 'all ideas are there');
select is((select count(*)::int from jsonb_array_elements(public.next_date_ideas(null, 200) -> 'ideas') i where (i ->> 'premium')::boolean), 0, 'a free couple gets the free ones');
select is((public.next_date_ideas() ->> 'locked')::int, 40, 'and knows how many more there are');
select throws_ok(format($$select public.vote_date_idea(%L, 'yes')$$, :'prem'), 'P0001', 'FLOVE:PREMIUM_REQUIRED', 'premium ones are refused');
select throws_ok($$select public.next_date_ideas('nope')$$, 'P0001', 'FLOVE:INVALID:filter', 'known filters only');
select is((select count(*)::int from jsonb_array_elements(public.next_date_ideas('free', 200) -> 'ideas') i where not i -> 'tags' ? 'free'), 0, 'a filter filters');
select is(public.vote_date_idea(:'i1', 'yes'), false, 'one yes is no match');
select is(public.vote_date_idea(:'i2', 'maybe'), false, 'a maybe never is');
select is((select count(*)::int from jsonb_array_elements(public.next_date_ideas(null, 200) -> 'ideas') i where i ->> 'id' in (:'i1', :'i2')), 0, 'what I voted on is gone');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.date_idea_votes), 0, 'RLS: the other''s votes are invisible, a yes too');
select is(public.vote_date_idea(:'i2', 'yes'), false, 'my yes to their maybe says nothing');
select is(public.vote_date_idea(:'i1', 'yes'), true, 'two yeses match');
select is(public.vote_date_idea(:'i1', 'yes'), true, 'told once');
select is((select jsonb_agg(m ->> 'key') from jsonb_array_elements(public.date_idea_matches()) m), '["movie_in_sync"]', 'only the match is shared');
reset role;
select is(tests.events('date_idea_match'), 1, 'one row for it');
select is((select count(*)::int from public.feed_events where payload::text like '%sunrise%'), 0, 'and none about the rest');

-- Cups -----------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.save_cup_result('{"time_together": 3}')$$, 'P0001', 'FLOVE:INVALID:scores', 'all seven ways');
select is(public.save_cup_result('{"time_together": 3, "kind_words": 5, "touch_or_voice": 3, "little_surprises": 3, "help_with_things": 0, "support_for_goals": 3, "play_and_laughter": 1}') #> '{mine,top3}',
  '["kind_words", "time_together", "touch_or_voice"]', 'the earlier way wins a tie');
select is(public.save_cup_result('{"time_together": 0, "kind_words": 2, "touch_or_voice": 0, "little_surprises": 0, "help_with_things": 0, "support_for_goals": 0, "play_and_laughter": 0}') #> '{mine,top3}',
  '["kind_words"]', 'nothing with zero');
select is(jsonb_array_length(public.cup_latest() -> 'earlier'), 1, 'my earlier one stays');
select tests.authenticate_as(:'b');
select is((public.cup_latest() -> 'partner', public.cup_latest() -> 'partner_done')::text, '(null,true)', 'theirs waits for mine');
select is((select count(*)::int from public.cup_results), 0, 'RLS: only my own snapshots');
select public.save_cup_result('{"time_together": 1, "kind_words": 1, "touch_or_voice": 1, "little_surprises": 1, "help_with_things": 1, "support_for_goals": 1, "play_and_laughter": 1}');
select is(public.cup_latest() #> '{partner,top3}', '["kind_words"]', 'then I see the latest, and only that');

-- The bucket list ------------------------------------------------------------------------------------------------------
select public.add_bucket_item('  See the northern lights ') as item \gset
select public.add_bucket_item('x', 'date_idea', 'movie_in_sync') as fromidea \gset
select is((select title from public.bucket_items where id = :'fromidea'), 'Movie night in sync', 'a match brings its own title');
select is(public.add_bucket_item('x', 'date_idea', 'movie_in_sync'), :'fromidea', 'once');
select throws_ok($$select public.add_bucket_item('x', 'date_idea', 'sunrise_walk')$$, 'P0001', 'FLOVE:NOT_FOUND', 'a vote that is no match stays mine');
select tests.authenticate_as(:'a');
select throws_ok(format($$select public.delete_bucket_item(%L)$$, :'item'), 'P0001', 'FLOVE:NOT_FOUND', 'only who added it can delete it');
select public.toggle_bucket_item(:'item', true);
select public.toggle_bucket_item(:'item', true);
select is((select done_by from public.bucket_items where id = :'item'), :'a', 'who ticked it is kept');
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.bucket_items), 0, 'RLS: not for others');
select throws_ok(format($$select public.toggle_bucket_item(%L, false)$$, :'item'), 'P0001', 'FLOVE:NOT_FOUND', 'nor to tick');
select tests.authenticate_as(:'b');
select lives_ok(format($$select public.delete_bucket_item(%L)$$, :'item'), 'mine goes');

select * from finish();
rollback;
