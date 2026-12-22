import assert from 'node:assert/strict';
import {
  buildMessage,
  nextAttemptAt,
  type OutboxRow,
  type OutboxStore,
  type OutboxUpdate,
  type PushSender,
  processOutbox,
  type SendResult,
} from './push.ts';

const NOW = new Date('2026-12-17T10:00:00.000Z');

function row(overrides: Partial<OutboxRow> = {}): OutboxRow {
  return {
    id: '6f1f3a8e-2b8a-4a58-9d3e-0c1f5e7d9a10',
    user_id: 'user-b',
    kind: 'question_answered',
    title_key: 'notif_question_answered_title',
    body_key: 'notif_question_answered_body',
    body_args: { name: 'Ada' },
    open_link: 'flove://open/question/item-1',
    collapse_key: 'question_answered',
    silent: false,
    attempts: 0,
    ...overrides,
  };
}

/** An in-memory outbox with one row and the tokens of its recipient. */
function fakeStore(options: { row: OutboxRow | null; tokens: string[] }) {
  const updates: { id: string; update: OutboxUpdate }[] = [];
  const removed: string[] = [];
  const store: OutboxStore = {
    async claim() {
      return options.row;
    },
    async tokens() {
      return options.tokens;
    },
    async removeToken(token) {
      removed.push(token);
    },
    async finish(id, update) {
      updates.push({ id, update });
    },
  };
  return { store, updates, removed };
}

/** Answers each token from a map; unknown tokens succeed. */
function fakeSender(results: Record<string, SendResult>) {
  const sent: { token: string; priority: string }[] = [];
  const sender: PushSender = {
    async send(token, message) {
      sent.push({ token, priority: message.message.android.priority });
      return results[token] ?? { ok: true };
    },
  };
  return { sender, sent };
}

const transient = (code = 'UNAVAILABLE'): SendResult => ({ ok: false, permanent: false, code });
const dead = (code = 'UNREGISTERED'): SendResult => ({ ok: false, permanent: true, code });

Deno.test('a visible message is high priority, a silent one normal', () => {
  assert.equal(buildMessage(row(), 't').message.android.priority, 'HIGH');
  assert.equal(buildMessage(row({ silent: true }), 't').message.android.priority, 'NORMAL');
});

Deno.test('the data message carries keys and arguments, every value a string', () => {
  const data = buildMessage(row(), 'token-1').message.data;
  assert.deepEqual(data, {
    v: '1',
    event_id: '6f1f3a8e-2b8a-4a58-9d3e-0c1f5e7d9a10',
    type: 'question_answered',
    title_key: 'notif_question_answered_title',
    body_key: 'notif_question_answered_body',
    args: '{"name":"Ada"}',
    open: 'flove://open/question/item-1',
    silent: 'false',
    quiet: 'false',
  });
  for (const value of Object.values(data)) assert.equal(typeof value, 'string');
});

Deno.test('collapse key and the open link are optional', () => {
  const message = buildMessage(row({ collapse_key: null, open_link: null }), 't').message;
  assert.equal('collapse_key' in message.android, false);
  assert.equal(message.data.open, '');
});

Deno.test('the first five failures are retried after 1, 2, 5, 15 and 60 minutes, then the row gives up', () => {
  const minutes = [1, 2, 5, 15, 60];
  minutes.forEach((m, i) => {
    const next = nextAttemptAt(i + 1, NOW);
    assert.equal(next?.toISOString(), new Date(NOW.getTime() + m * 60_000).toISOString());
  });
  assert.equal(nextAttemptAt(6, NOW), null);
  assert.equal(nextAttemptAt(0, NOW), null);
});

Deno.test('a row that another run already claimed is left alone', async () => {
  const { store, updates } = fakeStore({ row: null, tokens: ['t1'] });
  const { sender, sent } = fakeSender({});
  const outcome = await processOutbox('x', { store, sender, now: () => NOW });
  assert.equal(outcome, 'not_claimed');
  assert.equal(sent.length, 0);
  assert.equal(updates.length, 0);
});

