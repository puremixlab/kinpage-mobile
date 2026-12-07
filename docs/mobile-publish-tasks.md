# 移动端共享发布任务接口

手机通过中继和桌面协同发布稿件。桌面应用提供任务记录、执行发布和核验托管，手机在写作台的「发布任务」中查询两端发起的任务。

## 连接

二维码格式为 `kinpage://pair?v=1&relay=<HTTPS origin>&host=<hostId>&code=<code>`。手机为配对生成独立的设备凭据，在 `POST /remote/v1/desktops/{hostId}/pair` 中使用 `Authorization: Bearer <device token>`，JSON 请求体为 `{"code":"…","name":"…"}`。桌面返回 `hostId`、`desktopId` 和 `name`。原凭据可以找回这次已经落盘的配对回执。

配对后，以下 `/v0/mobile/` 路由经 `/remote/v1/desktops/{hostId}/mobile/` 访问，使用同一设备凭据。每次请求都由目标桌面核对授权。`401` 表示需要重新配对，`503` 表示桌面离线。任务请求仍携带 `X-Kinpage-Desktop-Id` 和 `Idempotency-Key`，客户端按中继地址、桌面路由和桌面资料库身份恢复原任务。

手动直连使用 `/v0/mobile/` 并要求本地 API 启用 Basic 认证。代理需保留路径、`Authorization`、`X-Kinpage-Desktop-Id` 和 `Idempotency-Key`，为响应设置 `Cache-Control: no-store`。客户端使用可信 HTTPS 并拒绝重定向。

`GET /v0/mobile/workspace` 验证连接并返回桌面身份和可访问站点。桌面身份是跨重启保持稳定的 UUID。站点 ID 沿用桌面资料库中的标识。

```json
{
  "desktopId": "b084f81a-9c58-4cf9-9b37-730c3fd48618",
  "publishTasksVersion": 1,
  "sites": [
    { "id": "293ad59a-15a2-4601-be81-efded07451a2", "name": "Journal", "canPublish": true }
  ]
}
```

Android 客户端要求工作区声明 `publishTasksVersion: 1`。已在本机确认的发布继续使用原桌面、站点和操作 ID。

## 创建和查询任务

下面的任务路由均要求 `X-Kinpage-Desktop-Id`。桌面先校验身份和授权，再读取任务或写入资料库。桌面身份校验失败返回 `412`。

| 方法和路径 | 成功响应 |
| --- | --- |
| `POST /v0/mobile/publish-tasks` | 新操作落盘后返回 `202` 和任务对象。已受理的同一操作可返回 `200` 或 `202`，两者都返回原任务对象的最新版本。 |
| `GET /v0/mobile/publish-tasks?limit=50` | 返回 `200` 与 `{"tasks":[]}`。按更新时间从新到旧，包含桌面和手机发起的任务。 |
| `GET /v0/mobile/publish-tasks/{taskId}` | 返回 `200` 和任务对象。已经受理的任务在队列完成或桌面重启后仍可按 ID 读取。 |

`POST` 带有 UUID 格式的 `Idempotency-Key`。手机在首次请求前持久化它和已确认的目标、标题、正文。请求体是同一次操作的固定内容。

```json
{
  "siteId": "293ad59a-15a2-4601-be81-efded07451a2",
  "articleId": "ef62d160-8da1-41fb-b397-8b19c246086d",
  "title": "Field notes",
  "content": "Write offline.\n"
}
```

桌面原子登记操作键、请求内容和任务标识，并将文章写入与这次受理关联。重复请求先查受理记录。相同键和内容复用同一个 `taskId` 和 `articleId`，包括并发重试、回执丢失或目标站点后来发生变化的情况。相同键和不同内容返回冲突。桌面界面直接调用同一任务队列，同一站点的任务串行运行。

工作区返回 `publishImagesVersion: 1` 时，手机可以把 `content` 发送为 `{"markdown":"正文","jpeg":"Base64 图片"}`。手机把相册图片转换为不超过 512 KiB 的 JPEG 并随草稿保存。确认和重试使用同一份正文与图片，桌面在同一个发布快照中提供两者。

