import assert from 'node:assert/strict';
import { mkdtempSync, rmdirSync, unlinkSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync, type SQLInputValue } from 'node:sqlite';
import { test } from 'node:test';
import { normalizeConnection } from './desktop.ts';
import {
  type PublicationDatabase, confirmSharedPublication, getLocalPublication, migrateDraftImages, migratePublicationQueue, rememberSharedTask, resumeSharedPublication,
} from './publication-queue.ts';

const draftId = 'ef62d160-8da1-41fb-b397-8b19c246086d';
const operationId = 'f6e595ad-286c-48f6-a1d9-1e8ec0d3c9d3';
const desktopId = 'b084f81a-9c58-4cf9-9b37-730c3fd48618';
const siteId = '293ad59a-15a2-4601-be81-efded07451a2';
const taskId = '5ae2f836-e5d4-4359-be7d-4d9927219768';
const connection = normalizeConnection('https://journal.example.org', 'Planet', 'test-passcode');
const target = { desktopOrigin: connection.origin, desktopId, siteId, siteName: 'Journal' };

function adaptSQLite(sql: DatabaseSync): PublicationDatabase {
  return {
    execSync: (source) => sql.exec(source),
    runSync(source, ...params) {
      return { changes: Number(sql.prepare(source).run(...params).changes) };
    },
    getFirstSync<T>(source: string, ...params: SQLInputValue[]) {
      return (sql.prepare(source).get(...params) as T | undefined) ?? null;
    },
    getAllSync<T>(source: string, ...params: SQLInputValue[]) {
      return sql.prepare(source).all(...params) as T[];
    },
    withTransactionSync(work) {
      sql.exec('BEGIN');
      try {
        work();
        sql.exec('COMMIT');
      } catch (error) {
        sql.exec('ROLLBACK');
        throw error;
      }
    },
  };
}

function createVersionOne(sql: DatabaseSync) {
  sql.exec(`
    PRAGMA user_version = 1;
    CREATE TABLE drafts (
      id TEXT PRIMARY KEY NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, updatedAt INTEGER NOT NULL,
      desktopOrigin TEXT, siteId TEXT, siteName TEXT, cid TEXT, publishedAt INTEGER
    );
  `);
  sql.prepare('INSERT INTO drafts (id, title, content, updatedAt) VALUES (?, ?, ?, ?)')
    .run(draftId, 'Field notes', 'Write offline.\n', 10);
}

test('recovers a desktop receipt after reopening SQLite using the exact confirmed payload', async () => {
  const dir = mkdtempSync(join(tmpdir(), 'kinpage-publish-'));
  const filename = join(dir, 'kinpage.db');
  let sql = new DatabaseSync(filename);
  try {
    createVersionOne(sql);
    let db = adaptSQLite(sql);
    migratePublicationQueue(db);
    migrateDraftImages(db);
    assert.equal(confirmSharedPublication(db, draftId, target, operationId), true);
    assert.equal(confirmSharedPublication(db, draftId, target, taskId), false);

    const accepted = {
      taskId, desktopId, siteId, articleId: draftId, title: 'Field notes', siteName: 'Journal',
      source: 'mobile', status: 'accepted', version: 1, updatedAt: 1787630400000,
    };
    const desktopTasks = new Map<string, typeof accepted>();
    const articles = new Map<string, string>();
    let dropReceipt = true;
    const desktop: typeof fetch = async (url, init) => {
      if (init?.method === 'POST') {
        const key = new Headers(init.headers).get('idempotency-key') ?? assert.fail('Missing operation ID');
        assert.equal(key, operationId);
        const body = JSON.parse(String(init.body));
        assert.deepEqual(body, { siteId, articleId: draftId, title: 'Field notes', content: 'Write offline.\n' });
        if (!desktopTasks.has(key)) {
          desktopTasks.set(key, accepted);
          articles.set(body.articleId, body.content);
        }
        if (dropReceipt) {
          dropReceipt = false;
          throw new TypeError('Connection dropped after commit');
        }
        return Response.json(desktopTasks.get(key), { status: 200 });
      }
      assert.equal(url, connection.origin + '/v0/mobile/publish-tasks/' + taskId);
      return Response.json({ ...accepted, status: 'completed', version: 2, updatedAt: accepted.updatedAt + 10 });
    };

    await assert.rejects(resumeSharedPublication(db, connection, draftId, desktop), { message: 'network' });
    sql.close();
    sql = new DatabaseSync(filename);
    db = adaptSQLite(sql);
    assert.equal(getLocalPublication(db, draftId)?.operationId, operationId);
    assert.equal(getLocalPublication(db, draftId)?.task, null);
    assert.equal((await resumeSharedPublication(db, connection, draftId, desktop))?.task?.taskId, taskId);
    assert.equal(articles.size, 1);
    assert.equal(desktopTasks.size, 1);
    assert.equal((await resumeSharedPublication(db, connection, draftId, desktop))?.task?.status, 'completed');
    assert.equal(sql.prepare('SELECT publishedAt FROM drafts WHERE id = ?').get(draftId)?.publishedAt, accepted.updatedAt + 10);
  } finally {
    sql.close();
    unlinkSync(filename);
    rmdirSync(dir);
  }
});

