---
name: lyixi-website-automation
description: Manage Lyixi website content, files, product releases and consultation leads through its API Key-protected MCP server. Use with a Lyixi website MCP URL and Key; excludes unrelated app and account APIs.
---

# Lyixi Website MCP

Connect to the administrator's `/mcp/website` MCP endpoint using `Authorization: Bearer <API_KEY>`. The current test endpoint is `http://claw.iwxyi.com:8888/mcp/website`; use an administrator-provided HTTPS endpoint for production. Configure the URL and Key in the MCP client, not in the task prompt. For Codex, the server entry is:

```toml
[mcp_servers.lyixi_website]
url = "http://claw.iwxyi.com:8888/mcp/website"
http_headers = { Authorization = "Bearer <API_KEY>" }
```

Replace the placeholder with a Key issued in the website admin's API Key page, with only the permissions needed for the task. Keep the Key in a runtime secret; never put it in source, URLs, logs, screenshots, or final replies. The server lists only tools allowed for this Key. Do not call an unavailable tool or try another credential after an authorization error.

Use `tools/list` to inspect the current tool names, input schemas, and descriptions. Re-list after a Key permission change. Product-scoped Keys can act only on their allowed product slugs; media upload also requires `productSlug` for such Keys.

Create products, articles, and pages as drafts, then publish according to the user's instructions. A standing authorization for unattended publishing covers only the specified sources, products, and publishing rules; do not infer it from broad API Key permissions alone. Updating published content also requires publish permission; withdraw before deletion. Read the current item before changing it when a read tool is available. Send only the fields to change on update; omitted fields remain unchanged.

For Markdown, send `content` and `contentFormat: "MARKDOWN"`. The server preserves the source in `contentSource`, returns rendered HTML in `content`, and applies the site's current Markdown theme on the website. `HTML` and `TXT` are also supported. In the admin editor, Markdown can be pasted directly in the Markdown source mode.

To upload a local image, GIF, video, or supported package up to 20 MB, call `media_upload` with `fileName`, `contentType`, and Base64 encoded bytes in `dataBase64`. For larger files, call `media_upload_start` with the exact byte size, send sequential Base64 chunks of at most 8 MB through `media_upload_chunk` using the returned offset, then call `media_upload_finish`. `media_upload_cancel` discards an unfinished upload. Replace local Markdown image paths with the returned relative media URL before creating or updating content. An uploaded Markdown file does not bring its local images along automatically.

Every write requires a stable `idempotencyKey` argument (or `Idempotency-Key` HTTP header). Reuse it with identical tool arguments after a timeout; a committed success is replayed without repeating the write. Reusing a committed key for different arguments returns conflict. `operations_get` with `operationKey` returns this Key's stored success result; `NOT_FOUND` means no committed success was found, and the original call may still be running. Retry with the original key rather than creating a new key. Successful results are retained in the database across restarts. A failed database transaction does not reserve the key.

Read a resource before changing, publishing, withdrawing, or deleting it, and pass its `revision` as `expectedRevision`. A conflict means the resource changed; read again and reassess the intended edit. Request permission to read as well as write when configuring a new Key. List tools accept zero-based `page` and `size` (default 20, maximum 100); continue until a short or empty page.

For product releases, upload the installer first and compare its returned `sha256` with a locally computed SHA-256. Call `releases_create` with `slug`, `channel`, `version`, `mediaId`, and `sha256` to store the release. It does not change the product. Then call `releases_activate` with its `id`, product `slug`, and the **product** revision as `expectedRevision`. Activation updates the channel's entry in `downloadJson` and the primary `downloadUrl` in one database transaction. Activate an earlier release ID to roll back. `releases_deactivate` withdraws that channel; `releases_delete` removes only an inactive history record and uses the **release** revision. Activation and withdrawal also require `products.update`, and published products require `products.publish`.

For manually supplied download links, `downloadUrl` is primary and `downloadJson` is a JSON **string** containing an array of download entries with `id`, `url`, `title`, `fileName`, `contentType`, `sizeBytes`, and `sortOrder`. Keep the primary URL consistent with the first entry. `media_get` returns file metadata and SHA-256. `media_references` lists using content and retained release records; `media_delete` refuses referenced files. Retain old packages while release history is needed for rollback.

Use `media_upload_status` to recover the current byte offset before resuming chunks. Sessions expire after one idle hour and do not survive a server restart; start a new session when absent. An incomplete finish keeps the session available. Uploads are limited to three active sessions per Key and 2 GiB per file (also subject to server storage limits).

For unattended runs, reconcile the approved source with the current website state before writing. Prefer stable slugs, compare content and file metadata to skip unchanged items, and process one product or article at a time so failures stay isolated. Record the source revision and MCP request IDs in the run log. Verify uploaded files and changed content through read tools after each write. Stop a failed item and report it; do not blindly retry writes with unknown outcomes. The MCP server supplies tools but does not itself schedule or run an AI agent.

Check `result.isError`, then `result.structuredContent.data`. Errors include a stable business `code`, `message`, and `requestId`; malformed JSON-RPC or arguments use JSON-RPC errors. Send `runId`, `sourceRevision`, and `changeReason` on writes to explain the operation in the audit trail. `audit_list` reads this Key's calls and supports `runId` and `failuresOnly`. `key_read` reports its permissions and product scope. Handle `403` by reporting missing scope, `409` by reconciling state, and `429` by waiting before retrying with the original idempotency key. A request ID identifies a call for audit; it is separate from idempotency.
