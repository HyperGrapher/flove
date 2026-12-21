-- M12 review fixes (docs/reviews/review-M12-2026-12-21.md): the free limit counts the letters the partner has not
-- opened (D-157), in this couple only (L10); a draft's photo can be removed (M1) and must be the caller's own and
-- unused (M7); a sender deletes a draft (M8). Supabase blocks DELETE on storage.objects from SQL, so the app deletes the
-- photo object through the Storage API: delete_letter_draft returns the path for it.
begin;
select plan(24);

select tests.create_user('lr-a@example.test', 'Ada') as a \gset
select tests.create_user('lr-b@example.test', 'Ben') as b \gset
select tests.create_user('lr-c@example.test', 'Cem') as c \gset
select tests.create_user('lr-d@example.test', 'Dora') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset
update public.profiles set timezone = 'UTC' where id in (:'a', :'b', :'c', :'d');

-- D-157: three letters the partner has not opened is the free limit, "any time" letters included -------------------
select tests.authenticate_as(:'a');
select public.create_letter_draft('anytime', 'One', 'First.') as n1 \gset
select public.create_letter_draft('anytime', 'Two', 'Second.') as n2 \gset
select public.create_letter_draft('anytime', 'Three', 'Third.') as n3 \gset
select public.create_letter_draft('anytime', 'Four', 'Fourth.') as n4 \gset
select public.create_letter_draft('date', 'Dated', 'Later.', now() + interval '1 day') as d1 \gset
select public.create_letter_draft('date', 'Dated two', 'Even later.', now() + interval '2 days') as d2 \gset
select is(public.seal_letter(:'n1') ->> 'status', 'delivered', 'the first any-time letter is delivered');
select is(public.seal_letter(:'n2') ->> 'status', 'delivered', 'the second any-time letter is delivered');
select is(public.seal_letter(:'n3') ->> 'status', 'delivered', 'the third any-time letter is delivered');
select throws_ok(format('select public.seal_letter(%L::uuid)', :'n4'), 'P0001', 'FLOVE:LIMIT_REACHED:sealed_letters',
  'a fourth any-time letter is refused while three are unopened');
select throws_ok(format('select public.seal_letter(%L::uuid)', :'d1'), 'P0001', 'FLOVE:LIMIT_REACHED:sealed_letters',
  'a fourth date letter is refused too');
select is((select status from public.letters where id = :'n4'), 'draft', 'the refused letter stays a draft');
select tests.authenticate_as(:'b');
select is(public.open_letter(:'n1') ->> 'status', 'opened', 'Ben opens the first letter');
select tests.authenticate_as(:'a');
select is(public.seal_letter(:'n4') ->> 'status', 'delivered', 'a slot is free once the partner opened a letter');
select throws_ok(format('select public.seal_letter(%L::uuid)', :'d1'), 'P0001', 'FLOVE:LIMIT_REACHED:sealed_letters',
  'the slot is used again');

-- L10: a letter Ada sealed in another couple does not count here ----------------------------------------------------
select tests.authenticate_as(:'b');
select is(public.open_letter(:'n2') ->> 'status', 'opened', 'Ben opens the second letter');
select tests.clear_auth();
insert into public.letters (couple_id, from_user, to_user, title, occasion, trigger_kind, status, sealed_at, delivered_at)
  values (:'other', :'a', :'b', 'From an earlier couple', 'anytime', 'anytime', 'delivered', now(), now());
select tests.authenticate_as(:'a');
select is(public.seal_letter(:'d1') ->> 'status', 'sealed', 'the letter of an earlier couple does not hold a slot');
select throws_ok(format('select public.seal_letter(%L::uuid)', :'d2'), 'P0001', 'FLOVE:LIMIT_REACHED:sealed_letters',
  'three unopened letters of this couple are still the limit');
select tests.clear_auth();

-- Photos (premium): M7 the object is the caller's own and unused, M1 a draft's photo can be removed ----------------
update public.couples set premium_source = 'test' where id = :'cpl';
insert into storage.objects (bucket_id, name, owner) values ('couple-media', :'cpl' || '/letters/ada-1.webp', :'a'::uuid);
insert into storage.objects (bucket_id, name, owner) values ('couple-media', :'cpl' || '/letters/ada-2.webp', :'a'::uuid);
insert into storage.objects (bucket_id, name, owner) values ('couple-media', :'cpl' || '/letters/ben-1.webp', :'b'::uuid);
select tests.authenticate_as(:'a');
select public.create_letter_draft('anytime', 'With photo', 'Look.') as p1 \gset
select public.create_letter_draft('anytime', 'Second photo', 'Look again.') as p2 \gset
select throws_ok(format('select public.update_letter_draft(%L::uuid, %L, %L, null, %L)', :'p1', 'With photo', 'Look.',
  :'cpl' || '/letters/ben-1.webp'), 'P0001', 'FLOVE:INVALID:photo', 'M7: a photo object the partner uploaded is refused');
select public.update_letter_draft(:'p1', 'With photo', 'Look.', null, :'cpl' || '/letters/ada-1.webp');
select is((select photo_path from public.letter_bodies where letter_id = :'p1'), :'cpl' || '/letters/ada-1.webp',
  'the caller''s own photo is accepted');
select throws_ok(format('select public.update_letter_draft(%L::uuid, %L, %L, null, %L)', :'p2', 'Second photo', 'Look again.',
  :'cpl' || '/letters/ada-1.webp'), 'P0001', 'FLOVE:INVALID:photo', 'M7: a photo another letter already uses is refused');
select public.update_letter_draft(:'p1', 'With photo', 'Look, edited.');
select is((select photo_path from public.letter_bodies where letter_id = :'p1'), :'cpl' || '/letters/ada-1.webp',
  'an update without a photo keeps the photo');
select public.update_letter_draft(:'p1', 'With photo', 'Look.', null, :'cpl' || '/letters/ada-2.webp');
select is((select photo_path from public.letter_bodies where letter_id = :'p1'), :'cpl' || '/letters/ada-2.webp',
  'a new photo replaces the old one');
select public.update_letter_draft(:'p1', 'With photo', 'Look.', null, null, true);
select is((select photo_path from public.letter_bodies where letter_id = :'p1'), null, 'M1: p_clear_photo removes the photo');

-- M8: the sender deletes a draft, nobody else, nothing sealed -----------------------------------------------------------
select public.update_letter_draft(:'p1', 'With photo', 'Look.', null, :'cpl' || '/letters/ada-1.webp');
select tests.authenticate_as(:'b');
select throws_ok(format('select public.delete_letter_draft(%L::uuid)', :'p1'), 'P0001', 'FLOVE:NOT_FOUND',
  'the partner cannot delete a draft');
select tests.authenticate_as(:'a');
select is(public.delete_letter_draft(:'p1'), :'cpl' || '/letters/ada-1.webp', 'the sender deletes the draft and gets the photo path');
select is((select count(*)::int from public.letters where id = :'p1'), 0, 'the draft is gone');
select is((select count(*)::int from public.letter_bodies where letter_id = :'p1'), 0, 'its body is gone');
select throws_ok(format('select public.delete_letter_draft(%L::uuid)', :'n4'), 'P0001', 'FLOVE:CONFLICT',
  'a delivered letter cannot be deleted');
select tests.authenticate_as(:'c');
select throws_ok(format('select public.delete_letter_draft(%L::uuid)', :'p2'), 'P0001', 'FLOVE:NOT_FOUND',
  'a member of another couple cannot delete it');

select * from finish();
rollback;
