-- Review 2026-12-17, M4: the other partner hears about an unpair.
-- After `unpair`, the partner no longer passed the couples policy, so Realtime delivered nothing and their app stayed
-- on Main with every call failing NOT_PAIRED. A member may now also read the ended couple row for a week; the `ended`
-- update then reaches the partner's open channel and the app routes back to Pairing. Only my own couples are visible.

create function private.is_my_couple(p_couple uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.couple_members cm
    where cm.couple_id = p_couple and cm.user_id = auth.uid()
      and (cm.left_at is null or cm.left_at > now() - interval '7 days')
  )
$$;
revoke execute on function private.is_my_couple(uuid) from public, anon;
grant execute on function private.is_my_couple(uuid) to authenticated;

drop policy couples_select_member on public.couples;
create policy couples_select_member on public.couples for select to authenticated
  using ((select private.is_my_couple(id)));
