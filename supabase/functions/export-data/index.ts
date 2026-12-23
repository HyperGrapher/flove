// export-data: everything the caller may read, as a JSON file behind a link (docs/design/02-backend.md 4.12).
import { exportData } from '../_shared/account.ts';
import { createBackend } from '../_shared/backend.ts';

Deno.serve((req) => {
  const backend = createBackend(Deno.env.get('SUPABASE_URL') ?? '', Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '');
  return exportData(req, backend, () => new Date());
});
