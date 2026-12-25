import assert from 'node:assert/strict';
import type { Backend } from './backend.ts';
import type { Found, MusicKeys } from './music.ts';
import { accountAction, common, SpotifyAccounts, syncPlaylists } from './spotify_account.ts';

const KEYS: MusicKeys = { spotifyId: 'client', spotifySecret: 'never-sent' };
const id = (n: number) => String(n).padStart(22, 'A');
const track = (n: number, more: Record<string, unknown> = {}) => ({
  id: id(n),
  name: `Song ${n}`,
  artists: [{ name: 'Lale' }],
  duration_ms: 200_000,
  album: { images: [{ url: `https://covers.example.test/${n}`, width: 640, height: 640 }] },
  ...more,
});
const person = (user: string, me = true, dev: unknown = null) => ({ user, me, token: dev ? null : `refresh-${user}`, dev });
const token = (more: Record<string, unknown> = {}) => Response.json({ access_token: 'access', expires_in: 3600, scope: 'a b', ...more });
const refused = (error: string) => Response.json({ error }, { status: 400 });

interface World {
  /** Answers by "METHOD path", each a list that is used up from the front; the last one stays. */
  replies?: Record<string, (() => Response | Error)[]>;
  rpc?: Record<string, unknown>;
  now?: number;
}

function world(w: World) {
  const asked: { call: string; auth: string | null; body: string | undefined }[] = [];
  const stored: Record<string, unknown>[] = [];
  const clock = { now: w.now ?? 1_000_000 };
  const accounts = new SpotifyAccounts(KEYS, (input, init) => {
    const url = new URL(input);
    const call = `${init?.method ?? 'GET'} ${url.pathname.replace('/v1/', '')}${url.search}`;
    asked.push({ call, auth: new Headers(init?.headers).get('Authorization'), body: init?.body as string | undefined });
    assert.ok(init?.signal, `no time limit for ${call}`);
    const list = w.replies?.[call] ?? (call === 'POST /api/token' ? [() => token()] : undefined);
    if (!list) return Promise.reject(new Error(`unexpected ${call}`));
    const reply = (list.length > 1 ? list.shift()! : list[0])();
    return reply instanceof Error ? Promise.reject(reply) : Promise.resolve(reply);
  }, () => clock.now);
  const backend = {
    rpc: (name: string, args: Record<string, unknown>) => {
      if (name === 'music_switches') return Promise.resolve({ spotify_account: w.rpc?.off !== true });
      const known = w.rpc?.[name];
      stored.push({ name, ...args });
      return Promise.resolve(typeof known === 'function' ? known(args) : structuredClone(known ?? null));
    },
  } as unknown as Backend;
  const call = async (body: Record<string, unknown>, user = 'ada') => {
    const res = await accountAction(body, user, accounts, { backend, keys: KEYS });
    return res === null ? null : { status: res.status, body: await res.json() };
  };
  return { accounts, backend, asked, stored, clock, call };
}

const PLAYING = 'GET me/player/currently-playing';
const VERIFIER = 'v'.repeat(43);
const connect = { action: 'connect', code: 'code', verifier: VERIFIER, redirect: 'flove-spotify://account' };

Deno.test('connect: the code and the verifier, and no client secret', async () => {
  const w = world({ replies: { 'POST /api/token': [() => token({ refresh_token: 'refresh' })], 'GET me': [() => Response.json({})] } });
  assert.deepEqual(await w.call(connect), { status: 200, body: { state: 'ok' } });
  assert.equal(w.asked[0].auth, null);
  assert.deepEqual(Object.fromEntries(new URLSearchParams(w.asked[0].body)), {
    grant_type: 'authorization_code',
    code: 'code',
    redirect_uri: 'flove-spotify://account',
    client_id: 'client',
    code_verifier: VERIFIER,
  });
  assert.deepEqual(w.stored, [{ name: 'save_music_account', p_user: 'ada', p_token: 'refresh', p_scopes: ['a', 'b'] }]);
});

