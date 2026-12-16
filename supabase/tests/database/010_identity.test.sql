begin;
select plan(19);

select tests.create_user('a@example.test', 'Ada') as a \gset
select tests.create_user('b@example.test') as b \gset
select tests.create_user('c@example.test', 'Cem') as c \gset

-- profile trigger
select is((select display_name from public.profiles where id = :'a'), 'Ada', 'profile takes the name from metadata');
select is((select display_name from public.profiles where id = :'b'), 'b', 'profile falls back to the email local part');
select is((select locale from public.profiles where id = :'a'), 'en', 'locale defaults to en');
select is((select timezone from public.profiles where id = :'a'), 'UTC', 'timezone defaults to UTC');

select tests.make_couple(:'a', :'b', 'Europe/Berlin', 120) as cpl \gset

-- own row and partner row
select tests.authenticate_as(:'a');
select is((select count(*)::int from public.profiles), 2, 'a sees own and partner profile');
select is((select private.my_couple_id()), :'cpl'::uuid, 'my_couple_id');
select is((select private.partner_id(:'cpl')), :'b'::uuid, 'partner_id');
select ok((select private.is_member(:'cpl')), 'is_member true for a member');
select is((select count(*)::int from public.couples), 1, 'member sees the couple');
select is((select count(*)::int from public.couple_members), 2, 'member sees both memberships');
select tests.clear_auth();

-- a stranger sees only self
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.profiles), 1, 'c sees only own profile');
select is((select count(*)::int from public.couples), 0, 'c sees no couples');
select ok(not (select private.is_member(:'cpl')), 'is_member false for a stranger');
select throws_ok($$select public.couple_today('00000000-0000-0000-0000-000000000000')$$, 'FLOVE:NOT_MEMBER', 'couple_today refuses non-members');

-- is_tester cannot be updated, other columns can
select throws_ok($$update public.profiles set is_tester = true where id = auth.uid()$$, '42501', null, 'is_tester is not updatable');
select lives_ok($$update public.profiles set display_name = 'Cem K' where id = auth.uid()$$, 'own display name is updatable');
with u as (update public.profiles set display_name = 'Hack' where id = (select private.partner_id(private.my_couple_id())) returning 1)
select is((select count(*)::int from u), 0, 'cannot update someone else');
select tests.clear_auth();

-- ended couple becomes invisible
update public.couples set status = 'ended' where id = :'cpl';
select tests.authenticate_as(:'a');
select is((select count(*)::int from public.profiles), 1, 'after the couple ended the partner profile is hidden');
select tests.clear_auth();

-- one active couple per user
select throws_ok(format($$insert into public.couple_members (couple_id, user_id) values (%L, %L)$$,
  (select id from public.couples limit 1), :'a'), '23505', null, 'duplicate membership rejected');

select * from finish();
rollback;
