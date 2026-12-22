// Outbox rows become FCM data messages (docs/design/09-notifications.md section 2) and retries (02-backend.md 4.4).
// Pure logic plus two ports (the outbox store and the sender), so the rules are unit tested without a network.

/** Failed tries wait 1, 2, 5, 15 and 60 minutes; after the fifth failure the row gives up. */
export const BACKOFF_SECONDS = [60, 120, 300, 900, 3600] as const;

export interface OutboxRow {
  id: string;
  user_id: string;
  kind: string;
  title_key: string;
  body_key: string;
  body_args: Record<string, string>;
  open_link: string | null;
  collapse_key: string | null;
  silent: boolean;
  /** Shown without sound or banner (a reminder in quiet hours). Missing on rows from an older database. */
  quiet?: boolean;
  attempts: number;
}

export interface FcmMessage {
  message: {
    token: string;
    android: {
      priority: 'HIGH' | 'NORMAL';
      ttl: string;
      collapse_key?: string;
    };
    data: Record<string, string>;
  };
}

/** Data-only message: the phone builds the notification in its own language (09-notifications.md section 2). */
export function buildMessage(
  row: OutboxRow,
  token: string,
): FcmMessage {
  return {
    message: {
      token,
      android: {
        // HIGH only for messages that show something; silent ones must not be deprioritised as "no visible effect"
        priority: row.silent ? 'NORMAL' : 'HIGH',
        ttl: '86400s',
        ...(row.collapse_key ? { collapse_key: row.collapse_key } : {}),
      },
      data: {
        v: '1',
        event_id: row.id,
        type: row.kind,
        title_key: row.title_key,
        body_key: row.body_key,
        args: JSON.stringify(row.body_args ?? {}),
        open: row.open_link ?? '',
        silent: String(row.silent),
        quiet: String(row.quiet === true),
      },
    },
  };
}

/** When the next try is due after the `attempts`-th failure, or null when the row gives up. */
export function nextAttemptAt(
  attempts: number,
  now: Date,
): Date | null {
  if (!Number.isInteger(attempts) || attempts < 1) return null;
  const delay = BACKOFF_SECONDS[attempts - 1];
  if (delay === undefined) return null;
  return new Date(now.getTime() + delay * 1000);
}

export interface OutboxUpdate {
  status: 'sent' | 'skipped' | 'failed';
  attempts: number;
  next_attempt_at: string | null;
  last_error: string | null;
  sent_at: string | null;
}

/** The database side: the service role talks to these through PostgREST (see db.ts). */
export interface OutboxStore {
  /** Moves a due `pending`/`failed` row to `sending` and returns it, or null when another run already has it. */
  claim(
    id: string,
    now: Date,
  ): Promise<OutboxRow | null>;
  tokens(userId: string): Promise<string[]>;
  removeToken(token: string): Promise<void>;
  finish(
    id: string,
    update: OutboxUpdate,
  ): Promise<void>;
}

export type SendResult =
  | { ok: true }
  | {
      ok: false;
      /** The token is dead (uninstalled app, invalid token): delete that token only. */
      permanent: boolean;
      code: string;
    };

/** The FCM side (fcm.ts in production, a fake in tests). */
export interface PushSender {
  send(
    token: string,
    message: FcmMessage,
  ): Promise<SendResult>;
}

export type PushOutcome = 'not_claimed' | 'skipped' | 'sent' | 'failed';

export interface ProcessDeps {
  store: OutboxStore;
  sender: PushSender;
  now: () => Date;
}

/**
 * Sends one outbox row to every device of its recipient.
 * - no claim (already sent, not due, unknown id): nothing to do
 * - no devices, or every device was removed as dead: `skipped`
 * - at least one device got it: `sent` (the other devices' errors do not matter)
 * - only transient errors: `failed` with the next attempt due, or given up after the last backoff step
 */
export async function processOutbox(
  id: string,
  deps: ProcessDeps,
): Promise<PushOutcome> {
  const now = deps.now();
  const row = await deps.store.claim(id, now);
  if (!row) return 'not_claimed';

  const tokens = await deps.store.tokens(row.user_id);
  if (tokens.length === 0) {
    await deps.store.finish(id, {
      status: 'skipped',
      attempts: row.attempts,
      next_attempt_at: null,
      last_error: 'NO_TOKENS',
      sent_at: null,
    });
    return 'skipped';
  }

  let delivered = 0;
  let transient = 0;
  let lastCode = '';
  for (const token of tokens) {
    const result = await deps.sender.send(token, buildMessage(row, token));
    if (result.ok) {
      delivered++;
    } else if (result.permanent) {
      await deps.store.removeToken(token);
    } else {
      transient++;
      lastCode = result.code;
    }
  }

  if (delivered > 0) {
    await deps.store.finish(id, {
      status: 'sent',
      attempts: row.attempts,
      next_attempt_at: null,
      last_error: null,
      sent_at: now.toISOString(),
    });
    return 'sent';
  }

  if (transient === 0) {
    // every device was dead and has been removed
    await deps.store.finish(id, {
      status: 'skipped',
      attempts: row.attempts,
      next_attempt_at: null,
      last_error: 'NO_TOKENS',
      sent_at: null,
    });
    return 'skipped';
  }

  const attempts = row.attempts + 1;
  const next = nextAttemptAt(attempts, now);
  await deps.store.finish(id, {
    status: 'failed',
    attempts,
    next_attempt_at: next ? next.toISOString() : null,
    last_error: lastCode || 'UNKNOWN',
    sent_at: null,
  });
  return 'failed';
}
