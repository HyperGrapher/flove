// The parts of the Supabase HTTP APIs that the account functions need, with the service role key. A small interface, so
// the tests run without a server.

export interface FileRef {
  bucket: string;
  path: string;
}

export interface Backend {
  /** The account a token belongs to, asked from the auth server; null when the token is not valid (any more). */
  userId(token: string): Promise<string | null>;
  /** Calls a database function: as the owner of [token], or with the service role when it is null. */
  rpc(name: string, args: Record<string, unknown>, token: string | null): Promise<unknown>;
  removeFiles(files: FileRef[]): Promise<void>;
  upload(file: FileRef, body: string, contentType: string): Promise<void>;
  /** The names of the files in a folder, the last by name first. */
  list(bucket: string, folder: string): Promise<string[]>;
  /** Links for files of one bucket, by path; a file that does not exist is left out. */
  sign(bucket: string, paths: string[], seconds: number): Promise<Map<string, string>>;
  deleteUser(userId: string): Promise<void>;
}

/** A call the server refused; `code` is the FLOVE code when the database raised one. */
export class BackendError extends Error {
  constructor(readonly status: number, readonly code: string | null) {
    super(`backend call failed with ${status}`);
    this.name = 'BackendError';
  }
}

type Fetch = (input: string, init?: RequestInit) => Promise<Response>;

/** The storage API takes at most this many files per call. */
const BATCH = 500;

export function batches<T>(items: T[], size = BATCH): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < items.length; i += size) out.push(items.slice(i, i + size));
  return out;
}

export function createBackend(
  baseUrl: string,
  serviceKey: string,
  fetcher: Fetch = (input, init) => fetch(input, init),
): Backend {
  const base = baseUrl.replace(/\/$/, '');

  async function call(path: string, init: RequestInit, token: string = serviceKey): Promise<Response> {
    const res = await fetcher(`${base}${path}`, {
      ...init,
      headers: {
        apikey: serviceKey,
        Authorization: `Bearer ${token}`,
        'Content-Type': 'application/json',
        ...(init.headers ?? {}),
      },
    });
    if (!res.ok) {
      const text = await res.text().catch(() => '');
      throw new BackendError(res.status, /FLOVE:([A-Z_]+(?::[a-z_]+)?)/.exec(text)?.[1] ?? null);
    }
    return res;
  }

  return {
    async userId(token) {
      try {
        const res = await call('/auth/v1/user', { method: 'GET' }, token);
        return ((await res.json()) as { id?: string }).id ?? null;
      } catch (error) {
        if (error instanceof BackendError && (error.status === 401 || error.status === 403)) return null;
        throw error;
      }
    },

    async rpc(name, args, token) {
      const res = await call(`/rest/v1/rpc/${name}`, { method: 'POST', body: JSON.stringify(args) }, token ?? serviceKey);
      const text = await res.text();
      return text === '' ? null : JSON.parse(text);
    },

    async removeFiles(files) {
      for (const bucket of new Set(files.map((file) => file.bucket))) {
        const paths = files.filter((file) => file.bucket === bucket).map((file) => file.path);
        for (const prefixes of batches(paths)) {
          await call(`/storage/v1/object/${bucket}`, { method: 'DELETE', body: JSON.stringify({ prefixes }) });
        }
      }
    },

    async upload(file, body, contentType) {
      await call(`/storage/v1/object/${file.bucket}/${file.path}`, {
        method: 'POST',
        body,
        headers: { 'Content-Type': contentType, 'x-upsert': 'true' },
      });
    },

    async list(bucket, folder) {
      const res = await call(`/storage/v1/object/list/${bucket}`, {
        method: 'POST',
        body: JSON.stringify({ prefix: folder, limit: 20, sortBy: { column: 'name', order: 'desc' } }),
      });
      return ((await res.json()) as { name: string }[]).map((row) => row.name);
    },

    async sign(bucket, paths, seconds) {
      const links = new Map<string, string>();
      for (const batch of batches(paths)) {
        const res = await call(`/storage/v1/object/sign/${bucket}`, {
          method: 'POST',
          body: JSON.stringify({ expiresIn: seconds, paths: batch }),
        });
        for (const row of (await res.json()) as { path: string; signedURL: string | null }[]) {
          if (row.signedURL) links.set(row.path, `${base}/storage/v1${row.signedURL}`);
        }
      }
      return links;
    },

    async deleteUser(userId) {
      try {
        await call(`/auth/v1/admin/users/${userId}`, { method: 'DELETE' });
      } catch (error) {
        // already gone: a second try after a lost answer
        if (!(error instanceof BackendError && error.status === 404)) throw error;
      }
    },
  };
}
