import assert from 'node:assert/strict';
import { FcmClient, isPermanentFailure, parseServiceAccount, signAssertion } from './fcm.ts';

function b64(bytes: ArrayBuffer | Uint8Array): string {
  const view = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let binary = '';
  for (const byte of view) binary += String.fromCharCode(byte);
  return btoa(binary);
}

async function generateAccount() {
  const pair = await crypto.subtle.generateKey(
    { name: 'RSASSA-PKCS1-v1_5', modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: 'SHA-256' },
    true,
    ['sign', 'verify'],
  );
  const pkcs8 = await crypto.subtle.exportKey('pkcs8', pair.privateKey);
  const pem = `-----BEGIN PRIVATE KEY-----\n${b64(pkcs8).match(/.{1,64}/g)?.join('\n')}\n-----END PRIVATE KEY-----\n`;
  return {
    account: { project_id: 'flove-test', client_email: 'push@flove-test.iam.example', private_key: pem },
    publicKey: pair.publicKey,
  };
}

Deno.test('the service account secret is accepted as base64 JSON or as plain JSON', () => {
  const json = JSON.stringify({ project_id: 'p', client_email: 'e@x', private_key: 'k', type: 'service_account' });
  assert.equal(parseServiceAccount(btoa(json)).project_id, 'p');
  assert.equal(parseServiceAccount(json).client_email, 'e@x');
});

Deno.test('an incomplete service account is refused', () => {
  assert.throws(() => parseServiceAccount(btoa('{"project_id":"p"}')), /incomplete/);
});

Deno.test('dead tokens are permanent failures; other errors are not', () => {
  assert.equal(isPermanentFailure('UNREGISTERED', ''), true);
  assert.equal(isPermanentFailure('INVALID_ARGUMENT', 'The registration token is not a valid FCM registration token'), true);
  assert.equal(isPermanentFailure('INVALID_ARGUMENT', 'Invalid value at message.data'), false, 'a bad message is not a dead token');
  assert.equal(isPermanentFailure('UNAVAILABLE', ''), false);
});

Deno.test('the assertion is an RS256 JWT for the Firebase messaging scope', async () => {
  const { account, publicKey } = await generateAccount();
  const jwt = await signAssertion(account, 1_800_000_000);
  const [header, claims, signature] = jwt.split('.');
  const decode = (part: string) => JSON.parse(atob(part.replace(/-/g, '+').replace(/_/g, '/')));
  assert.deepEqual(decode(header), { alg: 'RS256', typ: 'JWT' });
  assert.equal(decode(claims).scope, 'https://www.googleapis.com/auth/firebase.messaging');
  assert.equal(decode(claims).iss, account.client_email);
  assert.equal(decode(claims).exp - decode(claims).iat, 3600);
  const sig = Uint8Array.from(atob(signature.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));
  const ok = await crypto.subtle.verify(
    'RSASSA-PKCS1-v1_5',
    publicKey,
    sig,
    new TextEncoder().encode(`${header}.${claims}`),
  );
  assert.equal(ok, true);
});

type Call = { url: string; init?: RequestInit };

function fakeFetch(handlers: ((call: Call) => Response | undefined)[]) {
  const calls: Call[] = [];
  const fetcher = async (url: string, init?: RequestInit) => {
    const call = { url, init };
    calls.push(call);
    for (const handler of handlers) {
      const response = handler(call);
      if (response) return response;
    }
    throw new Error(`unexpected request to ${url}`);
  };
  return { fetcher, calls };
}

const oauth = (call: Call) =>
  call.url === 'https://oauth2.googleapis.com/token'
    ? new Response(JSON.stringify({ access_token: 'access-1', expires_in: 3600 }), { status: 200 })
    : undefined;

Deno.test('an UNREGISTERED token is reported as permanent, with the access token sent', async () => {
  const { account } = await generateAccount();
  const { fetcher, calls } = fakeFetch([
    oauth,
    () =>
      new Response(
        JSON.stringify({
          error: { status: 'NOT_FOUND', message: 'gone', details: [{ errorCode: 'UNREGISTERED' }] },
        }),
        { status: 404 },
      ),
  ]);
  const client = new FcmClient(account, fetcher, () => 1_000_000);
  const result = await client.send('dead-token', {
    message: { token: 'dead-token', android: { priority: 'HIGH', ttl: '1s' }, data: {} },
  });
  assert.deepEqual(result, { ok: false, permanent: true, code: 'UNREGISTERED' });
  const send = calls.find((c) => c.url.includes('messages:send'));
  assert.equal(send?.url, 'https://fcm.googleapis.com/v1/projects/flove-test/messages:send');
  assert.equal((send?.init?.headers as Record<string, string>).Authorization, 'Bearer access-1');
});

Deno.test('the OAuth token is reused until shortly before it expires', async () => {
  const { account } = await generateAccount();
  let now = 1_000_000;
  const { fetcher, calls } = fakeFetch([oauth, () => new Response('{}', { status: 200 })]);
  const client = new FcmClient(account, fetcher, () => now);
  const message = { message: { token: 't', android: { priority: 'HIGH' as const, ttl: '1s' }, data: {} } };
  assert.deepEqual(await client.send('t', message), { ok: true });
  assert.deepEqual(await client.send('t', message), { ok: true });
  assert.equal(calls.filter((c) => c.url.includes('oauth2')).length, 1, 'one exchange for two sends');
  now += 3600 * 1000;
  await client.send('t', message);
  assert.equal(calls.filter((c) => c.url.includes('oauth2')).length, 2, 'a new one after expiry');
});

Deno.test('a 503 from FCM is transient: the token is kept', async () => {
  const { account } = await generateAccount();
  const { fetcher } = fakeFetch([
    oauth,
    () => new Response(JSON.stringify({ error: { status: 'UNAVAILABLE', message: 'busy' } }), { status: 503 }),
  ]);
  const client = new FcmClient(account, fetcher, () => 1_000_000);
  const result = await client.send('t', { message: { token: 't', android: { priority: 'HIGH', ttl: '1s' }, data: {} } });
  assert.deepEqual(result, { ok: false, permanent: false, code: 'UNAVAILABLE' });
});
