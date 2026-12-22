-- M14: the seeded decks (content/games/, compiled by tools/content/games.py) reached the database complete and valid.
begin;
select plan(8);
select is((select array_agg(d.key order by t.sort, d.sort) from public.game_decks d join public.game_types t on t.key = d.type_key),
  array['little-things', 'inner-weather', 'tiny-debates', 'wyr-us', 'sweet-and-silly', 'us-in-the-wild', 'warm-up-to-real', 'after-midnight'],
  'two decks for each of the four types');
select is((select array_agg(key order by sort) from public.game_types where active), array['know_me', 'this_or_that', 'most_likely', 'deep_talk'], 'the other three types wait for M15');
select is((select count(*)::int from public.game_decks d join public.game_types t on t.key = d.type_key where (d.sort = 1) = d.premium), 0, 'the first deck of a type is free, the second premium');
select is((select count(*)::int from public.game_prompts p left join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where coalesce(v.body ->> 'self', '') = ''), 0, 'every prompt has its text');
select is((select count(*)::int from public.game_prompts p join public.game_decks d on d.id = p.deck_id join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where d.type_key = 'know_me' and (not p.guess_safe or coalesce(v.body ->> 'guess', '') = '')), 0, 'every Know Me prompt has a safe guess');
select is((select count(*)::int from public.game_prompts p join public.game_decks d on d.id = p.deck_id join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where p.kind = 'choice' and (jsonb_array_length(v.body -> 'options') < 2 or (d.type_key = 'this_or_that' and jsonb_array_length(v.body -> 'options') <> 2)
             or exists (select 1 from jsonb_array_elements(v.body -> 'options') o where coalesce(o ->> 'label', '') = '' or o ->> 'key' !~ '^[a-z0-9_]+$'))), 0, 'every choice has valid options with labels');
select is((select count(*)::int from public.game_prompts p where p.origin <> 'seed' or p.seed_hash is null), 0, 'seeded prompts know their hash');
select is((select min(n)::int from (select count(*) as n from public.game_prompts p join public.game_decks d on d.id = p.deck_id where p.depth = 1 and not d.premium group by d.id) s) >= 4, true, 'every free deck can be played at Light');
select * from finish();
rollback;
