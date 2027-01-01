# WebLite Browser — Project Status & Architecture Notes

_Last updated: 2027-01-01_

## 1. Current Capabilities
- **Minimal Start Page & Dynamic Floating Dock**
  - Clean centered URL/search capsule without wordmarks or `Private`/`Secret` clutter.
  - Translucent capsule bottom dock when browsing (`BottomAddressBar`) that:
    - Auto-hides on downward scroll and reappears on upward scroll.
    - Includes a manual dismiss (`×`) button and a subtle corner restore pill.
    - Adapts its container color, opacity, and ink contrast dynamically to each loaded page (`theme-color` / computed background color).
- **True Multi-Process Sandbox Isolation (`:sandbox_0` .. `:sandbox_9`, `:sandbox_overflow`, `:sandbox_secret`)**
  - Up to 10 isolated apps run in dedicated Linux OS processes with isolated WebView `ProfileStore` cookie/storage partitions.
  - Zero-trace **Secret** mode runs in `:sandbox_secret`, wipes on exit, and skips recents.
- **Shatranj Theme Studio**
  - Curated dual-tone palettes (Saga Sage default), Light/Dark/System, Solid/Glass surfaces, AMOLED black option, synced across Main UI, Sandboxed containers, and Share-to-Reader.
- **Site Hardening & Power Tools**
  - Security tiers (`Minimal`, `Balanced`, `Strict`, `Lockdown`, or inherit global), custom User-Agent presets, per-app userscripts & user CSS, biometric/PIN lock (`BiometricPrompt`), auto-wipe on close, DoH resolver diagnostics, ad/tracker filtering, HTTPS-Only upgrade.
  - Built-in **Reader Mode**, **Save as PDF**, **Find in Page**, **Share**, and zero-permission SAF document viewer (`.txt`, `.pdf`, `.docx`, `.xlsx`, `.pptx`, `.csv`, etc.).
- **Hermit-Style Productivity Integrations**
  - **Auto-open matching links in isolated apps (`AppLinkRouter`):** External `ACTION_VIEW` / `ACTION_SEND` links matching an installed app's domain launch directly inside its isolated container (toggleable in Settings).
  - **Portable Backup & Restore (`AppBackupManager`):** Export/import all isolated app configs, security settings, and scripts/CSS as JSON via Storage Access Framework (no storage permission required; cookies/history never exported).
  - **Share-to-Reader (`ShareToReaderActivity`):** Dedicated `"WebLite Reader"` share target extracts & displays clean article text without opening a tab or saving history.

---

## 2. Isolated PID Architecture: Main App Dependency & Battery Analysis

### Does opening or running an Isolated PID require the Main App (`MainActivity`) to stay running?
**Short answer: No at runtime, mostly no on launch — with two caveats noted below.**

1. **Runtime independence (`:sandbox_0` .. `:sandbox_9`):**
   - Each isolated app runs in its own `SandboxedWebActivity` process (`SandboxSlot0Activity` .. `SandboxSlot9Activity`).
   - WebLite runs **no** background services, **no** `WorkManager` jobs, and **no** Room `MultiInstanceInvalidationService` IPC binding keeping the main `:main` UI process alive.
   - Launching a pinned home-screen shortcut uses `ShortcutManagerCompat` / `LauncherApps`, which starts `SandboxSlotXActivity` directly in `:sandbox_X` even if the main browser process has been closed or evicted by Android.
   - WebViews inside `SandboxedWebActivity` call `onPause()` in `onStop()` and `onResume()` in `onResume()` to avoid background animation/JS battery burn.

2. **Remaining inefficiencies & caveats:**
   - **Shortcut snapshot staleness:** Home-screen shortcuts currently bake `SandboxedAppEntity` flags into `Intent` extras at the moment the shortcut is pinned. If a user later edits permissions, scripts, biometric lock, or theme override in Settings without going through `MainActivity`, an old pinned shortcut still carries stale extras until re-pinned or opened from the Apps Manager.
   - **Battery & RAM cost of multiple Chromium processes:** Every active `:sandbox_X` process starts an ART runtime (~30–40 MB) + Chromium WebView + GPU/Renderer process (~80–150 MB). Keeping 5–10 isolated apps open simultaneously in Android Recents consumes significant RAM and can cause background keep-alive sockets/timers if WebView timers are active globally (`pauseTimers()` affects process-wide WebViews in that PID).
   - **App-wide cold initialization:** Every `:sandbox_X` process instantiates the default Android `Application` class on launch.

---

## 3. Future Implementation Roadmap (Zero-Main-App & Battery Optimization)

Planned upgrades to make each isolated PID truly self-contained and ultra-light on battery:

1. **Live DB Config Hydration by `appId` (Decouple Pinned Shortcuts Completely):**
   - Change `SandboxLauncher` pinned shortcuts to pass minimal `EXTRA_APP_ID` + fallback `EXTRA_URL`.
   - Inside `SandboxedWebActivity.onCreate()`, read `dao.getSandboxedAppById(appId)` immediately (on a fast background dispatcher) so every launch reflects the latest scripts, security tier, UA, and lock settings **without needing `MainActivity` to rebuild shortcuts**.

2. **Aggressive Container Sleep / Low-Battery Mode (Per-App & Global Toggle):**
   - **Call `webView.pauseTimers()` safely inside `:sandbox_X` on `onStop()`** (since each dedicated slot only hosts *one* container, `pauseTimers()` will NOT affect other tabs or the main browser — instant CPU/battery win when swiped to background!).
   - **Optional `"Sleep when minimized"` (`autoSleepSeconds`) timer:** After *N* seconds in background (or immediately on screen off), optionally `finishAndRemoveTask()` non-pinned/background containers so zero Chromium renderer processes linger in memory.
   - **Process-aware `WebLiteApplication` subclass:** Inspect `Application.getProcessName()` on API 28+ so `:sandbox_*` processes skip any main-process-only initialization (VPN package scanning, shortcut sync, DoH probes).

3. **Battery Telemetry & Container Monitor:**
   - Track active running `:sandbox_*` PIDs via `ActivityManager.getRunningAppProcesses()` in the Apps Manager UI with a one-tap `"Put all containers to sleep"` action.
