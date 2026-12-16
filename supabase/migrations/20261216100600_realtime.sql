-- Realtime: clients subscribe with couple filters; RLS decides what each client receives.
alter publication supabase_realtime add table public.feed_events;
alter publication supabase_realtime add table public.couples;
