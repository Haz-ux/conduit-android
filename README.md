# Conduit Android

An unofficial, native **Kotlin + Jetpack Compose** Android phone and tablet client for [Hermes Agent](https://github.com/NousResearch/hermes-agent), inspired by and protocol-compatible with [Hermes Conduit](https://github.com/kaishi00/hermes-conduit) and [Conduit for Desktop](https://github.com/kaishi00/hermes-conduit-desktop) by [`kaishi00`](https://github.com/kaishi00).

## Highlights (`v0.3.0`)

- **Phone, Tablet & Foldable Adaptive UI:** Material 3 Adaptive `NavigationSuiteScaffold` + `NavigableListDetailPaneScaffold` (bottom bar + single pane on phones; navigation rail + two-pane split + dual-chat "Open Beside" on tablets and foldables).
- **Conduit Visual Language:** Mirrors Conduit's dark (`#0B0D12`) and light (`#F0F2FA`) living ambient canvases, warm gold user bubbles, editorial assistant prose, squircle agent avatars (with 12 premade starter faces), all 6 accent presets, and the animated 60fps 3D `thinking-orbs` indicator.
- **Full Chat & Media Experience:** Streaming replies with Markdown, syntax-highlighted code blocks, tables, LaTeX math, Mermaid diagrams, Diff cards, and `::preview` HTML cards; partial text highlight & copy; Pinned Replies, Jump-to-Latest FAB, Message Queue, Saved Prompt Vault, per-chat drafts, slash command / `@agent` autocomplete, mid-turn Steer, YOLO mode, Context % & Compress Now, photo/camera/file attachments, and Project Folders.
- **Hermes v1.0 Workspace & Insights:** Agents & Group Rooms (`groups.*`), MCP Servers Command Center, Tasks (Kanban), Scheduled Jobs & Inbox (with 1-tap **Follow up in Chat**), Pulse briefings, Artifacts & Host Folder browser, **Memory & Personality** editor, **Skills & Toolsets** manager, **Usage & Cost Analytics** (7d/30d/90d charts), and an in-app **Shared Browser** with 1-tap "Ask Hermes" page-context bridge.
- **Voice, Live Calls & Android-Native Power:** Composer dictation, voice messages with transcription, Read Aloud TTS (`1.0×`–`2.0×`), real-time Live Calls (**Auto / Gemini Live / Local Live 24 kHz PCM / Classic**), **Biometric App Lock**, **Android Share Target**, **QR Code Pairing Scanner**, **Home Screen Widget**, Multi-Host switching (with Cloudflare Access / custom proxy headers), and smart zero-relay notifications (always firing for Inbox & non-open chats, silently suppressed for the chat currently open on screen).
- **Target Platform:** Android 12 (API 31)+.

## Download & Install

Grab the latest APK from [**GitHub Releases**](https://github.com/hasid111/conduit-android/releases) (or the latest build artifact in **Actions → Android CI & APK Build**).

Optional repository secrets for signed Release APKs on version tags:
- `KEYSTORE_BASE64` — Base64-encoded `.jks` release keystore
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## Documentation

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — Module layout and architectural decisions
- [docs/PROTOCOL.md](docs/PROTOCOL.md) — Hermes HTTP + WebSocket / JSON-RPC 2.0 protocol specification
- [docs/DESIGN_TOKENS.md](docs/DESIGN_TOKENS.md) — Extracted Conduit color palettes, shapes, and adaptive layout specs

## Roadmap

### `v0.1.0` — Core Conduit Baseline (Released)
- [x] **Phase 1:** Native Kotlin + Compose scaffold, Hermes auth & JSON-RPC 2.0 WebSocket client (Classic + Canonical), Room local cache, Android Keystore credentials, adaptive Phone/Tablet UI shell, opt-in background Foreground Service listener, unit tests, and GitHub Actions CI.
- [x] **Phase 2:** Rich Markdown & syntax-highlighted code blocks (+ Copy), photo/camera/file attachments & Conduit photo mosaics + lightbox, server-side chat search (`/api/sessions/search`), and chat Pin/Rename/Archive/Delete actions.
- [x] **Phase 3:** Group Chats (`groups.*`), multi-question Clarify forms, optional `conduit_push/waiting` cross-profile polling, custom bot avatars, in-chat AI model & reasoning switcher, verbose Settings menu, and animated 3D `ThinkingOrb`.

### `v0.2.0` — Full Conduit Feature Parity (Released)
- [x] **Phase 4 — Everyday Chat Power Features:** Message row actions (Copy, Share, Read Reply Aloud TTS), per-chat composer drafts, Slash command & `@bot` mention autocomplete, mid-turn Steer, YOLO mode, Context % & Compress Now, plus Markdown tables, LaTeX math, Mermaid diagrams, Diff cards, and interactive `::preview` HTML cards.
- [x] **Phase 5 — Agent Management:** Create, edit, duplicate, and delete agents (name, model, description, 12 premade Conduit starter robot face icons, and custom avatar upload from gallery), plus New Chat agent picker and Chats agent filter menu.
- [x] **Phase 6 — Workspace, Automation & Productivity Tabs:** Tasks (Kanban board), Scheduled Jobs (Cron) & cross-agent Inbox deliveries with Android notification alerts, Pulse briefings feed, Artifacts & Host Folder browser, and 1-tap Conduit Plugin updater in Settings.
- [x] **Phase 7 — Voice & Live Calls:** Composer mic dictation, voice messages with transcription, and real-time Live Voice calls (Gemini Live PCM WebSocket + Classic Hermes Voice fallback) with audio level bars, speaker/mute, barge-in, and mid-call photo sharing.
- [x] **Phase 8 — Hermes v1.0 & Android-Native Power Features:** MCP Servers Command Center (`/api/mcp/servers` list, toggle, test, add), Multi-Host switching with Cloudflare Access / custom proxy headers & pairing links, Saved Prompt Vault, Tablet/Foldable dual-chat ("Open Beside"), and Android Home Screen Widget.

### `v0.3.0` — Hermes v1.0 Insights, Android Polish & Advanced Workflows (Released)
- [x] **Phase 9 — Memory, Skills & Analytics:** Memory & Personality viewer/editor (`/memory/context`, `/memory/recall`, `/personality`), Skills & Toolsets manager (`/api/skills`, `/api/tools/toolsets`), and Usage & Cost Analytics (7d/30d/90d daily charts & per-model breakdown), plus Hermes v1.0 "Agent" terminology across the UI.
- [x] **Phase 10 — Security, Chat Navigation & Android Integration:** Native Biometric App Lock, Pinned Replies + Jump-to-Latest FAB + Message Queue, Android Share Target (`ACTION_SEND`), partial text highlight & copy, and reliable foreground-service chat/Inbox notifications (suppressed for the actively open chat).
- [x] **Phase 11 — Browser, Local Live Voice, QR Pairing & Projects:** In-app Shared Browser with 1-tap "Ask Hermes" page-context bridge, Read Aloud Speed (`1.0×`–`2.0×`) & Live Voice Backend selector (`Auto / Gemini Live / Local Live / Classic`) with 24 kHz PCM Local Live WebSocket streaming, zero-permission QR Code Pairing Scanner, Project Folders, and 1-tap Inbox **Follow up in Chat**.

## License & Attribution

Licensed under the [MIT License](LICENSE).  
Conduit Android is an independent community project by `hasid111`. All credit for the original Hermes Conduit design, protocol, iOS app, desktop app, and notifier plugin belongs to [`kaishi00`](https://github.com/kaishi00).
