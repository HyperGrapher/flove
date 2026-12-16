-- Extensions used by Flove. pgTAP is used by `supabase test db` only; it is harmless in production.
create extension if not exists pgcrypto with schema extensions;
create extension if not exists moddatetime with schema extensions;
create extension if not exists pg_net;
create extension if not exists pg_cron;
create extension if not exists pgtap with schema extensions;
