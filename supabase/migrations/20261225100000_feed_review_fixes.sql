-- Review M08 (2026-12-18): H3 and M1.

-- H3: the set (with my answered flags) that holds one daily item, so a phone without it cached can open the Reveal
-- screen. Only items of my own couple; anything else is NOT_FOUND.
create function public.get_daily_set_of_item(p_item uuid) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_set uuid;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  select i.set_id into v_set
  from public.daily_set_items i
  join public.daily_sets s on s.id = i.set_id
  where i.id = p_item and s.couple_id = v_couple;
  if v_set is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  return private.daily_set_json(v_set, v_me);
end
$$;
revoke execute on function public.get_daily_set_of_item(uuid) from public, anon;
grant execute on function public.get_daily_set_of_item(uuid) to authenticated;

-- M1: reading a question thread also reads the feed rows about that question (the partner's answer and messages), so
-- the feed and its badge agree with the Reveal screen on every phone of this account.
create or replace function public.mark_read(subject_type text, subject_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
begin
  if not private.can_read_thread(subject_type, subject_id) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  insert into public.reads (user_id, subject_type, subject_id, last_read_at)
  values (v_me, mark_read.subject_type, mark_read.subject_id, now())
  on conflict on constraint reads_pkey do update set last_read_at = now();

  insert into public.feed_reads (user_id, event_id)
  select v_me, e.id
  from public.feed_events e
  where e.couple_id = v_couple
    and e.subject_type = mark_read.subject_type
    and e.subject_id = mark_read.subject_id
    and e.type in ('question_answered', 'thread_message')
  on conflict do nothing;
end
$$;
