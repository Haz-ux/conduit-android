# Conduit Android — Architecture Overview

**Conduit Android** (`io.github.hasid111.conduit`) is a native Kotlin + Jetpack Compose Android phone and tablet client for [Hermes Agent](https://github.com/NousResearch/hermes-agent), inspired by and protocol-compatible with [Hermes Conduit](https://github.com/kaishi00/hermes-conduit) and [Conduit for Desktop](https://github.com/kaishi00/hermes-conduit-desktop) by `kaishi00`.

## Module & Package Layout

```text
app/src/main/java/io/github/hasid111/conduit/
├── ConduitApplication.kt         # App container, notification channels, dependency wiring
├── MainActivity.kt               # Edge-to-edge Compose host + SplashScreen
├── data/
│   ├── local/
│   │   ├── ConduitDatabase.kt    # Room DB (chats, messages, bots, pending items)
│   │   ├── ConduitDao.kt         # DAOs for reactive local caching
│   │   ├── Entities.kt           # Room entities
│   │   └── SecureCredentialStore.kt # Android Keystore AES-GCM + DataStore preferences
│   ├── network/
│   │   ├── HermesUrlNormalizer.kt   # LAN / Tailscale URL normalization & WS URL builder
│   │   ├── HermesModels.kt          # Kotlinx Serialization DTOs for REST & JSON-RPC 2.0
│   │   ├── HermesAuthClient.kt      # Probe (/api/status, /api/auth/providers), open/token/password login, ws-ticket
│   │   └── HermesGatewayClient.kt   # OkHttp JSON-RPC 2.0 WebSocket client, handshake, heartbeat, backoff, event stream
│   └── repository/
│       └── ConduitRepository.kt     # Coordinates HermesGatewayClient + Room cache + UI state
├── service/
│   └── ConduitListenerService.kt    # Opt-in Android Foreground Service for background Tailscale/LAN notifications
└── ui/
    ├── theme/
    │   ├── ConduitColors.kt         # Dark/Light palettes + 6 upstream accent presets
    │   └── ConduitTheme.kt          # Material 3 theme + LocalConduitPalette + living canvas
    ├── components/
    │   ├── LivingCanvas.kt          # Signature radial amber + blue aura background
    │   └── ConduitBadges.kt         # Squircle bot avatars, unread/attention badges
    └── screens/
        ├── ConduitAppShell.kt       # NavigationSuiteScaffold + adaptive ListDetailPaneScaffold (Phone & Tablet)
        ├── ConnectionScreen.kt      # Hermes URL probe + Open / Token / Password sign-in
        ├── ChatsPane.kt             # Chat list, search, archived toggle, empty states
        ├── ChatDetailPane.kt        # Streaming transcript, user gold bubbles, editorial prose, tool/thinking accordions, composer
        ├── BotsPane.kt              # Bots grid/list + Group chats
        ├── NeedsYouPane.kt          # Command approvals & structured question forms
        └── SettingsPane.kt          # Host status, background listener toggle, theme & accent presets
```

## Key Design Decisions

1. **Android 12 (API 31)+ Baseline:** Uses modern Scoped Storage, native SplashScreen, predictive back, and Android Keystore AES-256-GCM without legacy compatibility shims.
2. **Phone + Tablet Adaptive UI:** Uses Material 3 `NavigationSuiteScaffold` (bottom bar on phones, navigation rail on tablets/foldables) paired with `ListDetailPaneScaffold` (single-pane push on compact screens, resizable two-pane list + conversation on medium/expanded widths).
3. **Zero Cloud Relay Notifications:** Background notifications run via an opt-in `ConduitListenerService` (Foreground Service `dataSync`) holding a direct WebSocket connection to your Hermes host over Tailscale or LAN. Notifications auto-cancel when answered on another device (`request.cancel`, `approval.settled`, `clarify.settled`).
4. **Hermes as Source of Truth + Room Cache:** Chats, bots, and recent messages cache in Room for instant startup and brief Wi-Fi/Tailscale transitions while Hermes remains canonical.
5. **CI-First Builds:** GitHub Actions (`.github/workflows/android-build.yml`) runs unit tests and produces installable debug/release APKs on every push and GitHub Release tag without requiring a local Android SDK.
