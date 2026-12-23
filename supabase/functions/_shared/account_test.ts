import assert from 'node:assert/strict';
import { deleteAccount, exportData, filesIn, LINK_SECONDS, purgeFiles, REAUTH_SECONDS, signedInAt } from './account.ts';
import { type Backend, BackendError, batches, createBackend, type FileRef } from './backend.ts';

const ME = '6f1f3a8e-2b8a-4a58-9d3e-0c1f5e7d9a10';
const NOW = new Date('2026-12-23T10:00:00Z');
const now = () => NOW;
const SECRET = 'a-secret-of-forty-plus-characters-0123456789';

function token(...ages: number[]): string {
  const amr = ages.map((age) => ({ method: 'password', timestamp: NOW.getTime() / 1000 - age }));
  return `x.${btoa(JSON.stringify({ sub: ME, amr })).replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_')}.y`;
}

function post(bearer: string | null, headers: Record<string, string> = {}): Request {
  return new Request('https://example.test/f', {
    method: 'POST',
    headers: { ...(bearer ? { Authorization: `Bearer ${bearer}` } : {}), ...headers },
  });
}

/** Records every step in order; `answers` are the results of database calls by name (an Error is thrown). */
function fake(answers: Record<string, unknown> = {}, steps: string[] = [], over: Partial<Backend> = {}): Backend {
  return {
    userId: async () => ME,
    rpc: async (name, _args, as) => {
      steps.push(`${name}:${as === null ? 'service' : 'me'}`);
      const answer = answers[name];
      if (answer instanceof Error) throw answer;
      return answer ?? null;
    },
    removeFiles: async (files) => void steps.push(`remove:${files.length}`),
    list: async () => [],
    upload: async (file, body) => void steps.push(`upload:${file.bucket}/${file.path}:${body}`),
    sign: async (bucket, paths) => new Map(paths.filter((p) => p !== 'gone.webp').map((p) => [p, `https://l/${bucket}/${p}`])),
    deleteUser: async (id) => void steps.push(`user:${id}`),
    ...over,
  };
}

Deno.test('delete: unpairs, removes the files, then the account', async () => {
  const steps: string[] = [];
  const res = await deleteAccount(post(token(30)), fake({ account_files: [{ bucket: 'avatars', path: 'a' }] }, steps), now);
  assert.equal(res.status, 200);
  assert.deepEqual(steps, ['dev_remove_partner:me', 'unpair:me', 'account_files:service', 'remove:1', `user:${ME}`]);
});

Deno.test('L9: delete: somebody who is no tester or has no Test partner is deleted as before', async () => {
  for (const code of ['FORBIDDEN', 'NOT_FOUND']) {
    const steps: string[] = [];
    const backend = fake({ dev_remove_partner: new BackendError(400, code), account_files: [] }, steps);
    assert.equal((await deleteAccount(post(token(30)), backend, now)).status, 200);
    assert.equal(steps.at(-1), `user:${ME}`);
  }
});

Deno.test('L9: delete: a Test partner that could not be removed keeps the account', async () => {
  const steps: string[] = [];
  const backend = fake({ dev_remove_partner: new BackendError(503, null) }, steps);
  assert.equal((await deleteAccount(post(token(30)), backend, now)).status, 500);
  assert.deepEqual(steps, ['dev_remove_partner:me']);
});

Deno.test('delete: works without a partner', async () => {
  const steps: string[] = [];
  const backend = fake({ unpair: new BackendError(400, 'NOT_PAIRED'), account_files: [] }, steps);
  assert.equal((await deleteAccount(post(token(30)), backend, now)).status, 200);
  assert.equal(steps.at(-1), `user:${ME}`);
});

