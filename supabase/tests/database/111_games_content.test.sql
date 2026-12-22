-- M14, M15: the seeded decks (content/games/, compiled by tools/content/games.py) reached the database complete and valid.
begin;
select plan(12);
select is((select array_agg(d.key order by t.sort, d.sort) from public.game_decks d join public.game_types t on t.key = d.type_key),
  array['little-things', 'inner-weather', 'tiny-debates', 'wyr-us', 'sweet-and-silly', 'us-in-the-wild', 'warm-up-to-real', 'after-midnight',
        'map-future', 'what-we-value', 'closer-with-care', 'little-adventures', 'how-are-we-doing', 'repair-kit'],
  'two decks for each of the seven types');
select is((select array_agg(key order by sort) from public.game_types where active), array['know_me', 'this_or_that', 'most_likely', 'deep_talk', 'same_page', 'wish_list', 'grow_together'], 'all seven types are live');
select is((select count(*)::int from public.game_decks d join public.game_types t on t.key = d.type_key where (d.sort = 1) = d.premium), 0, 'the first deck of a type is free, the second premium');
select is((select count(*)::int from public.game_prompts p left join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where coalesce(v.body ->> 'self', '') = ''), 0, 'every prompt has its text');
select is((select count(*)::int from public.game_prompts p join public.game_decks d on d.id = p.deck_id join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where d.type_key = 'know_me' and (not p.guess_safe or coalesce(v.body ->> 'guess', '') = '')), 0, 'every Know Me prompt has a safe guess');
select is((select count(*)::int from public.game_prompts p join public.game_decks d on d.id = p.deck_id join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where p.kind = 'choice' and (jsonb_array_length(v.body -> 'options') < 2 or (d.type_key = 'this_or_that' and jsonb_array_length(v.body -> 'options') <> 2)
             or exists (select 1 from jsonb_array_elements(v.body -> 'options') o where coalesce(o ->> 'label', '') = '' or o ->> 'key' !~ '^[a-z0-9_]+$'))), 0, 'every choice has valid options with labels');
select is((select count(*)::int from public.game_prompts p where p.origin <> 'seed' or p.seed_hash is null), 0, 'seeded prompts know their hash');
select is((select min(n)::int from (select count(*) as n from public.game_prompts p join public.game_decks d on d.id = p.deck_id where p.depth = 1 and not d.premium and d.type_key in ('know_me', 'this_or_that', 'most_likely', 'deep_talk') group by d.id) s) >= 4, true, 'every free deck of the four lighter types can be played at Light');
select is((select count(*)::int from public.game_prompts p join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where (p.kind = 'rank' and jsonb_array_length(v.body -> 'options') not between 5 and 6)
             or (p.kind = 'rank' and exists (select 1 from jsonb_array_elements(v.body -> 'options') o where o ->> 'icon' is null))), 0, 'a rank offers five or six options, each with its icon');
select is((select count(*)::int from public.game_prompts p join public.game_decks d on d.id = p.deck_id join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where d.type_key = 'same_page' and p.kind = 'scale' and (v.body ->> 'low' is null or v.body ->> 'high' is null)), 0, 'every Same Page slider has two ends');
select is((select count(*)::int from public.game_prompts p join public.game_prompt_revisions v on v.prompt_id = p.id and v.rev = p.rev
           where p.kind in ('consent', 'area_rating') and v.body ->> 'icon' is null), 0, 'every wish and check-up area has its icon');
select is((select array_agg(d.key) from public.game_decks d where d.flow = 'checkup'), array['how-are-we-doing'], 'one check-up deck');
select * from finish();
rollback;
