// The Spotify account of a person: listening now, recently played, songs both play, the playlist (docs/design/14-music.md 7).
// Whose Spotify may be asked for what is decided in the database (`music_access`), never here. Access tokens and "listening
// now" live in memory only. Nothing here logs a title, an id or a token.
import { json } from './account.ts';
import type { Backend } from './backend.ts';
import { sameSecret } from './handler.ts';
import { type Fetch, type Found, type MusicKeys, partOn, sameSong, shown, SPOTIFY_ID, spotifyTrackOf } from './music.ts';

/** The app's own address in the browser's answer, and Flove B's. */
const REDIRECTS = ['flove-spotify://account', 'flove-b-spotify://account'];
const CALL_MS = 5000;
/** One answer is shared for this long, however many ask. */
const NOW_MS = 20_000;
const BATCH = 100;
const TOP = 50;
const BOTH_MAX = 30;
const TIPS = 3;
/** Spotify's lists: about 4 weeks, 6 months, a year. */
const RANGES = ['short_term', 'medium_term', 'long_term'] as const;
const NAMES = {
  en: { name: 'Our songs', description: 'Follows Our songs in Flove.' },
  de: { name: 'Unsere Songs', description: 'Folgt Unseren Songs in Flove.' },
};

/** Somebody whose Spotify may be asked. [dev]: the Test partner's pretended one. */
interface Person {
  user: string;
  me: boolean;
  token: string | null;
  dev: { now?: Found & { startedAt: number }; top?: Found[] } | null;
}

/** `again`: sign in again. `not_listed`: Spotify doesn't know this person for our app. `gone`: no such thing. */
type Refusal = 'again' | 'not_listed' | 'gone' | 'unavailable';

interface Listening {
  song: Found;
  playing: boolean;
  positionMs: number;
  /** When it was there, by the server's clock. */
  at: number;
}

export class SpotifyAccounts {
  private readonly tokens = new Map<string, { value: string; until: number; refresh: string }>();
  private readonly listening = new Map<string, { at: number; answer: Listening | null }>();
  /** Spotify asked for a break (429). */
  private quietUntil = 0;

  constructor(private readonly keys: MusicKeys, private readonly fetcher: Fetch, private readonly now: () => number) {}

  /** The browser's code for a token. PKCE: the phone's verifier proves that it asked, no client secret is sent. */
  async signIn(
    code: string,
    verifier: string,
    redirect: string,
  ): Promise<{ refresh: string; scopes: string[] } | 'refused' | 'not_listed' | 'unavailable'> {
    const answer = await this.tokenCall({
      grant_type: 'authorization_code',
      code,
      redirect_uri: redirect,
      client_id: this.keys.spotifyId ?? '',
      code_verifier: verifier,
    });
    if (typeof answer === 'string') return answer;
    if (answer.refresh === undefined) return 'refused';
    // somebody who isn't in the dashboard's list can say yes, but every call is refused
    const known = await this.api('GET', 'me', answer.value);
    if (known === 'not_listed' || known === 'unavailable') return known;
    return { refresh: answer.refresh, scopes: answer.scopes };
  }

  age(listening: Listening): number {
    return this.now() - listening.at;
  }

  forget(user: string): void {
    this.tokens.delete(user);
    this.listening.delete(user);
  }

  /** What [person] is listening to; null for nothing, a podcast, an advert or a file of their own. */
  async nowOf(person: Person, backend: Backend): Promise<Listening | null | Refusal> {
    if (person.dev !== null) {
      const song = person.dev.now;
      return song === undefined ? null : {
        song,
        playing: true,
        positionMs: Math.round((this.now() - song.startedAt) % (song.durationMs ?? 180_000)),
        at: this.now(),
      };
    }
    const kept = this.listening.get(person.user);
    if (kept !== undefined && this.now() - kept.at < NOW_MS) return kept.answer;
    const body = await this.as(person, backend, 'GET', 'me/player/currently-playing');
    if (typeof body === 'string') return body;
    const song = body.currently_playing_type === undefined || body.currently_playing_type === 'track' ? found(body.item) : undefined;
    const answer = song === undefined ? null : {
      song,
      playing: body.is_playing === true,
      positionMs: typeof body.progress_ms === 'number' ? body.progress_ms : 0,
      at: this.now(),
    };
    this.listening.set(person.user, { at: this.now(), answer });
    return answer;
  }

  /** The last 50 plays, each song once with every time it was played. */
  async recentOf(person: Person, backend: Backend): Promise<{ song: Found; times: string[] }[] | Refusal> {
    const body = await this.as(person, backend, 'GET', 'me/player/recently-played?limit=50');
    if (typeof body === 'string') return body;
    const songs = new Map<string, { song: Found; times: string[] }>();
    for (const item of (body.items ?? []) as { track?: unknown; played_at?: unknown }[]) {
      const song = found(item.track);
      if (song === undefined || typeof item.played_at !== 'string') continue;
      const known = songs.get(song.id);
      if (known) known.times.push(item.played_at);
      else songs.set(song.id, { song, times: [item.played_at] });
    }
    return [...songs.values()];
  }

