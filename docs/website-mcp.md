# 官网 MCP

在 API Key 页面 `/admin/automation` 管理官网密钥。页面通过管理员 JWT 调用 `/admin/api/website/automation-keys`。MCP 客户端继续使用 `/mcp/website` 和原有站点密钥，无需更换配置。

## 旧站链接迁移

站点级 Key 可分别授权 `redirects.read`、`redirects.create`、`redirects.update` 和 `redirects.delete`。对应工具为 `redirects_list`、`redirects_get`、`redirects_create`、`redirects_update` 和 `redirects_delete`。链接跳转与 `/admin` 使用同一份规则。更新支持只提交变化的字段，启停使用 `enabled`，修改与删除须提供 `expectedRevision`。

Agent 可从旧站公开 sitemap、栏目链接或管理员提供的访问统计整理旧 URL，对照新站 sitemap 和已发布内容逐条匹配。使用访问统计才能按流量判断常用程度。写入前读取已有规则去重，只有明确匹配的目标才创建跳转，待核对的规则可用 `enabled: false` 暂存。旧链接查询参数会精确匹配，参数顺序不影响匹配。

连接地址为站点根地址加 `/mcp/website`，测试环境为 `http://claw.iwxyi.com:8888/mcp/website`。使用 `Authorization: Bearer <API_KEY>`，生产环境通过 HTTPS 访问。服务器采用 MCP Streamable HTTP 的无会话 JSON 响应模式，协议版本 `2025-03-26`；GET 返回 405，POST 支持 `initialize`、`notifications/initialized`、`ping`、`tools/list`、`tools/call`。不提供独立 SSE 推送，也不运行 Agent。

## 发现与权限

通过 `tools/list` 动态获取当前 Key 允许的工具和正式输入 Schema。`key_read` 返回权限与产品范围。后台可分别授予内容、资源、站点、咨询线索、发布记录和审计权限；限定产品的 Key 只能使用其产品及该产品上传的媒体，不能读取全站咨询或站点配置。Key 禁用或过期后立即拒绝后续请求。每个 Key 每分钟最多 300 次调用，最多同时上传 3 个文件。

| 工具 | 用途 |
| --- | --- |
| `products_*`、`articles_*`、`pages_*` | 列表、读取、创建草稿、局部修改、发布/撤回、删除 |
| `site_read`、`site_update` | 读取与局部修改站点设置、主题及首页内容 |
| `redirects_*` | 列表、读取、新建、修改、启停及删除旧链接跳转 |
| `leads_list`、`leads_get`、`leads_update` | 查询咨询；状态 NEW、PROCESSING、CLOSED |
| `media_list/get/update/delete/references` | 资源元数据、SHA-256、引用检查和删除保护 |
| `media_formats` | 获取当前下载文件、图片、视频扩展名目录；只读，无需幂等键 |
| `media_upload` | 单次最多 20,000,000 字节的 Base64 上传 |
| `media_upload_start/chunk/status/finish/cancel` | 顺序分块上传，分块最多 8 MiB，文件最多 2 GiB，状态含当前偏移和到期时间 |
| `releases_list/get/create/activate/deactivate/delete` | 版本与渠道记录、校验、切换、回退、撤下、删除非活跃记录 |
| `operations_get` | 查询当前 Key 某幂等键的已提交成功结果 |
| `audit_list` | 当前 Key 的调用记录、失败筛选与运行标识筛选 |

列表参数 `page` 从 0 开始，`size` 默认 20，最大 100；返回数组，直到短页或空页。内容格式支持 HTML、MARKDOWN、TXT，Markdown 原文保存在 `contentSource`，站点实时应用 Markdown 主题。

## 写入与恢复

每个写工具必须传 `idempotencyKey`，也支持 `Idempotency-Key` 请求头。键在当前 Key 下唯一，允许 1–128 个字母、数字及 `_ . : -`。相同键和工具参数返回数据库里保存的成功结果，`structuredContent.replayed` 和 HTTP `Idempotency-Replayed` 表示是否重放。同键不同参数返回 409。操作与成功结果在同一事务提交，数据库回滚不会保留成功记录。成功记录不自动到期，重启后仍可查询。

超时后用 `operations_get` 的 `operationKey` 查询；SUCCEEDED 带 `result`，NOT_FOUND 表示查询时没有已提交成功，原操作可能仍在执行。重试必须沿用原键。上传会话保存在内存，空闲一小时过期，重启后需重新建立；已经提交的媒体记录和发布版本会保留。相同偏移与内容的重复块不会重复追加。未完成文件的 finish 失败不会销毁会话。

