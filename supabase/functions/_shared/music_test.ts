import assert from 'node:assert/strict';
import type { Backend } from './backend.ts';
import { cleanTitle, durationMs, handleMusic, Music, type MusicKeys, readLink } from './music.ts';
import examples from './testdata/song_links.json' with { type: 'json' };

const SP = 'AAAAAAAAAAAAAAAAAAAAA1';
const YT = 'abc_DEF-123';
const KEYS: MusicKeys = { spotifyId: 'id', spotifySecret: 'secret', youtubeKey: 'key' };
const COVER = { thumbnail_url: 'https://covers.example.test/1', thumbnail_width: 300, thumbnail_height: 300 };

type Reply = Response | Error;

/** Answers by the start of the address and remembers what was asked. */
function web(replies: Record<string, () => Reply>, asked: string[] = []) {
  return (input: string, init?: RequestInit) => {
    asked.push(input);
    assert.ok(init?.signal, `no time limit for ${input}`);
    const key = Object.keys(replies).find((start) => input.startsWith(start));
    const reply = key === undefined ? new Error(`unexpected ${input}`) : replies[key]();
    return reply instanceof Error ? Promise.reject(reply) : Promise.resolve(reply);
  };
}

const ok = (body: unknown) => () => Response.json(body);
const status = (code: number) => () => new Response('no', { status: code });

function backend(calls: Record<string, unknown>[] = [], switches: Record<string, boolean> = {}): Backend {
  return {
    userId: (token) => Promise.resolve(token === 'good' ? 'me' : null),
    rpc: (name, args, token) => {
      calls.push({ name, token, ...args });
      return Promise.resolve(
        name === 'music_switches' ? Object.fromEntries((args.p_names as string[]).map((n) => [n, switches[n] ?? true])) : null,
      );
    },
  } as Backend;
}

async function call(
  body: unknown,
  replies: Record<string, () => Reply> = {},
  options: { keys?: MusicKeys; token?: string; asked?: string[]; calls?: Record<string, unknown>[]; switches?: Record<string, boolean> } = {},
) {
  const keys = options.keys ?? {};
  const req = new Request('https://example.test/music', {
    method: 'POST',
    headers: { Authorization: `Bearer ${options.token ?? 'good'}` },
    body: JSON.stringify(body),
  });
  const music = new Music(keys, web(replies, options.asked), () => 0);
  const res = await handleMusic(req, music, { backend: backend(options.calls, options.switches), keys });
  return { status: res.status, body: await res.json() };
}

const resolve = (text: string) => ({ action: 'resolve', text });
const spotify = `https://open.spotify.com/track/${SP}`;

Deno.test('links: the examples the phone reads too', () => {
  for (const { text, expect } of examples.links) assert.deepEqual(readLink(text), expect, text);
});

Deno.test('titles: extras go, "Artist - Title" splits, topic channels stay', () => {
  const table: [string, string | undefined, string, string | undefined][] = [
    ['Paper Lanterns', 'Lale - Topic', 'Paper Lanterns', 'Lale'],
    ['Lale - Paper Lanterns (Official Video)', 'LaleVEVO', 'Paper Lanterns', 'Lale'],
    ['Lale – Paper Lanterns [Official Music Video] [4K]', 'Some Label', 'Paper Lanterns', 'Lale'],
    ['Paper Lanterns (Lyric Video)', 'Lale', 'Paper Lanterns', 'Lale'],
    ['Paper Lanterns (Offizielles Musik Video)', 'Lale', 'Paper Lanterns', 'Lale'],
    ['Paper Lanterns - Lale', 'Lale', 'Paper Lanterns', 'Lale'],
    ['Paper Lanterns - Live', 'Lale - Topic', 'Paper Lanterns - Live', 'Lale'],
    ['Paper Lanterns (Live in Kaş)', 'Lale', 'Paper Lanterns (Live in Kaş)', 'Lale'],
    ['Paper Lanterns (feat. Mira Sol)', undefined, 'Paper Lanterns (feat. Mira Sol)', undefined],
    ['(Official Video)', 'Lale', '(Official Video)', 'Lale'],
    ['Well-known', 'Lale', 'Well-known', 'Lale'],
  ];
  for (const [title, channel, song, artist] of table) assert.deepEqual(cleanTitle(title, channel), { title: song, artist }, title);
});

