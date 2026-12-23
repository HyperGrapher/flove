// purge-files: nightly clean-up of files nobody owns any more, called by Postgres (docs/design/02-backend.md 4.12).
import { purgeFiles } from '../_shared/account.ts';
import { createBackend } from '../_shared/backend.ts';

Deno.serve((req) => {
  const backend = createBackend(Deno.env.get('SUPABASE_URL') ?? '', Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '');
  return purgeFiles(req, backend, Deno.env.get('PUSH_HOOK_SECRET'));
});
