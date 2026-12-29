# 管理端架构

官网运营页面使用 `/admin/<栏目>`，业务控制台使用 `/console/`。页面路由由 `AdminPageRoutes` 明确列出。新增管理接口必须放在 `/admin/api/**` 下，官网运营接口使用 `/admin/api/website/**`。同步检查角色、功能权限、密码策略与操作日志。

## 职责与边界

管理端由静态控制台 `/console/` 和管理 API `/admin/api/**` 组成，供内部管理员维护 APP、平台配置、商品/套餐、购买页、订单、用户、设备、会员、报表和审计数据。

管理端是运营入口，不是另一套业务系统：人工开通会员、退款、修改商品等操作必须调用核心服务，和客户端请求共享同一状态机与校验规则。

## 身份与安全

Spring Security 验证管理员 JWT、入口角色及敏感路由。MVC 在执行控制器前读取目标方法的 `@AdminAccess` 声明。缺少声明、空权限集合、未知权限或混用网站和业务权限时均拒绝执行，包括超级管理员。权限名称沿用 `AdminPermissions` 中的模块和操作，账号、剪贴板和已有授权无需转换。

| 方法声明 | 适用范围 |
| --- | --- |
| `@AdminAccess("products.read")` | 官网产品列表，网站管理员需有该权限 |
| `@AdminAccess("commerce.read")` | 业务商品列表，后台管理员需有该权限 |
| `@AdminAccess({"automation.read", "products.read"})` | 查询密钥可选产品，同时要求两项权限 |
| `@AdminAccess(value = "automation.create", fullWebsite = true)` | 签发站点密钥，需具备网站全量权限。更新密钥状态同样要求全量权限 |
| `@AdminAccess(scope = AdminAccess.Scope.LOGIN)` | 仅管理员登录允许匿名提交 |
| `@AdminAccess(scope = AdminAccess.Scope.SELF)` | 已登录管理员查看本人信息、使用原密码修改本人密码 |
| `@AdminAccess(scope = AdminAccess.Scope.SUPER_ADMIN)` | 管理员账号管理、管理员导出、配置迁移、演示数据操作 |

超级管理员可执行已正确声明的受保护操作。功能权限只控制操作入口，服务层仍需检查具体资源、所属应用和业务状态。官网 MCP 继续独立验证站点密钥及授权范围。

### 新增管理接口

1. 将接口放在 `/admin/api/**`，官网运营使用 `/admin/api/website/**`。为每个方法指定单一 HTTP 动词。
2. 显式声明所需权限。聚合查询应列出所有需要的读取权限。新增模块时同步更新权限目录及后台授权界面。
3. 普通列表使用 `AdminPagination.page(page, size)`，页码从 0 开始，每页限制为 1 至 100 条。默认按 ID 降序，自定义排序保留稳定的次级排序。导出沿用单独的数量上限。
4. 运行 `AdminApiSmokeTest`、`AdminPermissionInterceptorTest` 和 `AdminRoleIntegrationTest`。映射检查覆盖实际注册的处理方法，包括位于其他包的管理接口。新增特殊授权范围时需同步审查安全配置和测试中的允许名单。

### 响应约定

普通 JSON 响应沿用 `code`、`message`、`data`。成功时业务码为 0。必填参数缺失、参数类型不匹配和无法反序列化的请求体返回 HTTP 400。未登录和无权限分别返回 HTTP 401、403。已有业务异常仍使用原有业务码，调用方应同时检查 HTTP 状态和业务码。文件下载、CSV 和流式响应沿用各自的内容类型。

## 官网内容管理扩展

官网不应让开发人员通过修改前端源码维护文案。管理端将新增“官网内容”模块，管理产品展示、下载版本、Banner、公告、FAQ、联系信息、SEO 元数据及合作线索。发布内容后由官网公开 API 仅返回已发布且允许公开的版本。

内容模型与订单/支付模型分开；页面展示配置不能保存支付密钥、内部备注或用户数据。

AI 可作为内容草稿和 SEO 建议助手，但必须与现有面向用户的 AI 网关隔离，且只能产出待审核草稿，不能自动发布或执行高风险后台操作。详细约束见[官网内容运营与 AI 预留](content-and-ai.md)。
