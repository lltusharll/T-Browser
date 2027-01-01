# WebLite Browser — Project Status, Security Audit & Battery Roadmap

_Last updated: 2027-01-01 (App version `1.1` / `versionCode = 2`)_

---

## 1. Current Capabilities (Implemented & Verified)

- **Minimal Start Page & Dynamic Floating Dock**
  - Clean centered URL/search capsule without wordmarks or permanent mode clutter (`StartPageScreen.kt`).
  - Context-revealing **Secret**, **Incognito**, and **Isolate** pills appear only when focusing/tapping the search bar, dynamically tinting the capsule and ambient glow to the active mode.
  - Translucent capsule bottom dock when browsing (`BottomAddressBar`) with scroll auto-hide, manual dismiss (`×`) + corner restore pill, and page-adaptive container tinting (`theme-color` / computed background).
- **True Multi-Process Sandbox Isolation (`:sandbox_0` .. `:sandbox_9`, `:sandbox_overflow`, `:sandbox_secret`)**
  - Up to 10 isolated apps run in dedicated Linux OS processes with isolated `WebView.setDataDirectorySuffix(...)` directories and WebView `ProfileStore` partitions.
  - Zero-trace **Secret** mode runs in `:sandbox_secret`, wipes on normal close (`onDestroy()`), and excludes from Android Recents.
- **Shatranj Theme Studio**
  - Curated dual-tone palettes (Saga Sage default), Light/Dark/System, Solid/Glass surfaces, AMOLED black option, synced across Main UI, Sandboxed containers, and Share-to-Reader.
- **Site Hardening, Network Controls & Power Tools**
  - Security tiers (`Minimal`, `Balanced`, `Strict`, `Lockdown`, or inherit global), custom User-Agent presets, per-app userscripts & user CSS, biometric/PIN lock (`BiometricPrompt`), auto-wipe on close, ad/tracker filtering, HTTPS-Only upgrade.
  - **Main App & Per-App DNS / VPN Controls:** Global toggles (`SettingsScreen`) + per-app overrides (`dnsOverride`, `vpnPolicy`, Room v6 `MIGRATION_5_6`), active OS VPN warning dialog inside `SandboxedWebActivity`, and DoH reachability probes (`NetworkPrivacyManager`).
  - **WebView Crash Guard (`WebViewRuntimeGuard`):** Auto-detects virtualized renderers without DRM GPU nodes, detaches WebViews before `destroy()`, prioritizes active renderers, and auto-recovers once into compatibility mode on `onRenderProcessGone`.
  - Built-in **Reader Mode**, **Save as PDF**, **Find in Page**, **Share**, and zero-permission SAF document viewer.
- **Hermit-Style Integrations**
  - **Auto-open matching links in isolated apps (`AppLinkRouter`)**, **Portable JSON Backup/Restore (`AppBackupManager`)**, and **Share-to-Reader (`ShareToReaderActivity`)**.

---

## 2. Isolated PID Architecture: Main App Dependency & Battery Analysis

### Does opening or running an Isolated PID require `MainActivity` to stay running?
**Short answer: No at runtime, mostly no on launch — with two caveats:**

1. **Runtime independence (`:sandbox_0` .. `:sandbox_9`):**
   - Each isolated app runs in its own `SandboxedWebActivity` process (`SandboxSlot0Activity` .. `SandboxSlot9Activity`).
   - WebLite runs **no** background services, **no** `WorkManager` jobs, and **no** Room `MultiInstanceInvalidationService` IPC binding keeping the main `:main` UI process alive.
   - Launching a pinned home-screen shortcut starts `SandboxSlotXActivity` directly in `:sandbox_X` even if `:main` was closed or evicted by Android.
   - `SandboxedWebActivity` calls `webView.onPause()` in `onStop()` and `webView.onResume()` in `onResume()`.
2. **Remaining inefficiencies & caveats (tracked in Roadmap below):**
   - **Shortcut snapshot staleness (`SandboxLauncher`):** Pinned shortcuts currently bake `SandboxedAppEntity` extras into the `Intent`. Edits made later in Settings/Apps Manager are not reflected from old home-screen shortcuts until re-pinned or loaded live by `appId`.
   - **WebView pool & background tab battery/RAM (`BrowserWebView.kt`):** `WebViewPool` currently has no max size / LRU eviction, no `onTrimMemory` handler, and does not pause inactive background tabs (`onPause()`/`onResume()`), so many open tabs keep Chromium JS timers and memory alive.
   - **Dedicated PID WebView timers (`SandboxedWebActivity.kt`):** Inside dedicated `:sandbox_0..9` / `:sandbox_secret` processes (single container per PID), `webView.pauseTimers()` in `onStop()` is safe and cuts background JS timer battery drain, and process-aware `Application` startup avoids main-process-only work inside `:sandbox_*`.

