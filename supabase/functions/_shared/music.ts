// The Edge Function `music`: what a shared link is, and what is switched on (docs/design/14-music.md 3 and 4.4).
// Nothing here logs a title, an id or a link.
import { forCaller, json } from './account.ts';
import type { Backend } from './backend.ts';

export type Service = 'spotify' | 'youtube';
export type Fetch = (input: string, init?: RequestInit) => Promise<Response>;

export interface MusicKeys {
  spotifyId?: string;
  spotifySecret?: string;
  youtubeKey?: string;
}

export type Link = { service: Service; id: string } | { short: string };

interface Track {
  title: string;
  artist?: string;
  cover?: { url: string; w?: number; h?: number };
  durationMs?: number;
}

/** A track as a search found it. */
export interface Found extends Track {
  service: Service;
  id: string;
}

/** What a service said: the track, that it has no such track, or nothing we can use. */
type Answer = Track | 'not_found' | 'unavailable';

const MAX_TEXT = 2000;
/** With a key first; when that takes too long there is still time for the open address. */
const KEY_MS = 2500;
const OPEN_MS = 4000;
const SHORT_MS = 3000;

/** While typing the person waits for this one. */
const SEARCH_MS = 4000;
const PAGE = 10;
/** Spotify gives no results behind the thousandth; nobody scrolls that far. */
const MAX_OFFSET = 200;
const MATCH_DAYS = 30;
/** The same recording is as long, give or take the silence at its end. */
const SAME_MS = 5000;
const CLOSE_MS = 20_000;

export const SPOTIFY_ID = /^[A-Za-z0-9]{22}$/;
const YOUTUBE_ID = /^[A-Za-z0-9_-]{11}$/;
const YOUTUBE_HOSTS = ['music.youtube.com', 'www.youtube.com', 'youtube.com', 'm.youtube.com'];

