-- M21B: whose Spotify can start a chosen song (docs/design/14-music.md 5.6).
begin;
select plan(16);
select tests.create_user('ability-a@example.test', 'Ada') as a \gset
select tests.create_user('ability-b@example.test', 'Ben') as b \gset
select tests.create_user('ability-c@example.test', 'Cem') as c \gset
select tests.create_user('bot-ability@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
select tests.make_couple(:'a', :'b') as cpl \gset
create function tests.abilities() returns int language sql security definer as $$ select count(*)::int from public.music_people $$;
grant execute on all functions in schema tests to anon, authenticated;

select tests.authenticate_as(:'c');
select throws_ok('select public.set_music_ability(true)', 'FLOVE:NOT_PAIRED', 'there is nobody to tell without a partner');
select tests.authenticate_as(:'a');
select public.set_music_ability(true);
select public.set_music_ability(false);
select is((select can_play from public.music_people where user_id = :'a'), false, 'the newest answer counts');
select public.set_music_ability(true);
select throws_ok(format('insert into public.music_people (user_id, can_play) values (%L, true)', :'a'), '42501', null, 'only through the function');
select throws_ok('update public.music_people set can_play = false', '42501', null, 'also a change');
select is(public.export_my_data()::text ~ 'my_spotify_can_start_songs', true, 'the export names it');
select tests.authenticate_as(:'b');
select is((select can_play from public.music_people where user_id = :'a'), true, 'my partner sees it');
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.music_people), 0, 'a stranger does not');
select tests.authenticate_anon();
select throws_ok('select * from public.music_people', '42501', null, 'nor somebody signed out');
select throws_ok('select public.set_music_ability(true)', '42501', null, 'who cannot write it either');

select tests.authenticate_as(:'a');
select public.set_music_ability(null);
select is(tests.abilities(), 0, 'disconnecting forgets it');
select public.set_music_ability(true);
select tests.authenticate_as(:'b');
select public.set_music_ability(false);
select is(tests.abilities(), 2, 'one row each');
select public.unpair();
select is(tests.abilities(), 0, 'unpairing forgets both');

-- The Test partner
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select public.dev_partner_act('toggle_can_play', '{}');
select is((select can_play from public.music_people), true, 'the first tap: it can');
select ok(not public.dev_partner_status() -> 'pending' ? 'toggle_can_play', '"Do everything" leaves it alone');
select public.dev_partner_act('toggle_can_play', '{}');
select is((select can_play from public.music_people), false, 'the next: it cannot');
select is(public.dev_partner_act('share_song', '{}') ->> 'result', 'ok', 'the earlier actions still work');
select * from finish();
rollback;
