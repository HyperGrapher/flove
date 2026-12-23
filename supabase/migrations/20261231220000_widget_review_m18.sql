-- M18 review 2026-12-23, M1: silent `refresh` messages go only to people who have a widget on a phone. Before this,
-- every partner's phone was woken for a full sync, widget or not. Forward-only.

alter table public.push_tokens add column widgets boolean not null default false;

-- The app says it after registering the token and whenever the first widget is placed or the last one removed.
-- Only the caller's own token; an unknown or someone else's token changes nothing.
create function public.set_push_token_widgets(p_token text, p_on boolean) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
begin
  if p_token is null or p_on is null then
    raise exception 'FLOVE:INVALID:token';
  end if;
  update public.push_tokens set widgets = p_on, updated_at = now()
  where user_id = v_me and token = p_token and widgets <> p_on;
end
$$;

revoke execute on function public.set_push_token_widgets(text, boolean) from public, anon;
grant execute on function public.set_push_token_widgets(text, boolean) to authenticated;

create or replace function private.enqueue_widget_refresh() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_recipient uuid;
  v_id uuid;
begin
  if new.type not in ('mood_set', 'mood_cleared', 'nudge_sent', 'question_answered', 'questions_completed', 'new_day',
                      'event_created', 'event_updated', 'event_changed', 'couple_settings_changed', 'premium_changed') then
    return new;
  end if;
  -- only a date we spend together is on a widget; a changed one may have been
  if new.type = 'event_created'
     and not exists (select 1 from public.events ev where ev.id = new.subject_id and ev.together) then
    return new;
  end if;

  for v_recipient in
    select cm.user_id from public.couple_members cm
    where cm.couple_id = new.couple_id and cm.left_at is null and cm.user_id is distinct from new.actor_id
      -- a push for this event wakes the phone already
      and not exists (
        select 1 from public.notification_outbox o
        where o.feed_event_id = new.id and o.user_id = cm.user_id and o.status <> 'skipped')
      -- nothing to wake without a phone that has a widget
      and exists (select 1 from public.push_tokens t where t.user_id = cm.user_id and t.widgets)
  loop
    insert into public.notification_outbox (
      user_id, feed_event_id, kind, title_key, body_key, body_args, collapse_key, silent, dedupe_key, status, next_attempt_at
    ) values (
      v_recipient, new.id, 'refresh', 'notif_refresh', 'notif_refresh', jsonb_build_object('type', new.type),
      'refresh:' || new.type, true, 'refresh:' || new.id::text || ':' || v_recipient::text, 'pending', now()
    )
    on conflict (dedupe_key) do nothing
    returning id into v_id;
    if v_id is not null then
      perform private.post_push(v_id);
    end if;
  end loop;
  return new;
end
$$;
