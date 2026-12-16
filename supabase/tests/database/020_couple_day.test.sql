begin;
select plan(8);

select tests.create_user('a@example.test') as a \gset
select tests.create_user('b@example.test') as b \gset
-- Berlin is UTC+1 in winter; the day starts at 02:00 local (120 minutes).
select tests.make_couple(:'a', :'b', 'Europe/Berlin', 120) as berlin \gset
select tests.make_couple(tests.create_user('c@example.test'), tests.create_user('d@example.test'), 'UTC', 0) as utc \gset

select is(private.couple_day_at(:'berlin', '2026-12-16 00:30:00+00'), date '2026-12-15', '01:30 Berlin still belongs to the previous couple day');
select is(private.couple_day_at(:'berlin', '2026-12-16 01:30:00+00'), date '2026-12-16', '02:30 Berlin starts the new couple day');
select is(private.couple_day_at(:'berlin', '2026-12-16 22:59:00+00'), date '2026-12-16', '23:59 Berlin is still the same day');
select is(private.couple_day_at(:'utc', '2026-12-16 23:59:00+00'), date '2026-12-16', 'UTC couple, day_start 0');
select is(private.couple_next_day_start_at(:'berlin', '2026-12-16 12:00:00+00'), timestamptz '2026-12-17 01:00:00+00', 'next day starts 02:00 Berlin = 01:00 UTC');
select is(private.couple_next_day_start_at(:'utc', '2026-12-16 12:00:00+00'), timestamptz '2026-12-17 00:00:00+00', 'next day for UTC couple');
-- Summer time shifts the offset
select is(private.couple_next_day_start_at(:'berlin', '2026-07-16 12:00:00+00'), timestamptz '2026-07-17 00:00:00+00', 'DST: 02:00 Berlin summer = 00:00 UTC');

select tests.authenticate_as(:'a');
select ok((select public.couple_today(:'berlin')) is not null, 'members can call couple_today');
select tests.clear_auth();

select * from finish();
rollback;
