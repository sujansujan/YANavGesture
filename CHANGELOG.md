# Changelog

All notable changes to **YANavGesture** are documented here in plain English.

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