  /** What somebody plays the most, by [RANGES]. */
  async topOf(person: Person, backend: Backend): Promise<Found[][] | Refusal> {
    if (person.dev !== null) return RANGES.map(() => person.dev?.top ?? []);
    const lists: Found[][] = [];
    for (const range of RANGES) {
      const body = await this.as(person, backend, 'GET', `me/top/tracks?time_range=${range}&limit=${TOP}`);
      if (typeof body === 'string') return body;
      lists.push(((body.items ?? []) as unknown[]).flatMap((item) => found(item) ?? []));
    }
    return lists;
  }

  async createPlaylist(person: Person, backend: Backend, language: keyof typeof NAMES): Promise<{ id: string } | Refusal> {
    const body = await this.as(person, backend, 'POST', 'me/playlists', { ...NAMES[language], public: false });
    if (typeof body === 'string') return body;
    return typeof body.id === 'string' ? { id: body.id } : 'unavailable';
  }

  /** Adds what is new and takes out what is gone, a hundred at a time; what the person put in themselves stays. */
  async syncPlaylist(person: Person, backend: Backend, look: boolean): Promise<'ok' | Refusal> {
    const plan = (await backend.rpc('music_playlist_plan', { p_user: person.user }, null)) as
      | { playlist_id: string; add: string[]; remove: string[] }
      | null;
    if (plan === null) return 'ok';
    const { playlist_id: id, add, remove } = plan;
    const save = (playlist: string | null, added: string[], removed: string[], done: boolean) =>
      backend.rpc('save_music_playlist', {
        p_user: person.user,
        p_playlist: playlist,
        p_added: added,
        p_removed: removed,
        p_done: done,
      }, null);
    if (look) {
      // Spotify keeps a deleted playlist, it only leaves the person's library
      const there = await this.as(person, backend, 'GET', `me/library/contains?uris=${encodeURIComponent(`spotify:playlist:${id}`)}`);
      if (Array.isArray(there) && there[0] === false) {
        await save(null, [], [], true);
        return 'gone';
      }
      if (there === 'again' || there === 'unavailable') return there;
    }
    const steps = [
      ...hundreds(remove).map((ids) => ({ method: 'DELETE', ids, body: { items: ids.map((s) => ({ uri: uri(s) })) } })),
      ...hundreds(add).map((ids) => ({ method: 'POST', ids, body: { uris: ids.map(uri) } })),
    ];
    for (const { method, ids, body } of steps) {
      const answer = await this.as(person, backend, method, `playlists/${id}/items`, body);
      if (answer === 'gone') await save(null, [], [], true);
      if (typeof answer === 'string') return answer;
      await save(id, method === 'POST' ? ids : [], method === 'DELETE' ? ids : [], false);
    }
    await save(id, [], [], true);
    return 'ok';
  }

  /** A call in somebody's name. A token that was just refused is renewed once. */
  private async as(
    person: Person,
    backend: Backend,
    method: string,
    path: string,
    body?: unknown,
  ): Promise<Record<string, unknown> | Refusal> {
    for (let round = 0; round < 2; round++) {
      const token = await this.accessOf(person, backend);
      if (token === 'again' || token === 'unavailable') return token;
      const answer = await this.api(method, path, token.value, body);
      if (answer !== 'again') return answer;
      this.tokens.delete(person.user);
    }
    return 'unavailable';
  }

  private async accessOf(person: Person, backend: Backend): Promise<{ value: string } | 'again' | 'unavailable'> {
    const kept = this.tokens.get(person.user);
    if (kept !== undefined && kept.until > this.now() && kept.refresh === person.token) return kept;
    let refresh = person.token;
    for (let round = 0; round < 2 && refresh !== null; round++) {
      const used: string = refresh;
      const answer = await this.tokenCall({ grant_type: 'refresh_token', refresh_token: used, client_id: this.keys.spotifyId ?? '' });
      if (answer === 'unavailable') return answer;
      const renewed = answer !== 'refused';
      if (renewed && (answer.refresh === undefined || answer.refresh === used)) return this.keep(person, answer, used);
      const current = (await backend.rpc('renew_music_token', {
        p_user: person.user,
        p_old: used,
        p_new: renewed ? answer.refresh ?? null : null,
      }, null)) as string | null;
      if (renewed) return this.keep(person, answer, current ?? used);
      // refused, but another call has put a new one there meanwhile: try that
      refresh = current;
    }
    return 'again';
  }

