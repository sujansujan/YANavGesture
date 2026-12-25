# Changelog

All notable changes to **YANavGesture** are documented here in plain English.

## v1.2.1 (2026-12-25) — Smoother Live On-Screen Dragging

- **Fixed vertical drag jitter in "Adjust on screen":** Dragging a side touch strip up or down on your screen now follows your finger smoothly without bouncing or stuttering, and always uses your latest height and left/right settings.

## v1.2.0 (2026-12-25) — Choose Exactly Where Side Gestures Work

You can now limit side gestures to just the portion of the screen you want (like the **bottom 60%** or **bottom 50%**), leaving the rest of the screen edges free for scrolling, menus, and buttons inside your apps.

### What's New
- **Adjustable side trigger height (20% – 100%):** Pick how tall the active gesture zone is along your screen's left and right edges using a smooth slider or one-tap presets (**40%**, **50%**, **60%**, **80%**, **100%**).
- **Place it anywhere along the edge:** Anchor the side touch area to the **Bottom**, **Center**, or **Top** in one tap — or slide it smoothly anywhere in between. For example, pick **60%** + **Bottom** so gestures only trigger on the lower 60% of the screen.
- **Separate left & right edge sizing:** Turn on **Customize left & right separately** to give each side of your phone its own height and position (handy for one-handed use).
- **Live on-screen preview & drag editor:** Tap **Adjust on screen** under **Gesture settings → Touch area** to see the exact gesture zones highlighted on your real screen. Drag sideways to change width, drag up or down to slide the strip's position, or switch between **Width**, **Height**, and **Position** in the floating toolbar.
- **Smart split-edge & keyboard handling:** If you split a side edge into Top half and Bottom half, the split automatically divides your chosen touch zone in half (and still moves cleanly out of your keyboard's way while typing).
- **Included in Backup & Restore:** Your custom side heights and positions are saved and restored automatically in your JSON backups and reset cleanly with **Reset to defaults**.

## v1.1.0 (2026-12-22) — Major Speed, Smoothness & Battery Upgrade

This update eliminates heavy behind-the-scenes work across gestures, app switching, banking-app pause, and settings screens — making the app feel snappier while using far less battery and memory.

### What's Improved
- **Instant app shortcuts:** Instead of re-scanning every app on your phone on every shortcut swipe or overlay reload, YANavGesture now reads shortcuts once in bulk, remembers them for 10 minutes, and automatically refreshes only the specific app that changes when you install or update apps.
- **Snappier app switching & Recent apps strip:** Swiping to your previous app no longer re-reads up to 24 hours of app history or checks dozens of unused apps. It tracks recent apps incrementally, stops as soon as it finds what it needs, and caches app names and icons.
- **Much lighter "Bank Pause" monitoring (100×+ less work over long sessions):** Checking whether you've left your banking app now runs quietly in the background and only looks at what changed in the last second instead of re-reading your entire session from the start every second.
- **Smarter, quieter keyboard detection:** *Avoid keyboard* now ignores unrelated screen events, bundles rapid keyboard slide animations into a single check, and waits if your finger is mid-swipe.
- **Settings & app pickers open immediately:** The App Picker, Favourite Apps, Bank Apps, and Swipe Action Picker now load only the apps currently visible on screen (instead of decoding every app icon on your phone up front), cutting startup lag and memory usage dramatically.
- **Smoother 120 Hz gesture bubbles:** Reuses memory buffers and pre-measures action labels once instead of allocating temporary objects on every single animation frame, reducing micro-stutters while dragging from the edge.

## v1.0.0 (2026-11-30) — Initial YANavGesture Release

- Independent **YANavGesture** app package (`com.sujansujan.yanavgesture`) and custom app icon.
- Vertical side-edge **swipe up / swipe down** and **hold** gestures, plus split left/right edges.
- **Avoid keyboard** mode that automatically shortens side gesture strips above the keyboard without reading text or keystrokes.
- **Tasker** task runner, **Search / Assist** action, **Custom Activity** picker, and cleaner app shortcut launches.
- Per-action liquid bubble icons, color/opacity customization, optional action label pill, and **Light / Default / Strong** haptic presets.
- One-tap **Shizuku** permission grants and portable **JSON backup & restore** for all settings.
