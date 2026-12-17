-- Review 2026-12-17, part B: smaller backend fixes.
--   L1  duplicate index, L2 housekeeping of invites, L3 a racing pairing answers ALREADY_PAIRED,
--   L4  honest comment on set_together_since, M10 one call for my couple, M11 feed paging by (created_at, id).

-- L1: the unique (set_id, question_id, user_id) index already serves lookups by (set_id, question_id).
drop index if exists public.answers_set_question_idx;

-- L2 + L1 of create_invite: old attempts and finished invites are pruned whenever somebody makes a code.
create or replace function public.create_invite() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_code text;
  v_expires timestamptz;
begin
  if private.my_couple_id() is not null then
    raise exception 'FLOVE:ALREADY_PAIRED';
  end if;
  delete from private.invite_attempts where attempted_at < now() - interval '1 day';
  delete from public.pair_invites
    where (used_at is not null and used_at < now() - interval '1 day') or expires_at < now() - interval '1 day';
  delete from public.pair_invites where created_by = v_me and used_by is null;
  loop
    v_code := private.generate_invite_code();
    begin
      insert into public.pair_invites (code, created_by) values (v_code, v_me) returning expires_at into v_expires;
      exit;
    exception when unique_violation then
      -- a collision with an existing code: draw again
    end;
  end loop;
  return jsonb_build_object('code', v_code, 'expires_at', v_expires);
end
$$;

-- L3: two pairings racing for the same person hit the one-active-couple index; the loser gets a FLOVE code.
create or replace function public.accept_invite(code text) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_error text;
  v_code text;
  v_creator uuid;
  v_inviter public.profiles;
  v_mine public.profiles;
  v_couple uuid;
begin
  if private.my_couple_id() is not null then
    raise exception 'FLOVE:ALREADY_PAIRED';
  end if;
  select o_error, o_code, o_creator into v_error, v_code, v_creator from private.check_invite(code, v_me);
  if v_error is not null then
    return jsonb_build_object('error', v_error);
  end if;

  select * into v_inviter from public.profiles where id = v_creator;
  select * into v_mine from public.profiles where id = v_me;

  begin
    insert into public.couples (timezone, together_since)
    values (v_inviter.timezone, coalesce(v_inviter.together_since, v_mine.together_since))
    returning id into v_couple;
    insert into public.couple_members (couple_id, user_id) values (v_couple, v_inviter.id), (v_couple, v_me);
  exception when unique_violation then
    raise exception 'FLOVE:ALREADY_PAIRED';
  end;

  update public.pair_invites set used_by = v_me, used_at = now() where pair_invites.code = v_code;
  -- Neither of us needs another open code now.
  delete from public.pair_invites where created_by in (v_inviter.id, v_me) and used_by is null;
  -- Pairing completes onboarding for both (the inviter may still be on the last step).
  update public.profiles set onboarding_step = greatest(onboarding_step, 4) where id in (v_inviter.id, v_me);

  perform private.emit(v_couple, v_me, 'paired', 'couple', v_couple);
  return jsonb_build_object('couple_id', v_couple);
end
$$;

-- L4: either partner may change the shared date; clearing never erases a date that is already set.
create or replace function public.set_together_since(day date) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  if day is not null and (day > current_date + 1 or day < date '1900-01-01') then
    raise exception 'FLOVE:INVALID:day';
  end if;
  update public.profiles set together_since = day where id = v_me;
  update public.couples set together_since = day
  where id = private.my_couple_id() and (together_since is null or day is not null);
end
$$;

-- M10: my couple and my partner's profile in one call (the app used to need four).
create function public.get_my_couple() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
begin
  if v_couple is null then
    return null;
  end if;
  v_partner := private.partner_id(v_couple);
  return jsonb_build_object(
    'couple', (select to_jsonb(c) - 'created_at' - 'ended_at' from public.couples c where c.id = v_couple),
    'partner_id', v_partner,
    'partner', (select to_jsonb(p) - 'created_at' - 'updated_at' from public.profiles p where p.id = v_partner)
  );
end
$$;
revoke execute on function public.get_my_couple() from public, anon;
grant execute on function public.get_my_couple() to authenticated;

-- M11: the feed is paged by (created_at, id), so events of one transaction (same created_at) are never dropped or
-- repeated, and the full microsecond timestamp is kept. Security invoker: the feed_events policy still decides.
create function public.feed_page(before_ts timestamptz default null, before_id uuid default null,
                                 page_size int default 50)
returns setof public.feed_events
language sql stable security invoker set search_path = ''
as $$
  select e.*
  from public.feed_events e
  where e.couple_id = (select private.my_couple_id())
    and (before_ts is null
         or e.created_at < before_ts
         or (e.created_at = before_ts and before_id is not null and e.id < before_id))
  order by e.created_at desc, e.id desc
  limit least(greatest(coalesce(page_size, 50), 1), 100)
$$;
revoke execute on function public.feed_page(timestamptz, uuid, int) from public, anon;
grant execute on function public.feed_page(timestamptz, uuid, int) to authenticated;
