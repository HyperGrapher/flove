-- Review 2026-12-17, M1: submit_answer is serialised per set.
-- Without a lock, two partners answering the last open question at the same moment each counted only their own
-- committed row, so neither emitted `questions_completed`; a change could also land after the partner's answer
-- locked it; and a double tap hit the unique constraint with a raw Postgres error.

create or replace function public.submit_answer(set_id uuid, question_id uuid, choice int, text_value text) returns jsonb
language plpgsql security definer set search_path = ''
as $$
#variable_conflict use_column
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_day date;
  v_item uuid;
  v_kind text;
  v_options int;
  v_text text := nullif(btrim(text_value), '');
  v_mine int;
  v_total int;
  v_partner int;
  v_key text;
  v_inserted boolean;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  -- The row lock makes concurrent answers of one couple on one set queue up; the second one then sees the first.
  select s.day into v_day from public.daily_sets s
    where s.id = submit_answer.set_id and s.couple_id = v_couple for update;
  if v_day is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_day < private.couple_day_at(v_couple, now()) - 1 then
    raise exception 'FLOVE:EXPIRED';
  end if;
  select i.id, q.kind, q.key, coalesce(array_length(te.options, 1), 0)
    into v_item, v_kind, v_key, v_options
  from public.daily_set_items i
  join public.questions q on q.id = i.question_id
  left join public.question_texts te on te.question_id = q.id and te.locale = 'en'
  where i.set_id = submit_answer.set_id and i.question_id = submit_answer.question_id;
  if v_item is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;

  if v_kind = 'write' then
    if choice is not null or v_text is null or char_length(v_text) > 1000 then
      raise exception 'FLOVE:INVALID:text';
    end if;
  elsif choice is null or text_value is not null
        or choice < 0 or choice >= (case when v_kind = 'yes_no' then 2 else v_options end) then
    raise exception 'FLOVE:INVALID:choice';
  end if;

  -- Locked once the partner has answered the same question (and I have answered it too).
  if exists (select 1 from public.answers a
             where a.set_id = submit_answer.set_id and a.question_id = submit_answer.question_id and a.user_id <> v_me)
     and exists (select 1 from public.answers a
                 where a.set_id = submit_answer.set_id and a.question_id = submit_answer.question_id and a.user_id = v_me) then
    raise exception 'FLOVE:ALREADY_ANSWERED';
  end if;

  -- A repeated call (double tap, retry after a timeout) is a change, never a constraint error.
  insert into public.answers (couple_id, set_id, question_id, user_id, choice, text_value)
  values (v_couple, submit_answer.set_id, submit_answer.question_id, v_me, submit_answer.choice, v_text)
  on conflict (set_id, question_id, user_id)
    do update set choice = excluded.choice, text_value = excluded.text_value, updated_at = now()
  returning (xmax = 0) into v_inserted;
  if not v_inserted then
    return jsonb_build_object('changed', true);
  end if;

  select count(*) filter (where a.user_id = v_me), count(*) filter (where a.user_id <> v_me)
    into v_mine, v_partner
  from public.answers a where a.set_id = submit_answer.set_id;
  select count(*) into v_total from public.daily_set_items i where i.set_id = submit_answer.set_id;

  -- the payload never carries an answer value
  perform private.emit(v_couple, v_me, 'question_answered', 'question', v_item,
    jsonb_build_object('question_key', v_key, 'kind', v_kind, 'set_id', submit_answer.set_id, 'count', v_mine));
  if v_mine = v_total and v_partner = v_total then
    perform private.emit(v_couple, v_me, 'questions_completed', 'question', null,
      jsonb_build_object('set_id', submit_answer.set_id));
  end if;
  return jsonb_build_object('changed', false, 'count', v_mine);
end
$$;
