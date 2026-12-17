import assert from 'node:assert/strict';
import { handlePushHook, sameSecret } from './handler.ts';

const ID = '6f1f3a8e-2b8a-4a58-9d3e-0c1f5e7d9a10';
const SECRET = 'a-secret-of-forty-plus-characters-0123456789';

function post(body: unknown, headers: Record<string, string> = { 'x-flove-hook': SECRET }) {
  return new Request('https://example.test/send-push', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...headers },
    body: typeof body === 'string' ? body : JSON.stringify(body),
  });
}

const process = async () => 'sent' as const;

Deno.test('only POST is accepted', async () => {
  const res = await handlePushHook(new Request('https://example.test', { method: 'GET' }), {
    hookSecret: SECRET,
    process,
  });
  assert.equal(res.status, 405);
});

Deno.test('a missing or wrong hook secret is refused before anything is read', async () => {
  let called = false;
  const deps = { hookSecret: SECRET, process: async () => { called = true; return 'sent' as const; } };
  assert.equal((await handlePushHook(post({ outbox_id: ID }, {}), deps)).status, 401);
  assert.equal((await handlePushHook(post({ outbox_id: ID }, { 'x-flove-hook': 'nope' }), deps)).status, 401);
  assert.equal(called, false);
});

Deno.test('no configured secret means every call is refused', async () => {
  const res = await handlePushHook(post({ outbox_id: ID }), { hookSecret: undefined, process });
  assert.equal(res.status, 401);
});

Deno.test('a body without a uuid is a bad request', async () => {
  const deps = { hookSecret: SECRET, process };
  assert.equal((await handlePushHook(post('not json'), deps)).status, 400);
  assert.equal((await handlePushHook(post({ outbox_id: 'x; drop table' }), deps)).status, 400);
  assert.equal((await handlePushHook(post({}), deps)).status, 400);
});

Deno.test('a valid call returns the outcome of processing the row', async () => {
  let seen = '';
  const res = await handlePushHook(post({ outbox_id: ID }), {
    hookSecret: SECRET,
    process: async (id) => {
      seen = id;
      return 'skipped';
    },
  });
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { outcome: 'skipped' });
  assert.equal(seen, ID);
});

Deno.test('a crash while processing is a 500 that names only the error class', async () => {
  const original = console.error;
  const logged: unknown[] = [];
  console.error = (...args: unknown[]) => logged.push(args);
  try {
    const res = await handlePushHook(post({ outbox_id: ID }), {
      hookSecret: SECRET,
      process: async () => {
        throw new TypeError('token abc123 failed');
      },
    });
    assert.equal(res.status, 500);
    assert.equal(JSON.stringify(logged).includes('abc123'), false, 'the message is not logged');
  } finally {
    console.error = original;
  }
});

Deno.test('the secret comparison is exact', () => {
  assert.equal(sameSecret(SECRET, SECRET), true);
  assert.equal(sameSecret(SECRET.slice(1), SECRET), false);
  assert.equal(sameSecret(null, SECRET), false);
  assert.equal(sameSecret(SECRET, undefined), false);
});
