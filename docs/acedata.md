# ACE Data 接入

## 后台使用

在 `/console/` → AI 平台中新建平台，选择 **ACE Data**，填写 API Key 并保存。
生成请求使用固定服务地址 `https://api.acedata.cloud` 和 ACE Data API Key。
编辑时密钥留空表示保留现有密钥。

平台列表中的「接口工作台」提供文字与多模态、图片、视频、音频音乐、任务查询五类接口。
当前按官方文档收录 81 个 JSON 接口，参数模板、参数说明和文档链接随接口切换。
模板取自文档示例，需要按实际用途填写模型、提示词和资源地址；模板本身不保证符合所有模型的条件参数要求。

- 请求会消耗 ACE Data 账户额度。
- 当前支持非流式 HTTP JSON；不包含 WebSocket、文件 multipart 上传接口和第三方平台的非 AI 类业务。
- 图片编辑支持官方 JSON 形式的资源输入；文件上传形式暂未接入。
- 长任务建议使用 `async: true`，记录返回的 `task_id`，切换到同平台的任务查询接口继续查询。各平台的任务参数不同，以模板和官方文档为准。
- 工作台显示完整响应和结果文件链接，语音等二进制响应可下载。
- 请求最多等待 5 分钟。超时后先查询任务状态，避免重复生成和扣费。
- 客户端通过托管 AI 接口调用时，会按模型目录价格计入本地 AI 点数。

### 上游余额

在「AI 平台」→ ACE Data 配置 →「余额查询」中填写两项，可在平台列表的余额列查看剩余和已用额度。字段旁的箭头会在新窗口打开对应的 ACE 控制台页面。

- [ACE Application ID](https://platform.acedata.cloud/console/applications) 为要查询的 ACE 应用 UUID。查询通用额度时，选择 ACE 控制台中承载该额度的应用。
- [ACE 账户令牌](https://platform.acedata.cloud/console/platform-tokens) 用于调用管理接口。编辑时令牌留空会保留已保存的值。清空 Application ID 并保存会关闭查询并删除保存的账户令牌。

余额按 ACE 返回的原始单位显示，保留小数和负数。ACE 应用停用或过期时，余额列会标出状态。

管理员查询使用 `GET /admin/api/ai-platforms/{id}/account-balance`。ACE Data 的 `availableBalance` 和 `balanceSummary.usedAmount` 为十进制字符串或 `null`，`currencyUnit` 取自上游的 `service.unit`。ACE 通用应用未返回服务单位时显示 `Credit`。余额按配置中的 ACE Application 查询，可与用户的本地 AI 点数分别对账。[官方余额查询契约](https://platform.acedata.cloud/documents/application-remaining-amount)

## 应用接口

`POST /api/ai/chat` 是后台托管平台调用：`providerCode: "acedata"` 时只使用管理员在 AI 平台配置中保存的 ACE Key，按返回的模型用量折算并扣除用户 AI 点数。调用方不能传入或覆盖上游 Key。用户自行配置的供应商和 Key 属于客户端配置，由客户端直接请求供应商，不经本后台代理。

其他能力统一使用 `POST /api/ai/acedata/invoke`：

```json
{
  "appId": "your-app",
  "operation": "minimax-videos",
  "parameters": {
    "model": "MiniMax-H3",
    "ratio": "adaptive",
    "content": [{ "type": "text", "text": "海浪缓缓拍打岸边" }],
    "async": true
  }
}
```

需要用户登录、用户对 APP 的访问权限、APP 启用 ACE Data，以及处于启用状态的平台配置。应用与后台工作台均使用该后台平台配置中的 Key；个人自带 Key 不参与这条调用链。系统不再在用户登录或绑定 APP 时自动创建、分配上游 Key。

管理员接口：

- `GET /admin/api/ai-platforms/acedata/operations`：接口目录、请求 schema 和官方文档链接。
- `POST /admin/api/ai-platforms/{id}/acedata/invoke`：请求体为 `operation` 和 `parameters`，使用该平台已保存的密钥。

接口白名单与文档 schema 位于 `src/main/resources/ai/acedata-operations.json`，来源为
`https://platform.acedata.cloud/api/v1/documents/?limit=1000&offset=0`，收录日期为 2026-10-26。
所有请求均发送至固定官方域名，客户端不能指定转发地址。

## 后台旧数据排查（2026-10-26）

本次只读检查本机 MySQL 的 `lianpayhub` 库，实际 `COUNT(*)` 结果为：

| 表 | 记录数 |
| --- | ---: |
| app_info | 0 |
| user_info | 0 |
| payment_order | 0 |
| ai_provider_config | 0 |

这解释了当前业务后台为空，不能证明数据被重构删除。官网内容使用独立的 `website_*` 表，仍存在数据。
官网重构提交 `e7ca63dd` 没有修改数据库连接地址，当前默认仍连接本机 `lianpayhub`。
检查范围内没有发现 SQL 数据备份；现存的 2026-09-25 起 MySQL binlog 中没有找到上述业务表的写入或删除记录。
因此目前无法确定丢失原因，也未执行恢复、初始化或造数。恢复需要包含原业务记录的数据库备份、旧数据库实例或更早的 binlog。
