// Account deletion, the data export and the nightly file clean-up (docs/design/02-backend.md 4.12).
import type { Backend, FileRef } from './backend.ts';
import { BackendError } from './backend.ts';
import { sameSecret } from './handler.ts';

/** Deleting needs a password or Google sign-in this recent, read from the token itself. */
export const REAUTH_SECONDS = 10 * 60;
/** Links in an export, and the export itself, work this long. */
export const LINK_SECONDS = 7 * 24 * 60 * 60;
/** Asked again this soon, the last export is answered instead of a new one (D-288). */
export const EXPORT_AGAIN_SECONDS = 10 * 60;
/** More rounds than a night should ever need; the next night goes on. */
const PURGE_ROUNDS = 20;

export function json(body: unknown, status: number): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function bearer(req: Request): string | null {
  return /^Bearer (\S+)$/i.exec(req.headers.get('authorization') ?? '')?.[1] ?? null;
}

/**
 * When the person last proved who they are, in seconds: the newest `amr` entry of the token. Refreshing a session keeps
 * the old time. Only for tokens the auth server has just confirmed; the signature is not checked here.
 */
export function signedInAt(token: string): number | null {
  try {
    const part = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const claims = JSON.parse(atob(part.padEnd(Math.ceil(part.length / 4) * 4, '='))) as {
      amr?: { timestamp?: unknown }[];
    };
    const times = (claims.amr ?? []).map((entry) => entry.timestamp).filter((t) => typeof t === 'number');
    return times.length === 0 ? null : Math.max(...times);
  } catch {
    return null;
  }
}

/** Runs [work] for the signed-in caller; every failure is a `FLOVE:` code the app knows, and never shows details. */
export async function forCaller(
  req: Request,
  name: string,
  backend: Backend,
  work: (token: string, userId: string) => Promise<Response>,
): Promise<Response> {
  if (req.method !== 'POST') return json({ message: 'FLOVE:INVALID:method' }, 405);
  const token = bearer(req);
  try {
    const userId = token === null ? null : await backend.userId(token);
    if (token === null || userId === null) return json({ message: 'FLOVE:UNAUTHORIZED' }, 401);
    return await work(token, userId);
  } catch (error) {
    console.error(`${name} failed`, error instanceof BackendError ? error.status : error instanceof Error ? error.name : 'unknown');
    return json({ message: 'FLOVE:UNAVAILABLE' }, 500);
  }
}

/** Unpair, then the files, then the account. Each step can be repeated, so a failed call is simply sent again. */
export function deleteAccount(req: Request, backend: Backend, now: () => Date): Promise<Response> {
  return forCaller(req, 'delete-account', backend, async (token, userId) => {
    const proof = signedInAt(token);
    if (proof === null || now().getTime() / 1000 - proof > REAUTH_SECONDS) {
      return json({ message: 'FLOVE:REAUTH_REQUIRED' }, 403);
    }
    try {
      // a tester's Test partner is an account of its own, which nobody could remove afterwards
      await backend.rpc('dev_remove_partner', {}, token);
    } catch (error) {
      // FORBIDDEN: no tester, which is everybody on production. NOT_FOUND: no Test partner.
      if (!(error instanceof BackendError && (error.code === 'FORBIDDEN' || error.code === 'NOT_FOUND'))) throw error;
    }
    try {
      await backend.rpc('unpair', {}, token);
    } catch (error) {
      if (!(error instanceof BackendError && error.code === 'NOT_PAIRED')) throw error;
    }
    await backend.removeFiles((await backend.rpc('account_files', { p_user: userId }, null)) as FileRef[]);
    await backend.deleteUser(userId);
    return json({ deleted: true }, 200);
  });
}

function isFile(value: unknown): value is FileRef {
  const file = value as Partial<FileRef> | null;
  return typeof file === 'object' && file !== null && typeof file.bucket === 'string' &&
    typeof file.path === 'string' && Object.keys(file).length === 2;
}

/** Every `{bucket, path}` in the document. */
export function filesIn(value: unknown): FileRef[] {
  if (isFile(value)) return [value];
  if (Array.isArray(value)) return value.flatMap(filesIn);
  if (typeof value === 'object' && value !== null) return Object.values(value).flatMap(filesIn);
  return [];
}

