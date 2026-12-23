<div align="center">
  <img src="./public/logo-nav.png" alt="Phi Logo" width="88" height="88" />
  <h1>Phi (φ)</h1>
  <p><strong>A fast, unified Anime, Manhwa, Manga &amp; Manhua streaming and reading app for Android and Web.</strong></p>

  <p>
    <a href="https://github.com/not-using-namespace/Phi/releases/latest">
      <img src="https://img.shields.io/badge/Download-Latest%20APK-e53935?style=for-the-badge&logo=android&logoColor=white" alt="Download Latest APK" />
    </a>
    <img src="https://img.shields.io/badge/Java-17%2B-orange?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 17+" />
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3ddc84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  </p>
</div>

---

## Screenshots

<table>
  <tr>
    <td align="center"><strong>Home &amp; Spotlight</strong></td>
    <td align="center"><strong>Series Details</strong></td>
    <td align="center"><strong>Settings &amp; Themes</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="./release_images/1.jpeg" alt="Phi Home Screen" width="230" /></td>
    <td align="center"><img src="./release_images/3.jpeg" alt="Phi Manga Detail Screen" width="230" /></td>
    <td align="center"><img src="./release_images/4.jpeg" alt="Phi Settings and Theme Picker" width="230" /></td>
  </tr>
  <tr>
    <td align="center"><strong>Offline Downloads &amp; Storage</strong></td>
    <td align="center"><strong>Loading Screen</strong></td>
    <td align="center"><strong>Continue &amp; Bookmarks</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="./release_images/6.jpeg" alt="Phi Offline Downloads and Storage" width="230" /></td>
    <td align="center"><img src="./release_images/5.jpeg" alt="Phi Loading Screen" width="230" /></td>
    <td align="center"><img src="./release_images/8.jpeg" alt="Phi Library Continue and Bookmarks" width="230" /></td>
  </tr>
</table>

<details>
  <summary>More Library Screenshots</summary>
  <br />
  <table>
    <tr>
      <td align="center"><strong>Mixed Media Bookmarks</strong></td>
      <td align="center"><strong>Saved Comics Grid</strong></td>
    </tr>
    <tr>
      <td align="center"><img src="./release_images/7.jpeg" alt="Phi Library Mixed Bookmarks" width="230" /></td>
      <td align="center"><img src="./release_images/2.jpeg" alt="Phi Saved Bookmarks Grid" width="230" /></td>
    </tr>
  </table>
</details>

---

## What's New &amp; Features

- **Anime Streaming &amp; Offline Downloads** — Adaptive HLS playback (`hls.js`), Subtitled &amp; Dubbed switching, quality/mirror selector, +85s intro skip, Theater mode, and local episode downloads.
- **Multi-Source Comic Reader** — Browse and read Manhwa, Manga &amp; Manhua across multiple sources (`Atsu`, `MangaDex`, `WeebCentral`, `MangaPill`) with long-strip webtoon mode, paged (`LTR` / `RTL`) mode, scanlation group filtering, accurate single-source chapter counts, auto-scroll, and reader appearance controls (width, gap, dim, greyscale).
- **Fullscreen Reader Experience** — Distraction-free reading with hidden navigation bars, double-tap HUD toggle with quick-hint pill, and pinch-to-zoom enabled strictly inside the comic reader.
- **Concurrent Downloads &amp; Storage Control** — Parallel multi-chapter/page downloads with resume support, immediate deleting feedback and *Downloaded* completion badges, Internal Storage &amp; removable SD Card selection, and Wi-Fi-only download queue.
- **Redesigned Mobile UI &amp; 24 Themes** — Floating pill topbar, compact expandable mobile search, animated expanding bottom navigation pill, elevated chapter sheets, and **24 color themes** (*Yotsuba, Tokyo Night, Monochrome, Lavender, Midnight Dusk, Nord, Strawberry Daiquiri, Tako, Teal &amp; Turquoise, Tidal Wave, Yin &amp; Yang, Monokai*, and more) with **System / Light / Dark** modes and a *Fluid Smooth Animations* toggle.
- **Library, Schedule &amp; Trackers** — *Continue Watching &amp; Reading* history with non-overlapping bottom progress bars, bookmarks with one-click removal, upcoming episode schedule, and tracker integration (AniList, MyAnimeList, Google backup).
- **In-App OTA Updates (Android)** — Quiet daily update check plus manual **Settings → App Updates** downloader backed by GitHub Releases (`version.json`), strict HTTPS/host allowlisting, and SHA-256 verification before launching Android's installer.
- **Network Diagnostics (FortiGuard)** — Built-in connectivity diagnostics and Android Keystore-backed secret storage.
- **Zero-Dependency Backend** — Pure Java 17 embedded HTTP server shared between Desktop and Android (`API 26+`), requiring no Node.js or Python runtime.

---

## Download Android App

1. Download the latest `Phi.apk` from [**GitHub Releases**](https://github.com/not-using-namespace/Phi/releases/latest) *(Android 8.0+ / API 26+)*.
2. Open the APK on your device and allow **Install unknown apps** if prompted.
3. Launch **Phi** — the embedded local server starts automatically inside the app.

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

Pushing a version tag (e.g. `v1.0.1`) or running **Actions → Release Android APK** triggers [`.github/workflows/release-apk.yml`](./.github/workflows/release-apk.yml), which builds and signs `Phi.apk` using repository secret `PSI_KEYSTORE_B64`, verifies API 26 compatibility, generates `version.json` with its SHA-256 checksum, and publishes both assets to GitHub Releases.

---

## Project Structure

```text
Phi/
├── src/                                   # Pure-Java HTTP server, media/comic clients, download & network managers
├── public/                                # Responsive HTML/CSS/JS frontend, 24 themes, transparent brand assets, hls.min.js
├── android/
│   ├── AndroidManifest.xml                # Permissions, launcher activity & UpdateFileProvider registration
│   ├── res/                               # Adaptive app icon, splash & network security config
│   └── src/app/psi/reader/
│       ├── MainActivity.java              # WebView host, embedded server boot, storage & OTA updater bridges
│       └── UpdateFileProvider.java        # Pure-SDK read-only ContentProvider for in-app APK installs
├── .github/workflows/release-apk.yml      # Automated CI APK build, signing & GitHub Release publisher
├── release_images/                        # App screenshots featured in this README
├── build-apk.ps1                          # Local Android APK build & signing script
├── deploy-android.ps1                     # Rebuild & reinstall helper for USB-connected Android devices
├── start.ps1                              # Desktop launcher (PowerShell)
└── start.bat                              # Desktop launcher (Batch)
```
