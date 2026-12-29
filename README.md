<div align="center">
  <img src="./public/logo-nav.png" alt="Phi Logo" width="88" height="88" />
  <h1>Phi (φ)</h1>
  <p><strong>A fast, unified Anime, Manhwa, Manga, Manhua &amp; Light Novel streaming and reading app for Android and Web.</strong></p>

  <p>
    <a href="https://github.com/not-using-namespace/Phi/releases/latest">
      <img src="https://img.shields.io/badge/Release-v2.1.6-d61f2c?style=for-the-badge&logo=android&logoColor=white" alt="Download Phi v2.1.6 APK" />
    </a>
    <img src="https://img.shields.io/badge/Java-17%2B-orange?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 17+" />
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3ddc84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  </p>
</div>

---

## Patch Notes — v2.1.6

- **Fixed Settings Icon Not Opening** — Restored the missing setup block (`settings-wide` class, modal header reset, config/NetCompat/tracker status reads, and `effMode`) in `openSettingsModal()` that had been dropped during the `a91ccb2` recovery merge, which threw `ReferenceError: effMode is not defined` before the dialog opened.
- **Offline-Safe Settings Open** — Wrapped `refreshSystemAndLibrary()` in `try/catch` inside `openSettingsModal()` so Settings still opens cleanly if a status endpoint is unreachable or offline.

---

## What's New in v2.1.5 — New Year Update

- **Uninterrupted Background Downloads &amp; Per-Item Pause/Resume** — Added `ACCESS_WIFI_STATE` and a `WifiManager.WifiLock` inside `DownloadService`, skipped `webView.onPause()` while downloads are active, added `onTaskRemoved()` persistence so swiping Phi from Recents doesn't kill active transfers, and added a 3-second stop grace period. Every anime episode and manga/manhwa chapter now supports individual **Pause** and **Resume** (skipping already-downloaded HLS segments on resume).
- **Series-Only Completion Notifications** — Replaced noisy per-chapter completion alerts with a single push notification once the entire manhwa, manga, or anime series batch finishes saving.
- **Faster Manhwa &amp; Manga Downloads** — Boosted download concurrency (`6` chapters × `16` pages, `36` global workers), trimmed image read timeout to `10s`, throttled progress notification updates to `900ms`, and raised `HttpSupport.readAll()` initial buffer to `128 KB`.
- **New Comic Sources &amp; Multi-Index Alias Resolution** — Added **FlameComics** (`fc:`) and **MangaKatana** (`mk:`) providers. Introduced `ComicAliasResolver` (MangaUpdates API v1 + AniList GraphQL + MangaDex `altTitles`) to persist and query alternative titles across source switching, downloads, and detail-page mirror lookup (`GET /api/manga/sources`).
- **Stricter Title Matching &amp; Canonical Chapter Numbers** — Eliminated false-positive matches (stopword-aware token scoring across `ComicAliasResolver`, `FlameComicsClient`, `AniCliWebServer`, and the download modal) and normalized chapter numbers across `WeebCentral`, `MangaPill`, `MangaKatana`, `Mgeko`, and `FlameComics`.
- **Clearer Source Pickers &amp; Download Modal Fixes** — Added an interactive **Sources** selector card on manhwa/manga detail pages, filtered the reader floating provider dropdown (`#hudProviderSelect`) to the active source plus verified available mirrors with chapter counts, and fixed the Save Manhwa modal showing `0 chapters after Ch.1` / mismatched providers.
- **Instant Cancel/Delete, Refresh Recommendations &amp; UI Polish** — Cancelled active futures immediately and offloaded recursive deletions to a background thread with loading spinners and error toasts; wired the Home Continue `×` remove button; disabled `android:allowBackup` so fresh installs start clean without restored continue history; made **Refresh Recommendations** rotate through the top pool with loading skeletons and toasts; and replaced remaining play/pause emojis and text glyphs with crisp vector/drawn icons across both the web UI and `NativePlayerActivity`.

---

## What's New in v2.1.4

