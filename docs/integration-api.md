# 懒一夕官网客户端 API 详细接入文档

> 本文只承载当前 `/api/**` 客户端业务接口的字段、示例与接入细节。接口分区、统一鉴权、域名和官网公开 API 的总览以 [总接口文档](api/overview.md) 为准；架构边界见 [客户端 API 架构](architecture/app-api.md)。

本文档面向需要接入懒一夕官网业务服务的自有项目、客户端、服务端、自动化脚本和 AI 代码生成工具。目标是提供一份完整、稳定、可复用的内部接入说明，而不是只依赖 Swagger 页面临时联调。

## 1. 接入总览

| 项目 | 说明 |
|---|---|
| 服务定位 | 多 APP 支付、会员、设备、云同步、适配上报统一后端 |
| 默认服务地址 | 本地 `http://localhost:8888`；测试 HTTP `http://claw.iwxyi.com:8888` |
| OpenAPI JSON | `/v3/api-docs` |
| Swagger UI | `/swagger`、`/docs`、`/swagger-ui/index.html` |
| 管理后台 | `/console/` |
| 默认响应格式 | `ApiResponse<T>` |
| 适用接入方 | APP 客户端、业务服务端、支付渠道回调服务、脚本、AI 代码生成工具 |

## 2. 文档使用建议

| 场景 | 建议输入给 AI 的材料 |
|---|---|
| 快速生成 SDK/Client | 本文档 + `/v3/api-docs` |
| 对接启动记录 | 本文档的设备模块 + 启动记录示例 |
| 对接支付 | 本文档的支付模块 + 支付回调说明 |
| 对接会员查询 | 本文档的会员模块 + 鉴权说明 |
| 对接云同步 | 本文档的云同步模块 + 用户 JWT 说明 |
| 对接账号体系 | 本文档的账号模块 + 用户资料 / 密码 / 头像 / 配置同步说明 |

## 3. 统一约定

### 3.1 基础 URL

| 环境 | 示例 |
|---|---|
| 本地 | `http://localhost:8888` |
| 测试 | `http://claw.iwxyi.com:8888`（当前 API 入口；仅供联调） |
| 生产 | `https://your-prod-host` |

部署状态说明：`claw.iwxyi.com:8888` 当前提供明文 HTTP，不能使用 HTTPS。域名 443 目前未确认代理到 API，正式 HTTPS API 地址需由部署侧配置 TLS 反向代理后再公布；不要将测试 HTTP 地址用于生产凭据或用户数据。

### 3.2 统一响应结构

绝大多数 JSON 接口返回：

```json
{
  "code": 0,
  "message": "ok",
  "data": {}
}
```

| 字段 | 类型 | 说明 |
|---|---|---|
| `code` | number | `0` 表示成功；非 `0` 表示业务错误 |
| `message` | string | 结果描述 |
| `data` | any | 业务数据；无数据时可能为 `null` |

### 3.3 HTTP 状态码约定

| 场景 | HTTP 状态 | 说明 |
|---|---|---|
| 业务成功 | `200` | `code=0` |
| 业务异常 | 通常 `200` | 例如资源冲突、未找到、鉴权失败，需看 `code` |
| 参数校验失败 | `400` | 仍可能返回统一错误体 |
| 未捕获异常 | `500` | 返回统一错误体 |

### 3.4 鉴权方式

#### A. 管理员 JWT

用于 `/admin/api/**` 后台接口。

```http
Authorization: Bearer <admin-token>
```

#### B. 用户 JWT

用于需要用户态的接口，例如 `/api/sync/**`，以及启用用户绑定校验时的标准 APP 会员/订单接口。

```http
Authorization: Bearer <user-token>
```

#### C. APP Secret 模式

当服务端开启 APP 鉴权且模式为 `secret` 时，请求头为：

```http
X-App-Id: demo-app
X-App-Secret: app-secret-plaintext
```

#### D. APP Signature 模式

当服务端开启 APP 鉴权且模式为 `signature` 时，请求头为：

```http
X-App-Id: demo-app
X-App-Timestamp: 1718352000
X-App-Nonce: random-string
X-App-Signature: xxxxx
```

签名原文：

```text
appId + "\n" + timestamp + "\n" + nonce + "\n" + HTTP_METHOD + "\n" + requestPath
```

签名 key：

```text
SHA-256(appSecret 明文) 的十六进制字符串
```

然后用该 hash 作为 HMAC-SHA256 的 key。

### 3.5 APP 类型

| 类型 | 说明 | 典型标识 |
|---|---|---|
| `STANDARD` | 账号会员型 APP | `userId` |
| `DEVICE_ONLY` | 设备会员型 APP | `deviceId` / `deviceCode` |

### 3.6 对接优先级建议

| 接口范围 | 建议 |
|---|---|
| `/api/**` | 对外业务接入主入口 |
| `/api/sync/**` | 用户云同步接入 |
| `/api/adapter/**` | 系统对系统适配上报 |
| `/admin/api/**` | 不建议外部业务系统直接依赖 |
| `/api/payment/dev/**` | 仅开发联调使用 |

## 4. 对外开放接口总表

### 4.1 推荐外部项目直接接入的接口

| 模块 | 方法 | 路径 | 用途 |
|---|---|---|---|
| 认证 | POST | `/api/auth/send-code` | 发送短信验证码 |
| 认证 | POST | `/api/auth/login` | 用户登录并获取 JWT |
| 认证 | POST | `/api/auth/password-login` | 账号密码登录并获取 JWT |
| 认证 | POST | `/api/auth/password/reset` | 短信验证码找回密码 |
| 认证 | POST | `/api/auth/refresh` | 使用 refresh token 续期 |
| 认证 | POST | `/api/auth/logout` | 撤销当前 refresh token |
| 认证 | POST | `/api/auth/logout-all` | 当前账号退出所有设备 |
| 认证 | POST | `/api/auth/logout-device` | 撤销指定设备 refresh token |
| 设备 | POST | `/api/device/register` | 注册设备 |
| 设备 | POST | `/api/device/launch` | 上报启动记录 |
| 会员 | GET | `/api/member/status` | 查询会员状态 |
| 支付 | POST | `/api/payment/create-order` | 创建支付订单 |
| 支付 | POST | `/api/payment/notify/{payChannel}` | 支付结果回调 |
| 云同步 | POST | `/api/sync/upload` | 上传文件 |
| 云同步 | GET | `/api/sync/list` | 列目录 |
| 云同步 | GET | `/api/sync/{fileId}/url` | 获取下载链接 |
| 云同步 | DELETE | `/api/sync/{fileId}` | 删除文件 |
| 云同步 | GET | `/api/sync/changes` | 增量同步 |
| 账号 | GET | `/api/user/profile` | 获取当前用户总览（资料、会员、AI 点数） |
| 账号 | PUT | `/api/user/profile` | 修改用户名 / 昵称 |
| 账号 | POST | `/api/user/password/set` | 首次设置密码 |
| 账号 | POST | `/api/user/password/change` | 修改密码 |
| 账号 | POST | `/api/user/mobile/change` | 修改手机号 |
| 账号 | POST | `/api/user/close-account` | 验证手机号后注销当前账号 |
| 账号 | POST | `/api/user/avatar` | 上传头像 |
| 账号 | GET | `/api/user/login-logs` | 查询自己的登录记录 |
| AI | GET | `/api/ai/models?appId=...` | 查询当前 APP 默认平台的模型与点数价格 |
| AI | GET | `/v1/models?appId=...` | OpenAI 格式模型列表 |
| AI | GET | `/api/ai/points?appId=...` | 查询 AI 点数余额及累计收支 |
| AI | GET | `/api/ai/points/benefits?appId=...` | 查询日、周、月领取状态 |
| AI | POST | `/api/ai/points/benefits/{period}/claim?appId=...` | 领取当前周期的点数 |
| AI | GET | `/api/ai/points/transactions?appId=...` | 分页查询 AI 点数流水 |
| AI | GET/PUT/DELETE | `/api/ai/model-preference` | 查询、设置或清除当前账号在当前 APP 的首选模型 |
| 后台 AI 点数 | GET | `/admin/api/ai-points/users/{userId}/transactions?page=0&size=20` | 管理员分页查看指定账号的跨 APP 点数流水 |
| AI | POST/GET | `/api/ai/embeddings`、`/api/ai/embeddings/requests` | 生成向量、按幂等键查询请求结果 |
| AI | POST | `/api/ai/acedata/invoke` | 调用 ACE 模型 |
| 后台 APP 账号 | GET | `/admin/api/apps/{id}/account-scope/preview` | 预检关闭单独账号时的手机号冲突 |
| 后台 APP 账号 | POST | `/admin/api/apps/{id}/account-scope/merge` | 按管理员确认迁移 APP 数据并关闭单独账号 |
| 配置同步 | GET | `/api/configs` | 拉取当前用户配置 |
| 配置同步 | GET | `/api/configs/changes` | 拉取配置增量 |
| 配置同步 | PUT | `/api/configs/{key}` | 新建或更新配置 |
| 配置同步 | DELETE | `/api/configs/{key}` | 删除配置 |
| 适配器 | POST | `/api/adapter/report` | 适配上报 |
| 适配器 | GET | `/api/adapter/status` | 健康检查 |

### 4.2 仅后台或内部使用接口

| 方法 | 路径前缀 | 说明 |
|---|---|---|
| `*` | `/admin/api/**` | 后台运营、配置、导出、报表、人工处理 |
| POST | `/api/payment/dev/mark-paid` | 开发环境模拟支付 |
| GET | `/console/**` | 后台静态页面 |
| GET | `/swagger`、`/docs` | 文档入口 |

## 5. 模块一：认证接口

