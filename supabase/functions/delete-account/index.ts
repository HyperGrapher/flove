// delete-account: deletes the caller's account for good (docs/design/02-backend.md 4.12).
import { deleteAccount } from '../_shared/account.ts';
import { createBackend } from '../_shared/backend.ts';

Deno.serve((req) => {
  const backend = createBackend(Deno.env.get('SUPABASE_URL') ?? '', Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '');
  return deleteAccount(req, backend, () => new Date());
});
