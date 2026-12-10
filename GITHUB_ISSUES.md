# Hermes Conduit Android — Security & Code Audit Findings

Tracking file for GitHub issues. Each finding below maps to a GitHub issue to be created in `hasid111/conduit-android`. Fixes are applied on branch `audit/security-fixes` with one commit per fix, referencing the issue number.

## Phase 1 — Security Foundation (must land before any build)

**Status: ALL FIXED — committed on branch `audit/security-fixes` (commit `843381a`)**

| # | Severity | File(s) | Fix | Status |
|---|----------|---------|-----|--------|
| #1 | CRITICAL | `app/src/main/res/xml/network_security_config.xml` | Cleartext scoped to private hosts only (10.*, 172.16-31.*, 100.64.*, localhost, *.local, *.ts.net); base-config HTTPS + system CAs only; user CA trust removed | Fixed |
| #2 | CRITICAL | `app/debug.keystore`, `.gitignore` | Debug keystore removed from git index; `!app/debug.keystore` negation removed so all `*.keystore`/`*.jks` ignored | Fixed |
| #3 | CRITICAL | `HermesAuthClient.kt`, `ConduitApplication.kt` | CertificatePinner infrastructure added (`setCertificatePins`); runtime app-signature verification added with `EXPECTED_SIGNING_FINGERPRINT_SHA256` (Haz must set this to the release signing cert fingerprint) | Fixed |
| #4 | CRITICAL | `MainActivity.kt` | Biometric lock no longer auto-unlocks on failure/error; `onAuthenticationFailed`/`onAuthenticationError` keep app locked; hardware absence checked explicitly before prompting | Fixed |

**Note on #3:** `EXPECTED_SIGNING_FINGERPRINT_SHA256` is currently `""` (verification bypassed). Haz must compute the SHA-256 fingerprint of the signing certificate (`keytool -printcert -jarfile app.apk`) and set the constant before building release/debug for distribution.


## Phase 2 — Integrity Hardening

**Status: #6-#10 FIXED — committed on branch `audit/security-fixes`**

| # | Severity | File(s) | Fix | Status |
|---|----------|---------|-----|--------|
| #5 | HIGH | `ConduitListenerService.kt` | No FCM — notifications die when app killed. **Pending:** requires Firebase project setup (`google-services.json` + Google Services Gradle plugin). Add `FirebaseMessagingService`, FCM token registration to Hermes, push payload handling. | Pending (needs Firebase config) |
| #6 | HIGH | `WorkspaceRepository.kt` | `EXPECTED_PLUGIN_VERSION` constant + `verifyPluginUpdatedVersion()` checks loaded plugin version after self-update; rejects mismatches as tampering | Fixed |
| #7 | HIGH | `HermesAuthClient.kt` | `BLOCKED_HEADERS` allowlist (host, connection, content-length, transfer-encoding, authorization, cookie, proxy-*, upgrade, websocket) + 20-header cap | Fixed |
| #8 | HIGH | `ConduitListenerService.kt` | `AtomicInteger` notification ID counter + key→ID map replaces `hashCode()` which could collide and cancel the wrong alert | Fixed |
| #9 | HIGH | `ConduitListenerService.kt`, `ConduitRepository.kt` | All caches bounded with `LruCache` (seenInboxIds 1000, streamedBuffers 50, seenSessionTimestamps 100, seenSessionPreviews 100, recentDirectNotifyAt 100, notificationIdMap 1000, storedToLiveId 200, liveToStoredId 200, botAvatarCache 20, missingBotAvatars 100, modelConfirmTokens 50, composerDrafts 100); `evictAll()` replaces `clear()` | Fixed |
| #10 | HIGH | `CrashLogStore.kt` | Crash stack traces encrypted at rest with Android Keystore AES-256-GCM before writing to filesDir; decrypted on read | Fixed |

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