### 5.1 发送验证码

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/auth/send-code` |
| 用途 | 发送手机号登录验证码 |
| 推荐接入方 | 客户端、业务服务端 |
| 鉴权 | 通常不需要用户 JWT；若启用 APP 鉴权则需通过 APP Secret/签名 |

请求示例：

```http
POST /api/auth/send-code
Content-Type: application/json

{
  "appId": "demo-app",
  "mobile": "13800000001"
}
```

请求字段：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string | 是 | APP 标识 |
| `mobile` | string | 是 | 手机号 |

响应示例：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "sent": true,
    "expireSeconds": 300,
    "debugCode": "123456"
  }
}
```

响应字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `sent` | boolean | 是否发送成功 |
| `expireSeconds` | number | 验证码有效期 |
| `debugCode` | string | 开发环境辅助字段，生产不可依赖 |

前置条件：

| 条件 | 说明 |
|---|---|
| APP 已启用 | 否则发送失败 |
| APP 支持手机号登录 | `needMobileLogin=true` |
| 未触发发送冷却 | 默认同手机号有冷却时间 |

### 5.2 用户登录

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/auth/login` |
| 用途 | 验证手机号并签发用户 JWT |
| 鉴权 | 通常不需要用户 JWT；若启用 APP 鉴权则需通过 APP Secret/签名 |

请求示例：

```http
POST /api/auth/login
Content-Type: application/json

{
  "appId": "demo-app",
  "mobile": "13800000001",
  "code": "123456"
}
```

说明：在开发环境、且 `sms-code-required=false` 时，部分场景可只传手机号完成联调。

响应示例：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "token": "<user-jwt>",
    "userId": 1,
    "mobile": "13800000001",
    "appId": "demo-app"
  }
}
```

响应字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `token` | string | 用户 JWT，兼容字段，等同 `accessToken` |
| `accessToken` | string | Access Token |
| `refreshToken` | string | Refresh Token，客户端需安全保存 |
| `userId` | number | 用户 ID |
| `mobile` | string | 当前手机号 |
| `appId` | string | 当前 APP |
| `accessTokenExpiresInMinutes` | number | Access Token 有效期，来自 APP 设置 |
| `refreshTokenExpiresInMinutes` | number | Refresh Token 有效期，来自 APP 设置 |

登录请求 Schema：`/api/auth/login` 必须提供 `appId`、`mobile`，`mobile` 为 `^1\d{10}$`；`code` 和 `deviceCode` 可选（验证码是否必需由服务端配置决定）。`/api/auth/password-login` 必须提供 `appId`、`account`、`password`，`deviceCode` 可选。`/api/auth/refresh` 必须提供 `refreshToken`。字段定义以对应请求 DTO 为准。

认证错误：`code=1401` 表示 refresh token 无效、过期或会话已失效，客户端应清除本地会话并重新登录；登录凭据错误仍可能返回 `code=400`，其他权限错误可能返回 `code=403`。错误响应使用统一结构 `{"code": number, "message": string, "data": null}`。

### 5.3 账号密码登录

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/auth/password-login` |
| 用途 | 使用用户名或手机号 + 密码登录 |
| 鉴权 | 不需要用户 JWT；若启用 APP 鉴权则需通过 APP Secret/签名 |

请求示例：

```http
POST /api/auth/password-login
Content-Type: application/json

{
  "appId": "demo-app",
  "account": "alice",
  "password": "12345678"
}
```

说明：

- `account` 可以是用户名或手机号
- 当前 APP 需要开启密码登录能力
- 建议登录请求传 `deviceCode`，用于设备级 refresh token 撤销和设备黑名单
- 登录失败会累计失败次数，超过阈值后账号会临时锁定
- 密码重置后旧 token 会失效，登录结果可能返回 `mustChangePassword=true`

### 5.3.1 找回密码

先调用 `POST /api/auth/send-code` 向已绑定的手机号发送验证码，再调用：

```http
POST /api/auth/password/reset
Content-Type: application/json

{"appId":"demo-app","mobile":"13800138000","code":"123456","newPassword":"new-password-123"}
```

该 APP 必须启用手机号和密码登录。成功后所有旧 access token 和 refresh token 失效，客户端重新登录；密码长度 8–64 位。验证码当前由服务进程内存保存，部署多个后端实例时必须先改为共享存储或配置会话粘性。

### 5.3.2 自动续期与退出

| 方法 | 路径 | 鉴权 | 用途 |
|---|---|---|---|
| POST | `/api/auth/refresh` | 不需要 access token | 使用 refresh token 续期，成功后旧 refresh token 自动撤销并返回新 refresh token |
| POST | `/api/auth/logout` | 不需要 access token | 撤销传入的 refresh token |
| POST | `/api/auth/logout-all` | 需要用户 JWT | 当前账号退出所有设备：撤销该用户所有 refresh token，并推进 `tokenVersion` 让旧 access token 失效 |
| POST | `/api/auth/logout-device` | 需要用户 JWT | 撤销当前 APP 下指定 `deviceCode` 的 refresh token |

刷新请求示例：

```http
POST /api/auth/refresh
Content-Type: application/json

{
  "refreshToken": "<refresh-token>"
}
```

退出当前 refresh token：

```http
POST /api/auth/logout
Content-Type: application/json

{
  "refreshToken": "<refresh-token>"
}
```

退出指定设备：

```http
POST /api/auth/logout-device
Authorization: Bearer <access-token>
Content-Type: application/json

{
  "deviceCode": "device-001"
}
```

说明：

- Refresh token 只以 SHA-256 哈希落库，明文只返回给客户端一次
- Refresh token 刷新时会轮换，旧 refresh token 立即失效
- 如果轮换后的旧 refresh token 再次被使用，服务端会按重放处理，撤销该用户在当前 APP 的 refresh token，并推进用户令牌版本；当前 APP 的 access token 也随之失效，客户端必须重新登录
- `/api/auth/refresh` 和 `/api/auth/logout` 以 refresh token 自身作为凭证，即使开启 APP 接口鉴权，也不需要额外携带 APP Secret
- `POST /api/auth/logout` 只撤销请求体中指定的一个 refresh token；已签发 access token 不会因此立即失效，直到过期或用户令牌版本改变。全部设备退出使用 `/api/auth/logout-all`，它会撤销该用户所有 refresh token 并使旧 access token 失效
- APP 后台设置中可以分别调整 Access Token 和 Refresh Token 的分钟数
- 如果设备进入黑名单，带该 `deviceCode` 的 access token 会被拒绝，关联 refresh token 会被撤销

### 5.4 用户资料与账号管理

以下接口都需要用户 JWT：

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/api/user/profile` | 获取当前 APP 下的用户总览 |
| PUT | `/api/user/profile` | 修改用户名和昵称 |
| POST | `/api/user/password/set` | 首次设置密码 |
| POST | `/api/user/password/change` | 使用旧密码修改新密码 |
| POST | `/api/user/mobile/change` | 修改绑定手机号 |
| POST | `/api/user/close-account` | 验证当前绑定手机号后注销 |
| POST | `/api/user/avatar` | 上传头像 |
| GET | `/api/user/login-logs` | 查询自己的登录记录 |

资料响应常见字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | 用户 ID |
| `mobile` | string | 手机号 |
| `username` | string/null | 用户名，全局唯一 |
| `nickname` | string/null | 昵称 |
| `avatarUrl` | string/null | 头像下载地址 |
| `status` | string | `ENABLED`、`DISABLED`、`LOCKED`、`DELETED` |
| `lastLoginAt` | string/null | 最近登录时间 |
| `passwordSetAt` | string/null | 密码设置时间 |
| `mustChangePassword` | boolean | 是否必须修改密码 |
| `passwordEnabled` | boolean | 是否已设置密码 |
| `userType` | string | 用户类型 |
| `createdAt` | string/null | 账号创建时间 |
| `appId` | string | 当前登录 APP |
| `accountScope` | string | `GLOBAL` 表示全局账号，`APP` 表示 APP 独立账号 |
| `membership` | object | `active`、`status`、`expireAt` |
| `aiPoints` | object | `balancePoints`、`totalGrantedPoints`、`totalSpentPoints` |

说明：

- 用户名规则为 3-32 位字母、数字、点、横线或下划线，且全局唯一
- 头像上传使用 `multipart/form-data`，字段名为 `file`
- 头像上传后服务端会自动裁剪压缩为 256px JPEG 并删除旧头像
- 修改手机号需要同时校验旧手机号验证码和新手机号验证码
- 验证码按 APP 和手机号隔离，有有效期、发送冷却和错误次数限制；成功使用后立即失效。换绑时两个验证码同时校验，任一错误不会消耗正确的另一个验证码
- `PUT /api/user/profile` 可只提交 `username` 或 `nickname`；未提交的字段保持原值。昵称最长 128 个字符
- `GET /api/user/login-logs` 只返回当前 JWT 对应 `userId + appId` 的记录，不会跨 APP 暴露
- `GET /api/user/profile` 使用 JWT 中的 APP，不接收客户端传来的 userId 或 appId；会员权益按当前 APP 返回，AI 点数余额按账号汇总并跨 APP 共用
- 修改或设置密码会推进令牌版本，旧 access token 随即失效；客户端随后应重新登录

#### 自助注销

先通过 `POST /api/auth/send-code` 向当前绑定手机号发送验证码，再携带当前用户 JWT 请求 `POST /api/user/close-account`。请求体为 `{"code":"123456"}`。验证码属于当前登录的 APP。成功时返回 `code=0`，客户端应清除会话并回到登录页。

