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

/** What a service said: the track, that it has no such track, or nothing we can use. */
type Answer = Track | 'not_found' | 'unavailable';

const MAX_TEXT = 2000;
/** With a key first; when that takes too long there is still time for the open address. */
const KEY_MS = 2500;
const OPEN_MS = 4000;
const SHORT_MS = 3000;

const SPOTIFY_ID = /^[A-Za-z0-9]{22}$/;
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
    const { spotifyId, spotifySecret } = this.keys;
    if (!spotifyId || !spotifySecret) return 'unavailable';
    const signal = AbortSignal.timeout(KEY_MS);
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
    const res = await this.fetcher(`https://api.spotify.com/v1/tracks/${id}`, {
      headers: { Authorization: `Bearer ${this.token.value}` },
      signal,
    });
    if (res.status === 401) this.token = undefined;
    if (!res.ok) return await refused(res);
    const body = (await res.json()) as {
      name?: unknown;
      artists?: { name?: unknown }[];
      album?: { images?: { url?: unknown; width?: unknown; height?: unknown }[] };
      duration_ms?: unknown;
    };
    const title = text(body.name);
    if (title === undefined) return 'unavailable';
    const image = body.album?.images?.[0];
    return {
      title,
      artist: text((body.artists ?? []).map((a) => text(a.name)).filter(Boolean).join(', ')),
      cover: coverOf(image?.url, image?.width, image?.height),
      durationMs: positive(body.duration_ms),
    };
  }

  private async youtubeVideo(id: string): Promise<Answer> {
    if (!this.keys.youtubeKey) return 'unavailable';
    const res = await this.fetcher(`https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails&id=${id}`, {
      // in a header, so that the key is in no address
      headers: { 'X-Goog-Api-Key': this.keys.youtubeKey },
      signal: AbortSignal.timeout(KEY_MS),
    });
    if (!res.ok) return await refused(res);
    type Picture = { url?: unknown; width?: unknown; height?: unknown };
    const body = (await res.json()) as {
      items?: {
        snippet?: { title?: unknown; channelTitle?: unknown; thumbnails?: Record<string, Picture> };
        contentDetails?: { duration?: unknown };
      }[];
    };
    const item = body.items?.[0];
    const title = text(item?.snippet?.title);
    if (title === undefined) return 'not_found';
    const pictures = item?.snippet?.thumbnails ?? {};
    const picture = pictures.maxres ?? pictures.standard ?? pictures.high ?? pictures.medium;
    return {
      ...cleanTitle(title, text(item?.snippet?.channelTitle)),
      cover: coverOf(picture?.url, picture?.width, picture?.height),
      durationMs: durationMs(item?.contentDetails?.duration),
    };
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

async function refused(res: Response): Promise<'not_found' | 'unavailable'> {
  await res.body?.cancel();
  return res.status === 400 || res.status === 404 ? 'not_found' : 'unavailable';
}

/** A service that is slow, down or talks nonsense never fails the call: the song can be sent with own words. */
async function quiet(work: () => Promise<Answer>): Promise<Answer> {
  try {
    return await work();
  } catch {
    return 'unavailable';
  }
}

async function resolve(shared: unknown, music: Music, backend: Backend): Promise<Response> {
  if (typeof shared !== 'string' || shared.length > MAX_TEXT) return json({ message: 'FLOVE:INVALID:link' }, 400);
  let link = readLink(shared);
  if (link !== null && 'short' in link) link = await music.follow(link.short);
  if (link === null || 'short' in link) return json({ message: 'FLOVE:INVALID:link' }, 400);
  const { service, id } = link;
  const track = await music.lookUp(service, id);
  if (typeof track === 'string') return json({ service, external_id: id, lookup: track }, 200);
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

export function handleMusic(req: Request, music: Music, deps: { backend: Backend; keys: MusicKeys }): Promise<Response> {
  return forCaller(req, 'music', deps.backend, async () => {
    const body = (await req.json().catch(() => null)) as { action?: unknown; text?: unknown } | null;
    switch (body?.action) {
      case 'resolve':
        return await resolve(body.text, music, deps.backend);
      case 'config':
        return await config(deps.keys, deps.backend);
      default:
        return json({ message: 'FLOVE:INVALID:action' }, 400);
    }
  });
}
