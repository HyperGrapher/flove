-- M08: partner feed read marks (docs/design/05-feed.md §5, docs/plan/M08-feed.md).
-- Reads are per user: opening a row on one phone marks it read there only. Both functions only ever write
-- rows for the caller and only for events of the caller's couple.

create function public.mark_feed_read(p_ids uuid[]) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_count integer;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  if p_ids is null or cardinality(p_ids) = 0 then
    return 0;
  end if;
  if cardinality(p_ids) > 500 then
    raise exception 'FLOVE:TOO_MANY';
  end if;
  insert into public.feed_reads (user_id, event_id)
  select v_me, e.id
  from public.feed_events e
  where e.id = any (p_ids) and e.couple_id = v_couple
  on conflict do nothing;
  get diagnostics v_count = row_count;
  return v_count;
end;
$$;

create function public.mark_all_feed_read() returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_count integer;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  insert into public.feed_reads (user_id, event_id)
  select v_me, e.id
  from public.feed_events e
  where e.couple_id = v_couple
    and not exists (select 1 from public.feed_reads r where r.user_id = v_me and r.event_id = e.id)
  on conflict do nothing;
  get diagnostics v_count = row_count;
  return v_count;
end;
$$;

revoke execute on function public.mark_feed_read(uuid[]), public.mark_all_feed_read() from public, anon;
grant execute on function public.mark_feed_read(uuid[]), public.mark_all_feed_read() to authenticated;