注销覆盖该登录账号的全部会话。全局账号覆盖使用该账号的 APP，独立账号覆盖当前 APP。服务会释放绑定手机号和用户名，后台任务清理头像、云端同步文件和个人配置，交易、点数流水及审计记录按原用户 ID 保留。该手机号重新注册时会创建新账号。

#### 登录冻结和后台管理

APP 账号和后台管理员账号每累计 5 次错误密码，依次冻结 15、30、60、120、240 分钟，之后以 240 分钟为上限。冻结期间的登录请求不推进冻结时间。成功登录、密码重置或手动解除会清除计数。后台可以分别封禁账号和清除临时冻结。

用户和管理员的查询接口返回 `lockedUntil`、`failedPasswordAttempts` 和 `temporarilyLocked`。解除冻结分别使用 `POST /admin/api/users/{id}/clear-freeze` 和 `POST /admin/api/admin-users/{id}/clear-freeze`。封禁与解除封禁分别对对应的 `status` 接口提交 `DISABLED` 或 `ENABLED`。

### 5.4.1 AI 模型与点数

客户端使用同一个 `appId` 调用 `GET /api/ai/models?appId=...`，读取 `data.data[]`；`GET /v1/models?appId=...` 直接返回 `{"object":"list","data":[...]}`，适合要求 OpenAI 列表格式的客户端。两个接口均支持可选 `type` 参数，取值为 `chat`（文字，也接受 `text`）、`embedding`、`image`、`video`、`audio`、`search` 或 `3d`，例如 `GET /api/ai/models?appId=1003&type=chat`；不传则返回全部类型，未知类型返回参数错误。`audio` 当前同时包含音乐与语音。未传 `providerCode` 和 `platformId` 时只返回 APP 默认 AI 平台的模型；可显式指定 `platformId` 切换具体平台，或指定 `providerCode` 使用该供应商下优先设为默认的已启用平台。类型筛选在平台选择后生效，所选平台没有该类型时返回空列表，不自动合并其他平台；模型厂家由返回项的 `owned_by` 表示。两个模型列表接口均可在登录前匿名调用，只需提供已启用的 `appId`，不需要用户 JWT 或 APP Secret/签名。聊天、向量调用及点数接口继续使用各自的鉴权要求。

模型项含 `id`、`name`、`type`、`provider`、`platformId` 与 `pricing`。同名模型可能由多个平台提供，客户端应保存所选的 `platformId` 并在调用时传回。ACE 的 `pricing` 按平台倍率展示：聊天模型同时显示 `inputPointsPerMillion` 和 `outputPointsPerMillion`，单位是每百万 token；向量模型只有输入 token 单价；其他模型显示 `minPoints`、`maxPoints` 和原始 `unit`（如 `per second`、`per generation`、`per image`、`per 1M characters`），表示**每单位**点数区间，不是整次请求总价。例如视频按秒计费时还需乘时长。`priceType` 为 `token_usage`、`fixed`、`range`、`estimated` 或 `unavailable`；`estimated` 与 `usageMetered` 保留 ACE 原始报价性质。`available` 表示目录有报价，`billable` 表示当前服务能够可靠计算并扣点。ACE 目录没有提供视频尺寸/清晰度对应的具体档位，`variantPricesAvailable=false`；不能把价格区间当作某个尺寸的确定价格。仅有区间、估算价或无法核验实际用量的模型目前 `billable=false`，调用前返回模型不可用，避免按区间上限误扣。最终聊天/向量点数仍按实际 token 用量计算。

`GET /api/ai/points?appId=...` 返回明确 Schema：`data.unit` 固定为 `AI_POINT`，`balancePoints`、`totalGrantedPoints`、`totalSpentPoints` 均为十进制点数，最多 6 位小数；客户端应按十进制数处理，避免二进制浮点累加。点数余额按登录账号及 APP 的点数使用范围查询。账号共享点数可跨 APP 使用，APP 专属点数仅供当前 APP 使用。APP 单独账号使用独立的登录身份。`data.modelSelection` 则按当前 APP 返回模型选择：`defaultModels` 按类型返回 APP 默认，每项包含 `model` 和 `platformId`；`preferredModel`、`preferredPlatformId` 是账号在此 APP 保存的首选；`selectedModel`、`platformId`、`providerCode` 是当前生效值。未配置可用模型时相应字段为 `null`。`GET /api/user/profile` 中的 `aiPoints` 也包含同样的 `modelSelection`。余额和累计收支不随领取周期重置。`GET /api/ai/points/transactions?appId=...&page=0&size=20` 返回当前点数使用范围内的流水；每条记录的 `appId` 表示消费来源，账号级管理调整的来源为 `ADMIN`。`data.content[]` 字段为：`id`（流水 ID）、`appId`、`type`（`GRANT` 或 `CONSUME`）、`featureName`（发放原因或 ACE 操作名）、`model`、`deltaPoints`（正数入账、负数扣减）、`balanceAfter`、`aceCredits`、`multiplier`、`requestId`、`createdAt`（发生时间）。`deltaPoints` 与 `balanceAfter` 同样最多 6 位小数；正数入账、负数扣减。聊天流水的 `requestId` 与聊天响应相同，可用于对账；它不是客户端幂等键。`size` 限 1–100。数据始终限于当前 JWT 用户。

#### 默认赠点和周期领取

- **会员权益 → 会员配置** 设置全局默认。**APP 管理 → 编辑 APP → AI 点数 → 点数权益** 覆盖当前 APP，无论点数使用范围是账号共享还是 APP 专属。会员商品的「点数权益」覆盖日、周、月领取规则。额度、显示名称和有效期可分别留空继承上一级，额度填 0 关闭。全局额度留空时默认关闭。
- 新用户赠点按「全局 → APP」在首次创建账号时发放。同一全局账号首次绑定使用 APP 专属点数的应用时，也可领取该 APP 的新人赠点。日、周、月领取按「全局 → APP → 生效会员商品」计算。多个生效商品设置了同一周期的额度时，取最高的显式额度，并使用该商品设置的名称和有效期；同额按商品 ID 从小到大取第一个。没有商品设置额度时，第一个配置名称或有效期的商品可覆盖对应字段。
- 有效期从发放时按天、月或年加算。未配置时，新用户赠点默认 1 年，日、周、月领取均默认 1 个月。点数批次保存发放时的名称和到期时间。购买点数按所购方案有效期计算。
- 日、周、月独立领取，每个账号在同一点数使用范围内每周期最多领取一次。按北京时间零点切换，周一开启新一周，每月 1 日开启新月份。同周期已领取后，购买会员或调整配置不会再发一笔。账号共享点数在不同 APP 查询和领取时使用同一记录。

