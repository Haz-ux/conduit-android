# Conduit Android — Visual Design Tokens & Adaptive Layout Guide

Extracted directly from `.reference/hermes-conduit-desktop` (`src/renderer/src/styles/theme.css`, `app.css`) and `.reference/hermes-conduit` (`Conduit/Theme.swift`, `V2Shell.swift`, `ChatView.swift`, `ComposerBar.swift`) so **Conduit Android** faithfully mirrors Conduit's signature look on Android phones, tablets, and foldables.

---

## 1. Color Palette

### Core Surfaces & Text
| Token | Dark Theme | Light Theme |
|---|---|---|
| `backdrop` | `#0B0D12` | `#F5F5F7` (iOS canvas `#F0F2FA`) |
| `rail` | `#0B0D12` @ 35% | `#FFFFFF` @ 45% |
| `listSurface` | `#0B0D12` @ 25% | `#FFFFFF` @ 35% |
| `glass` | `#161820` @ 58% | `#FFFFFF` @ 62% |
| `glassStrong` | `#181A22` @ 82% | `#FFFFFF` @ 86% |
| `composer` | `#12141B` | `#FFFFFF` |
| `cardSurface` | `#FFFFFF` @ 5% | `#000000` @ 4% |
| `fieldSurface` | `#FFFFFF` @ 7% | `#000000` @ 5% |
| `menuSurface` | `#1C1F26` | `#FFFFFF` |
| `line` | `#FFFFFF` @ 6% | `#000000` @ 7% |
| `lineStrong` | `#FFFFFF` @ 12% | `#000000` @ 14% |
| `textPrimary` | `#FFFFFF` | `#111318` |
| `textSecondary` | `#EBEBF5` @ 75% | `#1E2028` @ 80% |
| `textTertiary` | `#EBEBF5` @ 60% | `#3C3C43` @ 65% |
| `textQuaternary` | `#EBEBF5` @ 45% | `#3C3C43` @ 50% |
| `codeBg` | `#FFFFFF` @ 6% | `#000000` @ 5% |

### Ambient Living Canvas
- Base: `#0B0D12` (Dark) / `#F0F2FA` (Light)
- Warm radial accent glow (top-center-right): active accent (`#E0AB47` default) @ 20% (Dark) / 18% (Light)
- Cool radial aura glow (bottom-right): `#6194FA` @ 14% (Dark) / 10% (Light)

### Accent Presets (6 Presets)
| Preset | Dark Accent | Dark Soft | Light Accent | Light Soft |
|---|---|---|---|---|
| **Amber** *(default)* | `#E0AB47` | `#FAD47A` | `#8C5E21` (desktop `#B9831F`) | `#AB7D47` |
| **Blue** | `#5494FA` | `#94C2FF` | `#1F5CCC` | `#457AD9` |
| **Green** | `#4DB878` | `#8ADBA3` | `#177845` | `#368F5E` |
| **Teal** | `#38B3BF` | `#80DBE3` | `#0A7382` | `#298C99` |
| **Purple** | `#9E7AF5` | `#C9B3FF` | `#6E47CC` | `#8A69D9` |
| **Pink** | `#ED6BA3` | `#FFA6C9` | `#C23070` | `#D4598F` |

### Chat Messages
- **User Bubble:** Warm gold gradient `#E0AB47` -> `#C99436` with dark ink `#1A1408` (matching desktop's high-contrast amber bubble), `21.dp` corner radius (no speech tail), `11.dp` vertical / `16.dp` horizontal padding.
- **Assistant Message:** No bubble — editorial prose rendered directly over the living canvas with bot squircle avatar (`22.dp`), bot name (`12.sp` SemiBold), and timestamp/action footer.

### Semantic Colors
| Semantic | Dark | Light |
|---|---|---|
| Success / Approve / Connected | `#30D158` | `#1F9D48` |
| Warning / Needs You | `#FFA83D` | `#C76A00` |
| Danger / Deny / Error | `#FF6B6B` | `#D43C3C` |
| Stop Streaming Button | `#D32F2F` (`#FFFFFF` icon) | `#D32F2F` (`#FFFFFF` icon) |
| Working / Running | `#7FA8FF` | `#2F62D0` |
| Aura / Voice | `#6194FA` | `#3B6FE0` |

---

## 2. Shapes & Radii
- **User Bubble:** `21.dp`
- **Cards (Thinking, Tool Call, Approval, Question Form):** `20.dp` (grouped consecutive tool steps fuse seamlessly with `0.dp` inner seam)
- **Composer Capsule:** `26.dp`
- **Selected Row Highlight:** `14.dp` (`accent @ 12%` fill, `1.dp` `accent @ 28%` border)
- **Bot Avatar Squircle:** corner radius = `28.57%` of side (e.g. `12.5.dp` on `44.dp`, `8.dp` on `28.dp`)
- **Photo Mosaic:** outer `14.dp`, inner tile `3.dp`, tile gap `2.dp` (1: single, 2: 2-col 5:3, 3: 1 top + 2 bottom 4:3, 4+: 2x2 with `+{N}` scrim)

---

## 3. Adaptive Navigation (Phone vs Tablet / Foldable)
- **Primary v1 Destinations (4 tabs):**
  1. **Chats** — Direct & group conversations, search, archive filter
  2. **Bots** — Bot profiles (grid/list toggle) + Group chats
  3. **Needs You** — Pending command approvals & interactive question forms (with amber count badge)
  4. **Settings** — Hermes connection, background listener service toggle, accent preset, theme mode
- **Phone (Compact Width):** Bottom navigation bar (`NavigationSuiteScaffold`) + single-pane list -> push conversation.
- **Tablet & Foldable (Medium / Expanded Width):** Leading navigation rail + Material 3 Adaptive `ListDetailPaneScaffold` showing the active list on the left beside the open conversation on the right.
