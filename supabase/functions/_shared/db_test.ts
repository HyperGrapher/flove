// M07 review H1: the outbox store never claims a row older than the expiry limit (migration 20261223100000).
import assert from 'node:assert/strict';
import { createOutboxStore, MAX_ROW_AGE_MS } from './db.ts';

Deno.test('claim asks only for rows younger than the expiry limit (H1)', async () => {
  const urls: string[] = [];
  const store = createOutboxStore('https://example.supabase.co', 'service-key', async (input) => {
    urls.push(String(input));
    return new Response('[]', { status: 200, headers: { 'Content-Type': 'application/json' } });
  });
  const now = new Date('2026-12-17T12:00:00Z');
  const row = await store.claim('11111111-1111-4111-8111-111111111111', now);
  assert.equal(row, null);
  const expected = encodeURIComponent(new Date(now.getTime() - MAX_ROW_AGE_MS).toISOString());
  assert.ok(urls[0].includes(`created_at=gte.${expected}`));
});

Deno.test('the expiry limit is six hours (H1, D-80)', () => {
  assert.equal(MAX_ROW_AGE_MS, 6 * 60 * 60 * 1000);
});