Deno.test('lengths', () => {
  assert.equal(durationMs('PT3M44S'), 224000);
  assert.equal(durationMs('PT1H0M1S'), 3601000);
  assert.equal(durationMs('PT0S'), undefined);
  assert.equal(durationMs(undefined), undefined);
});

Deno.test('resolve without a key: the open address, built from the id', async () => {
  const asked: string[] = [], calls: Record<string, unknown>[] = [];
  const res = await call(resolve(`Look ${spotify}?si=tracking`), {
    'https://open.spotify.com/oembed': ok({ title: 'Slow Ferry', ...COVER }),
  }, { asked, calls });
  assert.deepEqual(res, {
    status: 200,
    body: { service: 'spotify', external_id: SP, lookup: 'ok', title: 'Slow Ferry', cover_url: COVER.thumbnail_url },
  });
  assert.deepEqual(asked, [`https://open.spotify.com/oembed?url=${encodeURIComponent(spotify)}`]);
  assert.deepEqual(calls, [{
    name: 'save_music_track', token: null, p_service: 'spotify', p_external_id: SP, p_title: 'Slow Ferry', p_artist: null,
    p_cover_url: COVER.thumbnail_url, p_cover_w: 300, p_cover_h: 300, p_duration_ms: null,
  }]);
});

Deno.test('resolve YouTube without a key: the channel is the artist', async () => {
  const res = await call(resolve(`https://youtu.be/${YT}`), {
    'https://www.youtube.com/oembed': ok({ title: 'Paper Lanterns', author_name: 'Lale - Topic', ...COVER }),
  });
  assert.equal(res.body.title, 'Paper Lanterns');
  assert.equal(res.body.artist, 'Lale');
});

Deno.test('resolve with keys: artist and length too, and the token is kept', async () => {
  const asked: string[] = [], calls: Record<string, unknown>[] = [];
  const music = new Music(KEYS, web({
    'https://accounts.spotify.com/api/token': ok({ access_token: 't', expires_in: 3600 }),
    'https://api.spotify.com/v1/tracks/': ok({
      name: 'Slow Ferry', artists: [{ name: 'Mira Sol' }, { name: 'Lale' }], duration_ms: 221000,
      album: { images: [{ url: 'https://covers.example.test/640', width: 640, height: 640 }] },
    }),
  }, asked), () => 0);
  const ask = () => handleMusic(
    new Request('https://example.test', { method: 'POST', headers: { Authorization: 'Bearer good' }, body: JSON.stringify(resolve(spotify)) }),
    music, { backend: backend(calls), keys: KEYS });
  assert.equal((await (await ask()).json()).artist, 'Mira Sol, Lale');
  await (await ask()).json();
  assert.equal(asked.filter((a) => a.includes('accounts')).length, 1);
  assert.equal(calls[0].p_duration_ms, 221000);
  assert.equal(calls[0].p_cover_w, 640);
});

Deno.test('resolve YouTube with a key: the length, and no key in the address', async () => {
  const asked: string[] = [], calls: Record<string, unknown>[] = [];
  await call(resolve(`https://youtu.be/${YT}`), {
    'https://www.googleapis.com/youtube/v3/videos': ok({
      items: [{ snippet: { title: 'Lale - Paper Lanterns', channelTitle: 'Lale', thumbnails: { high: { url: 'https://c.test/1', width: 480, height: 360 } } },
        contentDetails: { duration: 'PT3M44S' } }],
    }),
  }, { keys: KEYS, asked, calls });
  assert.equal(calls[0].p_duration_ms, 224000);
  assert.equal(calls[0].p_title, 'Paper Lanterns');
  assert.ok(!asked[0].includes('key='));
});