`GET /api/ai/points/benefits?appId=1003` 返回三个周期的状态。`POST /api/ai/points/benefits/daily/claim?appId=1003` 不传请求体，返回指定周期状态。两者均使用该 APP 的登录访问令牌。周期参数为 `daily`、`weekly` 或 `monthly`。

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "period": "daily",
    "periodStart": "2026-12-14",
    "nextAt": "2026-12-15T00:00:00+08:00",
    "points": 1.25,
    "name": "每日领取点数",
    "validityAmount": 1,
    "validityUnit": "MONTH",
    "claimedPoints": 1.25,
    "claimable": false
  }
}
```

`points`、`name`、`validityAmount`、`validityUnit` 是当前生效规则。`validityUnit` 取 `DAY`、`MONTH` 或 `YEAR`。`claimedPoints` 是本周期实际入账，未领取时为 `null`。额度为零或本周期已领取时，POST 返回当前状态，无新增入账。同周期重试不会重复发放。领取后可刷新 `GET /api/ai/points` 获取余额和 `/api/ai/points/transactions` 获取流水。赠点与领取的流水事项分别为 `POINT_BENEFIT_WELCOME`、`POINT_BENEFIT_DAILY`、`POINT_BENEFIT_WEEKLY`、`POINT_BENEFIT_MONTHLY`。

后台 `POST /admin/api/ai-points/grant` 的 `points` 与 `POST /admin/api/ai-points/adjust` 的 `deltaPoints` 均接受最多 6 位小数；最小非零变动为 `0.000001` 点。AI 实际费用按 6 位小数向上取整，余额、扣费响应和流水保持相同精度。数据库升级使用 `V23__decimal_ai_points.sql` 将原有整数列改为 `DECIMAL(24,6)`，已有余额和流水数值保持不变。

账号首选模型使用当前用户 JWT 的 APP 作用域，不需要另传用户 ID 或 APP ID：`PUT /api/ai/model-preference` 请求体为 `{"model":"gpt-main","platformId":123}`，其中 `platformId` 可省略，省略时选择 APP 默认平台；模型必须属于该 APP 已启用的平台。`GET /api/ai/model-preference` 读取当前选择；`DELETE /api/ai/model-preference` 清除账号首选并恢复 APP 默认。账号跨 APP 共用时，各 APP 的模型首选彼此独立。

`/api/ai/chat` 和 `/api/ai/acedata/invoke` 都是后台托管平台调用，只使用管理员配置在 AI 平台中的凭据；请求体没有上游 API Key 字段。统一聊天请求是本服务的稳定 JSON 格式，不是原样透传的 OpenAI `/v1/chat/completions`：必须传 `appId` 和聊天内容（`message`，或支持对应协议时使用 `messages`），可选 `model`、`platformId`、`providerCode`、`stream`、`imageUrl`。省略 `model` 时依次使用所选平台上的账号首选模型、所选平台的默认模型、APP 默认模型；仍没有可用模型时返回 `1404`。省略 `platformId` 和 `providerCode` 时使用 APP 默认平台。显式 `platformId` 可在提供同一模型的多个平台实例间切换，其余聊天字段保持不变；同时传 `providerCode` 时两者必须匹配。模型名只用于选择上游模型，不用于推断接口协议；后端按平台类型调用 ACE、API2D、DeepSeek、MoaCode 或通用 OpenAI 兼容适配器。通用兼容平台的 Base URL 应指向 `/v1`，支持 `/models` 与 `/chat/completions`，按后台配置的 token 价格扣点。

API2D 使用后台主账号模型 Key，不会为用户创建或分发子 Key。API2D 和通用兼容平台按平台配置的模型输入/输出 token 单价、点数换算值和倍率记入用户内部点数流水；成功响应包含 `billing.pointsCharged`、`billing.pointsRemaining`，流水 `requestId` 与聊天响应一致。管理员需要为默认模型或具体模型配置 token 单价，否则模型不可用于托管聊天。`POST /api/ai/chat` 必须带 `Idempotency-Key` 请求头（1–128 位字母、数字、点、下划线、冒号或横线）。同一用户和 APP 下，同键同请求成功后返回原响应，不会再次调用上游或扣点；同键不同请求返回 `409`。响应 `data` 包含 `providerCode`、`platformId`、`model`、`content`、`requestId`、`usage`、`providerRequestId`、`billing`。ACE 聊天按实际用量结算，流水 `requestId` 与响应一致；预估额度不足时不调用上游。实际用量超过预估时余额可能短暂为负，后续点数发放先抵扣欠额。

MoaCode GPT 支持用 `messages` 替代 `message`，接收按顺序排列的 `system`、`developer`、`user` 和 `assistant` 文本消息。可选 `max_completion_tokens`（兼容 `max_tokens` 和 `max_output_tokens`）和 `response_format: {"type":"json_object"}`。JSON 模式的 `data.content` 仍是字符串，客户端需解析一次。纯文本、截断或拒答返回 `1452`，该请求不会写扣点流水。同一幂等键重试返回原错误。

DeepSeek 的 `/api/ai/chat` 支持按顺序发送 `system`、`user` 和 `assistant` 文本消息，支持 `response_format: {"type":"json_object"}`。客户端继续传 `max_completion_tokens`，后台转发为 DeepSeek 的 `max_tokens`。请在提示词中明确要求输出 JSON，并给出所需结构的示例。后台在该 JSON 模式下关闭上游思考，将输出预算留给 JSON 正文。成功时 `data.content` 保留上游正文的原始字符串。DeepSeek 遇到 `json_schema` 或 `developer` 角色时返回 `1404`。其他未适配的平台或模型协议遇到扩展参数时也返回 `1404`。

DeepSeek JSON 输出失败仍返回 HTTP 200、`code=1452`，且不扣点。新请求的错误响应示例：

```json
{
  "code": 1452,
  "message": "AI 未返回完整的 JSON 对象（上游达到输出长度上限），请求 ID 47c91e72-f9a8-484b-a146-4ad8c8217c3b",
  "data": {
    "requestId": "47c91e72-f9a8-484b-a146-4ad8c8217c3b",
    "reason": "OUTPUT_TRUNCATED"
  }
}
```

| `data.reason` | 含义 |
| --- | --- |
| `OUTPUT_TRUNCATED` | 上游以 `length` 结束，达到输出长度上限 |
| `EMPTY_CONTENT` | 上游结束后正文缺失、为 null 或只有空白 |
| `INVALID_JSON` | 上游正文无法解析为单个完整的 JSON 对象 |
| `OUTPUT_REFUSED` | 上游拒答或触发内容过滤 |
| `UNEXPECTED_RESPONSE` | 上游聊天响应结构或结束状态异常 |

同一幂等键重试返回原错误和请求 ID。可用 `GET /api/ai/chat/requests/{requestId}?appId=...` 查询状态。调整输出预算或精简任务后，应以新的幂等键发出请求。

#### 按 JSON Schema 输出

在同一个 `POST /api/ai/chat` 请求中设置 `response_format.type` 为 `json_schema`。继续发送 APP 登录令牌和 `Idempotency-Key`。

```json
{
  "appId": "1003",
  "messages": [
    {"role": "system", "content": "总结日记并生成标签。"},
    {"role": "user", "content": "今天学做饭。"}
  ],
  "response_format": {
    "type": "json_schema",
    "json_schema": {
      "name": "diary_result",
      "strict": true,
      "schema": {
        "type": "object",
        "properties": {
          "summary": {"type": "string"},
          "tags": {"type": "array", "items": {"type": "string"}}
        },
        "required": ["summary", "tags"],
        "additionalProperties": false
      }
    }
  }
}
```

`name` 允许 1–64 位字母、数字、下划线和横线。`schema` 的根类型须为 `object`，`description` 可选，`strict` 默认开启。MoaCode GPT 的 Chat Completions 使用 `response_format.json_schema`，Responses 使用 `text.format` 下的同名配置字段。具体 Schema 约束由上游执行，后台校验返回内容是一个完整的 JSON 对象，客户端可在解析 `data.content` 后校验业务字段。

配置格式错误返回 `400`，上游模型或协议不支持时返回 `1404`，纯文本、拒答和截断返回 `1452`。修改 Schema 属于修改请求，须使用新的幂等键。既有 `{"type":"json_object"}` 继续使用原请求和响应格式。

超时后用 `GET /api/ai/chat/requests?appId=...` 携带原 `Idempotency-Key` 查询；已拿到 `requestId` 时也可用 `GET /api/ai/chat/requests/{requestId}?appId=...`。状态为 `SUCCEEDED` 时 `data.result` 是原响应，`FAILED` 时查看 `errorCode`，`IN_PROGRESS` 或 `UNKNOWN` 时不得更换幂等键重发。`UNKNOWN` 表示上游或本地提交结果待人工核对，以避免重复扣费。聊天请求失败不会写扣点流水。

客户端生成向量使用统一入口 `POST /api/ai/embeddings`，认证头与聊天接口相同，并必须带 `Idempotency-Key`（1–117 位字母、数字、点、下划线、冒号或横线）。请求体示例：`{"appId":"demo-app","model":"text-embedding-3-small","input":"待检索文本","platformId":123}`。`input` 可以是单条文本或最多 128 条文本的数组；可选 `dimensions`（1–3072）和 `encoding_format`（`float` 或 `base64`）。`platformId` 省略时使用 APP 默认平台，该平台没有指定的可计费向量模型时返回 `1404`；指定时可切换同一模型的不同平台实例。模型从 `GET /api/ai/models?appId=...&platformId=<已启用的向量平台>` 的 `type=embedding` 且 `pricing.available=true` 条目选择。ACE 和通用 OpenAI 兼容平台可用同一入口；兼容平台需在后台填写向量模型 ID、输入 token 单价和支持 `/v1/embeddings` 的 Base URL。MoaCode 暂无向量适配器。

成功响应遵循固定的 `ApiResponse<AiEmbeddingResult>`：`data.data[]` 包含 `index` 和 `embedding`（数字数组或 base64 字符串）；`data.usage.inputTokens/totalTokens` 是用量；`data.billing` 包含 `unit=AI_POINT`、`pointsCharged`、`pointsRemaining`，ACE 另有 `aceCredits` 和 `multiplier`；`data.requestId`、`data.platformId`、`data.model` 表示实际调用。状态查询返回 `ApiResponse<AiEmbeddingRequestStatus>`，成功时 `data.result` 使用同一响应类型。同键同请求重试返回保存的原响应，不重复扣点；同键不同请求返回 `409`。超时后用 `GET /api/ai/embeddings/requests?appId=...` 并带原 `Idempotency-Key` 查询状态；`UNKNOWN` 时不要换键重发。向量只按输入 token 单价结算，不把返回的向量数组当作输出 token；缺少上游实际用量时保留待核对状态。

测试环境的完整路径为 `http://claw.iwxyi.com:8888/api/ai/embeddings`。请求示例（APP 鉴权已启用时，另按本文件的 APP 鉴权章节发送 `X-App-Id` 和服务端生成的认证头）：

```http
POST /api/ai/embeddings HTTP/1.1
Authorization: Bearer <user-token>
Idempotency-Key: document-42-v1
Content-Type: application/json

{"appId":"demo-app","model":"text-embedding-3-small","input":["第一段文本","第二段文本"],"platformId":123,"encoding_format":"float"}
```

```json
{"code":0,"message":"ok","data":{"object":"list","data":[{"index":0,"embedding":[0.12,-0.34]},{"index":1,"embedding":[0.56,0.78]}],"model":"text-embedding-3-small","usage":{"inputTokens":12,"totalTokens":12},"requestId":"server-request-id","platformId":123,"providerCode":"acedata","billing":{"unit":"AI_POINT","pointsCharged":0.000002,"pointsRemaining":99.999998,"aceCredits":0.000001,"multiplier":1.5}}}
```

示例中的向量维度和价格仅用于说明字段。请求状态查询：`GET http://claw.iwxyi.com:8888/api/ai/embeddings/requests?appId=demo-app`，请求头继续使用原 `Authorization` 和 `Idempotency-Key`。Swagger UI 位于 `http://claw.iwxyi.com:8888/swagger-ui/index.html`。

客户端可按业务码处理：`1401` 重新登录，`1402` 点数不足，`1404` 模型不可用或无可靠报价，`1409` 聊天请求处理中或结果待确认，`1429` AI 限流。通用 `400`、`403`、`404`、`409`、`500` 仍可能出现；上游错误在未能确认执行结果时会保持 `UNKNOWN`。

用户自行配置的 AI 供应商和 API Key 属于客户端侧配置：客户端直接按供应商提供的 API 地址和格式调用，不经过本后台，也不受 APP 的 AI 平台选择或后台 AI 点数机制影响。后台的 `/api/ai/models` 和 `/v1/models` 默认只列出该 APP 默认托管平台的模型，显式指定平台时仅查询 APP 已启用的平台。

