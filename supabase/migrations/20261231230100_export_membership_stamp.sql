-- Review M17 L11: `export-data` answers a recent export again, but never one made before the caller's couple changed
-- (an unpair or a new pairing), or the export after unpairing would lack `earlier_couples` (D-288).

-- A number that changes whenever I join or leave a couple; 0 while I never had one.
create function public.membership_stamp() returns bigint
language sql stable security definer set search_path = ''
as $$
  select coalesce((extract(epoch from max(greatest(m.joined_at, m.left_at))) * 1000000)::bigint, 0)
  from public.couple_members m where m.user_id = auth.uid()
$$;
revoke execute on function public.membership_stamp() from public, anon;
grant execute on function public.membership_stamp() to authenticated;
