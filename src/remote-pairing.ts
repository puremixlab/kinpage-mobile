import { isUUID, parseDesktopJSON, relayDesktopURL, type PairedConnection } from './desktop.ts';
import { httpsURL, MobileError, requestText } from './network.ts';

export type PairingOffer = { origin: string; relayHost: string; code: string };
const keyPattern = /^[0-9a-f]{64}$/;
const forbiddenCharacters = /[\u0000-\u001f\u007f]/;

function relayOrigin(value: unknown): string | null {
  if (typeof value !== 'string' || value.length > 255 || !/^https:\/\/[^/?#]+\/?$/i.test(value)) return null;
  const url = httpsURL(value);
  return url && url.hostname && url.pathname === '/' ? url.origin : null;
}

function secret(value: unknown): value is string {
  return typeof value === 'string' && keyPattern.test(value);
}

function deviceName(value: unknown): value is string {
  return typeof value === 'string' && !!value.trim() && new TextEncoder().encode(value).length <= 160 &&
    !forbiddenCharacters.test(value);
}

export function parsePairingLink(raw: string): PairingOffer {
  const invalid = () => new MobileError('invalid_pairing_link');
  const link = raw.trim();
  if (link.length > 1024 || !link.startsWith('kinpage://pair?') || forbiddenCharacters.test(link) || link.includes('#')) {
    throw invalid();
  }
  const params = new URLSearchParams(link.slice('kinpage://pair?'.length));
  const keys = ['v', 'relay', 'host', 'code'];
  if (Array.from(params.keys()).length !== keys.length || keys.some((key) => params.getAll(key).length !== 1) ||
    params.get('v') !== '1') throw invalid();
  const origin = relayOrigin(params.get('relay'));
  const relayHost = params.get('host');
  const code = params.get('code');
  if (!origin || !secret(relayHost) || !secret(code)) throw invalid();
  return { origin, relayHost, code };
}

export function parsePairedConnection(value: unknown): PairedConnection {
  const record = value as Partial<PairedConnection> | null;
  const origin = relayOrigin(record?.origin);
  if (!origin || !record || !secret(record.relayHost) || !secret(record.token) ||
    !isUUID(record.desktopId) || !deviceName(record.name)) throw new MobileError('desktop_error');
  return { origin, relayHost: record.relayHost, desktopId: record.desktopId.toLowerCase(), name: record.name, token: record.token };
}

export async function pairDesktop(offer: PairingOffer, token: string, name: string, fetcher: typeof fetch = fetch): Promise<PairedConnection> {
  if (relayOrigin(offer.origin) !== offer.origin || !secret(offer.relayHost) || !secret(offer.code) || !secret(token)) {
    throw new MobileError('invalid_pairing_link');
  }
  name = name.trim();
  if (!deviceName(name)) throw new MobileError('invalid_device_name');
  const { response, text } = await requestText(fetcher, relayDesktopURL(offer.origin, offer.relayHost) + '/pair', {
    method: 'POST', redirect: 'error',
    headers: { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ code: offer.code, name }),
  }, 4096, 12_000);
  if (response.status === 403) throw new MobileError('invalid_pairing_code');
  if (response.status === 409) throw new MobileError('too_many_devices');
  if (response.status === 503) throw new MobileError('network');
  if (response.status === 504) throw new MobileError('timeout');
  if (!response.ok) throw new MobileError('desktop_error');
  const receipt = parseDesktopJSON(text) as { hostId?: unknown; desktopId?: unknown; name?: unknown } | null;
  if (receipt?.hostId !== offer.relayHost) throw new MobileError('desktop_mismatch');
  return parsePairedConnection({ origin: offer.origin, relayHost: offer.relayHost, token,
    desktopId: receipt.desktopId, name: receipt.name });
}
