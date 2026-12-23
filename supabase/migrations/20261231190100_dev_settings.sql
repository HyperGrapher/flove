-- M17: the Test partner unpairs from its side, so one tester can see what the other phone goes through.
-- It is never "pending": "Do everything" must not end the couple (D-258).
alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m16;

create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
begin
  if p_action = 'unpair' then
    perform public.unpair();
    return jsonb_build_object('action', 'unpair', 'result', 'ok');
  end if;
  return private.dev_run_action_m16(p_caller, p_bot, p_action, p_args);
end
$$;
revoke execute on function private.dev_run_action(uuid, uuid, text, jsonb) from public, anon, authenticated;