---

## 3. External Security & Privacy Audit — Codebase Verification Verdict

Audit input reviewed against current WebLite codebase (`com.aistudio.weblite.browser`, Room v6):

| # | Audit Item | Codebase Verdict | Reality & Nuance |
|---|---|---|---|
| 1 | **Incognito Cookie Isolation** (`BrowserWebView.kt`) | **CONFIRMED P0 BUG — Implement** | Lines 366–382 fall back to global `CookieManager.getInstance()` if `MULTI_PROFILE` is unsupported or `getOrCreateProfile()` throws, leaking normal cookies into incognito and vice versa. Must hard-fail to an isolation-unavailable state (or offer `:sandbox_secret` launch) instead of silent fallback. |
| 2 | **Secret Mode Cleanup** (`SandboxedWebActivity.kt`) | **CONFIRMED P0 GAP — Implement** | Currently uses a single fixed suffix (`sandbox_secret`) and cleans mainly in `onDestroy()`. OS kills/crashes skip `onDestroy()`. Needs unique per-session suffix / on-disk directory sweeping at process start & main app startup (strictly scoped to `secret` prefixes, never touching `:sandbox_0..9` / `overflow`). Avoid claiming absolute zero-trace guarantees. |
| 3 | **Bounded Network Responses** (`ManifestMetadataFetcher.kt` & `BrowserFeatures.kt`) | **CONFIRMED P0 BUG — Implement** | `ManifestMetadataFetcher` calls `resp.body?.string()?.take(180_000)` and `resp.body?.bytes()` before size checks; `ReaderModeExtractor.fetchAndExtract` calls `body.source().readUtf8()` before truncating to `1_500_000`. Must stream with bounded byte counters, validate `Content-Type`, add `callTimeout`, and check bitmap bounds (`inJustDecodeBounds`) before decoding. |
| 4 | **DoH Enforcement Accuracy** (`NetworkPrivacyManager.kt`, `SettingsScreen.kt`, `SandboxedWebActivity.kt`) | **PARTIAL — Fix UI & OS Probe** | `testDohResolver()` only tests HTTPS reachability to `/dns-query`, yet UI says `"Using <Resolver> profile"` / `"HTTPS encrypted"` and container chip prints resolver ID. Android `WebView` has **no** public per-WebView DoH API (it relies on OS Private DNS or an active VPN tunnel). Must separate **Reachable (Diagnostic)** from **OS Private DNS Active** (`LinkProperties.isPrivateDnsActive` / `privateDnsServerName` on API 28+) and document WebView's limitation honestly. |
| 5 | **VPN Status Reporting** (`NetworkPrivacyManager.kt`, `SandboxedWebActivity.kt`) | **PARTIAL — Tighten Reporting** | We already added `vpnPolicy` (`INHERIT`/`ENABLED`/`DISABLED`) and the active-VPN warning dialog, but container subtitle shows `vpn ok` whenever policy allows VPN even if no OS tunnel is connected, and `SandboxedWebActivity` does a one-shot check instead of live monitoring. Must accurately show `vpn tunnel` (only when OS `TRANSPORT_VPN` is active & allowed), `no vpn`, or `vpn bypassed`, updating live on reconnect/disconnect. |
| 6 | **Android Runtime Permissions** (`AndroidManifest.xml`, `SandboxedWebActivity.kt`) | **CONFIRMED P1 GAP — Implement** | `onPermissionRequest()` and `onGeolocationPermissionsShowPrompt()` call `grant()` / `invoke(..., true)` when app flags are true, without `CAMERA`/`RECORD_AUDIO`/`ACCESS_FINE_LOCATION` manifest declarations, runtime checks, per-request user confirmation, or revocation checks. Must follow Play least-privilege rules: request runtime permission only on explicit site trigger + user confirmation. |
| 7 | **WebView Lifecycle & Pool Limits** (`BrowserWebView.kt`) | **CONFIRMED P1 GAP + BATTERY WIN** | `WebViewPool` is unbounded and lacks `onPause()`/`onResume()` on inactive tabs, LRU eviction (with `WebView.saveState` restoration), and `ComponentCallbacks2.onTrimMemory` handling. |
| 8 | **Sandbox Process & Battery Management** (`SandboxedWebActivity.kt`, `SandboxLauncher.kt`) | **CONFIRMED P1 GAP + BATTERY WIN** | Matches Section 2 roadmap: hydrate latest app config live from Room by `appId` (fixes stale pinned shortcuts without needing `MainActivity`), pause WebView JS timers in dedicated `:sandbox_0..9` `onStop()` (plus optional background sleep), and skip main-only work in sandbox processes. |
| 9 | **Per-Site Origin Permissions** (`BrowserDatabase.kt`, `SandboxedWebActivity.kt`) | **CONFIRMED P1 GAP — Implement** | Permissions are currently per-container (`SandboxedAppEntity`) rather than per `(appId, origin)`. Needs Room v7 (`SitePermissionEntity`, `MIGRATION_6_7`), prompt-on-first-request per origin, and view/revoke UI. |
| 10 | **Anti-Fingerprinting** (`SecurityGuard`, `BrowserFeatures`, `SandboxedWebActivity`) | **P2 — Scope Realistically** | UA/client-hints metadata & third-party cookie blocking already exist. Add consistent per-profile hardening (`Strict`/`Lockdown` deterministic overrides for `hardwareConcurrency`, `deviceMemory`, WebGL renderer masking, WebRTC IP-leak policy where WebView supports it) without per-request randomization. Document Chromium WebView limits (e.g., TLS JA3/system fonts cannot be altered without a custom engine). |
| 11 | **Incremental Refactoring & Test Suite** | **P2 — Implement Gradually** | `SandboxedWebActivity.kt` (1,868 lines), `BrowserViewModel.kt` (796 lines), and `BrowserWebView.kt` (596 lines) should be split into focused files inside the existing package structure (`core/`, `data/`, `ui/components/`, `ui/screens/`) while expanding Robolectric + JUnit regression coverage. |

