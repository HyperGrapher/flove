// Firebase Cloud Messaging HTTP v1 with the service account (docs/design/09-notifications.md, 02-backend.md 6).
// The OAuth access token is a JWT signed with RS256 (WebCrypto), exchanged once and cached until shortly before expiry.
import type { FcmMessage, PushSender, SendResult } from './push.ts';

const SCOPE = 'https://www.googleapis.com/auth/firebase.messaging';
const TOKEN_URL = 'https://oauth2.googleapis.com/token';

export interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

/** The function secret FCM_SERVICE_ACCOUNT holds the service account JSON, base64-encoded (supabase.yml). */
export function parseServiceAccount(secret: string): ServiceAccount {
  const trimmed = secret.trim();
  const text = trimmed.startsWith('{') ? trimmed : decodeBase64Utf8(trimmed);
  const json = JSON.parse(text) as Partial<ServiceAccount>;
  if (!json.project_id || !json.client_email || !json.private_key) {
    throw new Error('service account is incomplete');
  }
  return {
    project_id: json.project_id,
    client_email: json.client_email,
    private_key: json.private_key,
  };
}

function decodeBase64Utf8(value: string): string {
  const binary = atob(value);
  const bytes = Uint8Array.from(binary, (char) => char.charCodeAt(0));
  return new TextDecoder().decode(bytes);
}

function pemToDer(pem: string): ArrayBuffer {
  const body = pem
    .replace(/-----BEGIN [^-]+-----/g, '')
    .replace(/-----END [^-]+-----/g, '')
    .replace(/\s+/g, '');
  const bytes = Uint8Array.from(atob(body), (char) => char.charCodeAt(0));
  return bytes.buffer;
}

function base64url(bytes: Uint8Array): string {
  let binary = '';
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function base64urlJson(value: unknown): string {
  return base64url(new TextEncoder().encode(JSON.stringify(value)));
}

/** The JWT assertion for the token exchange (valid for one hour). */
export async function signAssertion(
  account: ServiceAccount,
  nowSeconds: number,
): Promise<string> {
  const header = base64urlJson({ alg: 'RS256', typ: 'JWT' });
  const claims = base64urlJson({
    iss: account.client_email,
    scope: SCOPE,
    aud: TOKEN_URL,
    iat: nowSeconds,
    exp: nowSeconds + 3600,
  });
  const input = `${header}.${claims}`;
  const key = await crypto.subtle.importKey(
    'pkcs8',
    pemToDer(account.private_key),
    { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
    false,
    ['sign'],
  );
  const signature = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, new TextEncoder().encode(input));
  return `${input}.${base64url(new Uint8Array(signature))}`;
}

type Fetch = (
  input: string,
  init?: RequestInit,
) => Promise<Response>;

/**
 * An FCM error that means "this token is dead": delete that token only. A bad message in general
 * (INVALID_ARGUMENT for something other than the token) must not delete every device, so it is retried instead.
 */
export function isPermanentFailure(
  code: string,
  message: string,
): boolean {
  if (code === 'UNREGISTERED') return true;
  return code === 'INVALID_ARGUMENT' && /registration token/i.test(message);
}

async function describeError(res: Response): Promise<{ code: string; message: string }> {
  try {
    const json = (await res.json()) as {
      error?: { status?: string; message?: string; details?: { errorCode?: string }[] };
    };
    const detailed = json.error?.details?.find((detail) => detail.errorCode)?.errorCode;
    return {
      code: detailed ?? json.error?.status ?? String(res.status),
      message: json.error?.message ?? '',
    };
  } catch {
    return { code: String(res.status), message: '' };
  }
}

export class FcmClient implements PushSender {
  private cached: { token: string; expiresAt: number } | null = null;

  constructor(
    private readonly account: ServiceAccount,
    private readonly fetcher: Fetch = (input, init) => fetch(input, init),
    private readonly now: () => number = () => Date.now(),
  ) {}

  async accessToken(): Promise<string> {
    if (this.cached && this.cached.expiresAt > this.now()) return this.cached.token;
    const assertion = await signAssertion(this.account, Math.floor(this.now() / 1000));
    const res = await this.fetcher(TOKEN_URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
        assertion,
      }),
    });
    if (!res.ok) throw new Error(`token exchange failed with ${res.status}`);
    const json = (await res.json()) as { access_token: string; expires_in: number };
    // refresh five minutes early
    this.cached = { token: json.access_token, expiresAt: this.now() + (json.expires_in - 300) * 1000 };
    return json.access_token;
  }

  async send(
    token: string,
    message: FcmMessage,
  ): Promise<SendResult> {
    const access = await this.accessToken();
    const res = await this.fetcher(
      `https://fcm.googleapis.com/v1/projects/${this.account.project_id}/messages:send`,
      {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${access}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ ...message, message: { ...message.message, token } }),
      },
    );
    if (res.ok) return { ok: true };
    if (res.status === 401) this.cached = null;
    const { code, message: text } = await describeError(res);
    return { ok: false, permanent: isPermanentFailure(code, text), code };
  }
}
