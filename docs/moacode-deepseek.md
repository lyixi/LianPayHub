# MoaCode / DeepSeek 托管 AI

客户端继续使用统一聊天接口。上游协议由后台平台配置决定，不增加客户端协议字段；客户端自带 Key 仍直连供应商，不经过托管平台。

## 平台配置

MoaCode 设置实际的模型 Base URL、API Key，以及 GPT 上游 API（根地址与末尾带 `/v1` 均可，后端统一规范化）：

- `configJson.apiType = "responses"`：默认，向 `{baseUrl}/responses` 发送 `input`，图片转换成 `input_image`。
- `configJson.apiType = "chat_completions"`：向 `{baseUrl}/chat/completions` 发送 `messages`。

Claude 模型独立使用 `/v1/messages`，同时发送 Bearer、`x-api-key` 和 `anthropic-version`；不受 GPT 协议选择影响。文本和 URL / data URL 图片按 Messages 格式转换，缓存读写用量转换为统一输入总量，避免漏计或重复计费。当前接口只支持文本结果，尚未提供工具调用或原生 Responses / Anthropic 扩展字段。

Gemini 文本模型独立使用 `/v1beta/models/{model}:generateContent`，通过 `x-goog-api-key` / Bearer 鉴权；不受 GPT 协议选择影响。统一消息转换为 `contents[].parts`，data URL 图片转换为 `inlineData`，URL 图片原样转发为 `fileData.fileUri`（是否可读取该 URL 由上游决定，后台不会下载用户提供的 URL）。只返回非 thought 的文本，保留原始 `usageMetadata` 字段，并将 `promptTokenCount` 映射为输入、`candidatesTokenCount + thoughtsTokenCount` 映射为输出、`cachedContentTokenCount` 映射为缓存读取，避免漏算思考 token。缺少有效用量、内容拦截或未完成的候选回复均失败，不自动改走 OpenAI 接口。图片生成、工具调用等原生扩展尚未纳入统一文本接口。

GPT、Claude 和 Gemini 均转换为现有 `content`、`model`、`requestId`、`providerRequestId`、`usage` 和 `billing` 响应。Responses 的 input/output token 也暴露为 prompt/completion token。当前统一接口不支持流式输出，传 `stream:true` 会拒绝；不会在协议失败后自动切换协议再次调用，避免重复消耗。

MoaCode 当前默认 Base URL 为 `https://moacode.org/v1`。旧域名 `api.moacode.com` 已失效，升级时会迁移这一旧地址；自定义地址不变。余额/用量 Base URL 可独立设置，也用于获取公开模型价格；Cookie 用于原有余额/用量查询，也用于读取当前账号的渠道优先级和专属倍率；同一模型存在多个不同报价而缺少账号渠道信息时，不猜测扣费价格。

DeepSeek 使用 Chat Completions API，通过 `{baseUrl}/models` 查询账户可用模型，再匹配官方中文价格页。新建平台默认模型为 `deepseek-flash`；现有管理员选择的模型不会被自动替换。旧模型下线后需要在平台或 APP 中选择有效模型。

## 模型目录与价格

表 `ai_model_catalog_snapshot` 为每个后台平台独立保存完整模型与价格快照，含最近成功时间、最近尝试时间和最近错误。模型、价格全部验证成功后原子替换快照；网络错误、空目录、无效价格或模型未匹配价格均保留上次成功快照。进程重启不会清空快照。首次同步失败时不编造模型或价格，调用返回业务码 `1404`。

- MoaCode：`{consoleBaseUrl 或模型根地址}/api/v1/public/models`。该接口报价已经包含渠道 `rate_multiplier`，不会再次乘上该倍率。通过公开渠道信息、Key 可用模型和当前账号渠道优先级，按 GPT 的 Responses / Chat Completions、Claude Messages、Gemini GenerateContent 分别匹配可用文本模型，并保存输入、输出、缓存读写及每请求价格；厂商使用 `vendor` 字段，不混淆内部渠道名称。账号倍率与公开倍率不同时只按二者比例换算一次；同模型存在不同渠道价格而不能唯一确定时同步失败，不任意选择第一个渠道。
- DeepSeek：`https://api-docs.deepseek.com/zh-cn/quick_start/pricing`，人民币/百万 token。完整保留峰谷档位。内部点数当前采用目录最低档价格（`rates.ratePolicy = lowest_published`），峰谷差额由平台承担，不依赖推测的节假日日历。控制台模型价格表明确显示这个计费档位。
- 公共 `GET /api/ai/models?appId=1003&type=chat` 只读取落库目录，不触发这些供应商的网络请求；不传平台参数时只返回 APP 默认平台目录；显式指定平台时只查询该 APP 已启用的平台。价格返回 `pricing.source=provider_model_catalog`、币种、`rates` 原始单价与折算后的输入/输出/缓存点数。

