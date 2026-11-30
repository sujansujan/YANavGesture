<div align="center">

# YANavGesture

### Edge navigation gestures for Android 11+ — with vertical edge swipes, Tasker, Assist, custom activity launches, Shizuku grants, and bubble/haptic customization.

[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-16a34a)](LICENSE)
![Android 11+](https://img.shields.io/badge/Android-11%2B-3ddc84?logo=android&logoColor=white)
![No root](https://img.shields.io/badge/root-not%20needed-0f172a)
![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff?logo=kotlin&logoColor=white)

</div>

> **Modification & License Notice (GPL-3.0-or-later §5):**
> **YANavGesture** (`com.sujansujan.yanavgesture`) is a modified version of **NavGesture** (Copyright © 2026 Vijayyaso, v1.4.0 / commit `a2db93d`, GPL-3.0-or-later), which is itself a modified version of **HyperGesture** (Copyright © 2026 Henrique Almeida, GPL-3.0-or-later).
> Modified by **Sujan** on **2026-11-29 – 2026-11-30**. Licensed as a whole under **GNU General Public License v3.0 or later** ([LICENSE](LICENSE)).

---

## Why YANavGesture

HyperOS ties its built-in gesture navigation to the stock launcher — switching to a third-party launcher like Nova, Niagara, or Lawnchair drops you back to three navigation buttons.

**YANavGesture** restores smooth, full-featured edge gesture navigation on any Android 11+ device, with its own package ID (`com.sujansujan.yanavgesture`) and app icon.

## Features

### Directional Edge & Hold Gestures
Configure every edge independently under **Gesture settings → Left edge / Right edge / Bottom edge** — or split either side into **Top half** and **Bottom half** for double the slots:
- **Swipe in** (short), **Swipe far in** (long), and **Swipe in and wait**
- **Swipe up** and **Swipe up and hold** (straight up along the edge or diagonally up-inward)
- **Swipe down** and **Swipe down and hold** (straight down along the edge or diagonally down-inward)
- **Bottom edge** swipe up, swipe up and pause (POCO-style Recents detection), corner shortcuts, macOS-style **Recent / Favourite app row**, and optional **Circle to Search**

### Rich Actions & Automation
- **Phone actions:** Back, Home, Recents, Previous app, Notifications, Quick Settings, Screenshot, Lock screen, Power menu, Split screen, Torch, **Search / Assist (`ACTION_ASSIST`)**
- **Tasker integration:** Browse and trigger your named Tasker tasks directly from any edge or corner gesture
- **App shortcuts:** Static and runtime shortcuts launched cleanly *above* the currently running app (without pulling the Home screen behind translucent overlays)
- **Custom Activity picker:** Launch any exported activity of any installed app directly — ideal for overlay search apps and hidden settings screens
- **Open any app** & **Recent / Favourite app lists** (drag, tap, or both)

### Smart Ergonomics & Visual Feedback
- **Avoid keyboard:** Automatically shortens the left and right touch strips above the soft keyboard while typing using `TYPE_INPUT_METHOD` window bounds (without reading any text or keystrokes)
- **Per-action fluid bubble:** Distinct vector icons for every action plus preloaded circular app/shortcut/activity icons
- **Bubble appearance:** Choose **Black**, **Dynamic (Material You)**, **Blue**, **Purple**, **Teal**, or **White** fill, adjust opacity (`30%–100%`), and optionally show a compact **action label pill** beside the bubble while gesturing
- **Haptic strength:** Switch between **Light**, **Default**, and **Strong** haptic feedback with live tap preview
- **Landscape confirmation:** Requires a second bottom swipe in landscape games/videos so accidental swipes don't exit

### Setup, Permissions & Portability
- **One-tap Shizuku permission grant:** Grant `WRITE_SECURE_SETTINGS`, `DUMP`, and `PACKAGE_USAGE_STATS` directly in-app via Shizuku (with ADB copy-paste fallback)
- **Backup & Restore (JSON):** Export and import all gesture mappings, split-edge settings, touch-area sizes, bubble & haptic preferences, favourite apps, and bank apps to a portable JSON file
- **Bank pause (GitHub build):** Automatically restores the system navigation bar and steps aside while chosen banking/payment apps are open, then resumes gestures when you leave
- **Interactive practice:** Built-in drawn demo and live on-edge practice mode

---

## Gesture Reference

| Gesture | Default |
| --- | --- |
| Swipe in from the left or right edge | Back |
| Swipe far in / Swipe in and wait | Configurable (Nothing by default) |
| Swipe up / Swipe up and hold (left or right edge) | Configurable (Nothing by default) |
| Swipe down / Swipe down and hold (left or right edge) | Configurable (Nothing by default) |
| Swipe up from the bottom edge | Home |
| Swipe up from the bottom, pause, then release | Recent apps |
| Swipe up from the bottom, then drag right / left | Recent apps / Favourite apps row |
| Swipe up and inward from bottom-left / bottom-right corner | Configurable corner shortcuts |
| Touch and hold the middle of the bottom edge | Circle to Search (when enabled) |

---

## Install

1. Download the APK from [GitHub Actions](https://github.com/sujansujan/YANavGesture/actions) or [Releases](https://github.com/sujansujan/YANavGesture/releases) (or build from source).
2. On Android 13+, allow restricted settings under **Settings → Apps → YANavGesture → ⋮ → Allow restricted settings**.
3. Enable **YANavGesture** under **Settings → Accessibility**, then open the app and follow the built-in setup checklist.
4. *(Optional)* Use **Gesture settings → ADB permissions (Shizuku)** to grant gesture-bar hiding and runtime-shortcut permissions in one tap.

---

## Privacy

- **No ads, no analytics, no accounts.**
- **Never reads screen text or keystrokes.** The accessibility service reads touch coordinates inside thin edge strips (and, when *Avoid keyboard* is on, only the keyboard window's screen bounding box — never view content or typed text).
- **Offline by default.** Network access is used only if you enable the opt-in GitHub update check.

---

## Built With

- **Kotlin** and **Jetpack Compose** (Material 3)
- `AccessibilityService` + `TYPE_ACCESSIBILITY_OVERLAY` edge strips (no `SYSTEM_ALERT_WINDOW` permission required)
- **Jetpack DataStore** for settings persistence + pure-Kotlin JSON backup/restore
- **Shizuku API** (`dev.rikka.shizuku`) for optional one-tap privileged permission grants
- **CI:** Android Lint, JUnit unit tests, JaCoCo coverage, ShellCheck, and APK signing verification via GitHub Actions

---

## License & Upstream Attribution

**YANavGesture** is free software licensed under the **GNU General Public License v3.0 or later** (**GPL-3.0-or-later**). See [LICENSE](LICENSE) for the full license text.

### Copyright & Modification Notices (GPL-3.0 §5)
- **Copyright © 2026 Henrique Almeida** and the HyperGesture contributors — original **HyperGesture** gesture service (`GPL-3.0-or-later`).
- **Copyright © 2026 Vijayyaso** and the NavGesture contributors — **NavGesture** (`GPL-3.0-or-later`, modified from HyperGesture commit `0ee6831` on 2026-10-23): Recents detection, fluid metaball drop, edge app list, configurable swipe slots, app shortcuts, bank pause, and practice demo.
- **Copyright © 2026 Victor Eduardo** — Circle to Search, Control Center tile, edge-to-edge UI, and wrapping labels (`GPL-3.0-or-later`).
- **Modified © 2026 Sujan** — **YANavGesture** (`com.sujansujan.yanavgesture`, modified from NavGesture v1.4.0 / commit `a2db93d` on **2026-11-29 – 2026-11-30**): vertical edge swipe & hold gestures, Tasker integration, Search/Assist action, custom activity picker, per-action bubble icons & appearance tweaks, haptic strength presets, keyboard-aware strips, Shizuku one-tap grants, JSON backup/restore, and custom app branding/icon.

### Third-Party Components & Inspiration
- **Ramotion Fluid Slider** & **Fluid Navigation Gestures** (MIT License): fluid drop metaball geometry and spring motion feel.
- **Shizuku API** by RikkaApps (Apache License 2.0): optional one-tap permission grants via `Shizuku.bindUserService`.
- **MiCTS** & **CTSLauncher**: Circle to Search launch mechanism.
- **UbikiTouch**: inspiration for left/right edge vertical swipe and hold gestures.

This program is distributed in the hope that it will be useful, but **WITHOUT ANY WARRANTY**; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.