---

## 4. Unified Prioritized Execution Plan & Tracker

### Phase 1 — P0 Critical Security & Memory Fixes (Completed)
- [x] **P0.1 Strict Incognito Cookie & Storage Isolation (`IncognitoIsolationManager.kt`, `BrowserWebView.kt`, `BrowserMainScreen.kt`)**
  - Never falls back to `CookieManager.getInstance()` for `isIncognito == true`.
  - When `WebViewFeature.MULTI_PROFILE` is unsupported or `ProfileStore` fails, fails closed and renders an explicit isolation-unavailable card offering launch in `:sandbox_secret` or closing the private tab.
  - Explicitly disables `domStorageEnabled`, `databaseEnabled`, `saveFormData`, geolocation, and HTTP caching (`LOAD_NO_CACHE`), and deletes ephemeral profiles on tab close, crash eviction, and `destroyAll()`.
- [x] **P0.2 Resilient Secret Mode Cleanup (`SecretSessionCleaner.kt`, `SandboxedWebActivity.kt`, `MainActivity.kt`)**
  - Assigns unique session-scoped Secret WebView data suffixes (`sandbox_secret_<timestamp>_<pid>`) on cold `:sandbox_secret` process start and sweeps abandoned Secret directories/cache dirs on startup and when `:sandbox_secret` is dead.
  - Strictly excludes `:sandbox_0..9` (`sandbox_slot_*`) and `:sandbox_overflow` from Secret sweeps.
  - Updated UI copy to `"ephemeral pid"` instead of promising absolute zero-trace guarantees.
- [x] **P0.3 Bounded Network Streaming (`ManifestMetadataFetcher.kt`, `BrowserFeatures.kt`)**
  - Replaced `.string()`, `.bytes()`, and unbounded `.readUtf8()` with 8 KB chunked `readBoundedStream` limits (`180 KB` HTML head, `256 KB` manifest JSON, `1.5 MB` Reader HTML, `2 MB` icons).
  - Enforced strict `Content-Type` allowlists, `Content-Length` pre-checks, `callTimeout`, SSRF redirect hop checks, magic-byte image checks, `inJustDecodeBounds` dimension caps (`4096 px`), and `inSampleSize` downsampling.

### Phase 2 — P1 Privacy Enforcement Accuracy, Permissions, Battery & Lifecycle (Next Up)
- [ ] **P1.1 Honest DoH Diagnostics vs. OS Private DNS (`NetworkPrivacyManager.kt`, `SettingsScreen.kt`, `SandboxedWebActivity.kt`)**
  - Add real OS Private DNS inspection via `ConnectivityManager.getLinkProperties(activeNetwork)` (`isPrivateDnsActive`, `privateDnsServerName`).
  - Clearly separate **Diagnostic Reachability (`Test DoH`)** from **OS Private DNS Status** and **App DNS Profile Preference**; never imply WebView traffic uses an unapplied resolver.