后台管理接口（管理员 Bearer Token）：

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/admin/api/ai-platforms/{id}/model-catalog` | 查看快照、价格、成功/失败时间与错误 |
| POST | `/admin/api/ai-platforms/{id}/model-catalog/refresh` | 主动刷新，失败返回原快照及 `lastError` |

`usingPreviousCatalog=true` 表示本次同步失败、继续使用以前的目录。后台保存平台后主动同步一次。定时器每分钟扫描，成功目录默认每 6 小时更新，失败默认 5 分钟后重试，可配置：

```yaml
lianpayhub:
  ai:
    model-pricing-scan-ms: 60000
    model-pricing-refresh-ms: 21600000
    model-pricing-retry-ms: 300000
```

## 点数折算

MoaCode 和 DeepSeek 的模型价格均以人民币计。扣点按模型成本乘以 `modelPointPricing.currencyToPoints`（每元折算点数）和 `billingMultiplier`，默认每元 100 点、倍率 1.5。升级时会把 MoaCode 原默认折算值 700 改为 100，保留其他配置值和历史流水。

```json
{
  "apiType": "responses",
  "modelPointPricing": {"currencyToPoints": 100, "billingMultiplier": 1.5}
}
```

单次成本 = 非缓存输入 token × 输入单价 / 1M + 缓存读 token × 缓存读价 / 1M + 缓存写 token × 缓存写价 / 1M + 输出 token × 输出价 / 1M + 每请求价格。

扣除点数 = 单次成本 × 每货币单位折算点数 × 倍率，按现有 6 位小数点数机制结算。输入 token 含缓存部分，缓存读写从普通输入中扣除，避免重复计费。缺少缓存价时按输入价处理，缺少输入/输出价时拒绝调用。切换 GPT 协议后，旧协议的快照不能用于新协议扣费，需先成功同步对应目录；Claude 和 Gemini 不受该开关影响。

调用前预估并检查余额；成功后根据上游实际 token 用量结算，响应和流水都保留本地 `requestId`。响应 `billing` 记录原币成本、币种、折算值、倍率与本次价格快照，并随聊天结果保存，历史流水可通过 `requestId` 对账。失败、未完成回复、缺少/无效用量不扣点；不会根据字符数为这两个平台估算最终扣点。实际消耗超过预估时按现有点数结算规则记录全部真实消耗。已有聊天幂等流程继续生效。

## 客户端调用

```http
POST /api/ai/chat
Authorization: Bearer <用户访问令牌>
Idempotency-Key: <每次操作唯一值；重试保持相同>
Content-Type: application/json
```

```json
{
  "appId": "1003",
  "platformId": 2,
  "model": "供应商目录中可用的模型 ID",
  "message": "你好",
  "stream": false
}
```

`platformId` 指向 APP 已启用的具体后台平台；不传时沿用 APP 默认平台。切换上游协议不改变上述请求和统一文本响应结构。

## 部署

Flyway `V33__provider_model_catalog.sql` 创建快照表，迁移 MoaCode/DeepSeek 点数设置，移除旧的统一 token 单价，保留凭据、平台 URL 和管理员选择的默认模型。生产环境继续使用已有 Flyway 自动升级流程；开发环境 Hibernate update 也可以创建新表。

本轮适配参考 `/root/temp/moacode.md` 与 Pneumata-Server 的 Moacode 实现，沿用其协议隔离和账号渠道计费原则；当前统一接口仍是现有非流式单条消息契约，未宣称移植完整工具调用与 SSE。

## 管理端模型选择与使用记录

AI 平台和 APP 平台设置的默认模型均可从下拉框选择，保留手动输入；APP 可选择继承平台默认模型。下拉目录按具体平台读取，不需要先将平台绑定或启用于 APP。新建平台可以参考已添加的同类平台目录，保存后以新平台自身同步结果为准。

| 方法 | 路径 | 内容 |
|---|---|---|
| GET | `/admin/api/ai-platforms/{id}/models?type=chat` | 指定平台的模型与价格；无需 APP 绑定 |
| GET | `/admin/api/ai-platforms/models?providerCode=moacode&type=chat` | 已添加同类平台的目录，供新建平台选择 |
| GET | `/admin/api/ai-usage?query=&platformId=&appId=&page=0&size=20` | 已扣费使用记录，搜索、平台和 APP 筛选、服务端分页及当前筛选消耗合计 |
| GET | `/admin/api/ai-usage/{id}` | 用户、平台、模型、点数及可关联的 token 用量和历史计费快照 |

模型条目包含 `id`、`type`、`owned_by`、`provider`、`platformId` 和 `pricing`。价格保留 `unit`、`priceType`、币种、原始单价与点数单价；无可靠价格时 `available=false`，不能当成免费。

AI 平台页点击「使用记录」可查看谁在什么时间、哪个 APP、哪个平台使用哪个模型、扣了多少点。记录来自已有消费流水，不包含人工发放/调整；旧记录也会显示。详情只返回用量和计费元数据，不返回对话正文或密钥。所有管理接口均要求管理员身份。