读取对象的 `revision` 是版本标记，修改、发布、删除时用 `expectedRevision` 传回。版本不符返回 409，重新读取并决定变更。MCP 与官网后台写入共用数据库锁，避免修改和资源删除同时发生。资源成功响应保留现有字段并附加 revision。

## 产品图标

产品入口使用 `actions` 有序数组（不是 JSON 字符串）。每项包含 `label`（1–80 字符）、`url`（HTTP(S) 或站内相对路径，最长 2048 字符）；不需要选择下载或跳转类型。已有发布渠道 `channel` 元数据应在修改时保留；`type` 仅作为可选兼容字段。最多 20 项，全部在新窗口打开；URL 留空隐藏该按钮，传 `[]` 清空全部按钮，局部更新省略则保留。修改单个按钮时先读取，提交完整的新数组并保留其余项及渠道信息。后台新建默认显示“下载安装包”“前往官网”两个空链接。旧的 `downloadUrl`、`downloadJson`、`purchaseUrl` 自动兼容读取，新调用应使用 `actions`。只有网址的旧产品按跳转链接展示，不再一律标为下载。

```json
{"slug":"my-product","actions":[{"label":"下载 Windows 版","url":"/media/website/app.zip"},{"label":"前往官网","url":"https://example.com"},{"label":"购买授权","url":""}],"expectedRevision":"读取结果中的 revision","idempotencyKey":"my-product-buttons-v1"}
```

安装包先通过媒体上传工具获得相对 URL，再写入对应按钮；按钮引用的资源受删除保护。`products_get`、`products_list` 和公开产品接口均返回 `actions`。后台以标题、链接、删除三列编辑，行首手柄支持拖拽排序，链接旁的文件图标可上传或选择媒体；前台保持相同顺序。字段结构可直接通过当前 Key 的 `tools/list` 发现。

产品的 `iconUrl` 为可选项，与 `coverUrl` 和画廊独立。上传图片后，将返回的媒体 URL 传入 `products_create` 或 `products_update`；`products_get`、`products_list` 和公开产品接口返回此字段。只接受媒体库中已有的图片。局部修改时省略 `iconUrl` 保留当前图标，传空字符串移除。替换时先上传新图片，再更新 `iconUrl`；旧图标无其他引用后才可删除。

官网媒体库支持 UTF-8 编码的静态和动态 SVG 图标（最多 1 MB），可使用内嵌 CSS 关键帧、SMIL 动画和文件内渐变引用。导出时保留 `viewBox`，移除脚本、事件属性、外部资源、DOCTYPE 和编辑器私有元素。通过 `media_upload` 上传 `.svg` 文件，类型为 `image/svg+xml`。产品图标以图片方式显示，不会改变站点标识、浏览器图标或安装包。

例如，先调用 `products_get` 获得 `revision`，再调用 `products_update`：

```json
{"slug":"my-product","iconUrl":"/media/website/uploaded-logo.png","expectedRevision":"读取结果中的 revision","idempotencyKey":"my-product-icon-v1"}
```

示例 URL 应替换为实际上传返回的 `url`。上传需要 `media.upload`，修改需要 `products.update`；已发布产品还需要 `products.publish`。产品范围受限的 Key 只能选择该范围内的媒体。`media_references` 和删除保护包含图标引用。

## 支持的安装包格式

调用 `media_formats` 获取 `downloadExtensions`、`imageExtensions`、`videoExtensions`。后台选择文件、拖拽校验、MCP 上传/分块完成校验和版本发布共用服务端目录，无需 Agent 写死格式。后台内部接口为 `GET /admin/api/website/media/formats`。

- Windows：EXE、MSI、MSP、APPX、APPXBundle、MSIX、MSIXBundle。
- Android / iOS：APK、APKX、XAPK、APKS、APKM、AAB、IPA。
- macOS：DMG、PKG、MPKG。
- Linux：DEB、UDEB、RPM、AppImage、Flatpak、FlatpakRef、FlatpakRepo、Snap、RUN、BIN、SH，以及 Alpine APK。
- 压缩与镜像：ZIP、RAR、7Z、TAR、TAR.GZ/TGZ、TAR.BZ2/TBZ2、TAR.XZ/TXZ、TAR.ZST、LZIP、LZ4、Z、ISO、IMG 等，实际以 `media_formats` 为准。

