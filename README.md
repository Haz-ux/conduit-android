# Conduit Android

An unofficial, native **Kotlin + Jetpack Compose** Android phone and tablet client for [Hermes Agent](https://github.com/NousResearch/hermes-agent), inspired by and protocol-compatible with [Hermes Conduit](https://github.com/kaishi00/hermes-conduit) and [Conduit for Desktop](https://github.com/kaishi00/hermes-conduit-desktop) by [`kaishi00`](https://github.com/kaishi00).

## Highlights

- **Phone, Tablet & Foldable Adaptive UI:** Material 3 Adaptive `NavigationSuiteScaffold` + `NavigableListDetailPaneScaffold` (bottom bar + single pane on phones; navigation rail + two-pane split on tablets and foldables).
- **Conduit Visual Language:** Mirrors Conduit's dark (`#0B0D12`) and light (`#F0F2FA`) living ambient canvases, warm gold user bubbles, editorial assistant prose, squircle bot avatars, and all 6 accent presets.
- **Direct Tailscale & LAN Connectivity:** Connects directly to `hermes dashboard` (default port `9119`) over Tailscale or LAN with No Auth, Password, or Session Token authentication stored via Android Keystore AES-256-GCM.
- **Zero-Relay Background Notifications:** Opt-in Android Foreground Service holding a direct WebSocket connection to your Hermes host for instant "Needs You" approval/question alerts and finished reply notifications.
- **Lightweight Room Cache:** Caches recent sessions, messages, and bot profiles locally for instant startup and brief Wi-Fi/Tailscale transitions while Hermes remains the source of truth.
- **Target Platform:** Android 12 (API 31)+.

## Build & Download APKs (GitHub Actions)

Every push to `main` and pull request runs unit tests and produces a debug APK artifact in **Actions → Android CI & APK Build**. Pushing a version tag (e.g. `v0.1.0`) publishes an installable APK directly to **GitHub Releases**.

Optional repository secrets for signed Release APKs on tags:
- `KEYSTORE_BASE64` — Base64-encoded `.jks` release keystore
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## Documentation

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — Module layout and architectural decisions
- [docs/PROTOCOL.md](docs/PROTOCOL.md) — Hermes HTTP + WebSocket / JSON-RPC 2.0 protocol specification
- [docs/DESIGN_TOKENS.md](docs/DESIGN_TOKENS.md) — Extracted Conduit color palettes, shapes, and adaptive layout specs

## Roadmap

- **Phase 1 (Complete):** Project scaffold, protocol/design docs, Hermes auth & JSON-RPC WebSocket client, Room cache, Android Keystore credential store, adaptive Phone/Tablet UI shell, opt-in background listener service, unit tests, and GitHub Actions CI.
- **Phase 2 (Complete):** Rich Markdown & syntax-highlighted code renderer, photo/camera/file attachment picker & upload (`image.attach_bytes`, `file.attach`), photo mosaics & lightbox, server-side chat search (`/api/sessions/search`), and chat Pin/Rename/Archive/Delete actions.
- **Phase 3 (Complete):** Group Chats (`groups.*` room creation, live logs, `@handle` messaging, stop & approvals), multi-question Clarify forms (single/multi-select, custom answers, skip), optional `conduit_push/waiting` cross-profile polling, and custom bot avatars (`profiles.get_asset`).

## License & Attribution

Licensed under the [MIT License](LICENSE).  
Conduit Android is an independent community project by `hasid111`. All credit for the original Hermes Conduit design, protocol, iOS app, desktop app, and notifier plugin belongs to [`kaishi00`](https://github.com/kaishi00).
