# Hermes Dashboard HTTP + WebSocket / JSON-RPC Protocol (Conduit Android v1)

Reverse-engineered directly from `.reference/hermes-conduit-desktop`, `.reference/hermes-conduit`, and `.reference/hermes-conduit-notifier`.

> **Backend Modes:** Hermes runs in two gateway modes identified by the initial WebSocket `gateway.ready` event:
> - **Classic Dashboard (`hermes dashboard`):** `session_authority` is absent/false. Approvals and questions arrive as JSON-RPC server-to-client requests (`approval`, `clarify`).
> - **Canonical Session Authority (Hermes 0.23+):** `session_authority === true`. Approvals and questions arrive as events (`approval.request`, `clarify.request`) and settle via fenced RPCs (`approval.respond`, `clarify.respond` carrying `execution_generation` + `prompt_id`), and `session.create` sends `source: "gui"`.
>
> Conduit Android v1 supports both modes seamlessly.

---

## 1. Base URL Normalization & Discovery

- Strip whitespace, trailing `/`, query, and fragment; preserve reverse-proxy path prefixes (e.g. `/hermes`).
- When scheme is omitted:
  - Default to `http://` for `localhost`, `*.local`, `127.*`, `10.*`, `192.168.*`, `172.16-31.*`, and Tailscale CGNAT `100.64.0.0/10`.
  - Default to `https://` for all other hosts.
- **Discovery probe (15s timeout, `Accept: application/json`):**
  1. `GET {baseUrl}/api/auth/providers` *(optional; 404 on older Hermes)*
  2. `GET {baseUrl}/api/status` -> `{ version, auth_required, auth_providers, auth_flows }`
- **Mode resolution:**
  - `auth_required == false` -> **`open`**
  - `supports_password == true` or `"basic"` in `auth_providers` -> **`password`**
  - `"session-token"` in `auth_providers` -> **`token`**
  - `native_pkce` in `auth_flows` -> **`oidc`** *(post-v1)*

## 2. Authentication & Required Headers

Send on every HTTP `/api/*` and WebSocket request:
- `X-Conduit-Client: conduit`
- `X-Conduit-Platform: android`

| Mode | Acquire Auth | HTTP Header | WebSocket URL & Header |
|---|---|---|---|
| **`open`** | `GET {baseUrl}/` (HTML) -> regex `/__HERMES_SESSION_TOKEN__\s*=\s*["']([^"']+)["']/` | `X-Hermes-Session-Token: <token>` | `ws(s)://{base}/api/ws?token=<token>` |
| **`token`** | User-supplied static token | `X-Hermes-Session-Token: <token>` | `ws(s)://{base}/api/ws?token=<token>` |
| **`password`** | `POST {baseUrl}/auth/password-login` body `{"provider":"basic","username":"...","password":"..."}` -> store `Set-Cookie` | `Cookie: <jar>` (single-flight re-login once on `401`) | Mint one-time ticket `POST {baseUrl}/api/auth/ws-ticket` -> `ws(s)://{base}/api/ws?ticket=<ticket>` + `Cookie: <jar>` |

## 3. WebSocket Framing, Handshake & Replay

- **JSON-RPC 2.0:**
  - Client request: `{"jsonrpc":"2.0","id":"c1","method":"<method>","params":{...}}`
  - Server response: `{"jsonrpc":"2.0","id":"c1","result":{...}}` or `{"error":{"code":...,"message":"...","data":{"reason":"...","detail":"..."}}}`
  - Server event: `{"jsonrpc":"2.0","method":"event","params":{"type":"...","session_id":"...","seq":42,"replay_epoch":"...","execution_generation":3,"payload":{...}}}`
  - Server request (Classic): `{"jsonrpc":"2.0","id":"req-1","method":"approval|clarify|...","params":{...}}`
- **Handshake:**
  1. Wait for `event` `type == "gateway.ready"` -> record `replay_epoch`, `heartbeat`, `session_authority`.
  2. Immediately send RPC `client.capabilities` with `{"server_requests": true}`.
