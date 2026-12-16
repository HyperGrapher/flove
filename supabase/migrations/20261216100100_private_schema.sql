-- The `private` schema holds helper functions and internal tables. It is not exposed through the
-- API (see [api] schemas in config.toml). `authenticated` gets USAGE only so that RLS policies,
-- which run as the caller, can call the helper functions; every helper is security definer.
create schema if not exists private;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;