Deno.test('connect: a strange address, an old code, and somebody who is not in the list', async () => {
  const w = world({});
  for (const wrong of [{ redirect: 'https://evil.example.test' }, { verifier: 'short' }, { code: '' }]) {
    assert.equal((await w.call({ ...connect, ...wrong }))?.status, 400);
  }
  assert.equal(w.asked.length, 0);
  const old = world({ replies: { 'POST /api/token': [() => refused('invalid_grant')] } });
  assert.deepEqual((await old.call(connect))?.body, { state: 'again' });
  const unknown = world({
    replies: { 'POST /api/token': [() => token({ refresh_token: 'r' })], 'GET me': [() => new Response('', { status: 403 })] },
  });
  assert.deepEqual((await unknown.call(connect))?.body, { state: 'not_listed' });
  assert.equal(unknown.stored.length, 0);
});

Deno.test('listening now: one answer for twenty seconds, and nothing when nobody shares', async () => {
  const w = world({
    rpc: { music_access: [person('ben', false)] },
    replies: { [PLAYING]: [() => Response.json({ is_playing: true, progress_ms: 61_000, currently_playing_type: 'track', item: track(1) })] },
  });
  const first = await w.call({ action: 'now' });
  assert.deepEqual(first?.body, {
    state: 'ok',
    song: {
      service: 'spotify',
      external_id: id(1),
      title: 'Song 1',
      artist: 'Lale',
      cover_url: 'https://covers.example.test/1',
      cover_w: 640,
      cover_h: 640,
      duration_ms: 200_000,
    },
    playing: true,
    position_ms: 61_000,
    age_ms: 0,
  });
  w.clock.now += 19_000;
  assert.deepEqual(
    (await w.call({ action: 'now' }))?.body,
    { ...first?.body, age_ms: 19_000 },
    'the same place, and how long ago that was',
  );
  assert.equal(w.asked.length, 2);
  w.clock.now += 2_000;
  await w.call({ action: 'now' });
  assert.equal(w.asked.length, 3, 'the token is still good');
  assert.ok(w.stored.every((s) => s.name === 'music_access'), 'nothing is stored');

  const nobody = world({ rpc: { music_access: [] } });
  assert.deepEqual((await nobody.call({ action: 'now' }))?.body, { state: 'off' });
  assert.equal(nobody.asked.length, 0);
  const off = world({ rpc: { off: true } });
  assert.deepEqual((await off.call({ action: 'now' }))?.body, { state: 'off' });
});

Deno.test('listening now: nothing, a podcast, an advert and a file are nothing', async () => {
  const answers = [
    () => new Response(null, { status: 204 }),
    () => Response.json({ is_playing: true, currently_playing_type: 'episode', item: track(1) }),
    () => Response.json({ is_playing: true, currently_playing_type: 'ad', item: null }),
    () => Response.json({ is_playing: true, currently_playing_type: 'track', item: track(1, { id: null }) }),
  ];
  for (const answer of answers) {
    const w = world({ rpc: { music_access: [person('ben', false)] }, replies: { [PLAYING]: [answer] } });
    assert.deepEqual((await w.call({ action: 'now' }))?.body, { state: 'ok' });
  }
});

Deno.test('mine asks for my own', async () => {
  const w = world({ rpc: { music_access: [person('ada')] }, replies: { [PLAYING]: [() => new Response(null, { status: 204 })] } });
  await w.call({ action: 'now', mine: true });
  assert.deepEqual(w.stored[0], { name: 'music_access', p_user: 'ada', p_need: 'mine' });
});

Deno.test('tokens: a new refresh token is stored, a refused one ends the account, a race does not', async () => {
  const quiet = { [PLAYING]: [() => new Response(null, { status: 204 })] };
  const rotated = world({
    rpc: { music_access: [person('ada')], renew_music_token: 'refresh-2' },
    replies: { ...quiet, 'POST /api/token': [() => token({ refresh_token: 'refresh-2' })] },
  });
  await rotated.call({ action: 'now', mine: true });
  assert.deepEqual(rotated.stored[1], { name: 'renew_music_token', p_user: 'ada', p_old: 'refresh-ada', p_new: 'refresh-2' });

  const ended = world({ rpc: { music_access: [person('ada')] }, replies: { 'POST /api/token': [() => refused('invalid_grant')] } });
  assert.deepEqual((await ended.call({ action: 'now', mine: true }))?.body, { state: 'again' });
  assert.equal(ended.stored[1].p_new, null);
  assert.equal(ended.asked.length, 1, 'never tried again');

  const race = world({
    rpc: { music_access: [person('ada')], renew_music_token: 'refresh-of-the-other-call' },
    replies: { ...quiet, 'POST /api/token': [() => refused('invalid_grant'), () => token()] },
  });
  assert.deepEqual((await race.call({ action: 'now', mine: true }))?.body, { state: 'ok' });

  const ours = world({ rpc: { music_access: [person('ada')] }, replies: { 'POST /api/token': [() => refused('invalid_client')] } });
  assert.deepEqual((await ours.call({ action: 'now', mine: true }))?.body, { state: 'unavailable' });
  assert.equal(ours.stored.length, 1, 'our own mistake signs nobody out');
});