test('leaves legacy pending and published drafts intact during the migration', () => {
  const sql = new DatabaseSync(':memory:');
  try {
    createVersionOne(sql);
    sql.prepare('UPDATE drafts SET desktopOrigin = ?, siteId = ?, siteName = ? WHERE id = ?')
      .run(target.desktopOrigin, target.siteId, target.siteName, draftId);
    sql.prepare('INSERT INTO drafts VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)')
      .run(taskId, 'Already published', 'Published text', 10, target.desktopOrigin, siteId, 'Journal', 'saved-cid', 20);
    const db = adaptSQLite(sql);
    migratePublicationQueue(db);
    migrateDraftImages(db);
    assert.equal(db.getFirstSync<{ user_version: number }>('PRAGMA user_version')?.user_version, 3);
    assert.equal(confirmSharedPublication(db, draftId, target, operationId), false);
    assert.equal(getLocalPublication(db, draftId), null);
    assert.equal(sql.prepare('SELECT cid FROM drafts WHERE id = ?').get(taskId)?.cid, 'saved-cid');
  } finally {
    sql.close();
  }
});

test('checks the original desktop and leaves a confirmed conflict pending for review', async () => {
  const sql = new DatabaseSync(':memory:');
  try {
    createVersionOne(sql);
    const db = adaptSQLite(sql);
    migratePublicationQueue(db);
    migrateDraftImages(db);
    confirmSharedPublication(db, draftId, target, operationId);
    const wrongConnection = normalizeConnection('https://another.example.org', 'Planet', 'test-passcode');
    await assert.rejects(resumeSharedPublication(db, wrongConnection, draftId, async () =>
      assert.fail('Must not send a publication to another origin')), { message: 'desktop_mismatch' });
    await assert.rejects(resumeSharedPublication(db, connection, draftId, async (_url, init) => {
      assert.equal(new Headers(init?.headers).get('x-kinpage-desktop-id'), desktopId);
      return new Response(null, { status: 412 });
    }), { message: 'desktop_mismatch' });
    assert.equal(getLocalPublication(db, draftId)?.blockedCode, null);
    await assert.rejects(resumeSharedPublication(db, connection, draftId, async () => new Response(null, { status: 409 })),
      { message: 'article_conflict' });
    const blocked = await resumeSharedPublication(db, connection, draftId, async () =>
      assert.fail('A conflict requires review before another submit'));
    assert.equal(blocked?.blockedCode, 'article_conflict');
    assert.equal(blocked?.content, 'Write offline.\n');
  } finally {
    sql.close();
  }
});

test('rolls back the draft lock if inserting the durable operation fails', () => {
  const sql = new DatabaseSync(':memory:');
  try {
    createVersionOne(sql);
    sql.prepare('INSERT INTO drafts (id, title, content, updatedAt) VALUES (?, ?, ?, ?)').run(taskId, 'Another draft', 'Text', 10);
    const db = adaptSQLite(sql);
    migratePublicationQueue(db);
    migrateDraftImages(db);
    confirmSharedPublication(db, draftId, target, operationId);
    assert.throws(() => confirmSharedPublication(db, taskId, target, operationId));
    assert.equal(sql.prepare('SELECT siteId FROM drafts WHERE id = ?').get(taskId)?.siteId, null);
    assert.equal(getLocalPublication(db, taskId), null);
  } finally {
    sql.close();
  }
});

test('keeps the newer task progress when an older response arrives after polling', () => {
  const sql = new DatabaseSync(':memory:');
  try {
    createVersionOne(sql);
    const db = adaptSQLite(sql);
    migratePublicationQueue(db);
    migrateDraftImages(db);
    confirmSharedPublication(db, draftId, target, operationId);
    const local = getLocalPublication(db, draftId) ?? assert.fail('Missing confirmed publication');
    const task = {
      taskId, desktopId, siteId, articleId: draftId, title: 'Field notes', siteName: 'Journal',
      source: 'mobile', updatedAt: 1787630400000,
    } as const;
    rememberSharedTask(db, local, { ...task, status: 'verifying', version: 3 });
    rememberSharedTask(db, local, { ...task, status: 'accepted', version: 1 });
    assert.equal(getLocalPublication(db, draftId)?.task?.status, 'verifying');
  } finally {
    sql.close();
  }
});