P0 部署缺口：`claw.iwxyi.com` 的 API HTTPS 反向代理尚未就绪；生产环境须配置 TLS 及受控 CORS 来源。ACE 通用调用入口仍须补幂等机制。

模型发现和账号登录是独立流程。客户端可以随时匿名读取 `/api/ai/models?appId=...` 并筛选模型，无需先登录，也无需在登录后重新读取；登录仅用于获取当前账号资料、AI 点数和发起付费 AI 调用。付费响应的 `billing.pointsRemaining` 可更新余额，也可重新读取 `/api/ai/points`。

### 5.4.2 APP 账号作用域

APP 配置项 `singleAppAccount` 默认为 `false`。关闭时账号按全局手机号/用户名查找，同一用户可以绑定多个 APP。开启时，新账号使用 APP 独立作用域；开启动作会为当前 APP 已绑定的全局用户创建独立副本、迁移该 APP 的订单/会员/配置/文件关联，并撤销此 APP 的旧会话。AI 点数绑定用户账号，不会随 APP 账号拆分复制。旧的全局账号只有在仍绑定该 APP 时才兼容登录。

关闭单独账号必须先由管理员调用预检。每个同手机号冲突需要显式指定 APP 用户、全局目标用户和数据优先级：

```json
[
  {"sourceUserId": 123, "targetUserId": 45, "dataPolicy": "APP_WINS"}
]
```

`dataPolicy` 可为 `GLOBAL_WINS` 或 `APP_WINS`，用于配置和文件的同键冲突。用户资料、密码凭据以全局账号为准；AI 点数余额相加，流水和订单等历史关联迁移到全局账号。预检后出现的新冲突会使整个合并事务失败；成功后同手机号登录继续返回全局用户 ID。管理员操作属于后台 API，不应由普通客户端调用。

### 5.5 用户配置同步

以下接口都需要用户 JWT，按当前 token 中的 `userId + appId` 隔离：

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/api/configs` | 列出当前用户当前 APP 的配置 |
| GET | `/api/configs/changes?sinceVersion=0` | 按版本号查询增量变更 |
| GET | `/api/configs/{key}` | 查询单个配置 |
| PUT | `/api/configs/{key}` | 新增或更新配置 |
| DELETE | `/api/configs/{key}` | 删除配置 |

配置同步适合保存小体积配置，例如 `ini/json/xml/yaml` 文本。服务端按用户 + APP 隔离，并维护单调递增版本号，客户端可以用 `changes` 做增量同步和删除感知。

## 6. 模块二：设备接口

### 6.1 注册设备

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/device/register` |
| 用途 | 注册设备或获取已有设备记录 |
| 鉴权 | 通常仅 APP 鉴权；不需要用户 JWT |

请求示例：

```http
POST /api/device/register
Content-Type: application/json

{
  "appId": "demo-app",
  "deviceCode": "device-001",
  "deviceName": "iPhone 15",
  "deviceType": "ios",
  "deviceFingerprint": "fingerprint-001"
}
```

请求字段：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string | 是 | APP 标识 |
| `deviceCode` | string | 是 | 设备唯一编码 |
| `deviceName` | string | 否 | 设备名 |
| `deviceType` | string | 否 | 设备类型，如 `ios`、`android` |
| `deviceFingerprint` | string | 否 | 设备指纹 |

响应常见字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | 设备 ID |
| `appId` | string | APP 标识 |
| `userId` | number/null | 当前绑定用户 |
| `deviceCode` | string | 设备编码 |
| `bindStatus` | string | 绑定状态 |
| `bindAt` | string/null | 绑定时间 |
| `lastLaunchAt` | string/null | 最近启动时间 |

### 6.2 上报启动记录

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/device/launch` |
| 用途 | 上报设备启动事件 |
| 推荐接入方 | 客户端、宿主 APP、设备代理服务 |
| 鉴权 | 通常仅 APP 鉴权；不需要用户 JWT |

请求示例：

```http
POST /api/device/launch
Content-Type: application/json

{
  "appId": "demo-app",
  "deviceCode": "device-001",
  "userId": 1,
  "platform": "ios",
  "version": "1.0.0",
  "networkType": "wifi",
  "ipAddress": "127.0.0.1",
  "sessionId": "sess-20260614-001",
  "previousSessionId": "sess-20260614-000",
  "previousSessionEndAt": "2026-06-14T10:25:30",
  "previousDurationSeconds": 1530,
  "eventData": "{\"channel\":\"appstore\"}"
}
```

请求字段：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string | 是 | APP 标识 |
| `deviceCode` | string | 是 | 设备编码 |
| `userId` | number | 否 | 启动时关联用户 |
| `platform` | string | 否 | 平台 |
| `version` | string | 否 | 客户端版本 |
| `networkType` | string | 否 | 网络类型 |
| `ipAddress` | string | 否 | IP |
| `sessionId` | string | 建议 | 本次启动会话 ID；客户端每次启动生成并持久化到本地 |
| `previousSessionId` | string | 否 | 上次启动会话 ID；下次启动补退出时传入，用于绑定对应 `LAUNCH` |
| `previousSessionEndAt` | string | 否 | 上次退出时间；需和 `previousSessionId` 一起传，匹配到对应启动后回填到该 `LAUNCH` |
| `previousDurationSeconds` | number | 否 | 上次使用时长秒数；不传时后台用对应 `LAUNCH.createdAt` 和 `previousSessionEndAt` 计算 |
| `eventData` | string | 否 | 扩展 JSON 字符串 |

接入建议：

| 建议 | 说明 |
|---|---|
| 首次启动先注册设备 | 没有本地设备标识时先调 `/register` |
| 启动上报不要阻塞主流程 | 失败时建议降级为日志/异步重试 |
| 每次启动生成 `sessionId` | 推荐 UUID 或雪花 ID；启动成功后本地保存，供下次启动补退出使用 |
| 下次启动补传上次退出数据 | 同时传 `previousSessionId` 和 `previousSessionEndAt`；后台匹配不到对应启动时不会回填时长，避免误算超长时长 |
| 保持 `deviceCode` 稳定 | 避免重复建设备 |

会话绑定流程：

| 时机 | 客户端行为 | 后台结果 |
|---|---|---|
| 第 1 次启动 | 生成并上报 `sessionId=A` | 写入 `LAUNCH(A)` |
| 第 1 次退出 | 本地记录退出时间，不立即要求上传 | 不变 |
| 第 2 次启动 | 生成 `sessionId=B`，同时上报 `previousSessionId=A` 和上次退出时间 | 找到 `LAUNCH(A)` 后回填退出时间和时长，再写入 `LAUNCH(B)` |
| 中间启动漏报 | 补传的 `previousSessionId` 找不到 | 不回填时长 |

## 7. 模块三：会员接口

### 7.1 查询会员状态

| 项目 | 内容 |
|---|---|
| 方法 | `GET` |
| 路径 | `/api/member/status` |
| 用途 | 查询账号会员或设备会员状态 |
| 鉴权 | 依 APP 模式而定；标准 APP 且用 `userId` 查询时通常应带用户 JWT |

请求示例（账号会员）：

```http
GET /api/member/status?appId=demo-app&userId=1
Authorization: Bearer <user-token>
```

请求示例（设备会员）：

```http
GET /api/member/status?appId=demo-app&deviceCode=device-001
```

请求参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string | 是 | APP 标识 |
| `userId` | number | 否 | 用户 ID |
| `deviceId` | number | 否 | 设备 ID |
| `deviceCode` | string | 否 | 设备编码 |

约束：

| 规则 | 说明 |
|---|---|
| 至少提供一个主体 | `userId` 或 `deviceId` 或 `deviceCode` |
| 标准 APP | 更推荐 `userId + user-token` |
| 设备会员 APP | 更推荐 `deviceId/deviceCode` |

响应常见字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `active` | boolean | 是否有效 |
| `status` | string | 会员状态 |
| `expireAt` | string/null | 到期时间 |

## 8. 模块四：支付接口

### 8.1 创建订单

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/payment/create-order` |
| 用途 | 创建支付订单并返回拉起支付所需参数 |
| 鉴权 | 通常需要 APP 鉴权；标准 APP 的用户订单建议带用户 JWT |

请求示例（账号会员）：

```http
POST /api/payment/create-order
Content-Type: application/json
Authorization: Bearer <user-token>

{
  "appId": "demo-app",
  "userId": 1,
  "packageId": 1,
  "payChannel": "ALIPAY"
}
```

请求示例（设备会员）：

```http
POST /api/payment/create-order
Content-Type: application/json

{
  "appId": "demo-device-app",
  "deviceId": 1,
  "packageId": 1,
  "payChannel": "AGGREGATE"
}
```

请求字段：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string | 是 | APP 标识 |
| `packageId` | number | 是 | 套餐 ID |
| `userId` | number | 条件必填 | 标准 APP 常用 |
| `deviceId` | number | 条件必填 | 设备会员 APP 常用 |
| `payChannel` | string | 否 | `ALIPAY`、`WECHAT`、`AGGREGATE`，默认支付宝 |

响应示例：

```json
{
  "code": 0,
  "message": "ok",
  "data": {
    "orderNo": "LFP202606140001",
    "amountCents": 990,
    "paymentParams": {
      "provider": "mock-aggregate",
      "configured": true
    }
  }
}
```

响应字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `orderNo` | string | 系统订单号 |
| `amountCents` | number | 金额，单位分 |
| `paymentParams` | object | 支付拉起参数，结构由渠道决定 |

