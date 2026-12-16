-- M03: every way of signing up ends with a usable profile row.
begin;
select plan(8);

-- Google sign-in: metadata carries full_name (and often name); locale is not provided.
insert into auth.users (id, aud, role, email, raw_app_meta_data, raw_user_meta_data, created_at, updated_at)
values ('00000000-0000-0000-0000-0000000000a1', 'authenticated', 'authenticated', 'g1@example.test',
        '{"provider":"google"}'::jsonb, '{"full_name":"Grace Hopper","picture":"https://example.test/p.png"}'::jsonb, now(), now()),
       ('00000000-0000-0000-0000-0000000000a2', 'authenticated', 'authenticated', 'g2@example.test',
        '{"provider":"google"}'::jsonb, '{"name":"Alan Turing","full_name":"Alan M. Turing"}'::jsonb, now(), now()),
       -- email sign-up through the app: no metadata at all
       ('00000000-0000-0000-0000-0000000000a3', 'authenticated', 'authenticated', 'Plain.User@example.test',
        '{"provider":"email"}'::jsonb, '{}'::jsonb, now(), now()),
       -- whitespace-only name falls back to the email local part
       ('00000000-0000-0000-0000-0000000000a4', 'authenticated', 'authenticated', 'blank@example.test',
        '{"provider":"email"}'::jsonb, '{"name":"   "}'::jsonb, now(), now()),
       -- no email at all: the last resort
       ('00000000-0000-0000-0000-0000000000a5', 'authenticated', 'authenticated', null,
        '{"provider":"email"}'::jsonb, '{}'::jsonb, now(), now()),
       -- a very long Google name is cut to 40 characters
       ('00000000-0000-0000-0000-0000000000a6', 'authenticated', 'authenticated', 'long@example.test',
        '{"provider":"google"}'::jsonb, jsonb_build_object('full_name', repeat('x', 80)), now(), now()),
       -- locale from sign-up metadata is kept when supported, ignored otherwise
       ('00000000-0000-0000-0000-0000000000a7', 'authenticated', 'authenticated', 'de@example.test',
        '{"provider":"email"}'::jsonb, '{"locale":"de"}'::jsonb, now(), now()),
       ('00000000-0000-0000-0000-0000000000a8', 'authenticated', 'authenticated', 'fr@example.test',
        '{"provider":"email"}'::jsonb, '{"locale":"fr"}'::jsonb, now(), now());

select is((select display_name from public.profiles where id = '00000000-0000-0000-0000-0000000000a1'),
          'Grace Hopper', 'google: name comes from full_name');
select is((select display_name from public.profiles where id = '00000000-0000-0000-0000-0000000000a2'),
          'Alan Turing', 'google: name wins over full_name');
select is((select display_name from public.profiles where id = '00000000-0000-0000-0000-0000000000a3'),
          'Plain.User', 'email sign-up: display name is the email local part');
select is((select display_name from public.profiles where id = '00000000-0000-0000-0000-0000000000a4'),
          'blank', 'blank name falls back to the email local part');
select is((select display_name from public.profiles where id = '00000000-0000-0000-0000-0000000000a5'),
          'Friend', 'no name and no email falls back to Friend');
select is((select length(display_name) from public.profiles where id = '00000000-0000-0000-0000-0000000000a6'),
          40, 'long names are cut to 40 characters');
select is((select locale from public.profiles where id = '00000000-0000-0000-0000-0000000000a7'),
          'de', 'supported locale from metadata is kept');
select is((select locale from public.profiles where id = '00000000-0000-0000-0000-0000000000a8'),
          'en', 'unsupported locale falls back to en');

select * from finish();
rollback;
