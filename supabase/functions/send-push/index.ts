// send-push: delivers one notification_outbox row to every device of its recipient (docs/design/02-backend.md 6).
// Called by Postgres through pg_net (trigger and push-retry job). Secrets: PUSH_HOOK_SECRET, FCM_SERVICE_ACCOUNT
// (base64 JSON). SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY are provided by the Edge runtime.
import { createOutboxStore } from '../_shared/db.ts';
import { FcmClient, parseServiceAccount } from '../_shared/fcm.ts';
import { handlePushHook } from '../_shared/handler.ts';
import { processOutbox } from '../_shared/push.ts';

let fcm: FcmClient | undefined;

Deno.serve((req) =>
  handlePushHook(req, {
    hookSecret: Deno.env.get('PUSH_HOOK_SECRET'),
    process: async (id) => {
      const url = Deno.env.get('SUPABASE_URL');
      const key = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY');
      const account = Deno.env.get('FCM_SERVICE_ACCOUNT');
      if (!url || !key || !account) throw new Error('send-push is not configured');
      // one client per instance: the OAuth token is reused across requests
      fcm ??= new FcmClient(parseServiceAccount(account));
      return processOutbox(id, {
        store: createOutboxStore(url, key),
        sender: fcm,
        now: () => new Date(),
      });
    },
  }),
);