### 8.2 支付回调

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `${domain}/api/payment/notify/{payChannel}` |
| 用途 | 接收第三方支付回调 |
| 鉴权 | 不走 APP Secret/签名鉴权，应由支付渠道验签保障 |

请求示例：

```http
POST ${domain}/api/payment/notify/ALIPAY
Content-Type: application/json

{
  "payload": "verified=true&orderNo=LFP202606140001&tradeNo=T202606140001&status=SUCCESS"
}
```

路径参数：

| 参数 | 说明 |
|---|---|
| `payChannel` | `ALIPAY`、`WECHAT`、`AGGREGATE` |

兼容字段：

| 语义 | 可识别字段 |
|---|---|
| 订单号 | `orderNo`、`order_no`、`out_trade_no` |
| 渠道交易号 | `tradeNo`、`trade_no`、`transaction_id` |
| 成功状态 | `verified=true`、`success=true`、`paid=true`、`status=SUCCESS`、`trade_status=TRADE_SUCCESS` |

回调建议：

| 建议 | 说明 |
|---|---|
| 保证幂等 | 第三方会重复通知 |
| 不依赖前端回跳 | 最终以服务端回调为准 |
| 生产接入时接官方验签 | 当前骨架仅用于本地联调 |

### 8.3 开发模拟支付

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/payment/dev/mark-paid` |
| 用途 | 开发环境一键把订单标记支付成功 |
| 属性 | 仅开发联调使用，禁止外部正式依赖 |

## 9. 模块五：云同步接口

说明：本模块默认要求用户 JWT，适合登录用户的私有配置、图片、增量同步场景。

### 9.1 上传文件

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/sync/upload` |
| 鉴权 | 必须用户 JWT |
| Content-Type | `multipart/form-data` |

请求字段：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `file` | file | 是 | 文件内容 |
| `path` | string | 否 | 目标虚拟路径，默认 `/` |

响应字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | number | 文件 ID |
| `virtualPath` | string | 虚拟路径 |
| `fileName` | string | 文件名 |
| `contentType` | string | MIME 类型 |
| `sizeBytes` | number | 文件大小 |
| `checksum` | string | SHA-256 |
| `fileCategory` | string | 文件类别 |
| `version` | number | 版本号 |
| `deleted` | boolean | 是否已删除 |
| `createdAt` | string | 创建时间 |
| `updatedAt` | string | 更新时间 |

### 9.2 列目录

| 项目 | 内容 |
|---|---|
| 方法 | `GET` |
| 路径 | `/api/sync/list` |
| 鉴权 | 必须用户 JWT |

请求示例：

```http
GET /api/sync/list?path=/settings
Authorization: Bearer <user-token>
```

### 9.3 获取下载链接

| 项目 | 内容 |
|---|---|
| 方法 | `GET` |
| 路径 | `/api/sync/{fileId}/url` |
| 鉴权 | 必须用户 JWT |

响应常见字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| `url` | string | 限时下载地址 |
| `expiresInSeconds` | number | 过期秒数 |

### 9.4 删除文件

| 项目 | 内容 |
|---|---|
| 方法 | `DELETE` |
| 路径 | `/api/sync/{fileId}` |
| 鉴权 | 必须用户 JWT |
| 说明 | 软删除，便于增量同步感知删除事件 |

### 9.5 查询增量变更

| 项目 | 内容 |
|---|---|
| 方法 | `GET` |
| 路径 | `/api/sync/changes` |
| 鉴权 | 必须用户 JWT |

请求示例：

```http
GET /api/sync/changes?since=1718352000000
Authorization: Bearer <user-token>
```

请求参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `since` | number | 是 | 毫秒时间戳 |

云同步限制：

| 项目 | 默认值 | 说明 |
|---|---|---|
| 配置文件最大大小 | `512 KB` | `max-config-file-bytes` |
| 图片最大大小 | `5 MB` | `max-image-file-bytes` |
| 默认用户配额 | `50 MB` | `default-quota-bytes` |
| 最大文件数 | `500` | `max-file-count` |
| 最大目录深度 | `8` | `max-path-depth` |
| 上传限频 | `20 次/分钟` | `upload-rate-limit-per-minute` |

## 10. 模块六：适配器接口

### 10.1 上报适配数据

| 项目 | 内容 |
|---|---|
| 方法 | `POST` |
| 路径 | `/api/adapter/report` |
| 用途 | 外部适配层/采集层向平台上报业务数据 |
| 鉴权 | 若启用 APP 鉴权，通常需通过 APP Secret/签名 |

请求字段：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `appId` | string | 是 | APP 标识 |
| `sourceId` | string | 是 | 来源标识 |
| `reportType` | string | 是 | 报告类型 |
| `payload` | string/object | 是 | 上报内容 |

### 10.2 适配器状态检查

| 项目 | 内容 |
|---|---|
| 方法 | `GET` |
| 路径 | `/api/adapter/status` |
| 用途 | 适配器或宿主系统探活 |
| 鉴权 | 若启用 APP 鉴权，通常需通过 APP Secret/签名 |

## 11. 后台接口概览

说明：以下接口存在完整实现，但主要面向运营后台，不建议其他业务系统直接耦合。

| 分组 | 路径前缀 | 能力 |
|---|---|---|
| 管理员认证 | `/admin/api/auth` | 登录、当前管理员信息 |
| APP 管理 | `/admin/api/apps` | 创建、查询、启停、重置 secret |
| 套餐管理 | `/admin/api/packages` | 创建、查询、修改、启停 |
| 支付配置 | `/admin/api/payment-configs` | 渠道配置维护 |
| 通知配置 | `/admin/api/notification-configs` | 短信/邮件通道维护与测试 |
| 用户与绑定 | `/admin/api/users`、`/admin/api/user-bindings` | 用户和绑定关系维护 |
| 设备/会员/订单 | `/admin/api/devices`、`/admin/api/members`、`/admin/api/orders` | 数据查看与人工处理 |
| 退款 | `/admin/api/refunds` | 退款申请、人工确认 |
| 报表 | `/admin/api/reports/*` | 总览、趋势、支付汇总、多维分析 |
| 日志 | `/admin/api/logs/*` | 操作日志、登录日志、启动日志、支付日志 |
| 导出 | `/admin/api/exports/*` | CSV 导出 |
| 演示 | `/admin/api/demo/*` | 构造演示数据 |

## 12. 典型接入流程

### 12.1 标准 APP：手机号登录 + 会员支付

| 步骤 | 接口 | 说明 |
|---|---|---|
| 1 | `/api/auth/send-code` | 发送验证码 |
| 2 | `/api/auth/login` | 获取 `user-token` 和 `userId` |
| 3 | `/api/member/status` | 查询当前会员状态 |
| 4 | `/api/payment/create-order` | 创建订单 |
| 5 | 客户端拉起支付 | 使用 `paymentParams` |
| 6 | `/api/payment/notify/{payChannel}` | 渠道服务端回调确认支付 |
| 7 | `/api/member/status` | 再查会员状态确认生效 |

### 12.2 设备会员 APP：设备启动 + 设备订单

| 步骤 | 接口 | 说明 |
|---|---|---|
| 1 | `/api/device/register` | 首次注册设备 |
| 2 | `/api/device/launch` | 每次启动上报 |
| 3 | `/api/member/status` | 按 `deviceCode` 或 `deviceId` 查会员 |
| 4 | `/api/payment/create-order` | 用 `deviceId` 创建订单 |
| 5 | `/api/payment/notify/{payChannel}` | 渠道回调 |

### 12.3 云同步

| 步骤 | 接口 | 说明 |
|---|---|---|
| 1 | `/api/auth/login` | 获取用户 JWT |
| 2 | `/api/sync/upload` | 上传文件 |
| 3 | `/api/sync/list` | 拉目录 |
| 4 | `/api/sync/changes` | 增量同步 |
| 5 | `/api/sync/{fileId}/url` | 下载文件 |
| 6 | `/api/sync/{fileId}` | 删除文件 |

## 13. curl 示例

### 13.1 启动记录接入

```bash
curl -X POST http://localhost:8888/api/device/register \
  -H 'Content-Type: application/json' \
  -d '{
    "appId":"demo-app",
    "deviceCode":"device-001",
    "deviceName":"iPhone",
    "deviceType":"ios"
  }'
```

```bash
curl -X POST http://localhost:8888/api/device/launch \
  -H 'Content-Type: application/json' \
  -d '{
    "appId":"demo-app",
    "deviceCode":"device-001",
    "platform":"ios",
    "version":"1.0.0"
  }'
```

### 13.2 会员查询

```bash
curl 'http://localhost:8888/api/member/status?appId=demo-app&deviceCode=device-001'
```

### 13.3 创建支付订单

```bash
curl -X POST http://localhost:8888/api/payment/create-order \
  -H 'Content-Type: application/json' \
  -d '{
    "appId":"demo-device-app",
    "deviceId":1,
    "packageId":1,
    "payChannel":"ALIPAY"
  }'
```

### 13.4 获取 OpenAPI

```bash
curl http://localhost:8888/v3/api-docs -o lianpayhub-openapi.json
```

## 14. 给 AI 的推荐输入模板

```text
请基于懒一夕官网接入文档和 OpenAPI 为我的项目生成接入代码。

基础信息：
- 服务地址：http://localhost:8888
- OpenAPI：http://localhost:8888/v3/api-docs
- 接入文档：docs/integration-api.md
- 接入场景：启动记录 / 支付 / 会员查询 / 云同步 / 适配器上报
- APP 类型：STANDARD 或 DEVICE_ONLY
- 鉴权模式：关闭 / secret / signature

要求：
1. 生成可直接运行的 client/service
2. 封装 DTO、鉴权、错误处理、超时与重试
3. 给出调用示例
4. 不要猜业务流程，严格按文档实现
```

