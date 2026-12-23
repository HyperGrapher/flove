-- M18: home-screen widgets stay fresh while the app is closed (docs/design/09-notifications.md 7).
-- A push wakes the phone and the widgets are drawn again. Some changes push nothing: a feeling that ends, the second
-- answer of a day, a removed date, or any type the partner switched off. For those, one silent message per event tells
-- the phone what to fetch. It shows nothing. Its kind is 'refresh', the feed type is in the arguments.
-- Forward-only.

create function private.enqueue_widget_refresh() returns trigger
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
      -- nothing to wake without a phone
      and exists (select 1 from public.push_tokens t where t.user_id = cm.user_id)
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

revoke execute on function private.enqueue_widget_refresh() from public, anon, authenticated;

-- Triggers of one table run in the order of their names: after feed_events_push, which writes the visible pushes.
create trigger feed_events_push_widgets
  after insert on public.feed_events
  for each row execute function private.enqueue_widget_refresh();
