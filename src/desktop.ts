import { httpsURL, MobileError, requestText } from './network.ts';

export type DirectConnection = { origin: string; username: string; password: string };
export type PairedConnection = { origin: string; relayHost: string; desktopId: string; name: string; token: string };
export type Connection = DirectConnection | PairedConnection;
export type DesktopSite = { id: string; name: string };
export type Publication = { articleId: string; cid: string };

export const publicGateway = 'https://eth.sucks';
const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const cidPattern = /^[a-z0-9]{32,120}$/i;

export function isUUID(value: unknown): value is string {
  return typeof value === 'string' && uuidPattern.test(value);
}

export function isCID(value: unknown): value is string {
  return typeof value === 'string' && cidPattern.test(value);
}

export function normalizeConnection(origin: string, username: string, password: string): DirectConnection {
  const url = httpsURL(origin);
  if (!url || url.pathname !== '/' || url.search || url.hash || url.origin.length > 255) {
    throw new MobileError('invalid_desktop_url');
  }
  const account = username.trim();
  if (!account || account.length > 80 || !password || password.length > 256 || /[:\x00-\x1f\x7f]/.test(account)) {
    throw new MobileError('invalid_credentials');
  }
  return { origin: url.origin, username: account, password };
}

export function relayDesktopURL(origin: string, host: string): string {
  return origin + '/remote/v1/desktops/' + host;
}

export function connectionIdentity(connection: Connection): string {
  return 'relayHost' in connection ? relayDesktopURL(connection.origin, connection.relayHost) : connection.origin;
}

export function connectionLabel(connection: Connection): string {
  return 'relayHost' in connection ? connection.name : connection.origin;
}

function desktopAuthorization(connection: Connection): string {
  if ('relayHost' in connection) return 'Bearer ' + connection.token;
  const credentials = new TextEncoder().encode(connection.username + ':' + connection.password);
  return 'Basic ' + btoa(String.fromCharCode(...credentials));
}

export function requestDesktop(
  connection: Connection,
  path: string,
  fetcher: typeof fetch,
  options: { method?: 'GET' | 'PUT' | 'POST'; headers?: Record<string, string>; body?: string } = {},
  timeoutMs = 12_000,
) {
  const base = 'relayHost' in connection ? connectionIdentity(connection) + '/mobile/' : connection.origin + '/v0/mobile/';
  return requestText(
    fetcher,
    base + path,
    {
      method: options.method ?? 'GET',
      redirect: 'error',
      headers: {
        Accept: 'application/json',
        ...options.headers,
        Authorization: desktopAuthorization(connection),
        ...(options.body !== undefined && { 'Content-Type': 'application/json' }),
      },
      body: options.body,
    },
    256 * 1024,
    timeoutMs,
  );
}

export function desktopRequestError(status: number, missing: string, connection?: Connection): MobileError {
  switch (status) {
    case 401: return new MobileError(connection && 'relayHost' in connection ? 'pairing_revoked' : 'auth_required');
    case 403: return new MobileError('auth_disabled');
    case 404: return new MobileError(missing);
    case 409: return new MobileError('article_conflict');
    case 410: return new MobileError('site_unavailable');
    case 412: return new MobileError('desktop_mismatch');
    case 422: return new MobileError('invalid_publication');
    case 502: return new MobileError('publish_failed');
    case 503: return new MobileError('network');
    case 504: return new MobileError('timeout');
    default: return new MobileError('desktop_error');
  }
}

export function parseDesktopJSON(text: string): unknown {
  try {
    return JSON.parse(text);
  } catch {
    throw new MobileError('desktop_unsupported');
  }
}

async function desktopRequest(
  connection: Connection,
  path: string,
  fetcher: typeof fetch,
  article?: { title: string; content: string },
): Promise<unknown> {
  const { response, text } = await requestDesktop(connection, path, fetcher,
    article ? { method: 'PUT', body: JSON.stringify(article) } : undefined,
    article ? 120_000 : undefined);
  if (!response.ok) throw desktopRequestError(response.status, article ? 'site_unavailable' : 'desktop_unsupported', connection);
  return parseDesktopJSON(text);
}

export async function listDesktopSites(connection: Connection, fetcher: typeof fetch = fetch): Promise<DesktopSite[]> {
  const sites = await desktopRequest(connection, 'sites', fetcher);
  if (!Array.isArray(sites) || sites.some((site) =>
    !site || !isUUID(site.id) || typeof site.name !== 'string'
  )) {
    throw new MobileError('desktop_unsupported');
  }
  return sites.map(({ id, name }) => ({ id, name }));
}

export async function publishArticle(
  connection: Connection,
  siteId: string,
  article: { id: string; title: string; content: string },
  fetcher: typeof fetch = fetch,
): Promise<Publication> {
  if (!isUUID(siteId) || !isUUID(article.id)) throw new MobileError('desktop_error');
  const path = 'sites/' + siteId + '/articles/' + article.id;
  const receipt = await desktopRequest(connection, path, fetcher, {
    title: article.title.trim(),
    content: article.content,
  }) as Partial<Publication> | null;
  if (!receipt || typeof receipt.articleId !== 'string' ||
    receipt.articleId.toLowerCase() !== article.id.toLowerCase() ||
    !isCID(receipt.cid)) {
    throw new MobileError('desktop_error');
  }
  return { articleId: receipt.articleId, cid: receipt.cid };
}

export function publishedURL(cid: string, articleId: string): string {
  return publicGateway + '/ipfs/' + cid + '/' + articleId.toUpperCase() + '/';
}
