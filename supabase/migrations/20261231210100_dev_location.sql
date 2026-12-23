-- M20: the Test partner bot and location (docs/plan/M04a-solo-testing.md). It says yes or takes it back, pauses, comes closer
-- step by step on a trip, and arrives at places. Its positions are made up around the tester's own.
alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m17;
alter function private.dev_pending_actions(uuid, uuid) rename to dev_pending_actions_m16;

-- Puts the bot about p_km kilometres north-east of the tester (or of the middle of Berlin while the tester has no position).
create function private.dev_bot_position(p_caller uuid, p_km double precision) returns boolean
language plpgsql set search_path = ''
as $$
declare
  v_lat double precision := 52.5200;
  v_lng double precision := 13.4050;
begin
  select l.lat, l.lng into v_lat, v_lng from public.live_locations l where l.user_id = p_caller;
  v_lat := coalesce(v_lat, 52.5200);
  v_lng := coalesce(v_lng, 13.4050);
  return public.report_location(
    least(v_lat + p_km * 0.7 / 111.32, 90), least(v_lng + p_km * 0.7 / (111.32 * greatest(cos(radians(v_lat)), 0.01)), 180), 18, 64);
end
$$;

create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
  v_mine public.location_consent;
  v_steps double precision[] := array[2.4, 1.6, 0.9, 0.4, 0.05];
  v_step int;
  v_place uuid;
  v_last text;
begin
  select * into v_mine from public.location_consent c where c.couple_id = v_couple and c.user_id = p_bot;
  case p_action
    when 'share_location' then
      if not coalesce(v_mine.consented, false) then
        perform public.set_location_consent(true, 'live');
      elsif v_mine.paused then
        perform public.pause_location(false);
      end if;
      perform private.dev_bot_position(p_caller, v_steps[1]);
      return jsonb_build_object('action', p_action, 'result', 'ok');

    when 'pause_location' then
      if not coalesce(v_mine.consented, false) then
        return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
      end if;
      perform public.pause_location(not v_mine.paused);
      if v_mine.paused then
        perform private.dev_bot_position(p_caller, v_steps[1]);
      end if;
      return jsonb_build_object('action', p_action, 'result', 'ok');

    when 'stop_location' then
      if not coalesce(v_mine.consented, false) then
        return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
      end if;
      perform public.set_location_consent(false);
      return jsonb_build_object('action', p_action, 'result', 'ok');

    -- The first tap starts the trip, every further one brings the bot closer, the last one ends it at my side.
    when 'on_my_way' then
      if not private.location_active(v_couple) then
        return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
      end if;
      if v_mine.trip_until is null then
        perform public.start_on_my_way();
        v_step := 1;
      else
        select 1 + count(*)::int into v_step
        from unnest(v_steps) s
        where s >= (select sqrt(((b.lat - a.lat) * 111.32) ^ 2 + ((b.lng - a.lng) * 111.32 * cos(radians(a.lat))) ^ 2) - 0.05
                    from public.live_locations b
                    left join public.live_locations m on m.user_id = p_caller
                    cross join lateral (select coalesce(m.lat, 52.52) as lat, coalesce(m.lng, 13.405) as lng) a
                    where b.user_id = p_bot);
      end if;
      perform private.dev_bot_position(p_caller, v_steps[least(v_step, 5)]);
      if v_step >= 5 then
        perform public.stop_on_my_way();
      end if;
      return jsonb_build_object('action', p_action, 'result', 'ok');

    -- Arrives at our first place that is about the bot; next time it leaves.
    when 'place_event' then
      select p.id into v_place from public.places p
      where p.couple_id = v_couple and p.active and (p.for_user is null or p.for_user = p_bot) order by p.created_at limit 1;
      if v_place is null or not private.location_active(v_couple) then
        return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
      end if;
      select e.kind into v_last from public.place_events e where e.place_id = v_place and e.user_id = p_bot order by e.created_at desc limit 1;
      perform public.report_place_event(v_place, case when v_last = 'arrive' then 'leave' else 'arrive' end);
      return jsonb_build_object('action', p_action, 'result', 'ok');

    else
      return private.dev_run_action_m17(p_caller, p_bot, p_action, p_args);
  end case;
end
$$;

create function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language plpgsql set search_path = ''
as $$
declare
  v_actions text[] := private.dev_pending_actions_m16(p_caller, p_bot);
  v_couple uuid := private.my_couple_id();
begin
  if public.is_premium(v_couple)
     and exists (select 1 from public.location_consent c where c.couple_id = v_couple and c.user_id = p_caller and c.consented)
     and not exists (select 1 from public.location_consent c where c.couple_id = v_couple and c.user_id = p_bot and c.consented) then
    v_actions := array_append(v_actions, 'share_location');
  end if;
  return v_actions;
end
$$;

revoke execute on function private.dev_bot_position(uuid, double precision), private.dev_run_action(uuid, uuid, text, jsonb),
  private.dev_pending_actions(uuid, uuid) from public, anon, authenticated;
