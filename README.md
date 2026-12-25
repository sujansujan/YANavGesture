<div align="center">

# YANavGesture

### Smooth, customizable edge gestures for Android 11+ — even with third-party launchers.

[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-16a34a)](LICENSE)
![Android 11+](https://img.shields.io/badge/Android-11%2B-3ddc84?logo=android&logoColor=white)
![No root](https://img.shields.io/badge/root-not%20needed-0f172a)
![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff?logo=kotlin&logoColor=white)

**[Download Latest Release](https://github.com/sujansujan/YANavGesture/releases/latest)** · **[What's New (Changelog)](CHANGELOG.md)**

</div>

> **Modification & License Notice (GPL-3.0-or-later §5):**
> **YANavGesture** (`com.sujansujan.yanavgesture`) is a modified version of **NavGesture** (Copyright © 2026 Vijayyaso, v1.4.0 / commit `a2db93d`, GPL-3.0-or-later), which is itself a modified version of **HyperGesture** (Copyright © 2026 Henrique Almeida, GPL-3.0-or-later).
> Modified by **Sujan** (`2026-11-29 – 2026-12-25`). Licensed as a whole under **GNU General Public License v3.0 or later** ([LICENSE](LICENSE)).

---

## Why YANavGesture?

Some phones (especially Xiaomi / HyperOS devices) disable full-screen swipe gestures as soon as you switch to a custom launcher like Nova, Niagara, or Lawnchair, forcing you back to three navigation buttons.

**YANavGesture** brings back smooth, reliable edge swipe navigation on any Android 11+ phone — **no root required** — and lets you customize almost every edge swipe to open apps, run shortcuts, switch between recent apps, or trigger automations.

---

## What It Can Do

### Customizable Edge & Corner Swipes
Set up the **Left edge**, **Right edge**, and **Bottom edge** independently — or split the left and right edges into **Top half** and **Bottom half** for twice as many shortcuts:
- **Choose the exact part of the screen edge that responds:** Pick any side trigger height from **20% to 100%** (with quick presets like **50%** and **60%**), anchor it to the **Bottom**, **Center**, **Top**, or anywhere in between, customize the **left and right sides separately**, and preview or drag the live touch area right on your screen
- **Short swipe in**, **long swipe in**, and **swipe in & hold**
- **Swipe up** / **swipe up & hold** along the side edges (straight up or diagonally)
- **Swipe down** / **swipe down & hold** along the side edges
- **Bottom edge** swipe up for Home, swipe up & pause for Recent Apps, bottom corner shortcuts, a quick **Recent / Favourite app strip**, and optional **Circle to Search**

### Everyday Actions & Power Shortcuts
Assign any gesture to:
- **Navigation & phone controls:** Back, Home, Recent apps, Jump to previous app, Notifications, Quick Settings, Screenshot, Lock screen, Power menu, Split screen, Flashlight (Torch), and Voice Assistant / Search
- **Any installed app** or a **Recent / Favourite apps** pop-out list
- **App shortcuts:** Jump straight to specific screens inside apps (like Scan QR, New Timer, or Compose Email) without flashing your home screen in between
- **Hidden app screens (Custom Activity picker):** Launch any open screen inside any app directly — handy for quick search overlays and settings pages
- **Tasker automations:** Run your Tasker tasks straight from an edge swipe

### Smooth, Fast & Keyboard-Friendly
- **Stays out of your keyboard's way:** Automatically shrinks the side gesture areas above your keyboard while you type so you don't accidentally trigger "Back" when tapping letters near the edge
- **Silky 120 Hz visual bubble:** Shows a smooth liquid-drop indicator with the exact icon (and optional label) of the action you're about to trigger, with customizable colors, transparency, and **Light / Default / Strong** vibration feedback
- **Built for speed & low battery use:** Caches app lists, icons, and shortcuts, loads settings lists lazily as you scroll, and avoids unnecessary background work so gestures feel instant all day
- **Game & video protection:** Requires a second bottom swipe in landscape mode so you don't accidentally exit a full-screen game or video

### Easy Setup & Peace of Mind
- **Automatic pause for banking apps (GitHub build):** Temporarily steps aside and restores the normal navigation bar while your chosen banking or payment apps are open, then turns gestures back on automatically once you leave
- **One-tap advanced setup with Shizuku:** Optionally grant extra permissions (like hiding the system gesture bar or reading dynamic app shortcuts) in one tap via Shizuku, or copy-paste a single ADB command from a computer
- **Backup & Restore:** Save all your gesture settings, layouts, favourite apps, and bank apps to a single file and restore them anytime
- **Built-in practice mode:** Try out gestures interactively right inside the app

---

## Default Gestures

| Gesture | What it does by default |
| --- | --- |
| Swipe inward from the left or right edge | Back |
| Long swipe / swipe & hold / swipe up or down on side edges | Customizable (off by default) |
| Swipe up from the bottom edge | Home |
| Swipe up from the bottom, pause, then let go | Recent apps |
| Swipe up from the bottom, then slide right or left | Recent apps / Favourite apps strip |
| Swipe diagonally up from the bottom-left or bottom-right corner | Customizable corner shortcuts |
| Touch and hold the middle of the bottom edge | Circle to Search (when turned on) |

---

## How to Install

1. Download the latest `yanavgesture.apk` from **[Releases](https://github.com/sujansujan/YANavGesture/releases/latest)** and install it.
2. On Android 13 or newer, Android blocks accessibility permissions for sideloaded apps until you allow them: go to **Settings → Apps → YANavGesture → ⋮ (top right) → Allow restricted settings**.
3. Turn on **YANavGesture** in **Settings → Accessibility**, then open the app and follow the quick setup checklist.
4. *(Optional)* To hide the system gesture bar or unlock dynamic app shortcuts, open **Gesture settings → ADB permissions (Shizuku)** inside the app.

---

## Privacy First

- **No ads, no tracking, no accounts.**
- **Never reads your screen or what you type.** The app only watches touches along the thin edge strips you choose. When *Avoid keyboard* is turned on, it only checks where the keyboard sits on screen — never your keystrokes or messages.
- **Offline by default.** It only connects to the internet if you turn on the optional GitHub update check.

---

## Under the Hood (For Developers)

- Built with **Kotlin** and **Jetpack Compose** (Material 3)
- Uses Android's `AccessibilityService` with `TYPE_ACCESSIBILITY_OVERLAY` edge strips (no "Display over other apps" permission needed)
- **Jetpack DataStore** for settings storage + portable JSON backup/restore
- **Shizuku API** (`dev.rikka.shizuku`) for optional one-tap privileged permission grants
- **GitHub Actions CI:** Android Lint, JUnit unit tests, JaCoCo coverage, ShellCheck, and verified APK signing

---

## License & Upstream Attribution

**YANavGesture** is free software licensed under the **GNU General Public License v3.0 or later** (**GPL-3.0-or-later**). See [LICENSE](LICENSE) for the full license text.

### Copyright & Modification Notices (GPL-3.0 §5)
- **Copyright © 2026 Henrique Almeida** and the HyperGesture contributors — original **HyperGesture** gesture service (`GPL-3.0-or-later`).
- **Copyright © 2026 Vijayyaso** and the NavGesture contributors — **NavGesture** (`GPL-3.0-or-later`, modified from HyperGesture commit `0ee6831` on 2026-10-23): Recents detection, fluid metaball drop, edge app list, configurable swipe slots, app shortcuts, bank pause, and practice demo.
- **Copyright © 2026 Victor Eduardo** — Circle to Search, Control Center tile, edge-to-edge UI, and wrapping labels (`GPL-3.0-or-later`).
- **Modified © 2026 Sujan** — **YANavGesture** (`com.sujansujan.yanavgesture`, modified from NavGesture v1.4.0 / commit `a2db93d` on **2026-11-29 – 2026-12-25**): customizable side trigger height & position (with independent left/right sizing and live drag preview), vertical edge swipe & hold gestures, Tasker integration, Search/Assist action, custom activity picker, per-action bubble icons & appearance tweaks, haptic strength presets, keyboard-aware strips, Shizuku one-tap grants, JSON backup/restore, custom app branding/icon, and major runtime/battery/UI performance optimizations.

### Third-Party Components & Inspiration
- **Ramotion Fluid Slider** & **Fluid Navigation Gestures** (MIT License): fluid drop metaball geometry and spring motion feel.
- **Shizuku API** by RikkaApps (Apache License 2.0): optional one-tap permission grants via `Shizuku.bindUserService`.
- **MiCTS** & **CTSLauncher**: Circle to Search launch mechanism.
- **UbikiTouch**: inspiration for left/right edge vertical swipe and hold gestures.

This program is distributed in the hope that it will be useful, but **WITHOUT ANY WARRANTY**; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.
