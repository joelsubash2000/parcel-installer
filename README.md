<div align="center">

<img src="docs/images/logo.jpg" alt="Parcel Logo" width="128" />

# Parcel

**A clean, modern `.apk`, `.apks`, `.xapk`, and `.apkm` installer crafted with Material 3 Expressive.**

[![Release](https://img.shields.io/github/v/release/joelsubash2000/parcel-installer?style=flat-square&color=5D3FD3&label=release)](https://github.com/joelsubash2000/parcel-installer/releases/latest)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-1F6E61?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Material 3 Expressive](https://img.shields.io/badge/UI-Material%203%20Expressive-6750A4?style=flat-square&logo=materialdesign&logoColor=white)](https://m3.material.io)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)](LICENSE)

[**Download Latest APK**](https://github.com/joelsubash2000/parcel-installer/releases/latest) · [**Features**](#-features) · [**Screenshots**](#-screenshots) · [**Build from Source**](#-building-from-source)

</div>

---

## 💡 About — Why Parcel?

Android's built-in package installer only opens single `.apk` files — it **cannot install split app bundles** like `.apks`, `.xapk`, or `.apkm`. Many sideloaded installers fill the gap with clunky legacy UIs, ads, unnecessary permissions, or blind "install everything" behavior that wastes storage.

**Parcel** solves that cleanly:

- **One app for every package format** — standalone `.apk` and modern split bundles (`.apks`, `.xapk`, `.apkm`, `.zip`) install atomically via Android's official `PackageInstaller` Session API.
- **No wasted storage or broken splits** — automatically detects your phone's CPU ABI, screen density, and language to recommend only the splits your device actually needs, while still letting you override any module manually.
- **Inspect before you install** — see app version changes (`Fresh Install` / `Update` / `Reinstall` / `Downgrade`), SDK targets, sensitive permissions, and the SHA-256 signing certificate *before* tapping Install.
- **Zero ads, zero trackers, no root required** — completely offline local processing with Zip Slip path traversal protection built in.
- **Genuine Material 3 Expressive design** — spring motion physics, dynamic wallpaper colors, floating toolbar navigation, split buttons, wavy progress indicators, and segmented cards.

---

## 📸 Screenshots

| Home | Inspect & Splits | Progress | Settings |
| :---: | :---: | :---: | :---: |
| <img src="docs/images/screenshot-home.jpg" alt="Parcel Home Screen" width="210" /> | <img src="docs/images/screenshot-inspect.jpg" alt="Parcel Package Inspector" width="210" /> | <img src="docs/images/screenshot-progress.jpg" alt="Parcel Install Progress" width="210" /> | <img src="docs/images/screenshot-settings.jpg" alt="Parcel Settings" width="210" /> |

> *Note: Screenshots above are Material 3 Expressive UI previews depicting the implemented Compose screens.*

---

## ✨ Features

### Installation Engine
- **Atomic Split Bundle Installs** — Streams single APKs or multi-split bundles through Android's `PackageInstaller.Session` API with real byte-level progress and `fsync`.
- **Smart Split Matching** — Categorizes `Base`, `CPU / ABI`, `Density`, `Language`, and `Feature` splits and auto-selects compatible modules for your device.
- **Manual Split Override** — Filter modules with expressive `ToggleButton` chips, choose *Recommended*, *All*, or *Base APK only*, and toggle individual splits on/off.
- **Open From Anywhere** — Registers `ACTION_VIEW` and `ACTION_SEND` intent filters for `.apk`, `.apks`, `.xapk`, and `.apkm` files so you can open packages directly from file managers or browsers.
- **Readable Error Diagnostics** — Translates Android `PackageInstaller` failure codes into clear explanations and troubleshooting steps, with one-tap retry.

### Safety & Transparency
- **Zip Slip Protection** — Validates canonical extraction paths when unpacking `.apks`, `.xapk`, `.apkm`, and `.zip` archives.
- **Signature Verification & Mismatch Alert** — Computes SHA-256 certificate fingerprints (tap to copy) and warns if an update is signed with a different key than the currently installed app.
- **Version Diffing** — Compares archive `versionCode` against the installed app to label `Fresh Install`, `Update`, `Reinstall`, or `Downgrade`.
- **Permission Breakdown** — Expandable requested permissions viewer highlighting sensitive permissions (camera, location, SMS, storage, etc.).
- **Automatic Cache Cleanup** — Optionally deletes staged extracted APKs immediately after installation completes, plus a live cache size readout in Settings.

### Material 3 Expressive UI
- `MaterialExpressiveTheme` with `MotionScheme.expressive()` spring physics
- Android 12+ **Dynamic Color** (Material You) + custom violet/mint/peach fallback palette
- `System` / `Light` / `Dark` theme mode switcher using a connected M3E `ButtonGroup`
- `LargeFlexibleTopAppBar` & floating `HorizontalFloatingToolbar` with adjacent 56dp FAB
- `SplitButtonLayout` for one-tap **Install / Update** plus quick overflow actions
- `ContainedLoadingIndicator`, `CircularWavyProgressIndicator`, and `LinearWavyProgressIndicator` (toggleable in Settings)
- `MaterialShapes` (`Cookie9Sided`, `SoftBurst`, `Clover4Leaf`, `Sunny`) & segmented stacked cards
- Edge-to-edge layout with adaptive launcher icon + Android 13+ themed monochrome icon

---

## 📦 Supported Formats

| Format | Description | Supported |
| :--- | :--- | :---: |
| `.apk` | Standard standalone Android package | ✅ |
| `.apks` | Split APK archive (e.g., SAI / bundletool output) | ✅ |
| `.xapk` | Split APK bundle with optional `manifest.json` metadata | ✅ |
| `.apkm` | Split APK bundle archive | ✅ |
| `.zip` | Any ZIP archive containing nested `.apk` files | ✅ |

---

## 📲 Installation

1. Download the latest `Parcel-v1.0.0.apk` from [**Releases**](https://github.com/joelsubash2000/parcel-installer/releases/latest).
2. Tap the downloaded APK in your file manager and allow **Install unknown apps** when prompted.
3. Open **Parcel**, grant **Install unknown apps** when prompted, and pick any `.apk` or split bundle.

Or install via ADB:

```bash
adb install -r Parcel-v1.0.0.apk
```

---

## 🔒 Permissions

Parcel requests only what is required to inspect and install local packages:

| Permission | Why it is needed |
| :--- | :--- |
| `REQUEST_INSTALL_PACKAGES` | Launches Android's `PackageInstaller` session to install your selected APKs and split bundles. |
| `QUERY_ALL_PACKAGES` | Checks the currently installed version and signing certificate of the app you are inspecting so Parcel can warn about conflicts, downgrades, or signature mismatches. |

Parcel requests **no** `INTERNET` permission — all parsing, inspection, history, and installation happen 100% locally on your device.

---

## 🛠️ Tech Stack

| Component | Version |
| :--- | :--- |
| Language | Kotlin `2.1.20` |
| UI Toolkit | Jetpack Compose (`1.11.0-beta02`) |
| Design System | Compose Material 3 Expressive (`1.5.0-alpha18`) |
| Android Gradle Plugin | `8.9.1` (Gradle `8.11.1`) |
| SDK Levels | `minSdk 26` · `compileSdk 36` · `targetSdk 36` |
| Async & State | Kotlin Coroutines + `StateFlow` / `SharedFlow` |
| Testing | JUnit 4 (JVM unit tests) |

> **Note:** `androidx.compose.material3:material3` is pinned to `1.5.0-alpha18` so full Material 3 Expressive APIs build cleanly with `compileSdk = 36` (stable `1.5.0` requires `compileSdk = 37.1`).

---

## 🏗️ Building from Source

```bash
git clone https://github.com/joelsubash2000/parcel-installer.git
cd parcel-installer

# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

The built APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

### Project Structure

```text
app/src/main/kotlin/dev/parcel/installer/
├── MainActivity.kt                  # Edge-to-edge host, intent filters, SAF pickers, floating toolbar
├── MainViewModel.kt                 # State machine for parsing, split selection, installs & history
├── data/
│   ├── ApkInstaller.kt              # PackageInstaller session streaming & error mapping
│   ├── InstallResultReceiver.kt     # BroadcastReceiver bridging session callbacks
│   ├── PackageParser.kt             # APK & APKS/XAPK/APKM parser + SHA-256 cert reader
│   ├── SplitClassifier.kt           # Pure JVM ABI/density/language split matcher
│   ├── VersionComparator.kt         # Fresh Install / Update / Reinstall / Downgrade detector
│   ├── HistoryStore.kt              # Local JSON install history
│   ├── SettingsStore.kt             # SharedPreferences persistence
│   └── Models.kt                    # Domain & UI state models
├── ui/
│   ├── theme/Theme.kt               # MaterialExpressiveTheme + MotionScheme.expressive()
│   ├── components/                  # Segmented cards, badges, MaterialShapes icon backdrops
│   └── screens/                     # Home, Review/Splits, Progress/Result, History, Settings
└── util/
    ├── ByteFormatter.kt             # Human-readable size formatting
    └── ZipSafety.kt                 # Zip Slip path traversal guard
```

---

## 🤝 Contributing

Issues and pull requests are welcome! If you run into a bundle format quirk or want to improve compatibility matching, feel free to open an issue with sample metadata (package name/structure only).

## 📄 License

Released under the [MIT License](LICENSE).
