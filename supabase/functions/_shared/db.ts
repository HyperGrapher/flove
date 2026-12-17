// The outbox store over PostgREST with the service role key (the Edge runtime provides SUPABASE_URL and
// SUPABASE_SERVICE_ROLE_KEY). Clients never reach these tables: RLS is on and only the service role may use them.
import type { OutboxRow, OutboxStore, OutboxUpdate } from './push.ts';

/** Rows older than this are never sent (migration 20261223100000: expired by push_retry, refused here too). */
export const MAX_ROW_AGE_MS = 6 * 60 * 60 * 1000;

type Fetch = (
  input: string,
  init?: RequestInit,
) => Promise<Response>;

export function createOutboxStore(
  baseUrl: string,
  serviceKey: string,
  fetcher: Fetch = (input, init) => fetch(input, init),
): OutboxStore {
  const rest = `${baseUrl.replace(/\/$/, '')}/rest/v1`;
  const headers = {
    apikey: serviceKey,
    Authorization: `Bearer ${serviceKey}`,
    'Content-Type': 'application/json',
  };

  async function call(
    path: string,
    init: RequestInit,
  ): Promise<Response> {
    const res = await fetcher(`${rest}/${path}`, {
      ...init,
      headers: { ...headers, ...(init.headers ?? {}) },
    });
    if (!res.ok) throw new Error(`database call failed with ${res.status}`);
    return res;
  }

  return {
    async claim(id, now) {
      // Only pending or failed rows that are due; the update returns the row only when this run took it.
      const oldest = new Date(now.getTime() - MAX_ROW_AGE_MS).toISOString();
      const path =
        `notification_outbox?id=eq.${id}&status=in.(pending,failed)` +
        `&next_attempt_at=lte.${encodeURIComponent(now.toISOString())}` +
        `&created_at=gte.${encodeURIComponent(oldest)}`;
      const res = await call(path, {
        method: 'PATCH',
        headers: { Prefer: 'return=representation' },
        body: JSON.stringify({ status: 'sending', updated_at: now.toISOString() }),
      });
      const rows = (await res.json()) as OutboxRow[];
      return rows[0] ?? null;
    },

    async tokens(userId) {
      const res = await call(`push_tokens?user_id=eq.${userId}&select=token`, { method: 'GET' });
      const rows = (await res.json()) as { token: string }[];
      return rows.map((row) => row.token);
    },

    async removeToken(token) {
      await call(`push_tokens?token=eq.${encodeURIComponent(token)}`, { method: 'DELETE' });
    },

    async finish(id, update: OutboxUpdate) {
      await call(`notification_outbox?id=eq.${id}`, {
        method: 'PATCH',
        headers: { Prefer: 'return=minimal' },
        body: JSON.stringify({ ...update, updated_at: new Date().toISOString() }),
      });
    },
  };
}