Deno.test('resolve: a refused key falls back to the open address', async () => {
  for (const token of [status(400), () => new Error('down')]) {
    const res = await call(resolve(spotify), {
      'https://accounts.spotify.com/api/token': token,
      'https://open.spotify.com/oembed': ok({ title: 'Slow Ferry', ...COVER }),
    }, { keys: KEYS });
    assert.equal(res.body.lookup, 'ok');
  }
  const youtube = await call(resolve(`https://youtu.be/${YT}`), {
    'https://www.googleapis.com/': status(403),
    'https://www.youtube.com/oembed': ok({ title: 'Paper Lanterns', author_name: 'Lale' }),
  }, { keys: KEYS });
  assert.equal(youtube.body.lookup, 'ok');
});

Deno.test('resolve: unknown, slow or broken services never fail the call, and store nothing', async () => {
  const cases: [() => Reply, string][] = [
    [status(404), 'not_found'],
    [status(401), 'unavailable'],
    [status(503), 'unavailable'],
    [() => new DOMException('slow', 'TimeoutError') as unknown as Error, 'unavailable'],
    [() => new Response('<html>'), 'unavailable'],
    [ok({ title: '' }), 'unavailable'],
  ];
  for (const [reply, lookup] of cases) {
    const calls: Record<string, unknown>[] = [];
    const res = await call(resolve(spotify), { 'https://open.spotify.com/oembed': reply }, { calls });
    assert.deepEqual(res, { status: 200, body: { service: 'spotify', external_id: SP, lookup } });
    assert.deepEqual(calls, []);
  }
});

Deno.test('resolve: a cover that is no https address is left out', async () => {
  const res = await call(resolve(spotify), {
    'https://open.spotify.com/oembed': ok({ title: 'Slow Ferry', thumbnail_url: 'http://covers.example.test/1' }),
  });
  assert.equal(res.body.lookup, 'ok');
  assert.equal(res.body.cover_url, undefined);
});

Deno.test('resolve: a short link is followed by one step, only to a Spotify song', async () => {
  const to = (location: string) => () => new Response(null, { status: 307, headers: { location } });
  const oembed = { 'https://open.spotify.com/oembed': ok({ title: 'Slow Ferry' }) };
  const short = resolve('https://spotify.link/AbC123');
  assert.equal((await call(short, { 'https://spotify.link/AbC123': to(`${spotify}?si=x`), ...oembed })).body.external_id, SP);
  for (const place of [`https://example.test/track/${SP}`, `https://open.spotify.com/album/${SP}`, `https://youtu.be/${YT}`, 'https://spotify.link/Next']) {
    const asked: string[] = [];
    const res = await call(short, { 'https://spotify.link/AbC123': to(place) }, { asked });
    assert.deepEqual(res, { status: 400, body: { message: 'FLOVE:INVALID:link' } });
    assert.equal(asked.length, 1);
  }
  assert.equal((await call(short, { 'https://spotify.link/': () => new Error('down') })).body.message, 'FLOVE:UNAVAILABLE');
});

Deno.test('resolve: what is no song is refused without asking anybody', async () => {
  const asked: string[] = [];
  for (const text of [`https://open.spotify.com/album/${SP}`, 'https://example.test', '', 'x'.repeat(1990) + ` ${spotify}`]) {
    assert.equal((await call(resolve(text), {}, { asked })).body.message, 'FLOVE:INVALID:link');
  }
  assert.equal((await call({ action: 'resolve' }, {}, { asked })).status, 400);
  assert.equal((await call({ action: 'search' }, {}, { asked })).body.message, 'FLOVE:INVALID:action');
  assert.equal((await call(resolve(spotify), {}, { asked, token: 'bad' })).status, 401);
  assert.deepEqual(asked, []);
});

Deno.test('config: a part needs its key, and no row that switches it off', async () => {
  const config = { action: 'config' };
  assert.deepEqual((await call(config)).body, {
    spotify_search: false, youtube_search: false, spotify_play: false, spotify_account: false, listen_together: false,
  });
  assert.deepEqual((await call(config, {}, { keys: { spotifyId: 'id' }, switches: { listen_together: false } })).body, {
    spotify_search: false, youtube_search: false, spotify_play: true, spotify_account: true, listen_together: false,
  });
  assert.equal((await call(config, {}, { keys: KEYS })).body.spotify_search, true);
});