扩展名不区分大小写；`.tar.gz`、`.tar.xz` 等复合扩展名会保留在资源 URL 中。已知容器进行文件头匹配；APK 同时识别 Android ZIP 和 Alpine gzip。包上传后仅保存供下载，不解压或执行。原有大小限制、SHA-256、权限、幂等和资源引用保护保持有效。

## 安装包发布与回退流程

1. 上传包并核对返回的 SHA-256 与本地文件一致。
2. `releases_create` 提交产品 slug、渠道 channel、版本 version、mediaId、sha256，只记录版本，不切换链接。同产品、渠道、版本不可重复。
3. 读取产品并将产品 revision 传给 `releases_activate`。启用会在同一数据库事务里更新对应渠道的按钮、兼容下载字段和活跃版本，保留自定义文字、顺序和官网等其他按钮。没有匹配渠道时复用空的默认“下载安装包”按钮，否则追加。
4. 读取产品核对版本、下载 URL 与校验值。回退时启用此前的 release ID。

启用和撤下需要 `releases.activate`、`products.update`；已发布产品还需 `products.publish`。`releases_deactivate` 清空该渠道按钮的 URL（保留文字、顺序、渠道，便于再次启用），移除兼容下载项；历史记录仍保留。`releases_delete` 只能删除非活跃记录，使用发布记录 revision。被内容、按钮或任意发布记录引用的媒体不能删除。文件上传与产品启用分两步，启用失败时当前下载链接不变，新文件可保留用于重试。

## 结果与审计

成功数据在 `result.structuredContent.data`，工具执行失败设 `result.isError=true`，`structuredContent` 含业务 `code`、`message` 和服务器生成的 `requestId`。输入参数错误返回 JSON-RPC `-32602`，认证失败返回 HTTP 401，GET 返回 405。常见业务码以服务端 ErrorCode 为准：400 参数、403 越权、404 不存在、409 冲突、429 限流。

写工具可传 `runId`、`sourceRevision`、`changeReason`。审计保存工具名、Key、运行标识、来源版本、原因、幂等键、重放状态、结果码、耗时与请求编号，不保存正文或文件 Base64。后台和 `audit_list` 均支持按运行标识、失败筛选；外部 Agent 可据此汇总失败、告警，并用原幂等键恢复任务。每个 Key 仅能查看自己的 MCP 审计记录，后台管理员可查看全部。

Skill：`/skills/lyixi-website-automation/SKILL.md`。将其与 MCP 地址交给外部 Agent，Key 配置在 MCP 客户端的凭据中。

产品的 `tagline`、`summary`、`content` 以及站点说明/主张均为选填。传空字符串清空，前台隐藏对应文字，不补默认宣传文案；局部更新省略字段仍表示保留。产品 `name` 和 `slug` 等身份字段继续必填。首页右侧主张使用 `heroTitle`，说明使用 `heroDescription`，后台路径为“首页内容 → 首屏主张/首屏说明”；页脚标题和说明使用 `contactHeading` / `contactDescription`。

## 站点展示设置

`site_read` / `site_update` 与后台「站点设置」使用同一份数据。新增设置包括品牌简称 `brandName`、标识 `logoUrl`、浏览器图标 `faviconUrl`、默认分享图 `socialImageUrl`、首页 SEO（`seoTitle` / `seoDescription` / `seoKeywords`）、动态列表标题说明 `newsHeading` / `newsIntro`、页脚署名 `footerSignature`、栏目与按钮文字、无内容时的提示。首页默认推荐产品使用 `featuredProductSlug`。空字符串表示按排序自动选择首个已发布产品，指定已发布产品的 slug 可固定推荐，`:off` 关闭默认推荐。手动轮播优先展示，关闭默认推荐且无有效轮播时隐藏横幅。

顶部导航 `navigationJson` 与页脚链接 `footerLinksJson` 为 JSON 字符串，内容是有序数组 `[{"label":"关于我们","url":"/about"}]`，最多 20 项；`[]` 清空。链接仅支持站内路径和 HTTP(S)，图片先上传媒体再引用返回的相对地址。被标识、图标、分享图、导航或页脚引用的媒体受删除保护。

局部更新省略字段保留原值；可选说明、按钮文字或图片传空字符串后隐藏，后续重启不会补回默认文字。公司全称必填，顶部导航固定使用公司全称；品牌简称用于首页与页脚，留空使用公司全称，首页搜索标题留空使用公司全称。公开接口 `/api/site/v1/site`、搜索元信息和网站安装清单同步使用这些设置。
