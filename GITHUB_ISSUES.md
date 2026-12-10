# Hermes Conduit Android — Security & Code Audit Findings

Tracking file for GitHub issues. Each finding below maps to a GitHub issue to be created in `hasid111/conduit-android`. Fixes are applied on branch `audit/security-fixes` with one commit per fix, referencing the issue number.

## Phase 1 — Security Foundation (must land before any build)

### Issue #1 — CRITICAL: Cleartext traffic permitted globally; user CAs trusted
**File:** `app/src/main/res/xml/network_security_config.xml`  
**Risk:** Any Hermes connection (LAN/Tailscale/remote) can be MITM'd. Session tokens, passwords, chat content, and approval decisions are exposed to network attackers and rogue user-installed CAs.  
**Fix:** Scope `cleartextTrafficPermitted="true"` to private hosts only (`10.*`, `192.168.*`, `172.16-31.*`, `100.64.0.0/10`, `*.local`, `*.ts.net`) via `<domain-config>`. Set `base-config` to `cleartextTrafficPermitted="false"` with system CAs only. Remove `<certificates src="user" />` unless Haz explicitly needs self-signed HTTPS (then scope to a specific domain).

### Issue #2 — CRITICAL: Debug keystore committed with known password
**File:** `app/debug.keystore` (password `android`, alias `androiddebugkey`)  
**Risk:** Anyone with repo access can re-sign a debug APK. A malicious debug build signed with the same key installs as an "update" over existing debug installs — silent code replacement.  
**Fix:** Remove `app/debug.keystore` from git; add `**/*.keystore`, `**/*.jks`, `**/release-keystore.*` to `.gitignore`. Let Gradle generate a per-machine debug keystore on first build.

### Issue #3 — CRITICAL: No certificate pinning or runtime signature verification
**Files:** `HermesAuthClient.kt` (OkHttp default trust), `ConduitApplication.kt` (no integrity check)  
**Risk:** A compromised/rogue Hermes dashboard presenting any device-trusted cert is fully trusted. A tampered/re-signed APK runs undetected at runtime.  
**Fix:** Add OkHttp `CertificatePinner` pinning the Hermes dashboard cert/public-key hash (configurable per saved host). Add runtime app-signature verification in `ConduitApplication.onCreate()` against an expected fingerprint; abort on mismatch.

### Issue #4 — CRITICAL: Biometric app lock is bypassable
**File:** `MainActivity.kt` — `promptBiometricUnlock()`  
**Risk:** `onAuthenticationError`/`onAuthenticationFailed` not overridden; `.onFailure { unlockedState = true }` auto-unlocks on biometric failure, error, or absent hardware. Lock UI is bypassed without authentication.  
**Fix:** Override `onAuthenticationError` and `onAuthenticationFailed` to keep `unlockedState = false` and show retry/fallback. Do not auto-unlock on `.onFailure`; only when biometric hardware is genuinely absent and user consents.

## Phase 2 — Integrity Hardening

### Issue #5 — HIGH: No push when app is killed
**File:** `ConduitListenerService.kt` (foreground-service WebSocket only, no FCM)  
**Risk:** "Needs You" approvals and reply notifications never arrive if app is swiped away, killed, or rebooted. Time-sensitive command approvals can be missed.  
**Fix:** Add Firebase Cloud Messaging: register FCM token on app start, POST to Hermes, handle push payloads in a `FirebaseMessagingService`, display via existing notification channels. Keep foreground-service WS as secondary low-latency path.

### Issue #6 — HIGH: Plugin self-update has no signature verification
**File:** `WorkspaceRepository.kt` — `runPluginSelfUpdate()`  
**Risk:** A compromised Hermes host can instruct the app to install a malicious plugin via `/api/plugins/conduit_push/self/update`. The client then trusts the plugin's capabilities and pushes.  
**Fix:** After update completes, verify plugin signature/digest against a pinned or out-of-band hash Haz provides. Do not auto-apply `force=true` updates without explicit user confirmation. Show scan findings and require acceptance before applying.

### Issue #7 — HIGH: Arbitrary custom headers accepted with minimal validation
**File:** `HermesAuthClient.kt` — `setCustomHeaders()`  
**Risk:** A user (or attacker who convinces the user) can add headers like `Host`, `Authorization`, `Cookie`, `Proxy-*` causing request smuggling, cache poisoning, or credential leakage.  
**Fix:** Allowlist safe header names. Block `Host`, `Connection`, `Content-Length`, `Transfer-Encoding`, `Authorization`, `Cookie`, `Proxy-*`. Cap header count. Warn in Settings when custom headers are active.

### Issue #8 — HIGH: Notification ID hash collisions can cancel wrong alert
**File:** `ConduitListenerService.kt` — `notificationId = req.id.hashCode()` / `s.id.hashCode()`  
**Risk:** Two different session/request IDs can hash to the same int. Cancelling one notification (`approval.settled`) can dismiss a different pending approval or chat alert, hiding it from the user.  
**Fix:** Use the full `prompt_id`/`session_id` string as notification tag and a monotonically increasing atomic counter for the ID. Keep an ID→tag map so cancellations match exactly.

