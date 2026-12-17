-- M04: invites, pairing, unpairing, onboarding progress, storage policies.
begin;
select plan(65);

select tests.create_user('a@example.test', 'Ada') as a \gset
select tests.create_user('b@example.test', 'Ben') as b \gset
select tests.create_user('c@example.test', 'Cem') as c \gset
select tests.create_user('d@example.test', 'Dil') as d \gset

-- Codes ---------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select (public.create_invite() ->> 'code') as code_a \gset
select matches(:'code_a'::text, '^[ABCDEFGHJKMNPQRSTUVWXYZ2-9]{6}$', 'code has 6 characters from the safe alphabet');
select is((select count(*)::int from public.pair_invites), 1, 'creator sees own invite');
select ok((select expires_at > now() + interval '23 hours' and expires_at <= now() + interval '24 hours'
           from public.pair_invites), 'expires in 24 hours');
select (public.create_invite() ->> 'code') as code_a2 \gset
select isnt(:'code_a2'::text, :'code_a'::text, 'a new invite replaces the old code');
select is((select count(*)::int from public.pair_invites where used_by is null), 1, 'only one open code per user');
select tests.clear_auth();

select is((select count(distinct private.generate_invite_code())::int from generate_series(1, 300)) > 290, true,
          'generated codes are not repeating');
select is((select bool_and(private.generate_invite_code() ~ '^[ABCDEFGHJKMNPQRSTUVWXYZ2-9]{6}$') from generate_series(1, 300)),
          true, 'every generated code matches the alphabet');

-- Anonymous callers are refused
select tests.authenticate_anon();
select throws_ok($$select public.create_invite()$$, '42501', null, 'anon cannot create invites');
select tests.clear_auth();

-- Preview ---------------------------------------------------------------------------------------
update public.profiles set avatar_path = :'a' || '/pic.webp', together_since = date '2024-02-14' where id = :'a';
select tests.authenticate_as(:'b');
select is((public.preview_invite(lower(substr(:'code_a2', 1, 3)) || ' ' || substr(:'code_a2', 4)) ->> 'display_name'), 'Ada',
          'preview ignores case and spaces and shows the inviter');
select is((public.preview_invite(:'code_a2') ->> 'avatar_path'), :'a' || '/pic.webp', 'preview returns the avatar path');
select is((public.preview_invite('ZZZZZZ') ->> 'error'), 'INVITE_INVALID', 'unknown code');
select tests.clear_auth();

select tests.authenticate_as(:'a');
select throws_ok(format($$select public.preview_invite(%L)$$, :'code_a2'), 'FLOVE:OWN_INVITE', 'own code is rejected');
select throws_ok(format($$select public.accept_invite(%L)$$, :'code_a2'), 'FLOVE:OWN_INVITE', 'own code cannot be accepted');
select tests.clear_auth();

-- Expiry --------------------------------------------------------------------------------------
update public.pair_invites set expires_at = now() - interval '1 minute' where code = :'code_a2';
select tests.authenticate_as(:'b');
select is((public.accept_invite(:'code_a2') ->> 'error'), 'INVITE_EXPIRED', 'expired code');
select is((public.preview_invite(:'code_a2') ->> 'error'), 'INVITE_EXPIRED', 'expired code in preview');
select tests.clear_auth();
update public.pair_invites set expires_at = now() + interval '1 hour' where code = :'code_a2';