Deno.test('a recipient without devices is skipped, with the reason', async () => {
  const { store, updates } = fakeStore({ row: row(), tokens: [] });
  const { sender } = fakeSender({});
  const outcome = await processOutbox('x', { store, sender, now: () => NOW });
  assert.equal(outcome, 'skipped');
  assert.equal(updates[0].update.status, 'skipped');
  assert.equal(updates[0].update.last_error, 'NO_TOKENS');
});

Deno.test('one device that received it is enough: sent, and the dead device is deleted alone', async () => {
  const { store, updates, removed } = fakeStore({ row: row(), tokens: ['alive', 'dead'] });
  const { sender } = fakeSender({ dead: dead() });
  const outcome = await processOutbox('x', { store, sender, now: () => NOW });
  assert.equal(outcome, 'sent');
  assert.deepEqual(removed, ['dead']);
  assert.equal(updates[0].update.status, 'sent');
  assert.equal(updates[0].update.sent_at, NOW.toISOString());
  assert.equal(updates[0].update.next_attempt_at, null);
});

Deno.test('a delivered message with a transient error on another device is still sent, not retried', async () => {
  const { store, updates } = fakeStore({ row: row(), tokens: ['ok', 'busy'] });
  const { sender } = fakeSender({ busy: transient('UNAVAILABLE') });
  assert.equal(await processOutbox('x', { store, sender, now: () => NOW }), 'sent');
  assert.equal(updates[0].update.status, 'sent');
});

Deno.test('every device dead: the row is skipped and every token removed', async () => {
  const { store, updates, removed } = fakeStore({ row: row(), tokens: ['a', 'b'] });
  const { sender } = fakeSender({ a: dead(), b: dead() });
  assert.equal(await processOutbox('x', { store, sender, now: () => NOW }), 'skipped');
  assert.deepEqual(removed, ['a', 'b']);
  assert.equal(updates[0].update.status, 'skipped');
});

Deno.test('only transient errors: failed, attempts counted, next try due in a minute', async () => {
  const { store, updates, removed } = fakeStore({ row: row({ attempts: 0 }), tokens: ['a'] });
  const { sender } = fakeSender({ a: transient('UNAVAILABLE') });
  assert.equal(await processOutbox('x', { store, sender, now: () => NOW }), 'failed');
  assert.equal(removed.length, 0, 'a transient error never deletes a token');
  assert.equal(updates[0].update.status, 'failed');
  assert.equal(updates[0].update.attempts, 1);
  assert.equal(updates[0].update.last_error, 'UNAVAILABLE');
  assert.equal(updates[0].update.next_attempt_at, new Date(NOW.getTime() + 60_000).toISOString());
});

Deno.test('after the last backoff step the row gives up (no next attempt)', async () => {
  const { store, updates } = fakeStore({ row: row({ attempts: 5 }), tokens: ['a'] });
  const { sender } = fakeSender({ a: transient() });
  await processOutbox('x', { store, sender, now: () => NOW });
  assert.equal(updates[0].update.attempts, 6);
  assert.equal(updates[0].update.next_attempt_at, null);
  assert.equal(updates[0].update.status, 'failed');
});

Deno.test('silent rows are sent with normal priority to each device', async () => {
  const { store } = fakeStore({ row: row({ silent: true }), tokens: ['a', 'b'] });
  const { sender, sent } = fakeSender({});
  await processOutbox('x', { store, sender, now: () => NOW });
  assert.deepEqual(sent.map((s) => s.priority), ['NORMAL', 'NORMAL']);
});

Deno.test('a quiet reminder is high priority and says so', () => {
  const message = buildMessage(row({ silent: false, quiet: true }), 't').message;
  assert.equal(message.data.quiet, 'true');
  assert.equal(message.data.silent, 'false');
  assert.equal(message.android.priority, 'HIGH');
});