## 15. 当前能力边界与未来预判

### 15.1 当前已适合稳定对接的能力

| 能力 | 状态 |
|---|---|
| 手机号验证码登录 | 可接入 |
| 设备注册与启动记录 | 可接入 |
| 会员状态查询 | 可接入 |
| 订单创建与支付回调 | 可接入 |
| 云同步基础能力 | 可接入 |
| 适配器数据上报 | 可接入 |

### 15.2 未来高概率会新增的能力

| 方向 | 说明 |
|---|---|
| 公开套餐查询 | 外部 APP 通常需要先拉套餐再下单 |
| 订单查询/轮询 | 用于支付结果确认和补偿 |
| 退款公开接口 | 面向外部业务闭环 |
| 刷新 token / 登出 | 完整登录态管理 |
| 更多登录方式 | 第三方登录、设备登录、账号密码 |
| 云同步批量/冲突处理 | 多端同步会进一步需要 |
| 支付渠道官方 SDK 深度对接 | 生产必需 |
| 更细粒度权限 | 多角色、多系统接入常见需求 |

### 15.3 外部项目对接时不要默认依赖的能力

| 能力 | 原因 |
|---|---|
| `/admin/api/**` 接口 | 面向运营后台，不稳定、权限高 |
| `/api/payment/dev/mark-paid` | 仅开发调试 |
| `debugCode` | 仅开发环境可能返回 |
| 未文档化的内部字段 | 后续可能调整 |

## 16. 文档入口

| 类型 | 地址 |
|---|---|
| OpenAPI JSON | `/v3/api-docs` |
| Swagger UI | `/swagger` |
| Swagger UI 备用 | `/docs` |
| Swagger 默认入口 | `/swagger-ui/index.html` |

## 17. 相关文档

| 文档 | 说明 |
|---|---|
| `README.md` | 项目总览与运行方式 |
| `docs/enterprise-payment-member-system.md` | 业务设计文档 |
| `docs/cloud-sync-file-system.md` | 云同步设计说明 |
| `docs/sql/mysql-5.7-init.sql` | 生产初始化 SQL |


MoaCode / DeepSeek 协议选择、模型价格目录与点数计费见 [托管 AI 接入说明](moacode-deepseek.md)。


模型发现与聊天沿用相同的 APP 默认平台：`/api/ai/models?appId=1003` 与 `/v1/models?appId=1003` 无需额外平台参数即可返回拾年默认 AI 平台的模型和价格。显式传入 `platformId` 或 `providerCode` 可查询其他已启用的平台；未设置默认平台时按聊天规则使用第一个已启用且平台本身启用的配置，无可用平台时返回空列表。账号首选模型不会影响匿名模型发现。


### 统一路由和功能分类

账号资料的 `data.aiPoints.modelSelection.defaultModels` 和点数接口的 `data.modelSelection.defaultModels` 按类型返回默认模型。每个条目包含 `platformId` 和 `model`，例如 `defaultModels.chat.model`、`defaultModels.image.model` 和 `defaultModels.embedding.model`。在「各类型默认平台」中先选择平台，再从该类型的可计费模型中选默认模型。只设置了平台时，非文本类型的 `model` 为 `null`；未配置的非文本类型可通过模型列表选择。旧的单值默认模型字段已移除。

APP 可在「AI 平台 → APP 可用平台 → 各类型默认平台」分别选择文本、向量、图片、视频、音频、语音、音乐、搜索和 3D 平台。例如将文本设为 Moacode、向量设为 ACE Data 后，`GET /api/ai/models?appId=1003&type=chat` 查询 Moacode，`GET /api/ai/models?appId=1003&type=embedding` 查询 ACE Data。`/v1/models` 使用相同规则。聊天与向量调用省略 `platformId` 时也会走对应的类型默认平台，向量仍需传 `model`。显式指定平台时按该平台查询或调用。未设置类型默认时继承 APP 总默认，语音和音乐可先继承音频默认。不传 `type` 的模型列表查询 APP 总默认平台。

客户端可在登录前调用 `GET /api/ai/platforms?appId=1003`。每个条目返回 `platformId`、`providerCode`、`name`、`default`、`modelTypes` 和 `supportsInvoke`。例如，可根据默认平台的 `modelTypes` 是否包含 `embedding` 来显示向量入口。再通过模型列表查询具体模型和价格。

扩展调用可携带 `Idempotency-Key`（1–121 位字母、数字、点、下划线、冒号或横线）。同一用户与 APP 下，同键重试复用已完成的结果，修改参数后复用同一个键会返回冲突。携带键时，成功响应的 `data` 包含 `requestId`、`status` 和 `result`。超时后调用 `GET /api/ai/invoke/requests?appId=1003` 并携带原键。状态为 `IN_PROGRESS` 或 `UNKNOWN` 时请查询原请求，避免重复提交。同一规则也适用于 `/api/ai/acedata/invoke`。省略键时沿用原响应格式，超时后不要自动重试。

聊天 `POST /api/ai/chat`、向量 `POST /api/ai/embeddings` 和扩展调用 `POST /api/ai/invoke` 均需登录并传入与会话一致的 `appId`。可选的 `platformId` 用于选择该 APP 已启用的平台，省略时使用 APP 默认平台（聊天仍支持旧的 `providerCode` 选择方式）。请求状态查询也需提供与会话一致的 `appId`。模型发现是匿名接口，需传 `appId`，可选传 `platformId`。平台不支持所选能力时返回 `1404`，不会切换供应商。向量仍需明确指定 `model`。扩展调用目前承载 ACE Data 的 `operation` 和 `parameters`，原路径 `/api/ai/acedata/invoke` 也可使用。

三个调用接口均可在 JSON 请求体中传 `feature`，例如：

```json
{"appId":"1003","message":"分析这篇日记","feature":"jurnal/parse"}
```

`feature` 是客户端定义的功能路径，使用 `/` 分级，每级由 ASCII 字母、数字、下划线、点或连字符组成，最多 8 级、191 字符。聊天和向量的幂等重试须保持该字段相同。成功扣点后，点数流水和管理端使用记录返回原始 `feature` 与显示用的 `featureName`。

在「AI 平台 → APP 可用平台 → 功能名称」配置字典。完整路径优先，例如 `jurnal/parse` 显示为「日记分析」。没有完整路径映射时逐段查找，例如单独配置 `jurnal` 为「日记」，结果为「日记 / parse」。流水保存扣费时的显示名。管理端可用 `GET /admin/api/ai-usage/feature-totals?appId=1003&feature=jurnal` 汇总指定路径及其下级的扣费次数和点数。

### MoaCode 图像生成

用 `GET /api/ai/models?appId=1003&type=image` 查询 APP 默认平台的图像模型。也可传 `platformId` 查询该 APP 已启用的其他平台。MoaCode 目录同步后会列出当前 Key 可用的 Nano Banana 模型及价格。

带登录令牌和 `Idempotency-Key` 调用 `POST /api/ai/invoke`：

```json
{
  "appId": "1003",
  "operation": "image-generation",
  "feature": "journal/illustration",
  "parameters": {
    "model": "gemini-3.1-flash-image-preview",
    "prompt": "为这篇日记生成一张插画"
  }
}
```

编辑图片时可选传 `parameters.image`，值为 PNG、JPEG、GIF 或 WebP 的 Base64 data URL。成功后在 `data.result.image` 读取生成图片的 data URL，`data.result.usage` 和 `data.result.billing` 分别包含实际用量和结算信息。扣点使用该模型的目录价格，包括每次请求价和适用的 token 价格。

### MoaCode 聊天协议

客户端统一调用 `POST /api/ai/chat`，无需自行转换供应商协议。MoaCode 平台中 GPT 按后台设置使用 `/v1/responses`（默认）或 `/v1/chat/completions`；`claude-*` 使用 `/v1/messages`；`gemini-*` 使用 `/v1beta/models/{model}:generateContent`。客户端只需从对应 APP / 平台的模型目录选择模型；后台按该账号可用渠道获取价格，成功后统一结算点数。Gemini 输出用量包含思考 token，缓存输入按缓存价结算，完整说明见 [MoaCode / DeepSeek 托管 AI](moacode-deepseek.md)。
# 会员商城

APP 商城的商品类型使用 `VIP`（订阅会员）、`PERMANENT_ACCESS`（永久授权）和 `AI_CREDITS`（点数）。目录的方案包含 `productId`、`productName` 和 `subtypeId`。后台商品名称可编辑，排序和订单履约继续使用既有商品与方案 ID。商品编码用于后台配置同步和旧购买接口。创建商品可省略编码和子类型 ID，服务端按 APP 和商品类型分配子类型，从 0 起递增。已有方案的商品保留其子类型 ID。

会员类型和等级由商品决定。管理员在商品的创建或更新请求中通过 `membershipLevel` 配置等级，默认 1，范围为 1 至 100。目录仍返回方案适用的商品会员类型和等级。新订单保存下单时的会员类型和等级。

订阅方案的 `durationMonths` 与 `durationDays` 可叠加。后台从生效时间或当前有效会员的到期时间起，先加自然月，再加天数。目标月份没有对应日期时取该月最后一天。例如 1 月 31 日加 1 个月为 2 月最后一天，再加 3 天为 3 月 3 日。仅按天时传 `durationMonths: 0` 和正整数 `durationDays`。永久授权无需填写时长。

方案默认 `sortOrder: 0`，可选的 `badgeText` 默认为空。方案按排序值升序排列，相同排序值按创建时间升序排列。

