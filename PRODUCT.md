# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

- 官网访客浏览已发布的软件产品、文章与公司信息。
- 网站管理员在 `/admin` 管理产品、文章、页面、媒体、首页内容和咨询线索。
- 具体访客群体与最重要的转化动作尚待确认。

## Product Purpose

懒一夕官网集中展示公司的软件作品与持续发布的内容；管理后台负责维护这些内容及其公开状态。

## Operating Context

公司目前约有十来款产品，其中许多尚未发布。官网展示已发布内容；管理员可以在后台维护草稿与发布状态。

## Capabilities and Constraints

- 公开产品、文章和独立页面接口按 `PUBLISHED` 状态返回内容。
- 后台支持产品、文章、页面、媒体、首页内容及咨询线索管理。
- 产品封面、文章封面和首页轮播可由后台内容提供。
- 未发布产品默认不在官网展示；是否建立公开预告机制尚未决定。

## Brand Commitments

保留“懒一夕”品牌名称与现有标识。公司公开资料和产品描述以仓库内已有内容为准，不新增未经确认的客户、业绩或产品能力声明。

## Evidence on Hand

- 已有官网与管理后台实现：`web/app`、`web/components`。
- 初始站点、产品及文章数据：`src/main/java/com/lianpayhub/bootstrap/WebsiteContentInitializer.java`。
- 内容发布过滤：`src/main/java/com/lianpayhub/service/website/WebsiteContentService.java`。
- 产品实际截图和品牌素材需要从已发布媒体中选取；缺失时不将界面示意当作真实截图。

## Product Principles

- 优先展示真实、已发布的软件作品。
- 让访客能从产品进入详细内容，也能从文章继续探索产品。
- 让管理员清楚地区分草稿与公开内容。
- 官网可以鲜明，后台应保持高效与清晰。