  private keep(person: Person, token: { value: string; until: number }, refresh: string): { value: string } {
    // the next step of this call asks with the same person
    person.token = refresh;
    this.tokens.set(person.user, { value: token.value, until: token.until, refresh });
    return token;
  }

  private async tokenCall(
    form: Record<string, string>,
  ): Promise<{ value: string; until: number; refresh?: string; scopes: string[] } | 'refused' | 'unavailable'> {
    if (this.quietUntil > this.now()) return 'unavailable';
    try {
      const res = await this.fetcher('https://accounts.spotify.com/api/token', {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: new URLSearchParams(form).toString(),
        signal: AbortSignal.timeout(CALL_MS),
      });
      const body = (await res.json().catch(() => ({}))) as Record<string, unknown>;
      // only this one is about the person; a wrong client id is ours to mend and must not sign anybody out
      if (!res.ok) return body.error === 'invalid_grant' ? 'refused' : 'unavailable';
      if (typeof body.access_token !== 'string') return 'unavailable';
      return {
        value: body.access_token,
        until: this.now() + (Number(body.expires_in ?? 3600) - 60) * 1000,
        refresh: typeof body.refresh_token === 'string' ? body.refresh_token : undefined,
        scopes: typeof body.scope === 'string' ? body.scope.split(' ').filter(Boolean) : [],
      };
    } catch {
      return 'unavailable';
    }
  }

  private async api(method: string, path: string, token: string, body?: unknown): Promise<Record<string, unknown> | Refusal> {
    if (this.quietUntil > this.now()) return 'unavailable';
    try {
      const res = await this.fetcher(`https://api.spotify.com/v1/${path}`, {
        method,
        headers: { Authorization: `Bearer ${token}`, ...(body === undefined ? {} : { 'Content-Type': 'application/json' }) },
        body: body === undefined ? undefined : JSON.stringify(body),
        signal: AbortSignal.timeout(CALL_MS),
      });
      if (res.ok && res.status !== 204) return (await res.json()) as Record<string, unknown>;
      await res.body?.cancel();
      if (res.status === 204) return {};
      if (res.status === 429) {
        const wait = Number(res.headers.get('retry-after') ?? 30);
        this.quietUntil = this.now() + (Number.isFinite(wait) ? Math.max(wait, 1) : 30) * 1000;
      }
      if (res.status === 401) return 'again';
      if (res.status === 403) return 'not_listed';
      return res.status === 404 ? 'gone' : 'unavailable';
    } catch {
      return 'unavailable';
    }
  }
}

const uri = (id: string) => `spotify:track:${id}`;

function hundreds(ids: string[]): string[][] {
  return Array.from({ length: Math.ceil(ids.length / BATCH) }, (_, i) => ids.slice(i * BATCH, (i + 1) * BATCH));
}

function found(item: unknown): Found | undefined {
  const body = item as Record<string, unknown> | null | undefined;
  const track = body ? spotifyTrackOf(body) : undefined;
  return track !== undefined && typeof body?.id === 'string' && SPOTIFY_ID.test(body.id)
    ? { service: 'spotify', id: body.id, ...track }
    : undefined;
}

type Span = 'year' | 'half' | 'month' | 'apart';
interface Common {
  both: (Found & { span: Span })[];
  /** For each of the two what the other plays a lot. */
  tips: Record<string, Found[]>;
}

const same = (a: Found, b: Found) => a.id === b.id || sameSong(a, b);

/** What is on both people's lists, the ones both like most first, and up to three songs each that only the other knows. */
export function common(people: { user: string; lists: Found[][] }[]): Common {
  const [one, two] = people;
  const all = (lists: Found[][]) => lists.flat().filter((song, i, songs) => songs.findIndex((s) => same(s, song)) === i);
  const place = (song: Found, lists: Found[][]) =>
    Math.min(...lists.map((list) => list.findIndex((s) => same(s, song))).filter((n) => n >= 0));
  const spanOf = (song: Found): Span => {
    const on = [2, 1, 0].find((range) => people.every((p) => p.lists[range].some((s) => same(s, song))));
    return on === undefined ? 'apart' : (['month', 'half', 'year'] as const)[on];
  };
  const both = all(one.lists).filter((song) => two.lists.some((list) => list.some((s) => same(s, song))))
    .sort((a, b) => place(a, one.lists) + place(a, two.lists) - place(b, one.lists) - place(b, two.lists))
    .slice(0, BOTH_MAX).map((song) => ({ ...song, span: spanOf(song) }));
  const unknown = (to: Found[][], from: Found[][]) =>
    from[0].filter((song) => !to.some((list) => list.some((s) => same(s, song)))).slice(0, TIPS);
  return { both, tips: { [one.user]: unknown(one.lists, two.lists), [two.user]: unknown(two.lists, one.lists) } };
}

const row = (song: Found) => shown([song])[0];