-- Rate limit: 4 failures so far (invalid, expired x2 from b) -> 3, plus more until blocked --------
select is((select count(*)::int from private.invite_attempts where user_id = :'b'), 3, 'failed lookups are counted');
select tests.authenticate_as(:'b');
select lives_ok($$select public.preview_invite('AAAAAA')$$, 'attempt 4');
select lives_ok($$select public.preview_invite('AAAAAB')$$, 'attempt 5');
select lives_ok($$select public.preview_invite('AAAAAC')$$, 'attempt 6');
select lives_ok($$select public.preview_invite('AAAAAD')$$, 'attempt 7');
select lives_ok($$select public.preview_invite('AAAAAE')$$, 'attempt 8');
select lives_ok($$select public.preview_invite('AAAAAF')$$, 'attempt 9');
select lives_ok($$select public.preview_invite('AAAAAG')$$, 'attempt 10');
select throws_ok(format($$select public.accept_invite(%L)$$, :'code_a2'), 'FLOVE:TOO_MANY_ATTEMPTS',
                 'the 11th try is blocked, even with a valid code');
select tests.clear_auth();
-- the limit is per user and per hour
select is((select count(*)::int from private.invite_attempts where user_id = :'c'), 0, 'other users are not affected');
update private.invite_attempts set attempted_at = now() - interval '2 hours' where user_id = :'b';

-- Accept ---------------------------------------------------------------------------------------
update public.profiles set timezone = 'Europe/Berlin' where id = :'a';
update public.profiles set together_since = date '2023-01-01' where id = :'b';
select tests.authenticate_as(:'b');
select (public.accept_invite(:'code_a2') ->> 'couple_id') as cpl \gset
select isnt(:'cpl'::text, null::text, 'accept returns the couple id');
select is((select count(*)::int from public.couple_members where couple_id = :'cpl'::uuid and left_at is null), 2, 'two members');
select is((select timezone from public.couples where id = :'cpl'::uuid), 'Europe/Berlin', 'timezone comes from the inviter');
select is((select together_since from public.couples where id = :'cpl'::uuid), date '2024-02-14',
          'the inviter''s start date wins');
select is((select display_name from public.profiles where id = :'a'), 'Ada', 'joiner can now read the partner profile');
select is((select onboarding_step from public.profiles where id = :'b'), 4, 'onboarding is complete for the joiner');
select tests.clear_auth();
select is((select onboarding_step from public.profiles where id = :'a'), 4, 'and for the inviter');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl'::uuid and type = 'paired' and actor_id = :'b'),
          1, 'a paired event is emitted');

-- One time use, already paired
select tests.authenticate_as(:'c');
select is((public.accept_invite(:'code_a2') ->> 'error'), 'INVITE_USED', 'a used code is rejected for others');
select tests.clear_auth();
select tests.authenticate_as(:'b');
select throws_ok($$select public.create_invite()$$, 'FLOVE:ALREADY_PAIRED', 'a paired user cannot create codes');
select throws_ok($$select public.accept_invite('AAAAAA')$$, 'FLOVE:ALREADY_PAIRED', 'a paired user cannot accept codes');
select tests.clear_auth();

-- The joiner's date is used only when the inviter has none
select tests.authenticate_as(:'c');
select (public.create_invite() ->> 'code') as code_c \gset
select tests.clear_auth();
update public.profiles set together_since = date '2022-05-05' where id = :'d';
select tests.authenticate_as(:'d');
select public.accept_invite(:'code_c');
select tests.clear_auth();
select is((select together_since from public.couples where id = (select couple_id from public.couple_members where user_id = :'c')),
          date '2022-05-05', 'the joiner''s date fills in when the inviter has none');

-- Onboarding progress ------------------------------------------------------------------------------
select tests.create_user('e@example.test', 'Eli') as e \gset
select tests.authenticate_as(:'e');
select is(public.set_onboarding_step(2), 2, 'step is saved');
select is(public.set_onboarding_step(1), 2, 'going back does not lower it');
select throws_ok($$select public.set_onboarding_step(5)$$, 'FLOVE:INVALID:step', 'step above 4 is invalid');
select throws_ok($$select public.set_onboarding_step(-1)$$, 'FLOVE:INVALID:step', 'negative step is invalid');
select lives_ok($$select public.set_together_since(date '2024-06-01')$$, 'start date is saved');
select throws_ok($$select public.set_together_since(current_date + 30)$$, 'FLOVE:INVALID:day', 'a future date is invalid');
select is((select together_since from public.profiles where id = :'e'), date '2024-06-01', 'start date is on the profile');
select tests.clear_auth();

