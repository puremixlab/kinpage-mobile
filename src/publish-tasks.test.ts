import assert from 'node:assert/strict';
import { test } from 'node:test';
import { normalizeConnection } from './desktop.ts';
import { getPublishTask, getPublishWorkspace, listPublishTasks, submitPublishTask } from './publish-tasks.ts';

const connection = normalizeConnection('https://journal.example.org', 'Planet', 'test-passcode');
const desktopId = 'b084f81a-9c58-4cf9-9b37-730c3fd48618';
const siteId = '293ad59a-15a2-4601-be81-efded07451a2';
const articleId = 'ef62d160-8da1-41fb-b397-8b19c246086d';
const operationId = 'f6e595ad-286c-48f6-a1d9-1e8ec0d3c9d3';
const taskId = '5ae2f836-e5d4-4359-be7d-4d9927219768';
const cid = 'bafybeihdwdcefgh4dqkjv67uzcmw7ojee6xedzdetojuzjevtenxquvyku';
const task = {
  taskId, desktopId, siteId, siteName: 'Journal', title: 'Field notes',
  source: 'desktop', status: 'accepted', version: 1, updatedAt: 1787630400000,
} as const;

test('detects the shared workspace and treats only a missing workspace route as legacy', async () => {
  const sites = [{ id: siteId, name: 'Journal', canPublish: true }];
  const workspace = await getPublishWorkspace(connection, async (url, init) => {
    assert.equal(url, connection.origin + '/v0/mobile/workspace');
    assert.equal(init?.redirect, 'error');
    assert.equal(init?.credentials, 'omit');
    assert.equal(new Headers(init?.headers).get('authorization'), 'Basic ' + btoa('Planet:test-passcode'));
    return Response.json({ desktopId, sites, publishTasksVersion: 1 });
  });
  assert.deepEqual(workspace, { desktopId, sites });
  assert.equal(await getPublishWorkspace(connection, async () => new Response(null, { status: 404 })), null);
  await assert.rejects(getPublishWorkspace(connection, async () => new Response(null, { status: 401 })),
    { message: 'auth_required' });
  await assert.rejects(getPublishWorkspace(connection, async () => Response.json({ desktopId, sites })),
    { message: 'desktop_unsupported' });
});

test('finds a desktop-created task and fetches its current version by the same ID', async () => {
  const list = await listPublishTasks(connection, desktopId, async (url, init) => {
    assert.equal(url, connection.origin + '/v0/mobile/publish-tasks?limit=50');
    assert.equal(new Headers(init?.headers).get('x-kinpage-desktop-id'), desktopId);
    return Response.json({ tasks: [task] });
  });
  assert.deepEqual(list, [task]);
  const published = { ...task, status: 'publishing', version: 2, updatedAt: task.updatedAt + 500 };
  assert.deepEqual(await getPublishTask(connection, desktopId, taskId, async (url) => {
    assert.equal(url, connection.origin + '/v0/mobile/publish-tasks/' + taskId);
    return Response.json(published);
  }), published);
  await assert.rejects(getPublishTask(connection, desktopId, taskId, async () => Response.json({
    ...task, taskId: articleId,
  })), { message: 'desktop_error' });
});

test('submits a publication with the original operation key and checks the returned article and site', async () => {
  const input = { desktopId, operationId, siteId, articleId, title: 'Field notes', content: 'Write offline.\n' };
  const accepted = { ...task, source: 'mobile', articleId };
  const receipt = await submitPublishTask(connection, input, async (url, init) => {
    assert.equal(url, connection.origin + '/v0/mobile/publish-tasks');
    assert.equal(init?.method, 'POST');
    const headers = new Headers(init?.headers);
    assert.equal(headers.get('x-kinpage-desktop-id'), desktopId);
    assert.equal(headers.get('idempotency-key'), operationId);
    assert.deepEqual(JSON.parse(String(init?.body)), { siteId, articleId, title: input.title, content: input.content });
    return Response.json(accepted, { status: 202 });
  });
  assert.deepEqual(receipt, accepted);
  await assert.rejects(submitPublishTask(connection, input, async () => Response.json({
    ...accepted, articleId: siteId,
  }, { status: 202 })), { message: 'desktop_error' });
  await assert.rejects(submitPublishTask(connection, input, async () => new Response(null, { status: 412 })),
    { message: 'desktop_mismatch' });
});

test('exposes HTTPS sharing and hosting only with matching verification evidence', async () => {
  const completed = {
    ...task, status: 'completed', result: {
      cid, articleUrl: 'https://hosted.example.org/field-notes/',
      hosted: { cid, verifiedAt: 1787630400000 },
    },
  };
  assert.deepEqual(await getPublishTask(connection, desktopId, taskId, async () => Response.json(completed)), completed);
  const stale = { ...completed, result: {
    ...completed.result, articleUrl: 'http://hosted.example.org/', hosted: { cid: cid.slice(0, -1), verifiedAt: task.updatedAt },
  } };
  const result = await getPublishTask(connection, desktopId, taskId, async () => Response.json(stale));
  assert.deepEqual(result.result, { cid });
});