- **Background Downloading (Anime, Manhwa &amp; Manga)** — Downloads now run inside an Android `dataSync` foreground service (`DownloadService`) with a partial `WakeLock` (30-min safety timeout) and keep the local server alive across activity recreation/backgrounding so downloads finish even when Phi is minimized or the screen is off.
- **Live Progress Notification** — Silent ongoing notification (`phi_dl_progress`) displaying active item count, combined percentage, title/episode/chapter breakdown, **Pause** control (for manga/manhwa queue), and tap-to-open Offline Downloads.
- **Download Complete &amp; Failed Push Notifications** — High-importance alert channel (`phi_dl_alerts`) notifying when each anime episode or manga/manhwa chapter finishes or fails.
- **Restart &amp; Switch Source Prompt** — Failed notifications include direct **Restart** (inline broadcast action via `DownloadActionReceiver`) and **Switch Source** / **Pick Server** actions. Tapping opens the new in-app `#downloadFailureDialog` prompt (also triggered automatically in-app or from failed card buttons) to restart the download, switch manga/manhwa providers (`WeebCentral`, `Mgeko`, `MangaPill`, `MangaDex`, `Atsu`) via `POST /api/manga-downloads/switch-source`, or jump to the anime episode to pick another server/quality.
- **Android 13+ Notification Permission &amp; Manifest Updates** — Added `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `POST_NOTIFICATIONS`, and `WAKE_LOCK` permissions, runtime prompt via `PsiAndroid.ensureNotificationPermission()`, and notification tap intent routing in `MainActivity`.

---

## Patch Notes — v2.1.3

- **Reverted Anime FDM Download Queue** — Removed the fixed 3-episode pool cap, shared per-host semaphores, 15s cooldown freezes, MP4 multi-range chunking, and `/api/downloads/resume` so new downloads start immediately without waiting on previous ones. Restored the cached-pool architecture with `12`-way bounded HLS segment concurrency and direct `64 KB` buffered MP4 streaming to disk.
- **Faster Manga &amp; Manhwa Downloads** — Raised concurrency (`4` chapters × `12` pages, `28` global threads at normal priority), replaced per-page `Files.isRegularFile()` stat calls with a single directory scan per chapter, cached SD card `ATOMIC_MOVE` support checks, decoupled `index.json` writes onto a dedicated lock with atomic rename, stripped unused `pageFiles` arrays from status polling, cached storage stats for `3s`, reused in-memory `HttpSupport` image cache entries, shortened retry backoffs, raised connect timeout cap (`3.5s` → `5s`), and aligned `http.maxConnections` to `48`.
- **Novel Reader Immersive Fix** — Fixed the floating bottom activity bar appearing over the imported/online novel reader by boosting `novel-immersive` CSS hide selector specificity over `.mobile-bottom-nav.phi-nav-3` and closing open explore/collection overlays when entering reading mode.

---

## Patch Notes — v2.1.2

- Fixed manhwa strip panel cutting / splitting:
  - Added `Content-Length` integrity checks, up to 3 retries, `_r=` cache bypass, and raised image buffer limit (`1.5 MB` → `6 MB`) in `HttpSupport.java` so truncated images are never cached.
  - Added `flex-shrink: 0` on `.reader-page-slot` and switched `.is-loaded` slots to `display: block; height: auto; overflow: visible;` in `phi-discovery.css`.
  - Disabled no-op full-height `filter:` layer on `.reader-canvas` (`styles.css`, `app.js`) and `setOffscreenPreRaster(false)` (`MainActivity.java`) to eliminate Android 13 WebView GPU tile-memory clipping.
  - Stopped forcing `loading="eager"` on all 200+ pages during `restorePending` and added 2 automatic silent retries on transient CDN image errors.
  - Deprioritized **Atsu** to last and made **WeebCentral** the default comic provider (`WeebCentral → Mgeko → MangaPill → MangaDex → Atsu`), auto-routing **Read Chapter 1 / Read** on Atsu-indexed titles to clean non-sliced servers with automatic fallback.

---

## Promo Video — v2.1.1 Christmas Update

<p align="center">
  <video src="https://raw.githubusercontent.com/not-using-namespace/Phi/main/release_images/Phi_promo.mp4" controls width="720"></video>
</p>

<p align="center">
  <a href="./release_images/Phi_promo.mp4">Watch or download <code>Phi_promo.mp4</code></a>
</p>

---

## What's New in v2.1.1 — Christmas Update

- **Native Media3 ExoPlayer &amp; External Player Handoff** — Smooth, smear-free `1080p` anime playback on Snapdragon/Qualcomm devices via a built-in native **Media3 `1.4.1` ExoPlayer** activity with a custom `MediaCodecSelector` (falls back cleanly to `c2.android.avc.decoder` at `24 fps`, `0` dropped frames), plus a one-tap **External Player** picker supporting **VLC**, **mpv**, **MX Player**, and the Android app chooser for both live streams and downloaded episodes.
- **Light Novels Module &amp; Local `.epub` / `.txt` Importer** — Browse **Discovery**, **Royal Road**, **Baka-Tsuki**, **RanobeDB**, and **Syosetu JP**, read inside a distraction-free OLED text reader with device Text-to-Speech, save chapters offline, and import your own local `.epub` or `.txt` files (up to 60 MB) with automatic **cover extraction**, **NCX / EPUB3 chapter titles**, and **inline chapter artwork**.
- **Radial Explore Wheel &amp; Clubbed Library/Offline Menu** — Compact 3-slot bottom nav bar with the new centered 4-quadrant **Explore** wheel (`Novel`, `Manhwa`, `Anime`, `Manga`) using custom SVG icons, plus **Library** and **Offline** grouped cleanly under one button.
- **Offline Continue &amp; Resume Everywhere** — Downloaded **Anime**, **Manhwa**, **Manga**, and **Light Novels / Imported EPUBs** now track reading/watching progress, display progress bars and `Continue` pills, and resume from the exact timestamp, chapter, or scroll position — both online and on the offline home screen.
- **Bulk &amp; Parallel FDM-Style Anime Downloads** — New **Bulk** episode download tab with server-checked quality &amp; sub availability, concurrent multi-episode downloads, parallel HTTP `Range` chunking for MP4s, per-host rate-limit throttling with `HTTP 429`/`503` backoff, live speed/ETA display, and one-tap **Resume** for failed downloads.
- **Cleaner Anime Server, Quality &amp; Subtitle Handling** — Never defaults to `auto` (explicit separate **Auto (Adaptive)** toggle), lists all server versions including unlabeled (`Standard`) streams, color-codes *Soft Sub* / *Hard Sub* per server card, fixes duplicate stacked subtitles, and preserves separate HLS audio tracks in both live and offline playback.

### Technical Fixes (v2.1.1)
- Fixed `NativePlayerActivity` startup stall on streams with 14+ external subtitle tracks by attaching only the active subtitle track inside `MergingMediaSource` (all languages remain selectable in the `CC` dialog).
- Fixed HLS proxy MIME detection by passing explicit stream `format` into `NativePlayerActivity` (`MimeTypes.APPLICATION_M3U8`).
- Fixed Android `onShowFileChooser()` MIME filters in `MainActivity.java` to allow selecting `.epub` files (`application/epub+zip`, `application/zip`, `application/octet-stream`).
- Fixed `openOfflineComicSeries()` omitting `resumePosition` (`readerMode`, `pageIndex`, `scrollY`, `scrollRatio`) when opening downloaded manhwa/manga chapters.
- Fixed `novel-reader` missing from `buildCurrentProgressPayload()` and throttled scroll progress persistence.
- Fixed RanobeDB external link path (`/search?q=` → `/series?q=`).
- Fixed `MiniHttpServer` request body cap (`20 MB` → `60 MB`) and added `GET /api/novel/asset` with path-traversal protection for extracted EPUB covers and illustrations.
- Updated `build-apk.ps1` and `.github/workflows/release-apk.yml` to fetch Media3 `1.4.1`, compile with `-cp android/libs/*`, support multi-dex (`classes*.dex`), and keep strict API 26 verification on app classes.

---

## Screenshots (v2.1.0)

<table>
  <tr>
    <td align="center"><strong>Home &amp; Spotlight (Anime)</strong></td>
    <td align="center"><strong>Spotlight Carousel (Manhwa)</strong></td>
    <td align="center"><strong>Anime Watch Room (Controls)</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="./release_images/1.jpeg" alt="Phi Home and Anime Spotlight" width="230" /></td>
    <td align="center"><img src="./release_images/2.jpeg" alt="Phi Manhwa Spotlight Carousel" width="230" /></td>
    <td align="center"><img src="./release_images/6.jpeg" alt="Phi Anime Watch Room Controls" width="230" /></td>
  </tr>
  <tr>
    <td align="center"><strong>Anime Watch Room (Clean View)</strong></td>
    <td align="center"><strong>Episode Download Options</strong></td>
    <td align="center"><strong>Redesigned Library</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="./release_images/9.jpeg" alt="Phi Anime Watch Room Playback" width="230" /></td>
    <td align="center"><img src="./release_images/8.jpeg" alt="Phi Episode Download Options Dialog" width="230" /></td>
    <td align="center"><img src="./release_images/5.jpeg" alt="Phi Redesigned Library View" width="230" /></td>
  </tr>
  <tr>
    <td align="center"><strong>Offline Downloads &amp; Storage</strong></td>
    <td align="center"><strong>Manhwa &amp; Recommendations</strong></td>
    <td align="center"><strong>Anime &amp; Recommendations</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="./release_images/7.jpeg" alt="Phi Offline Downloads and Storage" width="230" /></td>
    <td align="center"><img src="./release_images/3.jpeg" alt="Phi Manhwa Catalog and Recommendations" width="230" /></td>
    <td align="center"><img src="./release_images/4.jpeg" alt="Phi Anime Catalog and Recommendations" width="230" /></td>
  </tr>
</table>

<details>
  <summary>More Screenshots</summary>
  <br />
  <table>
    <tr>
      <td align="center"><strong>Manga Catalog Grid</strong></td>
    </tr>
    <tr>
      <td align="center"><img src="./release_images/10.jpeg" alt="Phi Manga Catalog Grid" width="230" /></td>
    </tr>
  </table>
</details>

---

## What's New in v2.1.0 (UI Redesign &amp; New Features)

Phi v2.1.0 is a **ground-up visual redesign** focused on making watching anime, reading comics, and managing your library feel simpler, cleaner, and faster on phones:

- **Brand-New Home &amp; 10-Title Spotlight Carousel** — The top of the home screen now lets you swipe through 10 featured anime, manhwa, and manga picks. Tapping anywhere on a spotlight card opens its details, and the main button smartly says *Watch Episode 1*, *Read Chapter 1*, or *Continue Watching / Reading* based on your history.
- **Redesigned OLED Anime Player** — A sleek black video player with clean, easy-to-tap overlay controls (back, settings, `-10s`, smooth play/pause, `+10s`, timeline scrubber, and fullscreen). Everything you need sits right beneath the video: *Previous / Next episode*, quick action buttons (*Restart, Save, Download, Theater*), an easy grouped menu for *Audio, Soft/Hard Sub, Server (`α`, `β`, `γ`…), Quality, and Subtitles*, and a vertically stacked episode list.
- **Choose Subtitle Type &amp; Quality When Downloading** — When saving an anime episode offline, a clean popup now asks whether you want *Soft Sub* (selectable text) or *Hard Sub* (burned into the video), along with which quality and server to download.
- **Seasons &amp; Adaptations Cards** — Anime pages now show horizontal scrollable cards for every related season (with cover art and season labels) and a separate *Adaptation* row linking to matching manga, manhwa, or light novels.
- **Smart Recommendations** — Personalized *Recommended for you* rows appear across Anime, Manhwa, and Manga based on what you actually watch and read, with quick options to refresh, scroll, or dismiss titles you aren't interested in.
- **New Library &amp; Sync Hub** — Tracked titles are now displayed in spacious dark cards with swipeable filter pills (*All, In progress, Plan to, Completed, On hold, Dropped*), a clear progress bar, a quick status dropdown, and one-tap `+1 Ep`, `+1 Ch`, *Start*, or *Rewatch* buttons. A dedicated **Sync &amp; backup** page groups *AniList*, *MyAnimeList*, *Google Drive*, *Export / Import JSON*, and a safe *Clear history* button (asks to confirm first).
- **Redesigned Offline &amp; Storage Screen** — Downloaded *Anime* and *Manhwa and manga* now feature large cover cards with one-tap crimson Play and Book buttons, inline *Delete* actions, expandable chapter lists, and a clean *Storage* card showing free space on Internal Storage and SD card plus a *Download on Wi-Fi only* toggle.
- **Polished Offline Mode** — When your phone loses internet, Phi shows a friendly animated offline screen and still surfaces your downloaded anime, manhwa, and manga right on the home screen so you can keep watching or reading without interruption.
- **Smoother Comic Reading** — Switch comic sources directly from the floating reader bar, see a subtle flashing Phi placeholder while slow pages load instead of blank gaps or stacked images, enjoy automatic preloading of upcoming pages, jump straight to your current chapter inside the chapter picker, and turn manga pages naturally by tapping the right side for next and left side for previous.
- **Refreshed Navigation &amp; Cleaner Look** — Rounded pill top bar featuring the circled `φ` symbol with a subtle fading grid and soft outer glow, cleaner splash screen without extra text, consistent card artwork placeholders, and **24 color themes** with *System / Light / Dark* modes.

---

## Bug Fixes &amp; Technical Improvements (v2.1.0)

- **Android MediaCodec H.264 Corruption &amp; Smearing (`c2.qti.avc.decoder`)**:
  - Identified via `adb logcat` (`QC2Comp: Queued/Done: Skip logging corrupted work`, `MediaCodec discarded an unknown buffer`) on `1920×1080` H.264 encodes on Qualcomm `SM4350` devices.
  - Updated `HttpSupport.handleProxyAsset()` to send `Accept-Encoding: identity`, atomically buffer non-ranged media segments (`≤ 10 MB`) with `Content-Length` integrity checks and 1 retry on truncated reads, and updated `MiniHttpServer.sendStream()` to avoid flushing partial payloads on byte-count mismatch.
  - Hardened `hls.js` pipeline in `public/app.js`: attached media before `loadSource()` via `MEDIA_ATTACHED`, enabled `enableWorker: true`, passed `startPosition` directly instead of double-seeking inside `onloadedmetadata`/`oncanplay`, merged the overwritten `video.onplaying` handler, raised `maxBufferHole` (`0.5`), `nudgeOffset` (`0.1`), `nudgeMaxRetry` (`5`), and `maxAudioFramesDrift` (`2`), deferred `video.play()` until `>= 2` fragments or `>= 2.5s` buffered, and locked `autoStartLoad: false` until `MANIFEST_PARSED` caps `auto`/`best` streams (including `"auto (1080p)"` regex handling) to `720p` via `startLevel`/`currentLevel`/`nextLevel`/`autoLevelCapping` (keeping explicit `1080p` selectable).
- **Subtitle State &amp; Rendering**:
  - Added `clearVideoSubtitles()` to flush disabled `TextTrack` cues and remove stale `<track>` elements across server/quality switches.
  - Enforced mutual exclusion between soft-sub and hard-sub streams (`hasSoftSub` / `hasHardSub` flags in `AniCliEngine.java`) and dynamically adjusted `VTTCue.line` based on HUD visibility and fullscreen state while flattening redundant hard line breaks on non-dialogue cues.
- **Fullscreen, Layout &amp; Scroll Stability**:
  - Implemented `PsiAndroid.setFullscreenMode(boolean)` in `MainActivity.java` paired with high-specificity `body.is-pw-fullscreen` viewport rules (`100vw × 100dvh`, safe-area insets) and back-button fullscreen exit handling in `window.__psiHandleBack`.
  - Fixed `flex-shrink` collapse on `.pw-detail-panel` / `.pw-scroll-pane` and converted mobile `.pw-detail-panel` to `display: block` with `overscroll-behavior-x: contain` to restore vertical scrolling and horizontal `.phi-season-rail` swiping.
  - Removed fixed `157.5px` height override on `.grid-catalog > .cw-anime-wrap.cw-comic-wrap .cw-anime-thumb` to eliminate uneven vertical card enlargement in Library grids.
- **Season &amp; Adaptation Graph Resolution**:
  - Updated `AniListClient.detail()` to traverse full `PREQUEL`/`SEQUEL` relation chains (up to 8 cached hops via `relhop|<id>`), filter `NOT_YET_RELEASED`/`CANCELLED` entries, sort chronologically into `animeSeasons`, and split non-anime entries into `adaptations`.
- **Offline API &amp; Reader Networking**:
  - Fixed offline comic library fetch endpoint mismatch (`/api/downloads/comics` → `/api/manga-downloads`) in `mountOfflineDownloadedMedia()`.
  - Added explicit provider switching (`preferSource` / `preferOffline=0`) and `fetchComicPagesFromSource()` in `AniCliWebServer.java` with API 26-compatible string checks (`trim().isEmpty()`).
  - Replaced stacked loading images with fixed-height `.reader-page-slot` placeholders and added `IntersectionObserver`-driven lookahead preloading (`900px` root margin) plus tap-to-retry on failed pages.
  - Fixed manga paged tap/key direction (`ArrowRight`/right-side tap → `+1`, `ArrowLeft`/left-side tap → `-1`) and auto-centered the active chapter in `openReaderChaptersModal()`.
- **Core Stack &amp; Android 12+ Performance**:
  - Added `MgekoClient.java` and `RecommendationEngine.java`, adaptive lite-mode rendering guards (`html[data-perf-mode="lite"]`), and eliminated recursive `150ms` player loading counter redraws in favor of static CSS spinner states.

---

## Download Android App

1. Download the latest `Phi.apk` from [**GitHub Releases**](https://github.com/not-using-namespace/Phi/releases/latest) *(Android 8.0+ / API 26+)*.
2. Open the APK on your device and allow **Install unknown apps** if prompted.
3. If Google Play Protect shows **Scan app**, tap *Scan app* — this is normal for sideloaded APKs outside Google Play (and because Phi requests `REQUEST_INSTALL_PACKAGES` for in-app OTA updates).
4. Launch **Phi** — the embedded local server starts automatically inside the app.

> Once installed, future releases can be downloaded and installed directly inside the app via **Settings → App Updates**.

---

## Running on Desktop

**Requirements:** Java 17 or newer (`javac` &amp; `java`).

```powershell
# Windows
.\start.ps1
# or double-click start.bat
```

Manual compile &amp; run:

```bash
javac -encoding UTF-8 --release 17 -d out src/*.java
java -cp out AniCliWebServer 4862
```

Then open [http://127.0.0.1:4862](http://127.0.0.1:4862) in your browser.

---

## Building &amp; Deploying the Android APK

Build a signed APK (`dist/Phi.apk`) using JDK 17+ and Android SDK build-tools (`aapt2`, `d8`, `zipalign`, `apksigner`):

```powershell
powershell -ExecutionPolicy Bypass -File .\build-apk.ps1
```

Rebuild and install directly to a USB-connected device (or add `-SkipBuild` to reinstall the existing APK):

```powershell
powershell -ExecutionPolicy Bypass -File .\deploy-android.ps1
```

### Automated GitHub Releases

Pushing a version tag (e.g. `v2.1.0`) or running **Actions → Release Android APK** triggers [`.github/workflows/release-apk.yml`](./.github/workflows/release-apk.yml), which builds and signs `Phi.apk` using repository secret `PSI_KEYSTORE_B64`, verifies API 26 compatibility, generates `version.json` with its SHA-256 checksum, and publishes both assets to GitHub Releases.

---

## Project Structure

```text
Phi/
├── src/                                   # Pure-Java HTTP server, media/comic/recommendation clients, download & network managers
├── public/                                # Responsive HTML/CSS/JS frontend, 24 themes, SVGs, logo assets, hls.min.js
├── android/
│   ├── AndroidManifest.xml                # Permissions, launcher activity & UpdateFileProvider registration
│   ├── res/                               # Adaptive app icon, splash & network security config
│   └── src/app/psi/reader/
│       ├── MainActivity.java              # WebView host, embedded server boot, fullscreen, storage & OTA updater bridges
│       └── UpdateFileProvider.java        # Pure-SDK read-only ContentProvider for in-app APK installs
├── .github/workflows/release-apk.yml      # Automated CI APK build, signing & GitHub Release publisher
├── release_images/                        # App screenshots featured in this README
├── build-apk.ps1                          # Local Android APK build & signing script
├── deploy-android.ps1                     # Rebuild & reinstall helper for USB-connected Android devices
├── start.bat                              # Desktop launcher (Batch)
└── start.ps1                              # Desktop launcher (PowerShell)
```