Deno.test('an access token that ran out early is renewed once', async () => {
  const w = world({
    rpc: { music_access: [person('ada')] },
    replies: { [PLAYING]: [() => new Response('', { status: 401 }), () => new Response(null, { status: 204 })] },
  });
  assert.deepEqual((await w.call({ action: 'now', mine: true }))?.body, { state: 'ok' });
  assert.equal(w.asked.filter((a) => a.call === 'POST /api/token').length, 2);
});

Deno.test('429: nobody asks Spotify again before the time is up', async () => {
  const w = world({
    rpc: { music_access: [person('ada')] },
    replies: { [PLAYING]: [() => new Response('', { status: 429, headers: { 'Retry-After': '7' } }), () => new Response(null, { status: 204 })] },
  });
  assert.deepEqual((await w.call({ action: 'now', mine: true }))?.body, { state: 'unavailable' });
  w.clock.now += 6_000;
  await w.call({ action: 'now', mine: true });
  assert.equal(w.asked.length, 2);
  w.clock.now += 2_000;
  assert.deepEqual((await w.call({ action: 'now', mine: true }))?.body, { state: 'ok' });
});

Deno.test('recently played: each song once, with its times', async () => {
  const w = world({
    rpc: { music_access: [person('ada')] },
    replies: {
      'GET me/player/recently-played?limit=50': [() =>
        Response.json({
          items: [
            { track: track(1), played_at: '2026-12-24T10:00:00Z' },
            { track: track(2), played_at: '2026-12-24T09:00:00Z' },
            { track: track(1), played_at: '2026-12-23T10:00:00Z' },
            { track: null, played_at: '2026-12-23T09:00:00Z' },
          ],
        })],
    },
  });
  const songs = (await w.call({ action: 'recent' }))?.body.songs as { title: string; times: string[] }[];
  assert.deepEqual(songs.map((s) => [s.title, s.times.length]), [['Song 1', 2], ['Song 2', 1]]);
});

const song = (n: number, more: Partial<Found> = {}): Found => ({ service: 'spotify', id: id(n), title: `Song ${n}`, artist: 'Lale', ...more });

Deno.test('songs both play: by id or by name, the best loved first, and three tips each', () => {
  const again = song(99, { title: 'Song 2 (feat. Mira)' });
  const result = common([
    { user: 'ada', lists: [[song(1), song(2), song(3)], [song(3)], [song(3)]] },
    { user: 'ben', lists: [[song(5), song(6), song(7), song(8), again], [], [song(3), song(1)]] },
  ]);
  assert.deepEqual(result.both.map((s) => [s.title, s.span]), [['Song 3', 'year'], ['Song 1', 'apart'], ['Song 2', 'month']]);
  assert.deepEqual(result.tips.ada.map((s) => s.title), ['Song 5', 'Song 6', 'Song 7']);
  assert.deepEqual(result.tips.ben, [], 'Ben knows all of Ada\'s');
});

Deno.test('songs both play: kept for the day, and only my tips', async () => {
  const kept = { both: [{ ...song(1), span: 'half' }], tips: { ada: [song(2)], ben: [song(3)] } };
  const w = world({ rpc: { music_access: [person('ada'), person('ben', false)], music_common_kept: kept } });
  const answer = (await w.call({ action: 'common' }))?.body;
  assert.deepEqual(answer.tips.map((s: { title: string }) => s.title), ['Song 2']);
  assert.equal(answer.both[0].span, 'half');
  assert.equal(w.asked.length, 0);

  const lists = Object.fromEntries(
    ['short', 'medium', 'long'].map((r) => [`GET me/top/tracks?time_range=${r}_term&limit=50`, [() => Response.json({ items: [track(1), track(4)] })]]),
  );
  const fresh = world({ rpc: { music_access: [person('ada'), person('ben', false, { top: [song(1), song(9)] })] }, replies: lists });
  const first = (await fresh.call({ action: 'common' }))?.body;
  assert.deepEqual([first.both.length, first.tips.length], [1, 1]);
  assert.equal(fresh.stored.at(-1)?.name, 'save_music_common');

  const broken = world({
    rpc: { music_access: [person('ada'), person('ben', false)] },
    replies: { ...lists, 'POST /api/token': [() => token(), () => refused('invalid_grant')] },
  });
  assert.deepEqual((await broken.call({ action: 'common' }))?.body, { state: 'unavailable' }, 'whose account it is stays unsaid');
});

