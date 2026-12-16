-- Premium entitlement helper (docs/design/07-premium.md 2).
create function public.is_premium(couple uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select coalesce(
    (select c.premium_source = 'test' or (c.premium_source = 'play' and c.premium_until > now())
     from public.couples c
     where c.id = couple and (private.is_member(couple) or auth.uid() is null)),
    false)
$$;
revoke execute on function public.is_premium(uuid) from public, anon;
grant execute on function public.is_premium(uuid) to authenticated;