同一订阅商品可用最早创建的 1 月方案作为定价基准。多月方案通过 `autoPrice` 与 `autoOriginalPrice` 分别启用售价、原价的自动计算，金额等于相应基准价乘以月数。修改基准价会同步有效金额。取消自动时按请求提交的金额保存。最后一个 1 月方案移除后，关联方案保留当时的金额并关闭自动。已下单的金额按订单记录处理。

订单响应的 `durationMonths` 和 `membershipDurationDays` 是订单实际发放的时长。启用叠加前已创建的按月订单按原条款履约。

商品与方案分别通过 `PATCH /admin/api/products/{id}/status?status=DISABLED` 和 `PATCH /admin/api/products/plans/{id}/status?status=DISABLED` 禁用，使用 `ENABLED` 重新启用。两者都启用时才能新建对应订单，已购买权益按原订单生效。

永久授权方案无需时长，通过 APP 商城确认支付后发放。永久订单返回 `permanentMembership=true`，有效的永久权益在会员状态中以 `permanent=true` 表示。客户端据此展示「永久有效」。购买记录可用 `type=VIP`、`type=PERMANENT_ACCESS` 或 `type=AI_CREDITS` 筛选。

商城人工下单和在线下单支持 `Idempotency-Key`。每次新的购买意图生成一个随机 UUID，请求超时或响应丢失时用原键和相同参数重试。键限 16 至 64 个 ASCII 字母、数字、下划线或连字符，按账号和 APP 隔离。相同键和参数返回原订单，改用不同方案、渠道或支付方式会返回业务码 `409`。在线订单待支付且未过期时会同时返回原支付参数。已支付、已关闭或超过支付有效期时应查询订单状态。

客户端按通用鉴权规则发送用户访问令牌及当前部署要求的 APP 鉴权头，例如密钥模式的 `X-App-Id` 和 `X-App-Secret`。客户端可以调用 `GET /api/purchase/catalog?appId=1003` 读取套餐与 `onlinePaymentChannels`，通过 `POST /api/purchase/checkout?appId=1003` 发起在线支付。例如请求体为 `{"planId":123,"payChannel":"ALIPAY","payMode":"APP"}`。响应包含 `order` 与 `paymentParams`。支付宝支持 `PAGE`、`APP`、`QR`。管理员为该 APP 的支付宝渠道开通「商城启用手机网站支付」后，可请求 `WAP`。开通前需要在支付宝商户侧开通手机网站支付并将同步跳转地址配置为正式商城的 `/account-purchase/index.html`。客户端支付完成后调用 `GET /api/purchase/orders/{orderNo}?appId=1003` 查询服务端支付结果。人工订单使用 `POST /api/purchase/orders?appId=1003`，请求体为 `{"planId":123}`。

在线支付响应中，`PAGE` 和 `WAP` 使用 `paymentParams.browserUrl`，`APP` 使用 `paymentParams.orderString`，`QR` 使用 `paymentParams.qrCode`。商城目录的 `browserPaymentModes` 列出已开通的网页支付方式。业务码 `1502` 表示商城支付渠道或方式未开通。业务码 `1501` 表示浏览器购买会话已失效，应从 APP 重新申请商城链接。

`GET /api/purchase/orders/{orderNo}/payment?appId=1003` 可读取本人已有订单的支付参数，无需重新下单。订单响应包含 `shopPlanName`、`durationMonths`、`payMode`、`expireAt`、`expired` 和 `canResume`。只有待支付、仍在有效期且有已保存参数的订单可继续支付。其他订单返回当前状态和空的 `paymentParams`。浏览器购买记录提供「继续付款」，适用于 `PAGE` 和 `WAP` 订单。

`GET /api/purchase/orders/{orderNo}` 的订单详情返回支付时间、退款金额和购买的会员类型、等级。点数已发放时返回 `pointBatch`，包含该笔购买的到账点数、剩余点数和到期时间。批次到期后 `expired=true`，`remainingPoints=0`。客户端只能查询当前 APP 下自己的商城订单。

`GET /api/purchase/orders?appId=1003&page=0&size=20&type=AI_CREDITS&status=PAID` 可按订单类型和支付状态筛选。两个条件均可省略，也可组合。类型支持 `VIP` 和 `AI_CREDITS`，状态支持 `PENDING`、`PAID`、`FAILED`、`CANCELLED`、`PARTIAL_REFUNDED` 和 `REFUNDED`。分页总数按筛选条件计算。

会员和点数的使用范围都先列「账号共享」，再列「APP 专属」。账号共享会员可以在同样启用该范围的 APP 使用，账号共享点数可以在同样使用账号共享点数的 APP 使用。商城目录的 `singleAppAccount` 为 `true` 时，界面按 APP 专属展示两项权益。

商城目录的 `pendingBrowserOrders` 包含同一 APP 和账户可继续支付的网页订单，可按 `planId` 优先展示「继续付款」。目录也会返回会员和点数的使用范围。管理员在「编辑 APP → 人工付款」填写付款指引后，商城才允许新建人工订单。客服链接为可选 HTTPS 地址。原有人工订单仍可查询和确认。

人工订单创建后显示「待付款」。用户完成转账后可点击「我已付款」，或调用 `POST /api/purchase/orders/{orderNo}/report-payment?appId=1003`，无需请求体。浏览器商城使用 `POST /public/account-purchase/orders/{orderNo}/report-payment` 和 `X-Purchase-Session`。两条接口均校验订单归属，重复提交返回同一提交时间。

返回 `manualShopOrder=true` 时表示人工商城订单。待支付状态下，有 `manualPaymentReportedAt` 的订单显示「已提交付款，待核对」，待核对订单进入人工处理，超过原付款截止时间仍可核对。用户提交只记录时间和操作事件。权益在管理员核对并确认收款后发放，订单此时才变为 `PAID`。已过期且尚未提交付款的订单需要联系商家核对。

支付宝回调延迟时，系统自动超时关闭的商城订单仍可在验签通过且金额匹配后更新为 `PAID`。客户端支付 SDK 报告成功后应查询服务端订单状态，避免把短暂的 `PENDING` 或 `CANCELLED` 直接当作支付失败。管理员主动关闭的订单进入人工核对流程。

管理员可以在订单列表查单。支付宝确认成功后，可通过 `POST /admin/api/orders/{id}/reconcile` 核对原订单号、交易号与金额并补发权益。响应的 `fulfilled` 表示本次是否完成发放，重复处理已支付订单返回 `false`。

后台默认每分钟扫描一次已到期的支付宝商城订单，覆盖到期后 24 小时内仍待支付或由系统自动关闭的订单。每轮最多查 10 笔，同一订单自动查单至少间隔 15 分钟。确认收款后自动发放权益，并在订单时间线记录系统入账。超出扫描窗口仍可由管理员查单补发。部署时可通过 `lianpayhub.payment.shop-reconciliation-enabled` 关闭自动查单。

1. 用户点击「会员与 AI 点数」时，如果尚未登录，先走 APP 登录流程。带当前 APP 的 `Authorization: Bearer <accessToken>` 和 `Content-Type: application/json` 调用 `POST /api/purchase/session`，请求体为 `{"appId":"1003"}`。后端校验账号与 APP 的绑定关系。
2. 收到 `code: 0` 后，从 `data.url` 读取相对路径（形如 `/account-purchase/index.html#<购买凭证>`），以正式环境的 HTTPS API 地址解析，确认目标与 API 同源，再用系统浏览器打开。保留 URL 的 `#` 片段。页面自动以 `X-Purchase-Session` 请求头使用凭证，并从地址栏移除片段，用户无需再登录。
3. `data.expiresIn` 单位为秒，当前为 `900`。凭证绑定账号与 APP，服务端存储其哈希，有效期内可重复使用。客户端只显示打开商城的入口，避免把完整链接写入日志、埋点或剪贴板。访问令牌与刷新令牌都留在客户端。同一个浏览器标签页可以在凭证有效期内刷新恢复。新标签页或凭证过期时，从 APP 重新申请链接，已创建的订单仍可在购买记录查到。如果 APP 登录已失效，先按登录续期流程恢复。
4. 网页加载当前 APP 的会员、点数套餐和购买记录。以服务端订单状态确认到账。人工收款订单由管理员在交易管理中确认，网页返回前台会查询当前订单，发起网页支付后也会短时查询，确认到账后自动更新权益。APP 回到前台时可调用 `GET /api/user/profile` 刷新会员和点数。
5. APP 可用登录令牌调用 `GET /api/purchase/orders?appId=1003&page=0&size=20` 查看商城订单，或调用 `GET /api/purchase/point-batches?appId=1003&page=0&size=20` 查看当前点数使用范围内的购买批次。批次包含 `orderNo`、`grantedPoints`、`remainingPoints` 和 `expiresAt`。

商城网页使用购买会话的 `X-Purchase-Session` 调用 `GET /public/account-purchase/point-balances` 查看点数明细。结果包含可用余额和 `groups`。永久点数汇总为一行，限时点数按批次返回，即使到期时间相同也分开列出。每行返回名称 `name`、来源 `source`（`PERMANENT`、`PURCHASE`、`WELCOME`、`DAILY`、`WEEKLY`、`MONTHLY`）、总点数、剩余点数、状态及到期时间。点数包使用下单时保存的方案名称，赠点和领取使用入账时生效的权益名称与到期时间。此前已按永久发放的权益点数继续计入永久点数。扣点优先使用最早到期的批次，已到期的批次不计入可用余额。
6. `GET /api/user/profile` 返回当前会员和 AI 点数摘要。会员状态包含类型、等级、范围和到期时间。`GET /api/ai/points` 和流水接口按 APP 配置的点数使用范围读取。购买点数从确认支付开始计有效期，余额即时排除已过期的点数。
