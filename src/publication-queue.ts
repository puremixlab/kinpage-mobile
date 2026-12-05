import { connectionIdentity, type Connection } from './desktop.ts';
import { MobileError } from './network.ts';
import { getPublishTask, isFinishedTask, type PublishTask, submitPublishTask } from './publish-tasks.ts';

type BindValue = number | string | null;
export type PublicationDatabase = {
  execSync(source: string): void;
  getFirstSync<T>(source: string, ...params: BindValue[]): T | null;
  getAllSync<T>(source: string, ...params: BindValue[]): T[];
  runSync(source: string, ...params: BindValue[]): { changes: number };
  withTransactionSync(work: () => void): void;
};

export type Target = { desktopOrigin: string; siteId: string; siteName: string };
export type LocalPublication = Target & {
  draftId: string;
  desktopId: string;
  title: string;
  operationId: string;
  updatedAt: number;
  task: PublishTask | null;
  blockedCode: string | null;
};
type StoredPublication = Omit<LocalPublication, 'task'> & { snapshot: string | null };
const publicationSelect = `
  SELECT d.id AS draftId, d.title, d.desktopOrigin, d.siteId, d.siteName, d.updatedAt,
         p.desktopId, p.operationId, p.snapshot, p.blockedCode`;
const publicationFrom = 'FROM publish_intents AS p JOIN drafts AS d ON d.id = p.draftId';

export function migratePublicationQueue(db: PublicationDatabase) {
  db.withTransactionSync(() => db.execSync(`
    CREATE TABLE publish_intents (
      draftId TEXT PRIMARY KEY NOT NULL REFERENCES drafts(id) ON DELETE CASCADE,
      desktopId TEXT NOT NULL,
      operationId TEXT UNIQUE NOT NULL,
      snapshot TEXT,
      blockedCode TEXT
    );
    PRAGMA user_version = 2;
  `));
}

export function migrateDraftImages(db: PublicationDatabase) {
  db.withTransactionSync(() => db.execSync(`
    ALTER TABLE drafts ADD COLUMN imageBase64 TEXT;
    PRAGMA user_version = 3;
  `));
}

export function beginPublication(db: PublicationDatabase, draftId: string, target: Target): boolean {
  return db.runSync(
    'UPDATE drafts SET desktopOrigin = ?, siteId = ?, siteName = ?, updatedAt = ? WHERE id = ? AND siteId IS NULL',
    target.desktopOrigin, target.siteId, target.siteName, Date.now(), draftId,
  ).changes === 1;
}

export function confirmSharedPublication(
  db: PublicationDatabase, draftId: string, target: Target & { desktopId: string }, operationId: string,
): boolean {
  let confirmed = false;
  db.withTransactionSync(() => {
    if (!beginPublication(db, draftId, target)) return;
    db.runSync('INSERT INTO publish_intents (draftId, desktopId, operationId) VALUES (?, ?, ?)',
      draftId, target.desktopId, operationId);
    confirmed = true;
  });
  return confirmed;
}

function readSnapshot<T extends StoredPublication>({ snapshot, ...record }: T) {
  return { ...record, task: snapshot ? JSON.parse(snapshot) as PublishTask : null };
}

export function listLocalPublications(db: PublicationDatabase): LocalPublication[] {
  return db.getAllSync<StoredPublication>(`${publicationSelect} ${publicationFrom} ORDER BY d.updatedAt DESC, d.id`)
    .map(readSnapshot);
}

export function getLocalPublication(db: PublicationDatabase, draftId: string): (LocalPublication & { content: string; imageBase64: string | null }) | null {
  const row = db.getFirstSync<StoredPublication & { content: string; imageBase64: string | null }>(
    `${publicationSelect}, d.content, d.imageBase64 ${publicationFrom} WHERE d.id = ?`, draftId);
  return row ? readSnapshot(row) : null;
}

export function rememberSharedTask(db: PublicationDatabase, local: LocalPublication, task: PublishTask) {
  if (task.desktopId !== local.desktopId || task.siteId.toLowerCase() !== local.siteId.toLowerCase() ||
    task.source !== 'mobile' || task.articleId?.toLowerCase() !== local.draftId.toLowerCase()) {
    throw new MobileError('desktop_error');
  }
  db.withTransactionSync(() => {
    const current = db.getFirstSync<{ snapshot: string | null }>(
      'SELECT snapshot FROM publish_intents WHERE operationId = ?', local.operationId);
    if (!current) return;
    const previous = current.snapshot ? JSON.parse(current.snapshot) as PublishTask : null;
    if (previous && previous.taskId !== task.taskId) throw new MobileError('desktop_error');
    if (previous && (isFinishedTask(previous) || previous.version >= task.version)) return;
    db.runSync('UPDATE publish_intents SET snapshot = ?, blockedCode = NULL WHERE operationId = ?',
      JSON.stringify(task), local.operationId);
    if (task.status === 'completed') {
      db.runSync('UPDATE drafts SET publishedAt = ? WHERE id = ?', task.updatedAt, local.draftId);
    }
  });
}

const blockedSubmissions = new Set(['article_conflict', 'invalid_publication', 'site_unavailable']);

export async function resumeSharedPublication(
  db: PublicationDatabase, connection: Connection, draftId: string, fetcher: typeof fetch = fetch,
) {
  const local = getLocalPublication(db, draftId);
  if (!local || local.blockedCode || isFinishedTask(local.task)) return local;
  if (connectionIdentity(connection) !== local.desktopOrigin) throw new MobileError('desktop_mismatch');
  try {
    const task = local.task
      ? await getPublishTask(connection, local.desktopId, local.task.taskId, fetcher)
      : await submitPublishTask(connection, {
        desktopId: local.desktopId, operationId: local.operationId, articleId: local.draftId,
        siteId: local.siteId, title: local.title.trim(), content: local.content,
        ...(local.imageBase64 && { imageBase64: local.imageBase64 }),
      }, fetcher);
    rememberSharedTask(db, local, task);
  } catch (error) {
    if (!local.task && error instanceof MobileError && blockedSubmissions.has(error.code)) {
      db.runSync('UPDATE publish_intents SET blockedCode = ? WHERE operationId = ? AND snapshot IS NULL',
        error.code, local.operationId);
    }
    throw error;
  }
  return getLocalPublication(db, draftId);
}
