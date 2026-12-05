import {
  type Connection, type DesktopSite, desktopRequestError, isCID, isUUID, parseDesktopJSON, requestDesktop,
} from './desktop.ts';
import { httpsURL, MobileError } from './network.ts';

export type PublishWorkspace = {
  desktopId: string;
  sites: (DesktopSite & { canPublish: boolean })[];
  supportsImages?: true;
};

const publishStatuses = ['accepted', 'publishing', 'verifying', 'completed', 'failed'] as const;
export type PublishStatus = (typeof publishStatuses)[number];
export type PublishTask = {
  taskId: string;
  desktopId: string;
  siteId: string;
  siteName: string;
  title: string;
  articleId?: string;
  source: 'desktop' | 'mobile';
  status: PublishStatus;
  version: number;
  updatedAt: number;
  result?: { cid?: string; articleUrl?: string; hosted?: { cid: string; verifiedAt: number } };
  failure?: { code: string; message: string };
};

export type PublishRequest = {
  desktopId: string;
  operationId: string;
  siteId: string;
  articleId: string;
  title: string;
  content: string;
  imageBase64?: string;
};

export function isFinishedTask(task: PublishTask | null | undefined): boolean {
  return task?.status === 'completed' || task?.status === 'failed';
}

function object(value: unknown) {
  return value && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, unknown> : null;
}

function isDate(value: unknown): value is number {
  return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0 && value <= 8.64e15;
}

function parseResult(value: unknown): PublishTask['result'] {
  const result = object(value);
  if (!result) return undefined;
  const cid = isCID(result.cid) ? result.cid : undefined;
  const articleUrl = typeof result.articleUrl === 'string' ? httpsURL(result.articleUrl)?.href : undefined;
  const hosted = object(result.hosted);
  const verification = cid && hosted?.cid === cid && isDate(hosted.verifiedAt)
    ? { cid, verifiedAt: hosted.verifiedAt } : undefined;
  if (!cid && !articleUrl) return undefined;
  return { ...(cid && { cid }), ...(articleUrl && { articleUrl }), ...(verification && { hosted: verification }) };
}

function parseTask(value: unknown, desktopId: string): PublishTask {
  const task = object(value);
  if (!task) throw new MobileError('desktop_error');
  const { taskId, siteId, siteName, title, articleId, source, status, version, updatedAt } = task;
  const expectedDesktop = desktopId.toLowerCase();
  if (isUUID(task.desktopId) && task.desktopId.toLowerCase() !== expectedDesktop) throw new MobileError('desktop_mismatch');
  if (!isUUID(task.desktopId) || !isUUID(taskId) || !isUUID(siteId) || typeof siteName !== 'string' ||
    typeof title !== 'string' || (articleId !== undefined && !isUUID(articleId)) ||
    (source !== 'mobile' && source !== 'desktop') || !(publishStatuses as readonly unknown[]).includes(status) ||
    typeof version !== 'number' || !Number.isSafeInteger(version) || version < 1 || !isDate(updatedAt)) {
    throw new MobileError('desktop_error');
  }
  const result = parseResult(task.result);
  const failure = object(task.failure);
  const reason = typeof failure?.code === 'string' && typeof failure.message === 'string'
    ? { code: failure.code, message: failure.message } : undefined;
  if (status === 'failed' && !reason) throw new MobileError('desktop_error');
  return {
    taskId: taskId.toLowerCase(), desktopId: expectedDesktop, siteId, siteName, title, source, status: status as PublishStatus,
    version, updatedAt, ...(articleId && { articleId }), ...(result && { result }), ...(reason && { failure: reason }),
  };
}

export async function getPublishWorkspace(connection: Connection, fetcher: typeof fetch = fetch): Promise<PublishWorkspace | null> {
  const { response, text } = await requestDesktop(connection, 'workspace', fetcher);
  if (response.status === 404 && !('relayHost' in connection)) return null;
  if (!response.ok) throw desktopRequestError(response.status, 'desktop_unsupported', connection);
  const workspace = object(parseDesktopJSON(text));
  if (!workspace || workspace.publishTasksVersion !== 1 || !isUUID(workspace.desktopId) || !Array.isArray(workspace.sites)) {
    throw new MobileError('desktop_unsupported');
  }
  if ('relayHost' in connection && workspace.desktopId.toLowerCase() !== connection.desktopId) {
    throw new MobileError('desktop_mismatch');
  }
  const sites = workspace.sites.map((value: unknown) => {
    const site = object(value);
    if (!site || !isUUID(site.id) || typeof site.name !== 'string' || typeof site.canPublish !== 'boolean') {
      throw new MobileError('desktop_unsupported');
    }
    return { id: site.id, name: site.name, canPublish: site.canPublish };
  });
  return { desktopId: workspace.desktopId.toLowerCase(), sites,
    ...(workspace.publishImagesVersion === 1 ? { supportsImages: true as const } : {}) };
}

function desktopIdentity(desktopId: string) {
  if (!isUUID(desktopId)) throw new MobileError('desktop_error');
  return { 'X-Kinpage-Desktop-Id': desktopId };
}

export async function listPublishTasks(connection: Connection, desktopId: string, fetcher: typeof fetch = fetch): Promise<PublishTask[]> {
  const { response, text } = await requestDesktop(connection, 'publish-tasks?limit=50', fetcher, { headers: desktopIdentity(desktopId) });
  if (!response.ok) throw desktopRequestError(response.status, 'desktop_unsupported', connection);
  const page = object(parseDesktopJSON(text));
  if (!page || !Array.isArray(page.tasks)) throw new MobileError('desktop_error');
  return page.tasks.map((task: unknown) => parseTask(task, desktopId));
}

export async function getPublishTask(
  connection: Connection, desktopId: string, taskId: string, fetcher: typeof fetch = fetch,
): Promise<PublishTask> {
  if (!isUUID(taskId)) throw new MobileError('desktop_error');
  const { response, text } = await requestDesktop(connection, 'publish-tasks/' + taskId, fetcher, { headers: desktopIdentity(desktopId) });
  if (!response.ok) throw desktopRequestError(response.status, 'publish_task_missing', connection);
  const task = parseTask(parseDesktopJSON(text), desktopId);
  if (task.taskId !== taskId.toLowerCase()) throw new MobileError('desktop_error');
  return task;
}

export async function submitPublishTask(
  connection: Connection, input: PublishRequest, fetcher: typeof fetch = fetch,
): Promise<PublishTask> {
  const { desktopId, operationId, articleId, siteId, title, content, imageBase64 } = input;
  if (!isUUID(operationId) || !isUUID(articleId) || !isUUID(siteId)) throw new MobileError('invalid_publication');
  const { response, text } = await requestDesktop(connection, 'publish-tasks', fetcher, {
    method: 'POST',
    headers: { ...desktopIdentity(desktopId), 'Idempotency-Key': operationId },
    body: JSON.stringify({ siteId, articleId, title, content: imageBase64 ? { markdown: content, jpeg: imageBase64 } : content }),
  });
  if (!response.ok) throw desktopRequestError(response.status, 'desktop_unsupported', connection);
  if (response.status !== 200 && response.status !== 202) throw new MobileError('desktop_error');
  const task = parseTask(parseDesktopJSON(text), desktopId);
  if (task.source !== 'mobile' || task.siteId.toLowerCase() !== siteId.toLowerCase() ||
    task.articleId?.toLowerCase() !== articleId.toLowerCase()) {
    throw new MobileError('desktop_error');
  }
  return task;
}
