-- M04A fix: the test partner can also be a REAL account that is a tester and is my partner.
-- Two registered tester accounts paired with each other can then run the bot actions on each other.
-- Forward-only: replaces the functions of 20261217110000_dev_partner.sql with `create or replace`.

-- Who acts as my partner: my active partner when that account is a tester too (real account), else my bot
-- while it is my partner. Returns null when there is none.
create function private.dev_actor(p_me uuid) returns uuid
language sql stable security definer set search_path = ''
as $$
  select coalesce(
    (select cm.user_id
       from public.couple_members cm
       join public.profiles p on p.id = cm.user_id
      where cm.couple_id = private.my_couple_id() and cm.left_at is null and cm.user_id <> p_me and p.is_tester),
    (select b.bot_id
       from private.dev_bots b
       join public.couple_members cm on cm.user_id = b.bot_id
      where b.owner_id = p_me and cm.left_at is null and cm.couple_id = private.my_couple_id())
  )
$$;
revoke execute on function private.dev_actor(uuid) from public, anon, authenticated;

create or replace function public.dev_partner_status() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_bot uuid := private.my_bot(v_me);
  v_actor uuid := private.dev_actor(v_me);
begin
  return jsonb_build_object(
    'exists', v_bot is not null or v_actor is not null,
    'paired', v_actor is not null,
    'real', v_actor is not null and v_actor is distinct from v_bot,
    'pending', case when v_actor is not null then to_jsonb(private.dev_pending_actions(v_me, v_actor)) else '[]'::jsonb end
  );
end
$$;

create or replace function public.dev_partner_act(action text, args jsonb default '{}'::jsonb) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_actor uuid := private.dev_actor(v_me);
  v_result jsonb;
begin
  if v_actor is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.as_user(v_actor);
  v_result := private.dev_run_action(v_me, v_actor, action, coalesce(args, '{}'::jsonb));
  perform private.as_user(v_me);
  return v_result;
end
$$;

create or replace function public.dev_partner_do_everything() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_actor uuid := private.dev_actor(v_me);
  v_action text;
  v_done jsonb := '[]'::jsonb;
begin
  if v_actor is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  foreach v_action in array private.dev_pending_actions(v_me, v_actor) loop
    perform private.as_user(v_actor);
    v_done := v_done || jsonb_build_array(private.dev_run_action(v_me, v_actor, v_action, '{}'::jsonb));
    perform private.as_user(v_me);
  end loop;
  return jsonb_build_object('done', v_done);
end
$$;

-- A real tester partner is only unpaired (the account stays); a bot is deleted with everything it did.
create or replace function public.dev_remove_partner() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_bot uuid := private.my_bot(v_me);
  v_actor uuid := private.dev_actor(v_me);
begin
  if v_actor is not null and v_actor is distinct from v_bot then
    perform public.unpair();
    return;
  end if;
  if v_bot is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  delete from public.couples where id in (select couple_id from public.couple_members where user_id = v_bot);
  delete from auth.users where id = v_bot;
end
$$;