| HTTP 状态 | 语义 |
| --- | --- |
| `401` / `403` | 凭据无效或本地 API 未启用认证。 |
| `404` | 路由或所查任务不存在。 |
| `409` | 操作键对应不同内容，或现有文章与提交冲突，需要核对稿件。 |
| `410` | 新操作的目标站点已移除或已不可发布。 |
| `412` | 请求所指定的桌面身份与服务端不匹配。 |
| `422` | 新操作的稿件或请求参数无法受理。 |

桌面以 `409`、`410` 或 `422` 拒绝一项新操作时，手机保留稿件并标为「待处理」。已受理后遇到的发布或托管错误写进原任务的 `failure`。网络错误和超时保留待确认操作，手机在任务页面恢复连接后用原键重试。

## 任务对象

```json
{
  "taskId": "5ae2f836-e5d4-4359-be7d-4d9927219768",
  "desktopId": "b084f81a-9c58-4cf9-9b37-730c3fd48618",
  "siteId": "293ad59a-15a2-4601-be81-efded07451a2",
  "siteName": "Journal",
  "articleId": "ef62d160-8da1-41fb-b397-8b19c246086d",
  "title": "Field notes",
  "source": "mobile",
  "status": "completed",
  "version": 4,
  "updatedAt": 1787630400000,
  "result": {
    "cid": "bafybeihdwdcefgh4dqkjv67uzcmw7ojee6xedzdetojuzjevtenxquvyku",
    "articleUrl": "https://gateway.example.org/ipns/k51qzi5uqu5dlvj2baxnqndepeb86cbk3ng7n3i46uzyxzyqj2xjonzllnv0v8/field-notes/",
    "hosted": {
      "cid": "bafybeihdwdcefgh4dqkjv67uzcmw7ojee6xedzdetojuzjevtenxquvyku",
      "verifiedAt": 1787630400000
    }
  }
}
```

- `taskId`、`desktopId`、`siteId` 和可选的 `articleId` 是 UUID。移动端发起的任务始终带回请求中的文章 ID。桌面发起整站发布时可以省略文章 ID。
- `source` 为 `desktop` 或 `mobile`。每次状态或结果变化递增 `version`，从 1 开始。时间字段使用 Unix 毫秒。
- `status` 为 `accepted`、`publishing`、`verifying`、`completed` 或 `failed`。完成和失败为终态。失败时必须提供 `failure` 对象，内含机器可读的 `code` 和面向用户的 `message`。
- `result` 在有发布结果时提供。桌面为文章生成 HTTPS 分享地址，有站点 IPNS 时使用该站点的 IPNS 入口。Kinpin 核验通过后也优先使用这个入口。桌面比较本次发布 CID 与远端核验快照，匹配后提供 `hosted`。`hosted.cid` 与 `result.cid` 使用相同格式。

## 联调验收

1. 连接实现了工作区和任务接口的 Windows 构建。从桌面发起发布，在手机的「写作台 → 发布任务」打开该条目，核对任务 ID 和阶段。
2. 从手机确认发布。桌面落盘后故意丢弃首次 HTTP 回执，再关闭并重开手机 App。打开发布任务，从原操作恢复回执，核对桌面只有一条任务和一篇文章。
3. 在手机查看进行中的任务时切断连接，重新连线或回到 App 前台后查看同一 ID 的进度。切换到另一个桌面时，原操作仍指向最初的桌面和站点。
4. 对已配置 Kinpin 的站点先返回上一次核验的 CID，再返回本次 CID。手机应先显示「托管核验」，匹配后才显示「已托管」及可打开的 HTTPS 文章地址。

在 `native-android/` 运行 Gradle 的 `:app:testDebugUnitTest` 可检查配对链接、桌面身份校验、丢失回执后的重复提交和托管版本匹配。使用启用了工作区和 Kinpin 的 Windows 构建完成两端联调。
