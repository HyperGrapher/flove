-- M04A: test partner bot (docs/plan/M04a-solo-testing.md). Lets a tester account create a fake partner and make it act,
-- on the server, so one person can test two-person features alone.
--
-- Everything here is `security definer` and gated by private.require_tester(): the caller must have
-- profiles.is_tester (set only in the SQL editor). The bot is a real auth user without a password or identity, so nobody
-- can sign in as it, and every action calls the same public functions the app calls, so RLS and validation are the same.
-- Later milestones add actions with `create or replace function private.dev_run_action` (see below).

create table private.dev_bots (
  bot_id uuid primary key references auth.users (id) on delete cascade,
  owner_id uuid not null unique references auth.users (id) on delete cascade,
  created_at timestamptz not null default now()
);
alter table private.dev_bots enable row level security;
revoke all on private.dev_bots from public, anon, authenticated;

create function private.require_tester() returns uuid
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := auth.uid();
begin
  if v_me is null or not exists (select 1 from public.profiles where id = v_me and is_tester) then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  return v_me;
end
$$;
revoke execute on function private.require_tester() from public, anon, authenticated;

-- Makes the rest of the transaction run as `p_user` (what auth.uid() returns). Callers restore the real caller.
create function private.as_user(p_user uuid) returns void
language plpgsql set search_path = ''
as $$
begin
  perform set_config('request.jwt.claims', json_build_object('sub', p_user, 'role', 'authenticated')::text, true);
  perform set_config('request.jwt.claim.sub', p_user::text, true);
end
$$;
revoke execute on function private.as_user(uuid) from public, anon, authenticated;

-- The caller's bot, or null.
create function private.my_bot(p_owner uuid) returns uuid
language sql stable security definer set search_path = ''
as $$ select bot_id from private.dev_bots where owner_id = p_owner $$;
revoke execute on function private.my_bot(uuid) from public, anon, authenticated;

-- The actions "Do everything pending" runs, in order. Later milestones replace this list.
create function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language plpgsql set search_path = ''
as $$
begin
  return array[]::text[];
end
$$;
revoke execute on function private.dev_pending_actions(uuid, uuid) from public, anon, authenticated;

-- One action as the bot. `p_args` is whatever the screen sends. Runs with auth.uid() = the bot; the caller
-- (dev_partner_act) restores the identity afterwards. Later milestones add a `when` per action, for example
-- `when 'answer_daily' then public.submit_answer(...)`, and keep every existing branch.
create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
begin
  case p_action
    when 'ping' then
      return jsonb_build_object('action', 'ping', 'result', 'ok');
    else
      raise exception 'FLOVE:INVALID:action';
  end case;
end
$$;
revoke execute on function private.dev_run_action(uuid, uuid, text, jsonb) from public, anon, authenticated;

-- Public functions -------------------------------------------------------------------------------

create function public.dev_create_partner() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_mine public.profiles;
  v_bot uuid := private.my_bot(v_me);
  v_code text;
  v_couple uuid;
begin
  if private.my_couple_id() is not null then
    raise exception 'FLOVE:ALREADY_PAIRED';
  end if;
  select * into v_mine from public.profiles where id = v_me;

  if v_bot is null then
    v_bot := gen_random_uuid();
    insert into auth.users (id, aud, role, email, email_confirmed_at, raw_app_meta_data, raw_user_meta_data,
                            created_at, updated_at)
    values (v_bot, 'authenticated', 'authenticated', 'bot-' || v_bot || '@bot.invalid', now(),
            '{"provider":"bot"}'::jsonb,
            jsonb_build_object('name', 'Test Partner', 'locale', v_mine.locale), now(), now());
    update public.profiles set onboarding_step = 4, timezone = v_mine.timezone where id = v_bot;
    insert into private.dev_bots (bot_id, owner_id) values (v_bot, v_me);
  end if;

  -- The normal path: I have a code, the bot accepts it.
  v_code := public.create_invite() ->> 'code';
  perform private.as_user(v_bot);
  v_couple := (public.accept_invite(v_code) ->> 'couple_id')::uuid;
  perform private.as_user(v_me);
  return jsonb_build_object('bot_id', v_bot, 'couple_id', v_couple);
end
$$;

create function public.dev_remove_partner() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_bot uuid := private.my_bot(v_me);
begin
  if v_bot is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- every couple the bot was ever in goes with it (members, feed and later tables cascade)
  delete from public.couples where id in (select couple_id from public.couple_members where user_id = v_bot);
  delete from auth.users where id = v_bot; -- profile and dev_bots row cascade
end
$$;

-- Whether I have a test partner, whether it is my partner right now, and what it could do (counts only).
create function public.dev_partner_status() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_bot uuid := private.my_bot(v_me);
  v_paired boolean := false;
begin
  if v_bot is not null then
    v_paired := exists (
      select 1 from public.couple_members cm
      where cm.user_id = v_bot and cm.left_at is null and cm.couple_id = private.my_couple_id()
    );
  end if;
  return jsonb_build_object(
    'exists', v_bot is not null,
    'paired', v_paired,
    'pending', case when v_paired then to_jsonb(private.dev_pending_actions(v_me, v_bot)) else '[]'::jsonb end
  );
end
$$;

create function public.dev_partner_act(action text, args jsonb default '{}'::jsonb) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_bot uuid := private.my_bot(v_me);
  v_result jsonb;
begin
  if v_bot is null or not exists (
    select 1 from public.couple_members cm
    where cm.user_id = v_bot and cm.left_at is null and cm.couple_id = private.my_couple_id()
  ) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.as_user(v_bot);
  v_result := private.dev_run_action(v_me, v_bot, action, coalesce(args, '{}'::jsonb));
  perform private.as_user(v_me);
  return v_result;
end
$$;

create function public.dev_partner_do_everything() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_tester();
  v_bot uuid := private.my_bot(v_me);
  v_action text;
  v_done jsonb := '[]'::jsonb;
begin
  if v_bot is null or not exists (
    select 1 from public.couple_members cm
    where cm.user_id = v_bot and cm.left_at is null and cm.couple_id = private.my_couple_id()
  ) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  foreach v_action in array private.dev_pending_actions(v_me, v_bot) loop
    perform private.as_user(v_bot);
    v_done := v_done || jsonb_build_array(private.dev_run_action(v_me, v_bot, v_action, '{}'::jsonb));
    perform private.as_user(v_me);
  end loop;
  return jsonb_build_object('done', v_done);
end
$$;

revoke execute on function public.dev_create_partner(), public.dev_remove_partner(), public.dev_partner_status(),
  public.dev_partner_act(text, jsonb), public.dev_partner_do_everything() from public, anon;
grant execute on function public.dev_create_partner(), public.dev_remove_partner(), public.dev_partner_status(),
  public.dev_partner_act(text, jsonb), public.dev_partner_do_everything() to authenticated;
