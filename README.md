# 懒一夕官网

懒一夕官网是公司统一的产品展示与内容运营入口。项目同时提供 `/admin` 官网运营后台、`/console` 业务控制台和供自有产品使用的 `/api` 接口；后端基于 Java、Spring Boot 与 MySQL，官网界面基于 Next.js。

历史技术标识仍使用 `lianpayhub`（Java 包名、配置前缀、数据库名、环境变量及 Maven artifactId）。这些标识是部署与接口兼容项，不是当前产品名称；更改它们需要单独的迁移方案。

## 管理接口迁移

官网后台使用独立页面地址，如 `/admin/products`、`/admin/media`。旧书签 `/admin#products` 登录后会自动切换到新地址。业务后台入口仍为 `/console/`。

| 用途 | 地址 |
| --- | --- |
| 管理员登录 | `POST /admin/api/auth/login` |
| 官网产品 | `GET /admin/api/website/products` |
| 业务商品 | `GET /admin/api/products` |
| 官网自动化密钥管理页面 | `/admin/automation` |
| 官网 MCP | `/mcp/website` |

旧管理接口不再提供兼容转发。自建客户端请将原管理接口前缀 `/admin/` 替换为 `/admin/api/`，保留原有方法、参数和认证方式。尤其注意，`GET /admin/products` 现在返回 HTML。

## 旧官网产品迁移

项目内置幂等迁移器，可将旧版 `lyixi.com` 的有效软件、正文和图片导入当前官网后台：

```bash
node scripts/import-legacy-products.mjs --update-existing
```

迁移器按产品 slug 和旧资源来源去重，不会重复创建数据；历史产品默认保持草稿，已有产品的发布状态不会改变。服务地址、管理员账号和密码可分别通过 `LIANPAYHUB_BASE_URL`、`LIANPAYHUB_ADMIN_USERNAME`、`LIANPAYHUB_ADMIN_PASSWORD` 环境变量覆盖。

## 旧官网链接跳转

进入 `/admin` 的「链接跳转」管理规则。旧链接和目标都支持 HTTP(S) 完整地址或站内路径。旧链接填写域名时限定来源域名，填写查询参数时按参数集合精确匹配，参数顺序不影响匹配。新建规则默认使用 301 永久跳转，也可切换为 302 临时跳转。

数据库迁移包含 `https://lyixi.com/?type=productinfo&S_id=100` 到 `/product/writing-world` 的规则。域名切换时，让反向代理将 `lyixi.com` 的请求连同原始 Host、路径及查询参数交给本服务。

## 目标

本项目为多个本地 APP 提供统一的：

- APP 管理与配置
- 套餐与订单管理
- 会员状态维护与查询
- 设备码 VIP 判定
- 支付发起与回调处理
- 数据展示与报表分析
- 适配层对接非统一登录/支付 APP

## 技术栈

- JDK 21
- Spring Boot 4.2.1
- Spring Data JPA
- MySQL 5.7.26（现有部署）或 MySQL 8.0+
- Redis（可选；当前验证码、nonce、限频使用本地内存，生产集群建议替换为 Redis）
- Maven 3.6.3 以上，推荐 3.9.x

## Windows 一键启动

Windows 一键启动使用项目自带的 Maven Wrapper，通过 PowerShell 下载并校验 Maven 3.9.16，首次运行后缓存在当前用户的 `.m2/wrapper/dists` 目录。无需修改系统 Maven 或 PATH。下载受限时，可在启动前设置 `MVNW_REPOURL=https://maven.aliyun.com/repository/central`。该变量只控制 Maven 发行包的下载来源。为官网单独准备 JDK 21，不用改动其他服务的 Java 配置。脚本只在本次启动的进程内设置 `JAVA_HOME` 和 `PATH`，优先使用 `D:\DevKits\Java\bin\java.exe`。该文件不存在时，回退到 PATH 上的默认 `java`，并按它的 `java.home` 为 Maven 选择同一套 JDK。若缺少编译器或版本不是 21，脚本会提示安装 JDK 21。

双击 [start-server.bat](start-server.bat) 会先执行 `git pull --ff-only` 更新当前分支。拉取失败时显示警告，继续使用本地文件构建。执行 `start-server.bat --build-local` 可主动跳过拉取。脚本使用 JDK 21 构建可执行 JAR（跳过测试），默认以 `prod` 启动。首次构建需要联网。浏览器访问 `http://localhost:8888/`，按 Ctrl+C 停止。若仅部署构建好的 JAR，可用官网专用 JDK 的绝对路径直接运行，无需在服务器上安装 Maven。

```bat
"D:\DevKits\Java\bin\java.exe" -jar target\lianpayhub-server-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod
```

