import * as Crypto from 'expo-crypto';
import * as SecureStore from 'expo-secure-store';
import { normalizeConnection, relayDesktopURL, type Connection, type DirectConnection } from './desktop.ts';
import { pairDesktop, parsePairedConnection, type PairingOffer } from './remote-pairing.ts';
import { MobileError } from './network.ts';
import { getPublishWorkspace } from './publish-tasks.ts';

const directKey = 'kinpage.desktop.connection.v1';
const listKey = 'kinpage.desktop.list.v1';
const pendingKey = 'kinpage.desktop.pairing.pending.v1';
const pairedPrefix = 'kinpage.desktop.paired.v1.';
const keychainOptions = { keychainAccessible: SecureStore.WHEN_UNLOCKED_THIS_DEVICE_ONLY };
const direct = 'direct';
type DesktopList = { active: string | null; paired: string[] };
type PendingPairing = { key: string; token: string };
let changes: Promise<unknown> = Promise.resolve();

function change<T>(work: () => Promise<T>): Promise<T> {
  const result = changes.then(work);
  changes = result.catch(() => {});
  return result;
}

async function read<T>(key: string): Promise<T | null> {
  const raw = await SecureStore.getItemAsync(key, keychainOptions);
  return raw ? JSON.parse(raw) as T : null;
}

function write(key: string, value: unknown) {
  return SecureStore.setItemAsync(key, JSON.stringify(value), keychainOptions);
}

function remove(key: string) {
  return SecureStore.deleteItemAsync(key, keychainOptions);
}

async function readList(): Promise<DesktopList> {
  return await read<DesktopList>(listKey) ?? { active: direct, paired: [] };
}

async function lookup(key: string): Promise<Connection | null> {
  if (key === direct) return getDirectConnection();
  const record = await read<unknown>(pairedPrefix + key);
  return record === null ? null : parsePairedConnection(record);
}

export async function getConnection(): Promise<Connection | null> {
  const { active } = await readList();
  return active ? lookup(active) : null;
}

export async function getDirectConnection(): Promise<DirectConnection | null> {
  const connection = await read<DirectConnection>(directKey);
  return connection ? normalizeConnection(connection.origin, connection.username, connection.password) : null;
}

export async function listConnections() {
  const { active, paired } = await readList();
  const keys = [...paired, direct];
  const records = await Promise.all(keys.map(lookup));
  return keys.flatMap((key, index) => {
    const connection = records[index];
    return connection ? [{ key, active: active === key, connection }] : [];
  });
}

export function storeConnection(connection: DirectConnection) {
  return change(async () => {
    const list = await readList();
    await write(directKey, connection);
    await write(listKey, { ...list, active: direct });
  });
}

export function selectConnection(key: string) {
  return change(async () => {
    const list = await readList();
    if ((key !== direct && !list.paired.includes(key)) || !await lookup(key)) throw new MobileError('desktop_mismatch');
    await write(listKey, { ...list, active: key });
  });
}

export function forgetConnection(key = direct) {
  return change(async () => {
    const list = await readList();
    if (key !== direct && !list.paired.includes(key)) return;
    await write(listKey, {
      active: key === list.active ? null : list.active,
      paired: list.paired.filter((saved) => saved !== key),
    });
    await remove(key === direct ? directKey : pairedPrefix + key);
  });
}

export function savePairedDesktop(offer: PairingOffer, deviceName: string) {
  return change(async () => {
    const identity = relayDesktopURL(offer.origin, offer.relayHost);
    const key = await Crypto.digestStringAsync(Crypto.CryptoDigestAlgorithm.SHA256, identity);
    const pending = await read<PendingPairing>(pendingKey);
    const list = await readList();
    const existing = await lookup(key);
    if (pending?.key !== key && existing && 'relayHost' in existing) {
      try {
        await getPublishWorkspace(existing);
        await write(listKey, { active: key, paired: [key, ...list.paired.filter((saved) => saved !== key)] });
        return existing;
      } catch (error) {
        if (!(error instanceof MobileError) || error.code !== 'pairing_revoked') throw error;
      }
    }
    const token = pending?.key === key ? pending.token : await newDeviceToken();
    await write(pendingKey, { key, token });
    const connection = await pairDesktop(offer, token, deviceName);
    await write(pairedPrefix + key, connection);
    await write(listKey, { active: key, paired: [key, ...list.paired.filter((saved) => saved !== key)] });
    await remove(pendingKey);
    return connection;
  });
}

async function newDeviceToken() {
  const bytes = await Crypto.getRandomBytesAsync(32);
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
}