- **Heartbeat:** If `gateway.ready.payload.heartbeat == true`, send `gateway.ping` every `15s`; reconnect if `45s` elapse with no inbound frames.
- **Reconnect:** Full-jitter exponential backoff (`1s` base, `30s` cap; reset attempt counter after `5s` stable open). Re-mint WS ticket / open token, then call `session.events.since` with `{session_id, last_seen, replay_epoch}` for active sessions.

## 4. Core Endpoints & RPC Methods (v1)

### Chats & History
- List active: `GET /api/profiles/sessions?limit=200&offset=0&min_messages=1&archived=exclude&order=recent&exclude_sources=cron,kanban,oneshot,tool` (fallback RPC `session.list`)
- List archived: same with `archived=only`
- Search: `GET /api/sessions/search?q={q}&limit=60&exclude_sources=kanban,oneshot,tool` (highlight delimiters `>>>match<<<`)
- Create: RPC `session.create` (`source: "gui"` in canonical mode, `"desktop"` in classic)
- Open / Resume: RPC `session.resume` (`{session_id, cols: 96, source: "desktop", profile?, omit_messages?}`)
- History pagination / tool details: `GET /api/sessions/{id}/messages?order=latest&limit=500&offset={offset}&include_compacted=true&inline_images=false`
- Archive / Restore / Pin / Rename / Unread: `GET /api/sessions/{id}/mutation-snapshot` -> `PATCH /api/sessions/{id}` (retry once on `409`)
- Delete: `DELETE /api/sessions/{id}` with mutation snapshot query params

### Streaming & Turn Control
- Send: RPC `prompt.submit` (`{session_id, text, profile?, submission_id?, attachments?}`)
- Stop: RPC `session.interrupt` (`{session_id, execution_generation?, profile?}`)
- Streaming WS events: `message.start`, `message.delta` (`text == null` seals bubble), `message.interim`, `reasoning.delta`, `reasoning.available`, `thinking.delta` (provider wait/retry line), `status.update`, `tool.generating`, `tool.start`, `tool.progress`, `tool.complete`, `todo.updated`, `message.complete`, `message.interrupted`, `session.interrupted`, `user.message`, `session.title`, `sessions.changed`.

### Bots & Group Chats
- List bots/profiles: RPC `profiles.list` `{"include_sessions": true}`
- Bot avatar: RPC `profiles.get_asset` `{"name": bot.name, "asset": "avatar"}`
- Group capabilities: RPC `groups.capabilities` `{}`
- Group rooms: RPC `groups.list`, `groups.create`, `groups.log`, `groups.state`, `groups.send`, `groups.stop`, `groups.continue`, `groups.approve`, `groups.rename`, `groups.context`, `groups.disband`; live WS event `groups.changed`.

### Needs You (Approvals & Question Forms)
- **Classic:** server request `approval` -> reply `{"choice": "once"|"session"|"always"|"deny"}`; server request `clarify` -> RPC `clarify.lock` per question (`{request_id, question_id, answer}`) or empty result `{}` to skip all.
- **Canonical:** WS events `approval.request` / `clarify.request` (and `prompts[]` on `session.resume`) -> RPC `approval.respond` / `clarify.respond` with `{session_id, execution_generation, prompt_id, choice|answer}`.
- **Optional Conduit Plugin:** `GET /api/plugins/conduit_push/waiting`, `POST /api/plugins/conduit_push/waiting/answer`, `POST /api/plugins/conduit_push/waiting/approval`.
- **Auto-dismiss:** WS events `request.cancel`, `approval.settled`, `clarify.settled`, `approval.cancelled`.

### Attachments (Base64 over JSON-RPC)
- Images (resize long edge > 2048px, JPEG 85% or PNG if transparent): RPC `image.attach_bytes` `{session_id, content_base64, filename, profile?}` (fallback to `file.attach` on error `4016`/`4018`).
- Files (default cap 16 MB): RPC `file.attach` `{session_id, data_url, name, path: "", profile?}` -> prepend returned `ref_text` (`@file:...`) to `prompt.submit.text`.
- Group room attachments: RPC `groups.attachment.upload` / `groups.attachment.download`.
- Render inline media (`MEDIA:` / `@image:`): `GET /api/fs/read-data-url?path={encoded}` (or `GET /api/fs/download?path={encoded}` for binary downloads).