Deno.test('delete: an old sign-in is not enough, and nothing happens', async () => {
  for (const bearer of [token(REAUTH_SECONDS + 1), token(), 'not.a.token']) {
    const steps: string[] = [];
    const res = await deleteAccount(post(bearer), fake({}, steps), now);
    assert.equal(res.status, 403);
    assert.deepEqual(await res.json(), { message: 'FLOVE:REAUTH_REQUIRED' });
    assert.deepEqual(steps, []);
  }
});

Deno.test('delete: a step that fails keeps the account, so it can be tried again', async () => {
  const steps: string[] = [];
  const backend = fake({ account_files: [] }, steps, {
    removeFiles: async () => {
      throw new BackendError(503, null);
    },
  });
  const res = await deleteAccount(post(token(30)), backend, now);
  assert.equal(res.status, 500);
  assert.equal(steps.some((step) => step.startsWith('user:')), false);
});

Deno.test('L3: an invalid token is answered as not signed in', async () => {
  const res = await exportData(post(token(1)), fake({}, [], { userId: async () => null }), now);
  assert.equal(res.status, 401);
  assert.deepEqual(await res.json(), { message: 'FLOVE:UNAUTHORIZED' });
});

Deno.test('L11: export: asked again within ten minutes, the last one is answered and nothing is stored', async () => {
  const steps: string[] = [];
  const backend = fake({ membership_stamp: 7 }, steps, {
    list: async () => ['20261223095500-7.json', '20261220100000-7.json'],
  });
  const res = await exportData(post(token(1)), backend, now);
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), {
    url: `https://l/exports/${ME}/20261223095500-7.json`,
    expires_at: '2026-12-30T09:55:00.000Z',
  });
  assert.deepEqual(steps, ['membership_stamp:me']);
});

Deno.test('L11: export: an older one does not count', async () => {
  const steps: string[] = [];
  const backend = fake({ export_my_data: {}, membership_stamp: 7 }, steps, {
    list: async () => ['20261223095000-7.json', 'other.json'],
  });
  assert.equal((await exportData(post(token(1)), backend, now)).status, 200);
  assert.equal(steps[1], 'export_my_data:me');
});

Deno.test('L11: export: after an unpair the export from before is not answered again', async () => {
  const steps: string[] = [];
  const answers: Record<string, unknown> = { export_my_data: {}, membership_stamp: 7 };
  const names: string[] = [];
  let seconds = 0;
  const later = () => new Date(NOW.getTime() + seconds * 1000);
  const backend = fake(answers, steps, {
    list: async () => [...names].sort().reverse(),
    upload: async (file) => void names.push(file.path.split('/')[1]),
  });
  const link = async () => ((await (await exportData(post(token(1)), backend, later)).json()) as { url: string }).url;

  const first = await link();
  seconds = 60;
  assert.equal(await link(), first);
  assert.equal(names.length, 1);

  answers.membership_stamp = 8; // unpaired
  seconds = 120;
  const after = await link();
  assert.notEqual(after, first);
  assert.equal(names.length, 2);
  assert.equal(steps.filter((step) => step === 'export_my_data:me').length, 2);
  seconds = 180;
  assert.equal(await link(), after);
});

Deno.test('nobody gets in without a valid token', async () => {
  for (const work of [deleteAccount, exportData]) {
    assert.equal((await work(post(null), fake(), now)).status, 401);
    assert.equal((await work(post(token(1)), fake({}, [], { userId: async () => null }), now)).status, 401);
    assert.equal((await work(new Request('https://example.test/f'), fake(), now)).status, 405);
  }
});

Deno.test('the newest proof counts', () => {
  assert.equal(signedInAt(token(5000, 10)), NOW.getTime() / 1000 - 10);
  assert.equal(signedInAt('x'), null);
});