升级前请确认目标系统受所选 JDK 发行版支持。[Oracle JDK 21 认证平台](https://www.oracle.com/java/technologies/javase/products-doc-jdk21certconfig.html)不含 Windows Server 2012。官网可继续使用现有 MySQL 5.7.26。通过 JDBC 元数据识别 5.7，并使用与 Hibernate 同版本的社区方言，MySQL 8 则沿用标准方言。无需修改共享数据库服务的版本或全局设置。

默认使用本机 MySQL `lianpayhub` 数据库，并默认启用 `prod` profile；如果服务器设置了 `SPRING_PROFILES_ACTIVE` 或数据库相关环境变量，则优先使用环境变量。数据库、密钥或 HTTPS 来源也支持通过 `SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATASOURCE_PASSWORD`、`LIANPAYHUB_SECURITY_JWT_SECRET`、`LIANPAYHUB_ADMIN_DEFAULT_PASSWORD` 和 `LIANPAYHUB_SECURITY_CORS_ALLOWED_ORIGIN_PATTERNS` 环境变量覆盖，覆盖后重新双击脚本即可。

该脚本使用项目中已有的官网静态资源；修改 `web/` 前端源码后，先在有 Node.js 的构建环境执行 `npm --prefix web run deploy:spring`，再双击脚本。对公网提供服务还需要 HTTPS 反向代理、数据库备份，以及故障自动重启；保持批处理窗口打开本身不提供这些能力。

### 服务器本地配置

在 `start-server.bat` 同级目录复制 `config.example.yml` 为 `config.yml`，填写 MySQL 账号和密码，保存为 UTF-8 后重启。已有 `config.yml` 时直接编辑，避免覆盖其他设置。直接运行 JAR 时从当前工作目录读取该文件。

`config.yml` 支持常规 Spring Boot 和项目配置。命令行参数、环境变量优先于该文件，该文件优先于内置的生产配置和旧的 `application-database.local.yml`。旧文件仍可使用，迁移时可将其中的设置合并到新文件。无需把实际凭据写入示例文件或启动脚本。

## 生产安全设置

发布前请先阅读[公开源码后的访问控制与升级](docs/security-boundaries.md)，其中列出了购买页、客户端和私有文件链接的兼容性变化。

- 服务默认仅监听 `127.0.0.1:8888`，适合同机 HTTPS 反向代理。跨主机或容器部署时通过 `SERVER_ADDRESS` 指定监听地址，并限制源站端口只允许代理访问。
- 用 `SPRING_DATASOURCE_USERNAME` 和 `SPRING_DATASOURCE_PASSWORD` 配置专用数据库账号。也可在启动目录的 `config.yml` 设置 `spring.datasource.password`，此文件不进入 Git 或 JAR。迁移到新服务器时单独提供凭据，并轮换历史版本中出现过的密码。
- 用 `openssl rand -base64 32` 生成密钥，安全保存到 `LIANPAYHUB_SECURITY_JWT_SECRET`，所有实例使用同一个值。未设置、非标准 Base64 或解码后不足 32 字节时，服务会警告并生成本次运行的临时密钥，重启后需要重新登录。
- `prod` 默认关闭 Swagger 和 OpenAPI，管理端点仅公开健康状态。默认只允许同源请求。同机 Nginx 终止 HTTPS 时按 [反向代理示例](docs/lyixi.com.nginx.conf.example) 覆盖转发头，后台与官网同域登录无需额外配置 CORS。仅在确需跨域调用时将受信任的来源填入 `LIANPAYHUB_SECURITY_CORS_ALLOWED_ORIGIN_PATTERNS`，多个来源用逗号分隔。
- 首次对公网开放前，用 `LIANPAYHUB_ADMIN_DEFAULT_PASSWORD` 提供独立初始密码，在 `/console/` 的「管理员」页面修改。已有账号不会因环境变量变化而重置。仍使用初始密码时每次启动记录警告，每次登录成功弹窗提醒，默认不阻止启动或登录。生产环境新设密码需 12–64 位，包含大小写字母、数字和特殊字符，UTF-8 编码不超过 72 字节。

## 目录结构

- `docs/`：设计文档
  - `docs/backend-platform-app-design.md`：后台统一平台配置与多 APP 覆盖设计
  - `docs/admin-roadmap.md`：后台功能优化路线图与优先队列
  - `docs/api/overview.md`：总接口文档、接口分区与模块导航
  - `docs/architecture/`：按管理端、客户端、官网和核心业务拆分的架构文档
  - `docs/architecture/content-and-ai.md`：官网内容运营、旧站迁移与 AI 预留设计
  - `docs/architecture/official-website-design.md`：官网 UI、后台运营体验与发布设计
  - `docs/deployment-runbook.md`：生产发布、无感更新、验收和回滚运行手册
- `src/main/java/`：后端服务代码
- `src/main/resources/`：配置文件

## 当前已实现

- APP 管理基础接口
- 支付渠道配置管理：按 APP 维护支付宝、微信、聚合支付商户参数和敏感凭据
- 通知通道配置管理：维护阿里云/腾讯云/HTTP 聚合短信、SMTP/云邮件等短信与邮件通道，支持后台测试短信和主动发送邮件
- 套餐管理基础接口
- 设备注册与启动记录
- 手机号验证码发送、登录校验、账号密码登录与用户 APP 绑定
- 用户资料维护：用户名、昵称、头像、手机号、密码、登录记录、设备记录
- 后台用户画像、重置密码、启停、绑定查询、创建与维护
- 设备会员/账号会员状态查询
- 支付订单创建与支付适配层骨架
- 支付统一回调入口、幂等处理、回调日志
- 待支付订单过期时间、后台手动关闭、定时自动关闭
- 后台订单手动标记支付、退款申请、手动确认成功/失败、退款事件日志
- 会员开通/续期基础流程
- 适配型 APP 数据上报
- 统一 API 返回与异常处理
- 后台管理员登录、JWT 鉴权、管理员角色授权、初始密码提醒、登录账号修改、管理员创建/启停/重置密码/修改自身密码
- 静态管理后台页面：总览、APP、平台（支付/短信/邮件/AI/搜索/存储）、交易（套餐/订单/退款）、用户、绑定、设备、会员、回调、启动、适配、日志、管理员、工具
- 后台用户、用户-APP 绑定、设备绑定/解绑、会员、订单、启动记录分页查询与基础维护
- 后台 APP、支付配置、通知配置、套餐、用户、绑定、设备、会员、订单、退款、回调、启动、适配上报、日志、管理员 CSV 导出
- APP 接入包 Markdown 下载、公开启用套餐列表接口
- 后台总览报表基础指标
- 后台支付汇总报表：按 APP 和支付渠道统计订单、支付订单与收入
- 后台多维统计报表：支持按日/月/年、全部或指定 APP、订单数、启动数、登录数、支付/退款金额等指标生成趋势图
- 后台操作日志、APP 登录日志、启动日志、支付事件日志查询

## 管理员角色与登录账号

| 角色 | 权限 |
|---|---|
| 超级管理员 | 官网与业务控制台全部功能，包括管理员账号、角色、账号清单导出和配置导入导出 |
| 网站管理员 | `/admin` 官网运营，包括内容、媒体、线索、重定向和官网自动化密钥 |
| 后台管理员 | `/console/` 日常业务，包括应用、订单、支付、用户、平台配置和日志 |

三种角色都可以在 `/console/` 修改自己的密码。仅使用初始密码时，页面顶部显示修改卡片。其他时候点击「修改密码」。超级管理员在「系统设置 → 管理员」编辑登录账号、显示名和角色。修改登录账号、角色或密码会使原登录失效。不能停用自己或降低自己的权限。

升级已有库时，V59 将启用账号中 ID 最小的一位设为超级管理员，其余账号设为后台管理员，停用状态不变。升级前确认这位管理员归属，并检查其余账号是否应拥有业务数据权限。原官网编辑请在开放访问前调整为网站管理员。若全部账号均已停用，须由数据库管理员先确认并恢复指定账号。新建账号未指定角色时默认为后台管理员，未指定权限时没有模块权限。V60 的旧角色数据以 NULL 保留原有范围。显式保存空列表则撤销全部模块权限。

在「管理员」编辑窗口选择身份，再按功能勾选增删改查。网站管理员使用 `/admin`，在 `/console/` 只能管理自己的密码。后台管理员使用 `/console/`。复制权限后，在同一控制台编辑另一个相同身份的账号，粘贴并保存。复制不包括登录名、密码或角色，退出时清除。切换身份会清空待保存的权限。修改权限后，目标账号需要重新登录。

查看包含相应列表、详情和导出。只授予写权限不会同时授予查看权限。控制台菜单需要查看权限，应用筛选器还需要应用管理的查看权限。跨模块聚合详情需要相关数据的查看权限。站点设置和首页内容分别授权。为防止通过密钥转授超出本人范围的权限，创建和启用官网自动化密钥要求完整的官网功能权限。已签发的独立自动化密钥需另行撤销。

### 超级管理员密码恢复

所有人修改自己的密码都需输入原密码。超级管理员可以直接重置其他账号的密码。有其他超级管理员可协助时，优先由对方重置。

忘记唯一超级管理员的密码时，先备份数据库，停下连接该库的官网实例。确认目标 ID 和登录账号后，在受控数据库连接中执行以下语句。示例中的 ID 和用户名需同时替换，检查仅影响一行。

```sql
UPDATE admin_user
SET password_hash = '', password_version = password_version + 1
WHERE id = 1 AND username = 'admin'
  AND admin_role = 'SUPER_ADMIN' AND status = 'ENABLED';
```

在一次启动的进程环境中配置 `LIANPAYHUB_ADMIN_RECOVERY_USERNAME` 为精确登录名，`LIANPAYHUB_ADMIN_RECOVERY_PASSWORD` 为独立、随机的临时密码（至少 16 个字符，UTF-8 不超过 72 字节，不能使用初始密码）。启动只会恢复满足条件的空密码账号，并清除登录冻结。未提供有效恢复配置时，空密码账号不能登录。使用临时密码登录后立即改密，删除两个恢复变量并正常重启。不要把恢复密码写入仓库或日志。

## 默认管理员

仅在 `admin_user` 表为空时创建初始超级管理员。修改登录账号后，重启不会重新创建原账号。开发环境默认值如下。

- 用户名：`admin`
- 密码：`admin123456`

以下是本地开发配置示例，生产环境请按上面的安全设置部署。

```yaml
lianpayhub:
  admin:
    default-username: admin
    default-password: admin123456
    force-default-password-change: false
    password-complexity-required: false
    export-enabled: true
  security:
    jwt-secret: "${LIANPAYHUB_SECURITY_JWT_SECRET:}"
    jwt-expire-minutes: 720
    admin-ip-whitelist: [] # 为空不限制；可填 127.0.0.1、192.168.1.*
    trusted-proxy-ips: [] # 用于应用额外解析 X-Forwarded-For，同机 Nginx 使用默认空列表
```

生产环境中 Tomcat 默认只信任来自 `127.0.0.1` 和 `::1` 的代理。Nginx 必须覆盖 `X-Forwarded-Host`、`X-Forwarded-Proto`、`X-Forwarded-Port` 和 `X-Real-IP`，以便后端识别浏览器访问的地址和客户端 IP。跨主机部署需按实际可信代理地址配置 `server.tomcat.remoteip.internal-proxies`，并限制源站端口访问。不要将普通客户端或整个公网网段列为可信代理。

登录接口：

```http
POST /admin/api/auth/login
Content-Type: application/json

{
  "username": "admin",
  "password": "admin123456"
}
```

后台接口需要携带：

```http
Authorization: Bearer <token>
```

## 接口文档

以开发配置启动服务后访问：

```text
http://127.0.0.1:8888/swagger-ui/index.html
```

后台接口调试步骤：

1. 先调用 `/admin/api/auth/login` 获取 `token`
2. 点击 Swagger 页面右上角 `Authorize`
3. 输入 `Bearer <token>`
4. 再调用 `/admin/api/**` 接口

可用 `/admin/api/auth/me` 验证当前 token 是否有效。

## 管理后台页面

启动服务后访问：

```text
http://127.0.0.1:8888/console/
```

默认登录：

```text
admin / admin123456
```

当前页面已包含运行总览、统计分析、应用、平台能力、交易、用户、绑定、设备、会员、回调、启动、适配、审计、管理员和诊断工具。平台能力内含支付、短信、邮件、AI、搜索与存储，交易中心内含商品、购买页、套餐、订单和退款。控制台采用高密度企业运行台设计，提供清晰的环境状态、审计入口、深浅色模式和移动端抽屉导航。

常用后台查询接口：

- `GET /admin/api/apps/{id}/integration-package`
- `GET /admin/api/users`
- `GET /admin/api/users/{id}/profile`
- `GET /admin/api/payment-configs`
- `GET /admin/api/payment-configs/{id}`
- `GET /admin/api/payment-configs/{id}/check`
- `GET /admin/api/notification-configs`
- `GET /admin/api/notification-configs/{id}`
- `GET /admin/api/app-platform-policies?appId=xxx`
- `GET /admin/api/search-platforms`
- `GET /admin/api/platform-search?appId=xxx&keyword=xxx`
- `GET /admin/api/user-bindings`
- `GET /admin/api/user-bindings/{id}`
- `GET /admin/api/devices`
- `GET /admin/api/devices/{id}/aggregate`
- `GET /admin/api/devices/{id}/device-code-logs`
- `GET /admin/api/members`
- `GET /admin/api/orders?keyword=<订单号/设备码/交易号/手机号>`
- `GET /admin/api/orders/{id}`
- `GET /admin/api/payment-callbacks`
- `GET /admin/api/payment-refunds`
- `GET /admin/api/launch-records`
- `GET /admin/api/launch-records/{id}`
- `GET /admin/api/adapter-reports`
- `GET /admin/api/adapter-reports/{id}`
- `GET /admin/api/reports/overview`
- `GET /admin/api/reports/trend?days=14`
- `GET /admin/api/reports/payment-summary`
- `GET /admin/api/reports/analytics?granularity=DAY&metric=PAID_AMOUNT&periods=30`
- `GET /admin/api/admin-users`
- `GET /admin/api/admin-users/{id}`
- `GET /admin/api/storage`

常用日志查询接口：

- `GET /admin/api/logs/admin-operations`
- `GET /admin/api/logs/app-logins`
- `GET /admin/api/logs/launches`
- `GET /admin/api/logs/payment-events`
- `GET /admin/api/exports/{resource}`
- `GET /admin/api/exports/logs/{logType}`

常用后台维护接口：

- `PUT /admin/api/apps/{id}`
- `PATCH /admin/api/apps/{id}/status`
- `POST /admin/api/apps/{id}/reset-secret`
- `DELETE /admin/api/apps/{id}`
- `POST /admin/api/payment-configs`
- `PUT /admin/api/payment-configs/{id}`
- `DELETE /admin/api/payment-configs/{id}`
- `PATCH /admin/api/payment-configs/{id}/status`
- `POST /admin/api/notification-configs`
- `PUT /admin/api/notification-configs/{id}`
- `DELETE /admin/api/notification-configs/{id}`
- `PATCH /admin/api/notification-configs/{id}/status`
- `POST /admin/api/notification-configs/sms/send`
- `POST /admin/api/notification-configs/email/send`
- `PUT /admin/api/packages/{id}`
- `PATCH /admin/api/packages/{id}/status`
- `POST /admin/api/orders/{id}/mark-paid`
- `POST /admin/api/refunds`
- `POST /admin/api/refunds/{id}/mark-success`
- `POST /admin/api/refunds/{id}/mark-failed`
- `POST /admin/api/demo/device-vip`
- `PATCH /admin/api/users/{id}/status`
- `PUT /admin/api/users/{id}/profile`
- `POST /admin/api/users/{id}/reset-password`
- `POST /admin/api/user-bindings`
- `PATCH /admin/api/user-bindings/{id}/status`
- `POST /admin/api/devices/{id}/bind-user`
- `POST /admin/api/devices/{id}/unbind`
- `POST /admin/api/adapter-reports/{id}/mark-processed`
- `POST /admin/api/adapter-reports/{id}/mark-failed`
- `POST /admin/api/members/grant`
- `POST /admin/api/members/{id}/cancel`
- `POST /admin/api/admin-users`
- `PUT /admin/api/admin-users/{id}`
- `PATCH /admin/api/admin-users/{id}/status`
- `POST /admin/api/admin-users/{id}/reset-password`
- `POST /admin/api/admin-users/me/change-password`
- `DELETE /admin/api/search-platforms/{id}`
- `DELETE /admin/api/ai-platforms/{id}`

本地调试时可以调用 `POST /admin/api/demo/device-vip` 一键创建演示 APP、套餐、设备、订单，并自动标记支付成功。调试接口 `/api/payment/dev/mark-paid` 默认只用于开发环境，生产配置中已关闭；管理后台订单页使用受管理员 JWT 保护的 `/admin/api/orders/{id}/mark-paid`。

## 账号体系

当前用户能力已经补齐：

- 用户名、昵称、头像
- 手机号登录和账号密码登录并存
- Access Token + Refresh Token 自动续期，APP 可分别配置两者有效期
- 支持刷新 token、当前会话退出、账号退出所有设备、单设备撤销 refresh token
- 密码设置、修改、重置、默认密码强制改密
- 头像上传、自动压缩、云同步
- 登录失败锁定、token 版本失效、设备黑名单
- 用户画像页：登录记录、设备记录、订单、会员、文件、绑定、AI Key
- 用户级配置同步：支持小体积 `ini/json/xml/yaml` 配置文件，带版本号和删除

常用接口：

- `POST /api/auth/password-login`
- `POST /api/auth/refresh`
- `POST /api/auth/logout`
- `POST /api/auth/logout-all`
- `POST /api/auth/logout-device`
- `GET /api/user/profile`
- `PUT /api/user/profile`
- `POST /api/user/password/set`
- `POST /api/user/password/change`
- `POST /api/user/mobile/change`
- `POST /api/user/avatar`
- `GET /api/user/login-logs`
- `GET /api/configs`
- `GET /api/configs/changes`
- `GET /api/configs/{key}`
- `PUT /api/configs/{key}`
- `DELETE /api/configs/{key}`

APP 侧常用接口：

- `POST /api/auth/send-code`
- `POST /api/auth/login`
- `POST /api/auth/password-login`
- `POST /api/auth/refresh`
- `POST /api/auth/logout`
- `POST /api/auth/logout-all`
- `POST /api/auth/logout-device`
- `GET /api/user/profile`
- `PUT /api/user/profile`
- `POST /api/user/password/set`
- `POST /api/user/password/change`
- `POST /api/user/mobile/change`
- `POST /api/user/avatar`
- `GET /api/user/login-logs`
- `GET /api/configs`
- `GET /api/configs/changes`
- `PUT /api/configs/{key}`
- `DELETE /api/configs/{key}`
- `POST /api/device/register`
- `POST /api/device/launch`：启动上报；客户端每次启动生成 `sessionId`；下次启动时补传 `previousSessionId`、`previousSessionEndAt`、`previousDurationSeconds`。后台只在找到同 APP、同设备、同会话 ID 的上一条 `LAUNCH` 时回填退出时间和时长，不再单独写 `EXIT` 行，避免异常漏报导致超长误算
- `GET /api/packages?appId=demo-app`：公开启用套餐列表
- `GET /api/member/status?appId=demo-app&userId=1`
- `GET /api/member/status?appId=demo-app&deviceCode=device-001`
- `POST /api/payment/create-order`
- `POST ${domain}/api/payment/notify/{payChannel}`

## 支付回调

统一回调入口：

```http
POST ${domain}/api/payment/notify/ALIPAY
Content-Type: application/json

{
  "payload": "verified=true&orderNo=LFPxxx&tradeNo=T202605220001&status=SUCCESS"
}
```

`payChannel` 可用：`ALIPAY`（支付宝）、`WECHAT`（微信支付）、`AGGREGATE`（聚合支付）。创建订单不传 `payChannel` 时默认使用支付宝。

支付宝已支持真实下单、异步通知验签、查单和原路退款。创建订单可传 `payMode`：

| payMode | 用途 | 返回字段 |
|---|---|---|
| `QR` | 扫码支付，适合 QT/桌面客户端展示二维码或打开链接 | `qrCode` / `payUrl` |
| `PAGE` | 电脑网站支付，适合 QT 客户端拉起系统浏览器 | `browserUrl` / `payUrl` |
| `APP` | App SDK 支付 | `orderString` |

支付宝配置示例：

```json
// configJson
{"sandbox":true,"gatewayUrl":"https://openapi-sandbox.dl.alipaydev.com/gateway.do","signType":"RSA2","returnUrl":"${domain}/pay.html"}

// credentialJson
{"merchantPrivateKey":"应用私钥","alipayPublicKey":"支付宝公钥"}
```

支付配置是可选的：未配置时仍使用骨架 Provider 方便本地联调；如果某个 APP 的某个渠道配置存在但被停用，创建订单会返回业务冲突。支付宝真实回调支持 `application/x-www-form-urlencoded`，回调地址默认使用 `${domain}/api/payment/notify/ALIPAY`，同步跳转默认使用 `${domain}/pay.html`；下单时会按当前请求域名与端口替换 `${domain}`。

管理后台 `工具 -> 模拟支付回调` 可用来本地验证订单支付成功和会员生效链路。

退款手动确认只能处理 `PENDING` 退款单，重复确认会返回业务冲突，避免订单重复累计退款金额。

订单默认 30 分钟过期，可通过 `lianpayhub.payment.order-expire-minutes` 调整。后台订单页可以手动关闭待支付订单；定时任务会按 `lianpayhub.payment.order-close-scan-fixed-delay-ms` 扫描并自动关闭过期待支付订单。关闭后的订单不会再接受支付回调、手动标记支付或退款申请，相关状态变更会写入支付事件日志。

## 手机号验证码

`POST /api/auth/send-code` 会校验 APP 是否启用且支持手机号登录，然后生成 6 位验证码。开发环境默认在响应中返回 `debugCode` 方便联调；生产配置应关闭：

```yaml
lianpayhub:
  security:
    sms-code-required: true
    sms-debug-return-code: false
```

## 数据库迁移

项目已接入 Flyway。默认本地开发仍使用 `spring.jpa.hibernate.ddl-auto=update` 并关闭 Flyway；生产配置 `application-prod.yml` 启用 Flyway 且使用 `ddl-auto=validate`。全新生产库自动执行全部版本迁移；已由 Flyway 管理的数据库自动执行新增版本。首次接管未登记 Flyway 历史的非空旧库必须先核对结构与数据，在副本上验证后登记实际基线，详见 `docs/deployment-runbook.md`。

- 手工初始化参考脚本：`docs/sql/mysql-5.7-init.sql`（生产新库不要先运行；应由 Flyway 从 V1 初始化）
- Flyway 迁移：`src/main/resources/db/migration/` 下的 SQL 迁移，以及 `src/main/java/db/migration/` 下的 Java 迁移。
- 后续表结构变化新增更高版本迁移，不要直接修改已发布迁移；测试包含全新库和旧版本库的 Flyway 启动校验。

相关配置：

- `sms-code-expire-minutes`：验证码有效期，默认 5 分钟
- `sms-code-cooldown-seconds`：同一 APP + 手机号发送冷却，默认 60 秒
- `sms-code-max-attempts`：错误尝试上限，默认 5 次，超过后需重新获取

当前验证码存储和发送限频使用本地内存，单机部署可直接使用；多实例生产部署建议把验证码、nonce 和限频窗口迁移到 Redis，并接入真实短信服务商发送短信。验证码在登录成功后会被消费，不能重复使用。

短信发送已抽象为通知通道，默认 `sms-provider: aliyun`。后台 `平台配置 -> 短信配置` 可以维护阿里云、腾讯云、HTTP 聚合短信或本地日志通道，并支持测试发送。阿里云短信和腾讯云短信已接入官方 Java SDK，填好密钥、签名、模板 ID 后即可真实提交发送；`local` 仅用于本地日志调试。

APP 级覆盖策略可在 `平台配置 -> APP覆盖` 中配置：

- `SMS`：`providerCode` 覆盖短信供应商，`policyJson.cooldownSeconds/expireMinutes` 覆盖发送冷却和有效期。
- `CAPTCHA`：`policyJson.ttlSeconds/length/maxAttempts/debugReturnCode` 控制独立验证码挑战。
- `PAYMENT`：`policyJson.defaultPayChannel` 控制未传支付渠道时的 APP 默认支付渠道。
- `AI`：`providerCode` 可作为 APP 默认 AI 供应商，`enabled=false` 会禁用该 APP 的 AI 网关和自动 Key 发放。
常用短信配置字段：

搜索平台如博查等第三方检索服务，统一放在 `平台配置 -> 搜索平台`。

- 阿里云 `aliyun`：`credentialJson` 填 `accessKeyId/accessKeySecret`，`configJson` 填 `templateCode`，签名可填 `senderName` 或 `configJson.signName`。
- 腾讯云 `tencent`：`credentialJson` 填 `secretId/secretKey`，`configJson` 填 `sdkAppId/templateId/region/templateParamKeys`，签名可填 `senderName` 或 `configJson.signName`。
- HTTP 聚合 `aggregate`：`endpoint` 填平台接口地址，`credentialJson` 可填 `apiKey` 或 `token`，`configJson.headers/extraBody` 可补充平台需要的固定头和固定参数。

## 邮件发送

后台 `平台配置 -> 邮件配置` 可以维护 SMTP、阿里云邮件推送、腾讯云 SES 等邮件通道。当前 SMTP 已支持真实发送：普通配置示例为 `{"host":"smtp.example.com","port":465,"ssl":true,"smtpAuth":true}`，敏感凭据示例为 `{"username":"noreply@example.com","password":"授权码"}`；非 SMTP 云邮件 provider 暂时走日志型占位发送，后续接官方 SDK 时复用同一套配置、脱敏和后台操作日志。

## APP 接口鉴权

开发阶段默认关闭 APP 接口鉴权：

```yaml
lianpayhub:
  security:
    api-auth-enabled: false
```

生产环境建议开启：

```yaml
lianpayhub:
  security:
    api-auth-enabled: true
    api-auth-mode: secret
```

`secret` 模式下，调用 `/api/**` 需要携带：

```http
X-App-Id: demo-app
X-App-Secret: 创建或重置 APP 时返回的明文 secret
```

服务端只保存 `app_secret_hash`，明文 secret 只在创建或重置时返回一次。

也可以切换到签名模式：

```yaml
lianpayhub:
  security:
    api-auth-enabled: true
    api-auth-mode: signature
    api-signature-time-window-seconds: 300
```

签名模式请求头：

```http
X-App-Id: demo-app
X-App-Timestamp: 当前 Unix 秒级时间戳
X-App-Nonce: 每次请求唯一随机串
X-App-Signature: 签名结果
```

签名原文：

```text
appId + "\n" + timestamp + "\n" + nonce + "\n" + HTTP_METHOD + "\n" + requestPath
```

签名 key 使用 `SHA-256(appSecret 明文)` 的十六进制结果。服务端保存的也是该 hash，不保存明文 secret；客户端拿到创建或重置 APP 时返回的明文 secret 后，先计算同样的 SHA-256 hash，再用该 hash 做 HMAC-SHA256。

支付回调 `/api/payment/notify/{payChannel}` 不走 APP Secret/签名鉴权，后续接真实支付宝、微信或聚合支付时应在对应 `PaymentProvider` 中做官方验签。设备码会员 APP（`DEVICE_ONLY`）的设备注册、启动、会员状态查询和创建订单不强制 APP Secret/签名，但仍有接口限频；标准 APP 仍需要按上述方式鉴权。

开启 `api-auth-enabled` 后，标准 APP 的账号会员查询和账号订单创建还需要携带 `/api/auth/login` 返回的用户 JWT：

```http
Authorization: Bearer <user-token>
```

服务端会校验用户 token 中的 `appId`、`userId` 与请求参数一致，且用户和绑定关系处于启用状态。设备码会员 APP 仍按 `deviceId/deviceCode` 识别会员，不要求用户 JWT。

`/api/auth/refresh` 和 `/api/auth/logout` 使用 refresh token 自身作为凭证，即使开启 APP 接口鉴权，也不需要额外携带 APP Secret。

## 运行方式

1. 先准备 MySQL 环境；生产集群建议额外准备 Redis
2. 在环境变量中设置数据库地址、账号及密码
3. 执行：

```bash
mvn org.springframework.boot:spring-boot-maven-plugin:4.2.1:run
```

如果你的 Maven 能正常解析 Spring Boot 插件前缀，也可以使用：

```bash
mvn spring-boot:run
```

## 数据库初始化

开发环境可以继续使用：

```yaml
spring:
  jpa:
    hibernate:
      ddl-auto: update
```

生产环境使用 Flyway 管理表结构。全新库使用空的 MySQL 数据库，已有库先备份并在独立副本上演练。已由 Flyway 管理的数据库保留原迁移历史，尚未纳入管理的旧库须先核对[部署手册](docs/deployment-runbook.md)中的基线步骤。不要将旧版建表 SQL 与新库迁移混用。

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

生产配置启用 Flyway 并使用 Hibernate 的 `ddl-auto=validate`。启动时 Flyway 会应用待执行的迁移，Hibernate 随后校验实体映射。回滚时使用配套的旧 JAR、旧运行环境和升级前数据库备份。

## 开发热更新

项目已接入 Spring Boot DevTools。开发时用下面命令启动：

```bash
mvn spring-boot:run
```

修改 Java 代码后，需要 IDE 或 Maven 触发重新编译，DevTools 会自动重启应用。VS Code 中建议安装 Java 扩展并开启自动编译；如果没有自动编译，可以手动执行：

```bash
mvn compile
```

配置文件和静态资源变更通常会触发重启；生产环境不要依赖 DevTools。

## 验证

轻量编译：

```bash
mvn -q -DskipTests compile
```

后台与支付主链路烟测：

```bash
mvn -q -Dtest=AdminApiSmokeTest test
```

该烟测使用 MySQL 独立临时库验证：默认管理员初始化、后台登录、管理员维护、创建 APP、手机号登录与绑定、支付配置脱敏与启停、创建套餐、设备注册、创建订单、支付回调、会员状态生效、退款重复确认保护。

完整流程回归测试：

```bash
mvn -q -Dtest=FullWorkflowIntegrationTest test
```

测试默认使用仓库配置的 MySQL 服务器和账号，但每个测试上下文都创建随机命名的 `lph_test_*` 数据库，正常结束时删除，不会读写业务库。测试账号需要 CREATE/DROP DATABASE 权限。可通过 `TEST_MYSQL_URL`、`TEST_MYSQL_USERNAME`、`TEST_MYSQL_PASSWORD` 单独指定测试服务器和账号；URL 中的数据库名会被替换为临时库名。测试固定使用 `test` profile，避免启动脚本的 `prod` profile 影响测试。异常中断时，可能遗留 `lph_test_*` 库，可在确认测试停止后清理。覆盖顺序包括：后台页面与鉴权、管理员维护、APP/支付配置/通知配置/套餐维护、测试短信与主动邮件发送、手机号跨 APP 统一用户、用户与绑定启停、设备注册/绑定/启动、会员赠送/取消、账号订单手动支付、设备会员订单回调与重复回调、退款成功/失败、适配上报、日志查询、多维报表查询和演示数据接口。

测试时可限制 Spring 测试上下文的缓存数量：

```powershell
$env:JAVA_TOOL_OPTIONS='-Dspring.test.context.cache.maxSize=2'
mvn -q -Dtest=FullWorkflowIntegrationTest test
```

Windows 本地也可以直接运行完整回归脚本：

```powershell
.\scripts\test-full.ps1
```

脚本会先编译，再按顺序运行 APP Secret 鉴权、签名鉴权、用户 JWT、短信验证码、订单生命周期、后台导出、完整业务流程和主链路烟测，全部使用 MySQL 独立临时库。若已经编译过，可以加 `-SkipCompile`：

```powershell
.\scripts\test-full.ps1 -SkipCompile
```

## 后续计划

- 接入真实支付宝、微信或聚合支付 SDK 与验签配置
- 补充更多短信平台适配、云邮件 SDK 和真实支付 SDK
- 补充更细的后台角色/权限与 APP 级数据范围
- 增加更多报表和定时汇总任务

## 文档

- 总接口文档：[`docs/api/overview.md`](docs/api/overview.md)
- 架构文档索引：[`docs/architecture/README.md`](docs/architecture/README.md)
- 生产发布运行手册：[`docs/deployment-runbook.md`](docs/deployment-runbook.md)
- 对外接入文档：`docs/integration-api.md`
- 设计文档：`docs/enterprise-payment-member-system.md`
- 云同步设计文档：`docs/cloud-sync-file-system.md`
- 初始化 SQL：`docs/sql/mysql-5.7-init.sql`