- [ ] **P1.2 Live & Accurate VPN Status (`NetworkPrivacyManager.kt`, `SandboxedWebActivity.kt`)**
  - Monitor `TRANSPORT_VPN` live inside `SandboxedWebActivity` so connect/disconnect updates immediately.
  - Replace misleading `vpn ok` pill with accurate states (`vpn tunnel`, `no vpn`, `vpn bypassed` when system tunnel is up while container VPN policy is `DISABLED`).
- [ ] **P1.3 Android Runtime Permissions & Per-Site Origin Grants (`AndroidManifest.xml`, `BrowserDatabase.kt` v7, `SandboxedWebActivity.kt`)**
  - Declare `CAMERA`, `RECORD_AUDIO`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` in `AndroidManifest.xml` (requested only at runtime on explicit user-confirmed website request).
  - Add Room `SitePermissionEntity` (`appId`, `origin`, `resourceType`, `granted`, `updatedAt`) with `MIGRATION_6_7`.
  - Prompt user per `(appId, origin, resource)` before granting WebView `PermissionRequest` / `GeolocationPermissions`; verify OS runtime permission is still granted on every call; add revoke controls in site sheet.
- [ ] **P1.4 WebView Pool Limits, Memory Trim & Tab Battery Optimization (`BrowserWebView.kt`)**
  - Convert `WebViewPool` to bounded LRU (e.g., max 4–5 live WebViews), saving `Bundle` state (`saveState`) before evicting least-recently-used views and restoring smoothly when returning to a tab.
  - Pause inactive background tabs (`onPause()` on deactivate, `onResume()` on activate) to stop background JS/canvas/video battery burn without affecting foreground tabs.
  - Hook `ComponentCallbacks2.onTrimMemory` / `onLowMemory` to evict non-active cached WebViews under memory pressure.
- [ ] **P1.5 Sandbox PID Independence & Battery Optimization (`SandboxedWebActivity.kt`, `SandboxLauncher.kt`, `WebLiteApplication.kt`)**
  - **Live DB Hydration by `appId`:** Read latest `SandboxedAppEntity` + global settings in `SandboxedWebActivity` by `appId` so pinned shortcuts always stay in sync without needing `MainActivity`.
  - **Dedicated-PID Timer Suspension & Sleep:** Pause WebView timers (`webView.pauseTimers()`) safely in `onStop()` on dedicated `:sandbox_0..9` / `:sandbox_secret` PIDs (resume in `onResume()`), plus optional background idle timeout / `"Sleep all containers"` monitor in Apps Manager.
  - **Process-Aware `Application` Class:** Inspect process name on API 28+ so `:sandbox_*` processes skip main-process-only initialization.

### Phase 3 — P2 Anti-Fingerprinting, Refactoring & Automated Verification
- [ ] **P2.1 Consistent Profile-Based Anti-Fingerprinting**
  - Harden `Strict` and `Lockdown` presets with consistent (non-per-request-random) navigator/WebGL/canvas/WebRTC safeguards where WebView permits, and document WebView engine limits clearly.
- [ ] **P2.2 Incremental File Modularization (Keep Existing UI & Interfaces Intact)**
  - Split `SandboxedWebActivity.kt` (extract `SandboxControlsSheet.kt`, `SandboxDialogs.kt`, `SandboxPermissionCoordinator.kt`), `BrowserViewModel.kt`, and `BrowserWebView.kt` into focused `< 500`-line files.
- [ ] **P2.3 Comprehensive Verification & Regression Tests**
  - Add Robolectric/JUnit tests covering: Incognito isolation + `MULTI_PROFILE` failure path, Secret cleanup + crash recovery sweep, bounded streaming + malformed/oversized/bad-MIME HTTP + image bound checks, DoH/OS Private DNS reporting + live VPN state transitions, runtime + per-origin permission grant/revoke, `WebViewPool` LRU + `onTrimMemory` + renderer crash recovery, Room `MIGRATION_6_7`.

---

## 5. Development & Platform Constraints
- **UI & Compatibility:** Preserve existing WebLite/Shatranj UI, user flows, Room migrations (`1->2->3->4->5->6->7`), `applicationId = "com.aistudio.weblite.browser"`, `compileSdk`/`targetSdk = 37`, `minSdk = 24`, and AI Studio `signingConfigs` (`debug.keystore` / `release`).
- **Workspace / Git Note:** This AI Studio environment does not maintain a local `.git` repository; use AI Studio's GitHub integration panel to push/branch changes to `T-Browser` (`security/privacy-hardening`).
- **Verification Gate per Phase:** `:app:testDebugUnitTest` (Robolectric + JUnit), `compile_applet`, `:app:assembleDebug` + `apksigner verify`, and Android Lint check.
