---
name: lyixi-website-automation
description: Manage Lyixi official website products, articles, pages, media, and site settings through its API Key-protected automation API. Use when a user supplies the Lyixi website automation OpenAPI URL and an API Key for content operations; do not use for unrelated application or account APIs.
---

# Lyixi Website Automation

Use the OpenAPI URL supplied by the administrator as the current interface contract. This skill describes the workflow; it is not a fixed list of available endpoints. An API Key grants capability, but the user's request determines which changes to make.

## Connect

1. Obtain the HTTPS OpenAPI URL and API Key through the user's approved secret channel. Keep the Key in a runtime secret or environment variable. Never put it in this skill, source files, logs, URLs, screenshots, or final replies. Do not print request headers or run verbose HTTP tracing.
2. Fetch the OpenAPI document with `X-API-Key: <key>`. Read `x-key` and `paths`; the document lists only the current Key's permissions. Follow the documented request and response schemas, including the server URL and any `productSlug` query parameter. Re-fetch after a permission or scope change.
3. Send the same header on each API call. A successful API response has `code: 0`; also check HTTP status. A `401` / business code `1401` means the Key is invalid, disabled, or expired. A `403` means the operation or product is outside its scope. Stop and report these conditions; do not try another credential or endpoint.

## Make Changes

- Identify the requested resource and target slug. Read the current item when the Key permits it. For updates, send only fields the user asked to change; omitted PATCH fields stay unchanged. Preserve unrelated content and media references.
- Create products, articles, and pages as drafts. Treat publishing, withdrawing, deleting, and site-wide changes as separate actions governed by the user's request. A Key's `*.publish` or `*.delete` permission alone is not an instruction to use it. Updating published content also requires `*.publish` permission. Published items must be withdrawn before deletion.
- Upload local images, GIFs, videos, and supported packages with the documented multipart media endpoint. Use the returned media URL or metadata in content. A product-scoped Key must supply an allowed `productSlug` when uploading. External URLs inserted directly into content are not automatically imported into the media library.
- For content, send `content` with optional `contentFormat`: `HTML` (default), `MARKDOWN`, or `TXT`. Markdown supports headings, links, lists, fenced code, blockquotes, and GFM tables; it is rendered to safe HTML by the server and styled with the site's selected Markdown theme. TXT is escaped and displayed with line breaks. Read-back `content` is rendered HTML; `contentSource` preserves the submitted source and `contentFormat` identifies its format.
- In the website admin editor, switch to **Markdown 源码** to paste Markdown directly, or import a `.md` file. Save and reopen to continue editing the preserved Markdown source; switching back to rich text discards unsaved source edits.
- For a local Markdown file with local images, upload each image first through the media API, replace each local image reference in the Markdown with the returned relative media URL, then submit the Markdown text in `content` and `contentFormat: "MARKDOWN"`. A Markdown file upload alone does not include its referenced local assets.
- Admins can choose `markdownTheme` (`classic`, `compact`, or `editorial`) through the site settings API. This setting affects converted Markdown blocks and does not restyle existing HTML content.
- Check both the returned `code` and `data`. If read permission is available, fetch the changed item after writing and verify its fields and status. Otherwise verify the write response and state the verification limit.

## Recover From Errors

- `X-Request-Id` correlates an API call with the audit log; it is **not** an idempotency key. Do not automatically replay a POST, PATCH, DELETE, media upload, or status change after a timeout or lost response.
- After an uncertain create, read by slug if allowed; after an uncertain update or status change, read the target; after an uncertain media upload, inspect the media list if allowed. Retry only when the result is known and the retry is still necessary. If the Key lacks the needed read permission, report the uncertain outcome instead of guessing.
- On a conflict (`409`), re-read before proposing another write. On rate limiting (`429`), wait according to the response and retry only when the operation's outcome is known. Report the request ID, endpoint, and status for failures, without exposing the Key.