Deno.test('export: is read as the caller, photos become links, the file is mine alone', async () => {
  const steps: string[] = [];
  const document = {
    profile: { photo: { bucket: 'avatars', path: 'me.webp' } },
    memories: [{ title: 'Kas', photos: [{ bucket: 'couple-media', path: 'a.webp' }, { bucket: 'couple-media', path: 'gone.webp' }] }],
  };
  const backend = fake({ export_my_data: document, membership_stamp: 7 }, steps);
  const res = await exportData(post(token(99999)), backend, now);
  assert.equal(res.status, 200);
  assert.equal(((await res.json()) as { url: string }).url, `https://l/exports/${ME}/20261223100000-7.json`);
  assert.deepEqual(steps.slice(0, 2), ['membership_stamp:me', 'export_my_data:me']);
  const written = JSON.parse(steps[2].slice(steps[2].indexOf('{')));
  assert.equal(written.profile.photo, 'https://l/avatars/me.webp');
  assert.deepEqual(written.memories[0].photos, ['https://l/couple-media/a.webp', null]);
  assert.equal(written.photo_links_work_until, new Date(NOW.getTime() + LINK_SECONDS * 1000).toISOString());
});

Deno.test('only a pure file reference is a file', () => {
  assert.deepEqual(filesIn({ a: { bucket: 'b', path: 'p', title: 't' }, c: null, d: 'x' }), []);
});

Deno.test('purge: goes on until nothing is left', async () => {
  const rounds: FileRef[][] = [[{ bucket: 'exports', path: 'a' }, { bucket: 'exports', path: 'b' }], [{ bucket: 'avatars', path: 'c' }], []];
  const backend = fake({}, [], { rpc: async () => rounds.shift() });
  const res = await purgeFiles(post(null, { 'x-flove-hook': SECRET }), backend, SECRET);
  assert.deepEqual(await res.json(), { removed: 3 });
});

Deno.test('purge: only Postgres may call it', async () => {
  assert.equal((await purgeFiles(post(token(1)), fake(), SECRET)).status, 401);
  assert.equal((await purgeFiles(post(null, { 'x-flove-hook': 'x' }), fake(), undefined)).status, 401);
});

Deno.test('backend: reads the FLOVE code, treats a missing account as deleted, and signs with full links', async () => {
  const seen: string[] = [];
  const replies: Record<string, Response> = {
    '/rest/v1/rpc/unpair': new Response('{"message":"FLOVE:NOT_PAIRED"}', { status: 400 }),
    [`/auth/v1/admin/users/${ME}`]: new Response('{}', { status: 404 }),
    '/storage/v1/object/sign/exports': new Response('[{"path":"a","signedURL":"/object/sign/exports/a?token=t"},{"path":"b","signedURL":null}]'),
    '/auth/v1/user': new Response('{}', { status: 403 }),
  };
  const backend = createBackend('https://p.test/', 'service', async (url, init) => {
    seen.push(new Headers(init?.headers).get('authorization') ?? '');
    return replies[new URL(url).pathname];
  });
  await assert.rejects(backend.rpc('unpair', {}, 'mine'), (e: BackendError) => e.code === 'NOT_PAIRED');
  await backend.deleteUser(ME);
  assert.deepEqual([...await backend.sign('exports', ['a', 'b'], 1)], [['a', 'https://p.test/storage/v1/object/sign/exports/a?token=t']]);
  assert.equal(await backend.userId('old'), null);
  assert.deepEqual(seen, ['Bearer mine', 'Bearer service', 'Bearer service', 'Bearer old']);
});

Deno.test('backend: lists a folder, the last name first', async () => {
  let asked = '';
  const backend = createBackend('https://p.test', 'service', async (url, init) => {
    asked = `${new URL(url).pathname} ${init?.body}`;
    return new Response('[{"name":"b.json"},{"name":"a.json"}]');
  });
  assert.deepEqual(await backend.list('exports', ME), ['b.json', 'a.json']);
  assert.match(asked, /^\/storage\/v1\/object\/list\/exports .*"prefix":"6f1f.*"order":"desc"/);
});

Deno.test('files go in batches', () => {
  assert.deepEqual(batches([1, 2, 3, 4, 5], 2), [[1, 2], [3, 4], [5]]);
});
