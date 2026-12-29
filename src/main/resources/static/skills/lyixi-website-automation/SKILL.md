---
name: lyixi-website-automation
description: Manage Lyixi website content, redirects, files, product releases and consultation leads through its API Key-protected MCP server. Use with a Lyixi website MCP URL and Key; excludes unrelated app and account APIs.
---

# Lyixi Website MCP

The admin UI manages keys at `/admin/api/website/automation-keys` with an administrator JWT. Use the website Key only with `/mcp/website`. Do not call `/admin/api/**` as a fallback.

Connect to the administrator's `/mcp/website` MCP endpoint using `Authorization: Bearer <API_KEY>`. The current test endpoint is `http://claw.iwxyi.com:8888/mcp/website`; use an administrator-provided HTTPS endpoint for production. Configure the URL and Key in the MCP client, not in the task prompt. For Codex, the server entry is:

```toml
[mcp_servers.lyixi_website]
url = "http://claw.iwxyi.com:8888/mcp/website"
http_headers = { Authorization = "Bearer <API_KEY>" }
```

Replace the placeholder with a Key issued in the website admin's API Key page (`/admin/automation`), with only the permissions needed for the task. Keep the Key in a runtime secret; never put it in source, URLs, logs, screenshots, or final replies. The server lists only tools allowed for this Key. Do not call an unavailable tool or try another credential after an authorization error.

Use `tools/list` to inspect the current tool names, input schemas, and descriptions. Re-list after a Key permission change. Product-scoped Keys can act only on their allowed product slugs; media upload also requires `productSlug` for such Keys.

Create products, articles, and pages as drafts, then publish according to the user's instructions. A standing authorization for unattended publishing covers only the specified sources, products, and publishing rules; do not infer it from broad API Key permissions alone. Updating published content also requires publish permission; withdraw before deletion. Read the current item before changing it when a read tool is available. Send only the fields to change on update; omitted fields remain unchanged.

Descriptions and marketing headings are optional: send an empty string to clear them and hide the text on the website; omit a field on partial update to preserve it. Product `tagline`, `summary`, and `content` can be empty; `name` and `slug` remain required. Homepage `heroTitle` controls the introductory slogan and `heroDescription` the supporting text; footer title/description use `contactHeading`/`contactDescription`.

For Markdown, send `content` and `contentFormat: "MARKDOWN"`. The server preserves the source in `contentSource`, returns rendered HTML in `content`, and applies the site's current Markdown theme on the website. `HTML` and `TXT` are also supported. In the admin editor, Markdown can be pasted directly in the Markdown source mode.

Products have an optional `iconUrl`, independent of cover and gallery images. Upload an image with `media_upload` (or chunked upload), then pass the returned `url` as `iconUrl` to `products_create` or `products_update`. Only existing image media are accepted. `products_get`, `products_list`, and the public product API return the icon. To replace it, upload/select another image and update `iconUrl`; to remove it, send an empty string. Omitted fields on update are preserved. The usual idempotency and revision requirements apply; changing a published product also requires `products.publish`. Media referenced as an icon cannot be deleted until the reference is replaced or cleared.

Call `media_formats` to discover the current `downloadExtensions`, `imageExtensions`, and `videoExtensions` before uploading; it is a read operation and requires no idempotency key. Download support includes Windows EXE/MSI/APPX/MSIX bundles; Android APK/APKX/XAPK/APKS/APKM; macOS DMG/PKG; Linux DEB/RPM/AppImage/Flatpak/Snap/RUN/BIN/SH, Alpine APK; and archives such as ZIP/RAR/7Z/TAR.GZ/TAR.XZ/TAR.BZ2/TAR.ZST. Use the returned list as authoritative instead of hardcoding extensions. Upload and release tools use the same catalog. Compound filename suffixes are preserved in returned URLs. The server checks known container signatures where available; it stores packages without unpacking or executing them.

To upload a local image, GIF, video, or supported package up to 20 MB, call `media_upload` with `fileName`, `contentType`, and Base64 encoded bytes in `dataBase64`. For larger files, call `media_upload_start` with the exact byte size, send sequential Base64 chunks of at most 8 MB through `media_upload_chunk` using the returned offset, then call `media_upload_finish`. `media_upload_cancel` discards an unfinished upload. Replace local Markdown image paths with the returned relative media URL before creating or updating content. An uploaded Markdown file does not bring its local images along automatically.

Every write requires a stable `idempotencyKey` argument (or `Idempotency-Key` HTTP header). Reuse it with identical tool arguments after a timeout; a committed success is replayed without repeating the write. Reusing a committed key for different arguments returns conflict. `operations_get` with `operationKey` returns this Key's stored success result; `NOT_FOUND` means no committed success was found, and the original call may still be running. Retry with the original key rather than creating a new key. Successful results are retained in the database across restarts. A failed database transaction does not reserve the key.

Read a resource before changing, publishing, withdrawing, or deleting it, and pass its `revision` as `expectedRevision`. A conflict means the resource changed; read again and reassess the intended edit. Request permission to read as well as write when configuring a new Key. List tools accept zero-based `page` and `size` (default 20, maximum 100); continue until a short or empty page.