-- Storage policies --------------------------------------------------------------------------------
select tests.create_user('f@example.test', 'Fay') as f \gset
select tests.authenticate_as(:'a');
select lives_ok(format($$insert into storage.objects (bucket_id, name) values ('avatars', %L)$$, :'a' || '/one.webp'),
                'owner uploads into own avatar folder');
select throws_ok(format($$insert into storage.objects (bucket_id, name) values ('avatars', %L)$$, :'b' || '/evil.webp'),
                 '42501', null, 'cannot upload into somebody else''s folder');
select lives_ok(format($$insert into storage.objects (bucket_id, name) values ('avatars', %L)$$, :'a' || '/two.webp'), 'second file');
with u as (update storage.objects set metadata = '{}'::jsonb where name = :'a' || '/two.webp' returning 1)
select is((select count(*)::int from u), 1, 'owner may update own file');
with u as (update storage.objects set metadata = '{}'::jsonb where name = :'a' || '/one.webp' returning 1)
select is((select count(*)::int from u), 1, 'first file updatable too');
select lives_ok(format($$insert into storage.objects (bucket_id, name) values ('couple-media', %L)$$, :'cpl' || '/x.webp'),
                'couple member writes into the couple folder');
select throws_ok(format($$insert into storage.objects (bucket_id, name) values ('couple-media', %L)$$, gen_random_uuid() || '/x.webp'),
                 '42501', null, 'cannot write into another couple''s folder');
select tests.clear_auth();

select tests.authenticate_as(:'b');
select is((select count(*)::int from storage.objects where name = :'a' || '/two.webp'), 1, 'partner reads the avatar');
select is((select count(*)::int from storage.objects where name = :'cpl' || '/x.webp'), 1, 'partner reads couple media');
select tests.clear_auth();

select tests.authenticate_as(:'e');
select is((select count(*)::int from storage.objects where name = :'a' || '/two.webp'), 0, 'a stranger cannot read the avatar');
select is((select count(*)::int from storage.objects where name = :'cpl' || '/x.webp'), 0, 'a stranger cannot read couple media');
select tests.clear_auth();

select tests.authenticate_as(:'f');
select public.create_invite();
select lives_ok(format($$insert into storage.objects (bucket_id, name) values ('avatars', %L)$$, :'f' || '/f.webp'), 'f uploads');
select tests.clear_auth();
select tests.authenticate_as(:'e');
select is((select count(*)::int from storage.objects where name = :'f' || '/f.webp'), 1,
          'while an invite is open, a joiner can see the inviter''s avatar');
select tests.clear_auth();
update public.pair_invites set expires_at = now() - interval '1 minute' where created_by = :'f';
select tests.authenticate_as(:'e');
select is((select count(*)::int from storage.objects where name = :'f' || '/f.webp'), 0, 'not once the invite has expired');
select tests.clear_auth();

-- Unpair ---------------------------------------------------------------------------------------------
select tests.authenticate_as(:'e');
select throws_ok($$select public.unpair()$$, 'FLOVE:NOT_PAIRED', 'cannot unpair when not paired');
select tests.clear_auth();
select tests.authenticate_as(:'b');
select lives_ok($$select public.unpair()$$, 'a member can unpair');
select is((select count(*)::int from public.profiles), 1, 'the partner profile is hidden afterwards');
select is((select count(*)::int from public.couples where status = 'active'), 0, 'no active couple is visible');
select lives_ok($$select public.create_invite()$$, 'and a new pairing can start');
select tests.clear_auth();
select is((select status from public.couples where id = :'cpl'::uuid), 'ended', 'couple is ended');
select is((select count(*)::int from public.couple_members where couple_id = :'cpl'::uuid and left_at is null), 0,
          'both members have left');

select * from finish();
rollback;
