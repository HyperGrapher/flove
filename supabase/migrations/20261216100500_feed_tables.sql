-- Feed events: the change signal for the whole app (docs/design/05-feed.md).
create table public.feed_events (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  actor_id uuid references public.profiles (id) on delete set null,
  type text not null check (char_length(type) between 1 and 60),
  subject_type text,
  subject_id uuid,
  day date not null,
  payload jsonb not null default '{}'::jsonb,
  silent boolean not null default false,
  created_at timestamptz not null default now()
);
create index feed_events_couple_created_idx on public.feed_events (couple_id, created_at desc);

create table public.feed_reads (
  user_id uuid not null references public.profiles (id) on delete cascade,
  event_id uuid not null references public.feed_events (id) on delete cascade,
  read_at timestamptz not null default now(),
  primary key (user_id, event_id)
);

alter table public.feed_events enable row level security;
alter table public.feed_reads enable row level security;

revoke all on public.feed_events, public.feed_reads from anon, authenticated;
grant select on public.feed_events to authenticated;
grant select, insert, delete on public.feed_reads to authenticated;

create policy feed_events_select_member on public.feed_events for select to authenticated
  using (couple_id = (select private.my_couple_id()));

create policy feed_reads_select_own on public.feed_reads for select to authenticated
  using (user_id = (select auth.uid()));
create policy feed_reads_insert_own on public.feed_reads for insert to authenticated
  with check (
    user_id = (select auth.uid())
    and exists (select 1 from public.feed_events e where e.id = event_id and e.couple_id = (select private.my_couple_id()))
  );
create policy feed_reads_delete_own on public.feed_reads for delete to authenticated
  using (user_id = (select auth.uid()));

-- Only server functions and triggers create events.
create function private.emit(
  couple uuid, actor uuid, type text, subject_type text, subject_id uuid,
  payload jsonb default '{}'::jsonb, silent boolean default false
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_id uuid;
begin
  insert into public.feed_events (couple_id, actor_id, type, subject_type, subject_id, day, payload, silent)
  values (couple, actor, type, subject_type, subject_id, private.couple_day_at(couple, now()), coalesce(payload, '{}'::jsonb), silent)
  returning id into v_id;
  return v_id;
end
$$;
revoke execute on function private.emit(uuid, uuid, text, text, uuid, jsonb, boolean) from public, anon, authenticated;
