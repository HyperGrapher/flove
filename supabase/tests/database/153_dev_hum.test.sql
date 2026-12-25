-- M21D: the Test partner bot and "Hum it" (docs/plan/M04a-solo-testing.md).
begin;
select plan(11);
select tests.create_user('bot-hum@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
create function tests.put(p_path text) returns void language plpgsql security definer as $$
begin
  insert into storage.objects (bucket_id, name, owner_id, metadata)
  values ('couple-audio', p_path, auth.uid()::text, '{"mimetype": "audio/mp4", "size": 40000}');
end $$;
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select ok(not public.dev_partner_status() -> 'pending' ?| array['guess_hum', 'judge_guess'], 'nothing to guess or judge yet');
select is(public.dev_partner_act('guess_hum', '{}') ->> 'result', 'nothing_pending', 'which it says');

-- the bot hums: the app uploads the tune between the two calls
select public.dev_partner_act('hum_draft', '{"duration_ms": 5200, "peaks": [40, 100, 60]}') as d \gset
select ok(private.can_upload_hum(:'d'::jsonb ->> 'path'), 'the tester may upload the tune for the bot');
select tests.put(:'d'::jsonb ->> 'path');
select public.dev_partner_act('hum_send', jsonb_build_object('round_id', :'d'::jsonb ->> 'round_id'));
select is(public.round_list() #>> '{rounds,0,status}', 'sent', 'the round is there');
select is(public.round_list() #>> '{rounds,0,title}', null, 'without its title');
select is(public.guess_round((:'d'::jsonb ->> 'round_id')::uuid, 'Something else') ->> 'title', 'Ode to Joy', 'which comes with my guess');
select ok(public.dev_partner_status() -> 'pending' ? 'judge_guess', 'the bot is asked');
select public.dev_partner_act('judge_guess', '{}');
select is(public.round_list() #>> '{rounds,0,verdict}', 'close', 'and says so close');

-- I hum
select gen_random_uuid() as r \gset
select tests.put(public.create_round(:'r', 'Second Sunday', null, null, 6000, array[10, 100]::smallint[]));
select public.send_round(:'r');
select public.dev_partner_act('guess_hum', '{}');
select is((select status from public.guess_rounds where id = :'r'), 'guessed', 'a guess that I judge');
select public.judge_round(:'r', 'no');
select gen_random_uuid() as r2 \gset
select tests.put(public.create_round(:'r2', 'Second Sunday', null, null, 6000, array[10, 100]::smallint[]));
select public.send_round(:'r2');
select public.dev_partner_act('guess_hum_right', '{}');
select is((select verdict from public.guess_rounds where id = :'r2'), 'yes', 'and the exact title counts at once');
select is((select count(*)::int from public.guess_rounds), 3, 'three rounds in all');
select * from finish();
rollback;
