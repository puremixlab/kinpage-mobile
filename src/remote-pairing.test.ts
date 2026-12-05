import assert from 'node:assert/strict';
import test from 'node:test';
import { connectionIdentity } from './desktop.ts';
import { getPublishWorkspace } from './publish-tasks.ts';
import { pairDesktop, parsePairingLink } from './remote-pairing.ts';

const origin = 'https://relay.example.org';
const host = '1'.repeat(64);
const otherHost = '2'.repeat(64);
const code = 'a'.repeat(64);
const token = 'b'.repeat(64);
const desktopId = '52461525-6e36-4a93-9f30-9c0ea1bedd20';
const offer = `kinpage://pair?v=1&relay=${encodeURIComponent(origin)}&host=${host}&code=${code}`;

test('accepts a single versioned pairing offer from an HTTPS origin', () => {
  assert.deepEqual(parsePairingLink(offer), { origin, relayHost: host, code });
  for (const invalid of [offer + '&host=' + otherHost, offer + '#extra', offer.replace('v=1', 'v=2'),
    offer.replace('https%3A', 'http%3A'), offer.replace('relay.example.org', 'user%3Asecret%40relay.example.org'),
    offer.replace('relay.example.org', 'relay.example.org%2Fother'), offer.replace(code, 'abc')]) {
    assert.throws(() => parsePairingLink(invalid), { message: 'invalid_pairing_link' });
  }
});

test('sends the phone key only to the chosen relay and validates the desktop receipt', async () => {
  const pairing = parsePairingLink(offer);
  const connection = await pairDesktop(pairing, token, 'Phone A', async (url, init) => {
    assert.equal(url, `${origin}/remote/v1/desktops/${host}/pair`);
    assert.equal(init?.redirect, 'error');
    assert.equal(init?.credentials, 'omit');
    assert.equal(new Headers(init?.headers).get('Authorization'), 'Bearer ' + token);
    assert.deepEqual(JSON.parse(String(init?.body)), { code, name: 'Phone A' });
    return Response.json({ hostId: host, desktopId, name: 'Desktop A' }, { status: 201 });
  });
  assert.equal(connection.name, 'Desktop A');
  assert.notEqual(connectionIdentity(connection), connectionIdentity({ ...connection, relayHost: otherHost }));
  await assert.rejects(pairDesktop(pairing, token, 'Phone A', async () =>
    Response.json({ hostId: otherHost, desktopId, name: 'Desktop B' })), { message: 'desktop_mismatch' });
  await assert.rejects(pairDesktop({ ...pairing, origin: 'http://relay.example.org' }, token, 'Phone A', async () => {
    assert.fail('invalid origins must never receive the token');
  }), { message: 'invalid_pairing_link' });
});

test('remote workspace pins the paired identity and reports disconnection and revocation', async () => {
  const connection = { origin, relayHost: host, desktopId, token, name: 'Desktop A' };
  const workspace = await getPublishWorkspace(connection, async (url, init) => {
    assert.equal(url, `${origin}/remote/v1/desktops/${host}/mobile/workspace`);
    assert.equal(new Headers(init?.headers).get('Authorization'), 'Bearer ' + token);
    return Response.json({ desktopId, sites: [], publishTasksVersion: 1 });
  });
  assert.deepEqual(workspace, { desktopId, sites: [] });
  await assert.rejects(getPublishWorkspace(connection, async () =>
    Response.json({ desktopId: '084489ae-d241-48b9-b977-fe6b202a48d7', sites: [], publishTasksVersion: 1 })),
  { message: 'desktop_mismatch' });
  for (const [status, message] of [[401, 'pairing_revoked'], [503, 'network'], [504, 'timeout']] as const) {
    await assert.rejects(getPublishWorkspace(connection, async () => new Response(null, { status })), { message });
  }
});