/** The document with each file replaced by its link, or null when the file is gone. */
export function withLinks(value: unknown, links: Map<string, string>): unknown {
  if (isFile(value)) return links.get(`${value.bucket}/${value.path}`) ?? null;
  if (Array.isArray(value)) return value.map((item) => withLinks(item, links));
  if (typeof value === 'object' && value !== null) {
    return Object.fromEntries(Object.entries(value).map(([key, item]) => [key, withLinks(item, links)]));
  }
  return value;
}

/**
 * When an export was made and in which couple state, from its name: {yyyyMMddHHmmss}-{membership stamp}.json, UTC.
 */
function exportOf(name: string): { made: number; stamp: string } | null {
  const match = /^(\d{4})(\d\d)(\d\d)(\d\d)(\d\d)(\d\d)-(\d+)\.json$/.exec(name);
  if (!match) return null;
  const [year, month, day, hour, minute, second] = match.slice(1, 7).map(Number);
  return { made: Date.UTC(year, month - 1, day, hour, minute, second), stamp: match[7] };
}

/**
 * The link to an export the caller made a moment ago, so that a loop can't fill the bucket. Not one from before an
 * unpair or a new pairing: it would hold something else.
 */
async function recentExport(backend: Backend, userId: string, stamp: string, now: Date): Promise<Response | null> {
  for (const name of await backend.list('exports', userId)) {
    const found = exportOf(name);
    if (found === null || found.stamp !== stamp) continue;
    const made = found.made;
    if (now.getTime() - made >= EXPORT_AGAIN_SECONDS * 1000) continue;
    const path = `${userId}/${name}`;
    const expires = new Date(made + LINK_SECONDS * 1000);
    const left = Math.floor((expires.getTime() - now.getTime()) / 1000);
    const url = (await backend.sign('exports', [path], left)).get(path);
    if (url) return json({ url, expires_at: expires.toISOString() }, 200);
  }
  return null;
}

/** Collects what the caller may read (as the caller), adds photo links, and answers with a link to the file. */
export function exportData(req: Request, backend: Backend, now: () => Date): Promise<Response> {
  return forCaller(req, 'export-data', backend, async (token, userId) => {
    // read before the document: a change in between only means that the next call builds a new one
    const stamp = String(await backend.rpc('membership_stamp', {}, token));
    const recent = await recentExport(backend, userId, stamp, now());
    if (recent) return recent;
    const document = await backend.rpc('export_my_data', {}, token);
    const files = filesIn(document);
    const links = new Map<string, string>();
    for (const bucket of new Set(files.map((file) => file.bucket))) {
      const paths = [...new Set(files.filter((file) => file.bucket === bucket).map((file) => file.path))];
      for (const [path, url] of await backend.sign(bucket, paths, LINK_SECONDS)) links.set(`${bucket}/${path}`, url);
    }
    const expires = new Date(now().getTime() + LINK_SECONDS * 1000);
    const body = { photo_links_work_until: expires.toISOString(), ...(withLinks(document, links) as object) };
    const path = `${userId}/${now().toISOString().replace(/\D/g, '').slice(0, 14)}-${stamp}.json`;
    await backend.upload({ bucket: 'exports', path }, JSON.stringify(body, null, 2), 'application/json');
    const url = (await backend.sign('exports', [path], LINK_SECONDS)).get(path);
    if (!url) throw new Error('no link for the export');
    return json({ url, expires_at: expires.toISOString() }, 200);
  });
}

/** Called by Postgres every night with the hook secret: deletes files whose couple or account is gone, and old exports. */
export async function purgeFiles(req: Request, backend: Backend, hookSecret: string | undefined): Promise<Response> {
  if (req.method !== 'POST') return json({ error: 'method' }, 405);
  if (!sameSecret(req.headers.get('x-flove-hook'), hookSecret)) return json({ error: 'unauthorized' }, 401);
  try {
    let removed = 0;
    for (let round = 0; round < PURGE_ROUNDS; round++) {
      const files = (await backend.rpc('purge_orphans', {}, null)) as FileRef[];
      if (files.length === 0) break;
      await backend.removeFiles(files);
      removed += files.length;
    }
    return json({ removed }, 200);
  } catch (error) {
    console.error('purge-files failed', error instanceof BackendError ? error.status : 'unknown');
    return json({ error: 'failed' }, 500);
  }
}
