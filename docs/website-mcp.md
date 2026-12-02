# 官网 MCP

连接地址为站点根地址加 `/mcp/website`，测试环境为 `http://claw.iwxyi.com:8888/mcp/website`。使用 `Authorization: Bearer <API_KEY>`，生产环境通过 HTTPS 访问。服务器采用 MCP Streamable HTTP 的无会话 JSON 响应模式，协议版本 `2025-03-26`；GET 返回 405，POST 支持 `initialize`、`notifications/initialized`、`ping`、`tools/list`、`tools/call`。不提供独立 SSE 推送，也不运行 Agent。

## 发现与权限

通过 `tools/list` 动态获取当前 Key 允许的工具和正式输入 Schema。`key_read` 返回权限与产品范围。后台可分别授予内容、资源、站点、咨询线索、发布记录和审计权限；限定产品的 Key 只能使用其产品及该产品上传的媒体，不能读取全站咨询或站点配置。Key 禁用或过期后立即拒绝后续请求。每个 Key 每分钟最多 300 次调用，最多同时上传 3 个文件。

| 工具 | 用途 |
| --- | --- |
| `products_*`、`articles_*`、`pages_*` | 列表、读取、创建草稿、局部修改、发布/撤回、删除 |
| `site_read`、`site_update` | 读取与局部修改站点设置、主题及首页内容 |
| `leads_list`、`leads_get`、`leads_update` | 查询咨询；状态 NEW、PROCESSING、CLOSED |
| `media_list/get/update/delete/references` | 资源元数据、SHA-256、引用检查和删除保护 |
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

## 安装包发布与回退

1. 上传包并核对返回的 SHA-256 与本地文件一致。
2. `releases_create` 提交产品 slug、渠道 channel、版本 version、mediaId、sha256，只记录版本，不切换链接。同产品、渠道、版本不可重复。
3. 读取产品并将产品 revision 传给 `releases_activate`。启用会在同一数据库事务里更新渠道下载项、主下载地址和活跃版本。
4. 读取产品核对版本、下载 URL 与校验值。回退时启用此前的 release ID。

启用和撤下需要 `releases.activate`、`products.update`；已发布产品还需 `products.publish`。`releases_deactivate` 删除该渠道的下载项；历史记录仍保留。`releases_delete` 只能删除非活跃记录，使用发布记录 revision。被内容或任意发布记录引用的媒体不能删除。文件上传与产品启用分两步，启用失败时当前下载链接不变，新文件可保留用于重试。

## 结果与审计

成功数据在 `result.structuredContent.data`，工具执行失败设 `result.isError=true`，`structuredContent` 含业务 `code`、`message` 和服务器生成的 `requestId`。输入参数错误返回 JSON-RPC `-32602`，认证失败返回 HTTP 401，GET 返回 405。常见业务码以服务端 ErrorCode 为准：400 参数、403 越权、404 不存在、409 冲突、429 限流。

写工具可传 `runId`、`sourceRevision`、`changeReason`。审计保存工具名、Key、运行标识、来源版本、原因、幂等键、重放状态、结果码、耗时与请求编号，不保存正文或文件 Base64。后台和 `audit_list` 均支持按运行标识、失败筛选；外部 Agent 可据此汇总失败、告警，并用原幂等键恢复任务。每个 Key 仅能查看自己的 MCP 审计记录，后台管理员可查看全部。

Skill：`/skills/lyixi-website-automation/SKILL.md`。将其与 MCP 地址交给外部 Agent，Key 配置在 MCP 客户端的凭据中。
