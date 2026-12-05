# 邻页移动版

邻页在 iOS 和 Android 上提供离线写作、订阅阅读和桌面协同发布。应用随系统切换浅色与深色外观，支持简体中文和英文。

- 在写作台创建 Markdown 草稿，随输入保存，切换预览或从系统分享菜单导出正文。
- 订阅 RSS、Atom、JSON Feed 及 Planet 站点。可输入 HTTPS 网站、`.eth` 域名或 `planet://`、`ipns://`、`ipfs://` 地址。正文缓存在本机，已读状态和收藏在刷新后仍保留。订阅里的图片和外部媒体可从原文查看。
- 连接桌面版邻页后，选择站点并发布。桌面支持共享任务时，可在手机的「写作台 → 发布任务」查看两端发起的发布、进度和文章链接。

## 运行和检查

使用 Node.js 22.18 或更高版本，从本目录运行以下命令。

```powershell
npm ci
npm run check
npm run bundle
```

`npm run bundle` 将 iOS 和 Android 的生产 JS bundle 输出到 `dist/`。原生工程由 Expo 根据 `app.json` 生成。

| 平台 | 运行命令 | 原生工具 |
| --- | --- | --- |
| Android | `npm run android` | JDK 17、Android SDK 37.0、模拟器或 USB 调试设备 |
| iOS | `npm run ios` | macOS、Xcode 26.4 或更新版本、CocoaPods、iOS 模拟器 |

运行命令会生成平台工程并安装调试构建。Android 7 及以上和 iOS 16.4 及以上均受 Expo SDK 58 支持。设备分发需要各平台的签名配置。[Expo SDK 58](https://docs.expo.dev/versions/v58.0.0/)，[Expo 原生运行与构建](https://docs.expo.dev/workflow/overview/)。

在 Windows 的深目录中构建 Android 时，Ninja 可能遇到路径长度限制。可将同一版本源码检出到较短的实际磁盘路径，例如 `D:\kp`，再从其中的 `mobile` 目录运行构建。

## 连接桌面后发布

1. 在 Windows 邻页的「设置 → 手机远程」启用中继，连接成功后点「生成配对二维码」。
2. 在手机的「设置 → 桌面连接 → 配对桌面」扫码并授权。也可以粘贴桌面复制的配对链接。已经配对的桌面可在列表中查看在线状态和切换。
3. 写好文章后，在写作台选「发布」，选择站点并确认。桌面端可在「手机远程」撤销某台手机的访问权限。

手机仅在确认发布后提交内容。共享发布先在手机保存已确认的稿件、所选站点和操作 ID，再由桌面受理。断线后打开「发布任务」，手机会用原操作 ID 找回回执，并按任务 ID 继续查询。

### 手动连接

已有可信 HTTPS 入口转发 `/v0/mobile/*` 的安装可以使用「手动连接」。在 Windows 本地 API 设置中开启 Basic 认证，默认监听 `127.0.0.1:8086`。将 HTTPS 地址、用户名和口令填入手机。下例中的域名、证书和网络访问由使用者配置。

```caddy
kinpage.example.org {
    handle /v0/mobile/* {
        reverse_proxy 127.0.0.1:8086
    }
}
```

旧版移动发布仍可按原文章 ID 手动重试。两种方式都要求目标站点在桌面端具备发布能力。共享任务的 Windows 对接要求见 [移动端共享发布任务接口](docs/mobile-publish-tasks.md)。

草稿、订阅和阅读状态使用本机 SQLite。配对凭据和手动连接口令通过 iOS Keychain 或 Android Keystore 保护。草稿尚未提交时可离线编辑。