Product entry buttons use the ordered `actions` array in `products_create` / `products_update`; read it through `products_get` / `products_list`. For an ordinary button, send only `label` (1–80 characters) and `url` (HTTP(S) or site-relative; up to 2048 characters). Every button opens in a new window; no download/navigation type selection is needed. An empty URL hides that button; `actions: []` clears all buttons. Omit `actions` on a partial update to preserve it. When changing one button, read the current array and submit the complete intended array, preserving other buttons, order and any existing release `channel` metadata. The optional `type` field is retained for compatibility and does not change link behavior. Up to 20 buttons are allowed. The admin starts with “下载安装包” and “前往官网”, both with empty URLs, in a compact title/link/delete table with a leading drag handle; the file picker is hidden behind the icon beside each URL.

```json
{"slug":"my-product","actions":[{"label":"下载安装包","url":"/media/website/installer.zip"},{"label":"前往官网","url":"https://example.com"}],"expectedRevision":"revision-from-products-get","idempotencyKey":"my-product-buttons-v1"}
```

Upload a local package first, then use the returned relative URL in its button. Creating or updating a product does not automatically upload local files. Files referenced by actions are protected from deletion. `downloadUrl`, `downloadJson` and `purchaseUrl` are legacy compatibility fields; use `actions` for new button edits, and releases tools for managed installer versions. Existing legacy links remain readable as actions until an explicit array is saved.

For product releases, upload the installer first and compare its returned `sha256` with a locally computed SHA-256. Call `releases_create` with `slug`, `channel`, `version`, `mediaId`, and `sha256` to store the release. It does not change the product. Then call `releases_activate` with its `id`, product `slug`, and the **product** revision as `expectedRevision`. Activation updates the channel's button, legacy download metadata and active version in one transaction, preserving custom labels, order and other buttons. It reuses a matching release channel or an empty default “下载安装包” slot, or adds a button if none matches. Activate an earlier release ID to roll back. `releases_deactivate` blanks that channel's button URL while retaining its label, position and channel, so reactivation restores the same entry. `releases_delete` removes only an inactive history record and uses the **release** revision. Activation and withdrawal also require `products.update`, and published products require `products.publish`.

`media_get` returns file metadata and SHA-256. `media_references` lists using content, buttons and retained release records; `media_delete` refuses referenced files. Retain old packages while release history is needed for rollback.

Use `media_upload_status` to recover the current byte offset before resuming chunks. Sessions expire after one idle hour and do not survive a server restart; start a new session when absent. An incomplete finish keeps the session available. Uploads are limited to three active sessions per Key and 2 GiB per file (also subject to server storage limits).

For unattended runs, reconcile the approved source with the current website state before writing. Prefer stable slugs, compare content and file metadata to skip unchanged items, and process one product or article at a time so failures stay isolated. Record the source revision and MCP request IDs in the run log. Verify uploaded files and changed content through read tools after each write. Stop a failed item and report it; do not blindly retry writes with unknown outcomes. The MCP server supplies tools but does not itself schedule or run an AI agent.

Check `result.isError`, then `result.structuredContent.data`. Errors include a stable business `code`, `message`, and `requestId`; malformed JSON-RPC or arguments use JSON-RPC errors. Send `runId`, `sourceRevision`, and `changeReason` on writes to explain the operation in the audit trail. `audit_list` reads this Key's calls and supports `runId` and `failuresOnly`. `key_read` reports its permissions and product scope. Handle `403` by reporting missing scope, `409` by reconciling state, and `429` by waiting before retrying with the original idempotency key. A request ID identifies a call for audit; it is separate from idempotency.

### Site display settings

Use `site_read` then `site_update` for the same settings managed in the website admin: `brandName`, `logoUrl`, `faviconUrl`, `socialImageUrl`, `seoTitle`, `seoDescription`, `seoKeywords`, `newsHeading`, `newsIntro`, `footerSignature`, section labels, action labels and empty-list copy. Discover exact fields in `tools/list`. `featuredProductSlug` selects the published product used when no carousel is configured.

`navigationJson` and `footerLinksJson` are JSON strings containing ordered arrays of `{label,url}` (max 20); `[]` hides the links. Upload images first and use the relative media URL. Optional copy/image fields accept an empty string to hide; omitted fields remain unchanged. Empty `brandName` or `seoTitle` uses the company name, which is required. Site media references are protected from deletion. Preserve `expectedRevision` and provide an `idempotencyKey` as for other writes.

### Legacy website redirects

Use a site-wide Key with `redirects.read` and the required write permissions. Discover `redirects_list`, `redirects_get`, `redirects_create`, `redirects_update`, and `redirects_delete` through `tools/list`. Use `enabled: false` to stage a rule and `redirects_update` to enable it. Include `expectedRevision` when updating or deleting a rule. Omitted fields on update are preserved. Rules appear in the website admin.

Build the candidate list from the old public sitemap, navigation, or administrator-provided access statistics. Compare with published destinations on the new site. Deduplicate against `redirects_list`, verify the destination identifies the same content, and report ambiguous matches. Use visit counts when available to prioritize common pages. Keep the original query parameters that identify old content. For example, the old source `https://lyixi.com/?type=productinfo&S_id=100` maps to `/product/writing-world`. Query order is irrelevant. Use 301 for approved permanent moves and preserve the existing rules unless the task authorizes changing them.
