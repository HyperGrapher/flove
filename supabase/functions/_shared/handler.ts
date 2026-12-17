// The HTTP side of send-push: only Postgres (pg_net) may call it, with the shared hook secret in x-flove-hook.
import type { PushOutcome } from './push.ts';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Constant-time comparison of the header with the secret (no early exit on the first different character). */
export function sameSecret(
  given: string | null,
  expected: string | undefined,
): boolean {
  if (!given || !expected || given.length !== expected.length) return false;
  let difference = 0;
  for (let i = 0; i < given.length; i++) {
    difference |= given.charCodeAt(i) ^ expected.charCodeAt(i);
  }
  return difference === 0;
}

export interface HookDeps {
  hookSecret: string | undefined;
  process: (id: string) => Promise<PushOutcome>;
}

function json(
  body: unknown,
  status: number,
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

export async function handlePushHook(
  req: Request,
  deps: HookDeps,
): Promise<Response> {
  if (req.method !== 'POST') return json({ error: 'method' }, 405);
  if (!sameSecret(req.headers.get('x-flove-hook'), deps.hookSecret)) {
    return json({ error: 'unauthorized' }, 401);
  }

  let body: unknown;
  try {
    body = await req.json();
  } catch {
    return json({ error: 'body' }, 400);
  }
  const id = (body as { outbox_id?: unknown } | null)?.outbox_id;
  if (typeof id !== 'string' || !UUID.test(id)) return json({ error: 'outbox_id' }, 400);

  try {
    return json({ outcome: await deps.process(id) }, 200);
  } catch (error) {
    // the class name only: messages can contain tokens or hosts
    console.error('send-push failed', error instanceof Error ? error.name : 'unknown');
    return json({ error: 'failed' }, 500);
  }
}