Deno.test('the Test partner plays without Spotify', async () => {
  const bot = person('bot', false, { now: { ...song(1), durationMs: 100_000, startedAt: 1_000_000 - 130_000 } });
  const w = world({ rpc: { music_access: [bot] } });
  assert.equal((await w.call({ action: 'now' }))?.body.position_ms, 30_000);
  assert.equal(w.asked.length, 0);
});

const ITEMS = 'playlists/playlist1/items';

Deno.test('playlist: private, with its name in the person\'s language, a hundred songs at a time', async () => {
  const add = Array.from({ length: 120 }, (_, i) => id(i));
  const w = world({
    rpc: { music_access: [person('ada')], music_playlist_plan: { playlist_id: 'playlist1', add, remove: [] } },
    replies: { 'POST me/playlists': [() => Response.json({ id: 'playlist1' }, { status: 201 })], [`POST ${ITEMS}`]: [() => Response.json({}, { status: 201 })] },
  });
  assert.deepEqual((await w.call({ action: 'playlist_create', language: 'de' }))?.body, { state: 'ok' });
  const made = JSON.parse(w.asked[1].body!);
  assert.deepEqual([made.name, made.public], ['Unsere Songs', false]);
  assert.deepEqual(w.asked.slice(2).map((a) => JSON.parse(a.body!).uris.length), [100, 20]);
  assert.deepEqual(w.stored.filter((s) => s.name === 'save_music_playlist').map((s) => [(s.p_added as string[]).length, s.p_done]), [
    [0, false],
    [100, false],
    [20, false],
    [0, true],
  ]);
});

const LOOK = `GET me/library/contains?uris=${encodeURIComponent('spotify:playlist:playlist1')}`;
const plan = { playlist_id: 'playlist1', add: [id(1)], remove: [id(2)] };

async function sync(w: ReturnType<typeof world>, secret = 'hook-secret') {
  const req = new Request('https://example.test/music', {
    method: 'POST',
    headers: { 'x-flove-hook': secret },
    body: JSON.stringify({ action: 'playlist_sync', users: ['ada'] }),
  });
  const res = await syncPlaylists(req, w.accounts, { backend: w.backend, keys: KEYS, hookSecret: 'hook-secret' });
  return { status: res.status, body: await res.json() };
}

Deno.test('playlist: follows by itself, and only the database may ask', async () => {
  const w = world({
    rpc: { music_access: [person('ada')], music_playlist_plan: plan },
    replies: { [LOOK]: [() => Response.json([true])], [`POST ${ITEMS}`]: [() => Response.json({})], [`DELETE ${ITEMS}`]: [() => Response.json({})] },
  });
  assert.equal((await sync(w, 'something-else')).status, 401);
  assert.equal(w.stored.length, 0);
  assert.deepEqual((await sync(w)).body, { synced: 1 });
  assert.deepEqual(JSON.parse(w.asked.find((a) => a.call.startsWith('DELETE'))!.body!), { items: [{ uri: `spotify:track:${id(2)}` }] });
});

Deno.test('playlist: deleted in Spotify turns it off, a slow Spotify does not', async () => {
  const gone = world({ rpc: { music_access: [person('ada')], music_playlist_plan: plan }, replies: { [LOOK]: [() => Response.json([false])] } });
  assert.deepEqual((await sync(gone)).body, { synced: 0 });
  assert.equal(gone.stored.at(-1)?.p_playlist, null);
  const slow = world({
    rpc: { music_access: [person('ada')], music_playlist_plan: plan },
    replies: { [LOOK]: [() => Response.json([true])], [`DELETE ${ITEMS}`]: [() => new Error('timeout')] },
  });
  assert.deepEqual((await sync(slow)).body, { synced: 0 });
  assert.ok(slow.stored.every((s) => s.name !== 'save_music_playlist'), 'the next run goes on');
});

Deno.test('other actions are not ours', async () => {
  assert.equal(await world({}).call({ action: 'search' }), null);
});