/** The first https address of a text as a song, by the same rules as `SongLink` on the phone. */
export function readLink(text: string): Link | null {
  const address = /https:\/\/[^\s<>"']+/i.exec(text)?.[0].replace(/[).,!?;:\]]+$/, '');
  const parts = address === undefined ? null : /^https:\/\/([^/?#]+)([^?#]*)(?:\?([^#]*))?/i.exec(address);
  if (!parts) return null;
  const host = parts[1].toLowerCase();
  const path = parts[2].replace(/\/$/, '');
  if (host === 'open.spotify.com') {
    const id = /^(?:\/intl-[a-z-]+)?\/track\/([^/]+)$/.exec(path)?.[1];
    return id !== undefined && SPOTIFY_ID.test(id) ? { service: 'spotify', id } : null;
  }
  if (host === 'spotify.link') {
    const short = /^\/([A-Za-z0-9]+)$/.exec(path)?.[1];
    return short === undefined ? null : { short };
  }
  let id: string | undefined;
  if (host === 'youtu.be') id = path.slice(1);
  if (YOUTUBE_HOSTS.includes(host) && path === '/watch') {
    id = (parts[3] ?? '').split('&').find((pair) => pair.startsWith('v='))?.slice(2);
  }
  return id !== undefined && YOUTUBE_ID.test(id) ? { service: 'youtube', id } : null;
}

const EXTRAS =
  /\s*[([](?:the\s+)?(?:official|offizielles?|lyrics?|audio|visuali[sz]er|hd|hq|4k|mv|m\/v)(?:\s+(?:official|music|musik|lyrics?|audio|video|visuali[sz]er|clip|hd|hq|4k))*[)\]]/gi;

/** A video's title and channel as a song's title and artist: "Lale - Lanterns (Official Video)" is Lanterns by Lale. */
export function cleanTitle(title: string, channel?: string): { title: string; artist?: string } {
  const plain = title.replace(EXTRAS, '').replace(/\s+/g, ' ').trim() || title.trim();
  const topic = channel !== undefined && / - Topic$/.test(channel);
  const artist = channel?.replace(/ - Topic$/, '').replace(/VEVO$/, '').trim() || undefined;
  // the channels that YouTube Music makes itself have the bare title already
  const split = topic ? null : /^(.+?) [-–—] (.+)$/.exec(plain);
  if (!split) return { title: plain, artist };
  if (artist !== undefined && split[2].toLowerCase() === artist.toLowerCase()) return { title: split[1], artist };
  return { title: split[2], artist: split[1] };
}

/** PT1H2M3S in milliseconds. */
export function durationMs(iso: unknown): number | undefined {
  const parts = typeof iso === 'string' ? /^PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?$/.exec(iso) : null;
  if (!parts) return undefined;
  const seconds = Number(parts[1] ?? 0) * 3600 + Number(parts[2] ?? 0) * 60 + Number(parts[3] ?? 0);
  return seconds > 0 ? seconds * 1000 : undefined;
}

function text(value: unknown): string | undefined {
  return typeof value === 'string' && value.trim() !== '' ? value.trim().slice(0, 300) : undefined;
}

function positive(value: unknown): number | undefined {
  return typeof value === 'number' && value >= 1 ? Math.round(value) : undefined;
}

function coverOf(url: unknown, w: unknown, h: unknown): Track['cover'] {
  return typeof url === 'string' && url.startsWith('https://') && url.length <= 500
    ? { url, w: positive(w), h: positive(h) }
    : undefined;
}

export class Music {
  private token: { value: string; until: number } | undefined;

  constructor(private readonly keys: MusicKeys, private readonly fetcher: Fetch, private readonly now: () => number) {}

  age(at: string): number {
    return this.now() - Date.parse(at);
  }

  /** Follows a short link by one step, without going there. Null: it leads to no song. Throws when nobody answers. */
  async follow(short: string): Promise<Link | null> {
    const res = await this.fetcher(`https://spotify.link/${short}`, { redirect: 'manual', signal: AbortSignal.timeout(SHORT_MS) });
    await res.body?.cancel();
    if (res.status >= 500) throw new Error('short link');
    const link = readLink(res.headers.get('location') ?? '');
    return link !== null && 'service' in link && link.service === 'spotify' ? link : null;
  }

  async lookUp(service: Service, id: string): Promise<Answer> {
    const known = await quiet(() => service === 'spotify' ? this.spotifyTrack(id) : this.youtubeVideo(id));
    if (typeof known === 'object') return known;
    return await quiet(() => service === 'spotify' ? this.spotifyOpen(id) : this.youtubeOpen(id));
  }

  private async spotifyTrack(id: string): Promise<Answer> {
    const body = await this.spotifyApi(`tracks/${id}`, KEY_MS);
    return typeof body === 'string' ? body : spotifyTrackOf(body) ?? 'unavailable';
  }

  /** Asks Spotify with the app's own key; the token is kept for as long as it lasts. */
  private async spotifyApi(path: string, ms: number): Promise<Record<string, unknown> | 'not_found' | 'unavailable'> {
    const { spotifyId, spotifySecret } = this.keys;
    if (!spotifyId || !spotifySecret) return 'unavailable';
    const signal = AbortSignal.timeout(ms);
    if (this.token === undefined || this.token.until <= this.now()) {
      this.token = undefined;
      const res = await this.fetcher('https://accounts.spotify.com/api/token', {
        method: 'POST',
        headers: {
          Authorization: `Basic ${btoa(`${spotifyId}:${spotifySecret}`)}`,
          'Content-Type': 'application/x-www-form-urlencoded',
        },
        body: 'grant_type=client_credentials',
        signal,
      });
      if (!res.ok) return await refused(res);
      const body = (await res.json()) as { access_token: string; expires_in: number };
      // a minute early, so it never runs out on the way
      this.token = { value: body.access_token, until: this.now() + (body.expires_in - 60) * 1000 };
    }
    const res = await this.fetcher(`https://api.spotify.com/v1/${path}`, {
      headers: { Authorization: `Bearer ${this.token.value}` },
      signal,
    });
    if (res.status === 401) this.token = undefined;
    if (!res.ok) return await refused(res);
    return (await res.json()) as Record<string, unknown>;
  }

  /** Ten tracks of Spotify, from the [offset]th on. */
  async searchSpotify(query: string, offset: number): Promise<Found[] | 'unavailable'> {
    const body = await quiet(() =>
      this.spotifyApi(`search?type=track&limit=${PAGE}&offset=${offset}&q=${encodeURIComponent(query)}`, SEARCH_MS)
    );
    if (typeof body === 'string') return 'unavailable';
    const items = (body.tracks as { items?: unknown[] } | undefined)?.items ?? [];
    return items.flatMap((item) => {
      const id = (item as { id?: unknown } | null)?.id;
      const track = item === null ? undefined : spotifyTrackOf(item as Record<string, unknown>);
      return track !== undefined && typeof id === 'string' && SPOTIFY_ID.test(id) ? [{ service: 'spotify' as const, id, ...track }] : [];
    });
  }

  /** Ten music videos, with their lengths from a second call; without those the songs still show. */
  async searchYoutube(query: string): Promise<Found[] | 'unavailable'> {
    const body = await quiet(() =>
      this.youtubeApi(
        `search?part=snippet&type=video&videoCategoryId=10&maxResults=${PAGE}&q=${encodeURIComponent(query)}`,
        SEARCH_MS,
      )
    );
    if (typeof body === 'string') return 'unavailable';
    const found = ((body.items ?? []) as { id?: { videoId?: unknown }; snippet?: Snippet }[]).flatMap((item) => {
      const id = item.id?.videoId;
      // titles come with HTML entities in a search, unlike in videos.list
      const track = videoOf(item.snippet, undefined, plainText);
      return track !== undefined && typeof id === 'string' && YOUTUBE_ID.test(id) ? [{ service: 'youtube' as const, id, ...track }] : [];
    });
    if (found.length === 0) return found;
    const lengths = await quiet(() =>
      this.youtubeApi(`videos?part=contentDetails&id=${found.map((f) => f.id).join(',')}`, KEY_MS)
    );
    if (typeof lengths !== 'string') {
      for (const item of (lengths.items ?? []) as { id?: string; contentDetails?: { duration?: unknown } }[]) {
        const one = found.find((f) => f.id === item.id);
        if (one) one.durationMs = durationMs(item.contentDetails?.duration);
      }
    }
    return found;
  }

  private async youtubeApi(path: string, ms: number): Promise<Record<string, unknown> | 'not_found' | 'unavailable'> {
    if (!this.keys.youtubeKey) return 'unavailable';
    const res = await this.fetcher(`https://www.googleapis.com/youtube/v3/${path}`, {
      // in a header, so that the key is in no address
      headers: { 'X-Goog-Api-Key': this.keys.youtubeKey },
      signal: AbortSignal.timeout(ms),
    });
    return res.ok ? (await res.json()) as Record<string, unknown> : await refused(res);
  }

  private async youtubeVideo(id: string): Promise<Answer> {
    const body = await this.youtubeApi(`videos?part=snippet,contentDetails&id=${id}`, KEY_MS);
    if (typeof body === 'string') return body;
    const item = (body.items as { snippet?: Snippet; contentDetails?: { duration?: unknown } }[] | undefined)?.[0];
    return videoOf(item?.snippet, item?.contentDetails?.duration) ?? 'not_found';
  }

  private async spotifyOpen(id: string): Promise<Answer> {
    const body = await this.oembed(
      `https://open.spotify.com/oembed?url=${encodeURIComponent(`https://open.spotify.com/track/${id}`)}`,
    );
    if (typeof body === 'string') return body;
    const title = text(body.title);
    return title === undefined ? 'unavailable' : { title, cover: body.cover };
  }

  private async youtubeOpen(id: string): Promise<Answer> {
    const body = await this.oembed(
      `https://www.youtube.com/oembed?format=json&url=${encodeURIComponent(`https://www.youtube.com/watch?v=${id}`)}`,
    );
    if (typeof body === 'string') return body;
    const title = text(body.title);
    return title === undefined ? 'unavailable' : { ...cleanTitle(title, text(body.author)), cover: body.cover };
  }

  private async oembed(
    address: string,
  ): Promise<{ title: unknown; author: unknown; cover: Track['cover'] } | 'not_found' | 'unavailable'> {
    const res = await this.fetcher(address, { signal: AbortSignal.timeout(OPEN_MS) });
    if (!res.ok) return await refused(res);
    const body = (await res.json()) as Record<string, unknown>;
    return {
      title: body.title,
      author: body.author_name,
      cover: coverOf(body.thumbnail_url, body.thumbnail_width, body.thumbnail_height),
    };
  }
}

interface Snippet {
  title?: unknown;
  channelTitle?: unknown;
  thumbnails?: Record<string, { url?: unknown; width?: unknown; height?: unknown }>;
}

export function spotifyTrackOf(body: Record<string, unknown>): Track | undefined {
  const title = text(body.name);
  if (title === undefined) return undefined;
  const image = (body.album as { images?: { url?: unknown; width?: unknown; height?: unknown }[] } | undefined)?.images?.[0];
  return {
    title,
    artist: text(((body.artists ?? []) as { name?: unknown }[]).map((a) => text(a.name)).filter(Boolean).join(', ')),
    cover: coverOf(image?.url, image?.width, image?.height),
    durationMs: positive(body.duration_ms),
  };
}

function videoOf(snippet: Snippet | undefined, duration: unknown, read = (words: string) => words): Track | undefined {
  const title = text(snippet?.title);
  if (title === undefined) return undefined;
  const channel = text(snippet?.channelTitle);
  const pictures = snippet?.thumbnails ?? {};
  const picture = pictures.maxres ?? pictures.standard ?? pictures.high ?? pictures.medium;
  return {
    ...cleanTitle(read(title), channel === undefined ? undefined : read(channel)),
    cover: coverOf(picture?.url, picture?.width, picture?.height),
    durationMs: durationMs(duration),
  };
}

const ENTITIES: Record<string, string> = { amp: '&', lt: '<', gt: '>', quot: '"', '#39': "'" };

function plainText(words: string): string {
  return words.replace(/&(amp|lt|gt|quot|#39);/g, (_, name: string) => ENTITIES[name]);
}

/** A title or artist to compare: no case, accents, brackets, "feat." or signs. */
export function bare(words: string | undefined): string {
  return (words ?? '')
    .normalize('NFKD').replace(/\p{M}/gu, '').toLowerCase()
    .replace(/[([](?:feat|ft|with|prod)[^)\]]*[)\]]/g, ' ')
    .replace(/\s(?:feat|ft)\.? .*$/, ' ')
    .replace(/[^\p{L}\p{N}]+/gu, ' ').trim();
}

function sameArtist(a: string | undefined, b: string | undefined): boolean {
  const [one, two] = [bare(a), bare(b)];
  return one !== '' && two !== '' && (` ${one} `.includes(` ${two} `) || ` ${two} `.includes(` ${one} `));
}

function apart(a: Track, b: Track): number | undefined {
  return a.durationMs === undefined || b.durationMs === undefined ? undefined : Math.abs(a.durationMs - b.durationMs);
}

/** Two results of one song: the same title and artist, and as long as each other when both lengths are known. */
export function sameSong(a: Track, b: Track): boolean {
  return bare(a.title) !== '' && bare(a.title) === bare(b.title) && sameArtist(a.artist, b.artist) && (apart(a, b) ?? 0) <= SAME_MS;
}

/** The Spotify version of a video among what a search found: a sure one first, else the closest that may be it. */
export function bestMatch(video: Track, found: Found[]): { track: Found; sure: boolean } | null {
  const sure = found.find((f) => sameSong(video, f));
  if (sure) return { track: sure, sure: true };
  const maybe = found.find((f) => {
    const [a, b] = [bare(video.title), bare(f.title)];
    const titles = a !== '' && b !== '' && (` ${a} `.includes(` ${b} `) || ` ${b} `.includes(` ${a} `));
    return titles && (sameArtist(video.artist, f.artist) || a.includes(bare(f.artist))) && (apart(video, f) ?? 0) <= CLOSE_MS;
  });
  return maybe ? { track: maybe, sure: false } : null;
}

async function refused(res: Response): Promise<'not_found' | 'unavailable'> {
  await res.body?.cancel();
  return res.status === 400 || res.status === 404 ? 'not_found' : 'unavailable';
}

/** A service that is slow, down or talks nonsense never fails the call: the song can be sent with own words. */
async function quiet<T>(work: () => Promise<T | 'unavailable'>): Promise<T | 'unavailable'> {
  try {
    return await work();
  } catch {
    return 'unavailable';
  }
}

async function saveTrack(backend: Backend, service: Service, id: string, track: Track): Promise<void> {
  await backend.rpc('save_music_track', {
    p_service: service,
    p_external_id: id,
    p_title: track.title,
    p_artist: track.artist ?? null,
    p_cover_url: track.cover?.url ?? null,
    p_cover_w: track.cover?.w ?? null,
    p_cover_h: track.cover?.h ?? null,
    p_duration_ms: track.durationMs ?? null,
  }, null);
}

export const shown = (found: Found[]) =>
  found.map((f) => ({
    service: f.service,
    external_id: f.id,
    title: f.title,
    artist: f.artist,
    cover_url: f.cover?.url,
    cover_w: f.cover?.w,
    cover_h: f.cover?.h,
    duration_ms: f.durationMs,
  }));

export async function partOn(name: string, backend: Backend): Promise<boolean> {
  return ((await backend.rpc('music_switches', { p_names: [name] }, null)) as Record<string, boolean>)[name] === true;
}

/** `state`: ok, off (no key or switched off), unavailable (try again) or used_up (YouTube, with `back_at`). */
async function search(
  body: { query?: unknown; service?: unknown; offset?: unknown },
  music: Music,
  keys: MusicKeys,
  backend: Backend,
): Promise<Response> {
  const query = typeof body.query === 'string' ? body.query.normalize('NFC').toLowerCase().replace(/\s+/g, ' ').trim() : '';
  if (query.length < 2 || query.length > 100) return json({ message: 'FLOVE:INVALID:query' }, 400);
  const youtube = body.service === 'youtube';
  const offset = typeof body.offset === 'number' && !youtube ? Math.min(Math.max(Math.floor(body.offset), 0), MAX_OFFSET) : 0;
  const answer = (state: string, results: Found[] = [], more: Record<string, unknown> = {}) =>
    json({ state, results: shown(results), ...more }, 200);
  const keyed = youtube ? keys.youtubeKey : keys.spotifyId && keys.spotifySecret;
  if (!keyed || !(await partOn(youtube ? 'youtube_search' : 'spotify_search', backend))) return answer('off');

  const cacheKey = (from: number) => from === 0 ? query : `${query} +${from}`;
  const cached = async (service: Service, from: number) =>
    (await backend.rpc('music_search_cached', { p_service: service, p_query: cacheKey(from) }, null)) as Found[] | null;
  const keep = (service: Service, found: Found[]) =>
    backend.rpc('save_music_search', { p_service: service, p_query: cacheKey(offset), p_results: found }, null);

  if (!youtube) {
    let found = await cached('spotify', offset);
    if (found === null) {
      const fresh = await music.searchSpotify(query, offset);
      if (fresh === 'unavailable') return answer(fresh);
      await keep('spotify', found = fresh);
    }
    return answer('ok', found, { more: found.length === PAGE && offset + PAGE <= MAX_OFFSET });
  }
  let videos = await cached('youtube', 0);
  if (videos === null) {
    const turn = (await backend.rpc('take_music_search', { p_service: 'youtube' }, null)) as { ok: boolean; back_at: string };
    if (!turn.ok) return answer('used_up', [], { back_at: turn.back_at });
    const fresh = await music.searchYoutube(query);
    if (fresh === 'unavailable') return answer(fresh);
    await keep('youtube', videos = fresh);
  }
  // a song that Spotify's list shows already stays one row, Spotify's
  const spotify = (await cached('spotify', 0)) ?? [];
  return answer('ok', videos.filter((v) => !spotify.some((s) => sameSong(v, s))), { more: false });
}

/** The Spotify version of a YouTube Music song. The answer is kept, "there is none" too. */
async function match(id: unknown, music: Music, keys: MusicKeys, backend: Backend): Promise<Response> {
  if (typeof id !== 'string' || !YOUTUBE_ID.test(id)) return json({ message: 'FLOVE:INVALID:link' }, 400);
  const read = async () =>
    (await backend.rpc('music_track', { p_service: 'youtube', p_external_id: id }, null)) as
      | { title: string; artist?: string | null; duration_ms?: number | null; matched_at?: string | null; spotify?: unknown }
      | null;
  const kept = await read();
  if (kept?.matched_at && music.age(kept.matched_at) < MATCH_DAYS * 86_400_000) {
    return json({ state: 'ok', spotify: kept.spotify ?? null }, 200);
  }
  if (!keys.spotifyId || !keys.spotifySecret || !(await partOn('spotify_search', backend))) return json({ state: 'off' }, 200);
  let video: Track;
  if (kept) {
    video = { title: kept.title, artist: kept.artist ?? undefined, durationMs: kept.duration_ms ?? undefined };
  } else {
    const track = await music.lookUp('youtube', id);
    if (typeof track === 'string') return json({ state: 'unavailable' }, 200);
    await saveTrack(backend, 'youtube', id, video = track);
  }
  const found = await music.searchSpotify([video.artist, video.title].filter(Boolean).join(' ').slice(0, 100), 0);
  if (found === 'unavailable') return json({ state: found }, 200);
  const best = bestMatch(video, found);
  if (best) await saveTrack(backend, 'spotify', best.track.id, best.track);
  await backend.rpc('save_music_match', {
    p_youtube_id: id,
    p_spotify_id: best?.track.id ?? null,
    p_sure: best?.sure ?? null,
  }, null);
  return json({ state: 'ok', spotify: (await read())?.spotify ?? null }, 200);
}

async function resolve(shared: unknown, music: Music, backend: Backend): Promise<Response> {
  if (typeof shared !== 'string' || shared.length > MAX_TEXT) return json({ message: 'FLOVE:INVALID:link' }, 400);
  let link = readLink(shared);
  if (link !== null && 'short' in link) link = await music.follow(link.short);
  if (link === null || 'short' in link) return json({ message: 'FLOVE:INVALID:link' }, 400);
  const { service, id } = link;
  const track = await music.lookUp(service, id);
  if (typeof track === 'string') return json({ service, external_id: id, lookup: track }, 200);
  await saveTrack(backend, service, id, track);
  return json({
    service,
    external_id: id,
    lookup: 'ok',
    title: track.title,
    artist: track.artist,
    cover_url: track.cover?.url,
  }, 200);
}

/** One boolean per part that needs a key: the key is there, and nobody switched the part off. */
async function config(keys: MusicKeys, backend: Backend): Promise<Response> {
  const spotify = Boolean(keys.spotifyId);
  const parts: Record<string, boolean> = {
    spotify_search: spotify && Boolean(keys.spotifySecret),
    youtube_search: Boolean(keys.youtubeKey),
    spotify_play: spotify,
    spotify_account: spotify,
    listen_together: spotify,
  };
  const on = (await backend.rpc('music_switches', { p_names: Object.keys(parts) }, null)) as Record<string, boolean>;
  return json(Object.fromEntries(Object.entries(parts).map(([name, key]) => [name, key && on[name] === true])), 200);
}

/** The person's own Spotify (spotify_account.ts). Null: that action is not one of its. */
export type AccountActions = (body: Record<string, unknown>, userId: string) => Promise<Response | null>;

export function handleMusic(
  req: Request,
  music: Music,
  deps: { backend: Backend; keys: MusicKeys; account?: AccountActions },
): Promise<Response> {
  return forCaller(req, 'music', deps.backend, async (_token, userId) => {
    const body = (await req.json().catch(() => null)) as
      | { action?: unknown; text?: unknown; query?: unknown; service?: unknown; offset?: unknown; id?: unknown }
      | null;
    switch (body?.action) {
      case 'resolve':
        return await resolve(body.text, music, deps.backend);
      case 'search':
        return await search(body, music, deps.keys, deps.backend);
      case 'match':
        return await match(body.id, music, deps.keys, deps.backend);
      case 'config':
        return await config(deps.keys, deps.backend);
      default:
        return (body && await deps.account?.(body, userId)) || json({ message: 'FLOVE:INVALID:action' }, 400);
    }
  });
}