### Issue #9 — HIGH: Unbounded in-memory caches grow forever
**Files:** `ConduitListenerService.kt` (`streamedBuffers`, `seenInboxIds`, `seenSessionTimestamps`, `recentDirectNotifyAt`); `ConduitRepository.kt` (`storedToLiveId`/`liveToStoredId`)  
**Risk:** Long-running sessions cause memory growth; on memory-constrained devices this leads to process kills and lost state.  
**Fix:** Cap all caches: bounded LRU + TTL eviction for `streamedBuffers`, `seenInboxIds`, `seenSessionTimestamps`, ID maps.

### Issue #10 — HIGH: Crash logs written unencrypted
**File:** `CrashLogStore.kt` — `last_crash.txt` in `filesDir`  
**Risk:** Stack traces can include session IDs, URLs, usernames, internal Hermes endpoints. Device compromise or backup leaks operational data.  
**Fix:** Encrypt `last_crash.txt` with the Android Keystore key used by `SecureCredentialStore`, or strip URLs/session IDs before writing.

## Phase 3 — Code Quality / Attack Surface

### Issue #11 — MEDIUM: God classes hard to audit for tampering
**Files:** `ConduitRepository.kt` (~2000 LOC), `WorkspaceRepository.kt` (~1224 LOC), `ChatDetailPane.kt` (~2196 LOC)  
**Risk:** A single large file hides logic; a malicious contributor can slip in a backdoor hard to spot in review.  
**Fix:** Refactor `ConduitRepository` into domain repositories (Session, Auth, Approval, Attachment). Split `WorkspaceRepository` by feature (Kanban, Inbox, Artifacts, PluginUpdate, MCP).

### Issue #12 — MEDIUM: No outgoing attachment picker
**Risk:** Users cannot attach files from gallery/camera in composer (`ACTION_SEND` is incoming-only). Composer infrastructure exists but picker is missing.  
**Fix:** Add `PickVisualMedia`/`OpenDocument`/camera capture via `AttachmentHelper.createCameraCaptureUri`. Feed into `ConduitRepository.sendMessage(..., attachments=)`. 16 MB cap + mime validation.

### Issue #13 — MEDIUM: No OAuth/OIDC or Cloudflare service-token flow
**Files:** `HermesAuthClient.kt` (Open/Token/Password only); `PROTOCOL.md` marks `native_pkce` post-v1  
**Risk:** Users with Google/OIDC or Cloudflare Access-protected dashboards cannot sign in.  
**Fix:** Add WebView-based OAuth/OIDC login flow and optional Cloudflare service-token header injection behind a feature flag.

### Issue #14 — MEDIUM: Attachment handling trusts MIME/type only
**File:** `AttachmentHelper.kt` — `prepareUpload()`  
**Risk:** Spoofed image MIME could contain executables or polyglots. 16 MB cap is the only guard.  
**Fix:** Add magic-byte file type verification. Reject executables/scripts (`.apk`, `.exe`, `.sh`, `.ps1`, `.jar`). Scan for image polyglots before base64 encoding.

### Issue #15 — MEDIUM: Media path extraction from server data
**File:** `MediaExtractor.kt` — `unquotePath()`/`extract()`  
**Risk:** Server-supplied `@image:`/`@file:`/`MEDIA:` paths rendered in UI. Paths with `..` or special chars could confuse UI or leak local file references.  
**Fix:** Sanitize extracted paths: reject `..`, absolute paths, null bytes before displaying or passing to `/api/fs/read-data-url`.

### Issue #16 — MEDIUM: Markdown link handling not restricted
**File:** `MarkdownRenderer.kt` — `buildAnnotatedString`, `LinkAnnotation`, `LocalUriHandler`  
**Risk:** Links from Hermes messages could trigger arbitrary intents or `custom-scheme://` URLs.  
**Fix:** Restrict `LocalUriHandler` to `http`/`https` (and `conduit://pair` for pairing only). Show confirmation dialog before opening external URLs.

## Phase 4 — Hardening / Hygiene

### Issue #17 — LOW: ProGuard rules minimal
**File:** `app/proguard-rules.pro`  
**Fix:** Add `-keep` rules for entry points; obfuscate everything else. Verify reflection/serialization still works.

### Issue #18 — LOW: Bleeding-edge compile/target SDK
**File:** `app/build.gradle.kts` — `compileSdk = 36`, `targetSdk = 35`, `minSdk = 31`  
**Fix:** Pin `compileSdk = 35` (stable), `targetSdk = 35`, `minSdk = 24` unless API 31+ features are needed. Verify SDK installed before building.

### Issue #19 — LOW: No instrumented tests
**Risk:** UI/integration behavior (auth flow, WebSocket reconnect, notification delivery) not covered by device tests.  
**Fix:** Add Espresso/Compose tests for `ConnectionScreen` probe flow, `NeedsYouPane` approve/clarify, `ConduitAppShell` navigation.

---

## Fix Branch & Process

- **Branch:** `audit/security-fixes` (created from `main`)
- **Commit convention:** `fix: <short description> (resolves #<issue>)`
- **One commit per issue** — no bundling unrelated fixes
- **Sandbox:** `C:/Users/eezoc/conduit-android-sandbox` (isolated clone, not Project Aegis)
- **GitHub remote:** `https://github.com/hasid111/conduit-android.git` (push requires auth; `gh` CLI not installed on S7R-APH)

## Verification Gate

A fix is considered complete only when:
1. Patch applied and committed referencing the issue
2. `gradle assembleDebug` succeeds (or CI build via GitHub Actions)
3. No new compiler warnings introduced
4. Commit pushed to `audit/security-fixes` and a draft PR opened against `main`