/** The actions of a signed-in person. Every answer has a `state`: ok, off, again, not_listed or unavailable. */
export async function accountAction(
  body: Record<string, unknown>,
  userId: string,
  accounts: SpotifyAccounts,
  deps: { backend: Backend; keys: MusicKeys },
): Promise<Response | null> {
  const { backend, keys } = deps;
  if (!['connect', 'now', 'recent', 'common', 'playlist_create'].includes(String(body.action))) return null;
  const answer = (state: string, more: Record<string, unknown> = {}) => json({ state, ...more }, 200);
  if (!keys.spotifyId || !(await partOn('spotify_account', backend))) return answer('off');
  const who = async (need: string) => (await backend.rpc('music_access', { p_user: userId, p_need: need }, null)) as Person[];

  switch (body.action) {
    case 'connect': {
      const { code, verifier, redirect } = body;
      const given = typeof code === 'string' && code !== '' && code.length <= 2000 && typeof verifier === 'string' &&
        /^[A-Za-z0-9._~-]{43,128}$/.test(verifier) && typeof redirect === 'string' && REDIRECTS.includes(redirect);
      if (!given) return json({ message: 'FLOVE:INVALID:code' }, 400);
      const account = await accounts.signIn(code, verifier, redirect);
      if (typeof account === 'string') return answer(account === 'refused' ? 'again' : account);
      await backend.rpc('save_music_account', { p_user: userId, p_token: account.refresh, p_scopes: account.scopes }, null);
      accounts.forget(userId);
      return answer('ok');
    }
    case 'now': {
      const [person] = await who(body.mine === true ? 'mine' : 'now');
      if (person === undefined) return answer('off');
      const listening = await accounts.nowOf(person, backend);
      if (typeof listening === 'string') return answer(listening);
      if (listening === null) return answer('ok');
      return answer('ok', {
        song: row(listening.song),
        playing: listening.playing,
        position_ms: listening.positionMs,
        // the phone counts back from its own clock
        age_ms: Math.max(0, accounts.age(listening)),
      });
    }
    case 'recent': {
      const [person] = await who('recent');
      if (person === undefined) return answer('off');
      const songs = await accounts.recentOf(person, backend);
      if (typeof songs === 'string') return answer(songs);
      return answer('ok', { songs: songs.map(({ song, times }) => ({ ...row(song), times })) });
    }
    case 'common': {
      const people = await who('common');
      if (people.length !== 2) return answer('off');
      let result = (await backend.rpc('music_common_kept', { p_user: userId }, null)) as Common | null;
      if (result === null) {
        const lists = await Promise.all(people.map((person) => accounts.topOf(person, backend)));
        const refused = lists.findIndex((l) => typeof l === 'string');
        // whose Spotify it was is not said: "again" is only for me
        if (refused >= 0) return answer(people[refused].me ? lists[refused] as string : 'unavailable');
        result = common(people.map((person, i) => ({ user: person.user, lists: lists[i] as Found[][] })));
        await backend.rpc('save_music_common', { p_user: userId, p_result: result }, null);
      }
      return answer('ok', {
        both: result.both.map((song) => ({ ...row(song), span: song.span })),
        tips: (result.tips[userId] ?? []).map(row),
      });
    }
    default: {
      const [person] = await who('playlist');
      if (person === undefined) return answer('again');
      const made = await accounts.createPlaylist(person, backend, body.language === 'de' ? 'de' : 'en');
      if (typeof made === 'string') return answer(made);
      await backend.rpc('save_music_playlist', { p_user: userId, p_playlist: made.id, p_added: [], p_removed: [], p_done: false }, null);
      // what doesn't fit into this call follows with the next run
      await accounts.syncPlaylist(person, backend, false);
      return answer('ok');
    }
  }
}

/** The database's call every ten minutes, for the playlists where something changed. */
export async function syncPlaylists(
  req: Request,
  accounts: SpotifyAccounts,
  deps: { backend: Backend; keys: MusicKeys; hookSecret: string | undefined },
): Promise<Response> {
  if (req.method !== 'POST') return json({ error: 'method' }, 405);
  if (!sameSecret(req.headers.get('x-flove-hook'), deps.hookSecret)) return json({ error: 'unauthorized' }, 401);
  const body = (await req.json().catch(() => null)) as { users?: unknown } | null;
  const users = Array.isArray(body?.users) ? body.users.filter((u): u is string => typeof u === 'string').slice(0, 20) : [];
  let synced = 0;
  for (const user of deps.keys.spotifyId ? users : []) {
    try {
      const [person] = (await deps.backend.rpc('music_access', { p_user: user, p_need: 'playlist' }, null)) as Person[];
      if (person !== undefined && await accounts.syncPlaylist(person, deps.backend, true) === 'ok') synced++;
    } catch {
      console.error('a playlist could not be synced');
    }
  }
  return json({ synced }, 200);
}
