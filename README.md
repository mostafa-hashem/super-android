<div align="center">

# Super Android

### *Care for your Android*

An honest, **100% offline-first** Android storage cleaner, app manager, disk analyzer, and system health utility — built with Jetpack Compose, an adaptive **AGSL Liquid Glass** rendering engine, trash-first safety invariants, and progressive privileges (**Standard → Shizuku → Root**).

<p>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
  <img alt="Android API" src="https://img.shields.io/badge/Android-8.0%E2%80%9316_(API_26%E2%80%9336)-3DDC84?style=flat-square&logo=android&logoColor=white" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack_Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" />
  <img alt="Offline First" src="https://img.shields.io/badge/Network-Zero_Telemetry_%2F_Offline-0EA5E9?style=flat-square" />
  <img alt="16KB Page Aligned" src="https://img.shields.io/badge/ELF-16KB_Page_Aligned-10B981?style=flat-square" />
  <img alt="Localization" src="https://img.shields.io/badge/i18n-English_%2B_Arabic_RTL-8B5CF6?style=flat-square" />
</p>

</div>

---

## Core Philosophy

Most Android "cleaner" apps rely on scare tactics, ads, and placebo buttons. **Super Android** is engineered around non-negotiable guarantees:

- **Zero Snake Oil:** No fake "RAM boosters," no placebo task killers, no fake "CPU coolers," and no fabricated junk sizes. Every byte and metric comes from real filesystem traversal or official Android APIs (`StatFs`, `StorageStatsManager`, `ActivityManager.MemoryInfo`, `BatteryManager`, `MediaStore`, `UsageStatsManager`).
- **100% Offline-First & Zero Telemetry:** No ads, no analytics SDKs, no cloud uploads, no accounts. The default **`foss`** build flavor explicitly strips `INTERNET` and `ACCESS_NETWORK_STATE` permissions at manifest-merge time.
- **Trash-First Destructive Safety:** Deletions default to a reversible **30-day Quarantine Vault** with pre-flight free-space checks (`required * 1.15`), SHA-256 copy verification, rollback on I/O failure, and conflict-safe restoration (`Ask` / `Keep both` / `Skip`). Permanent deletion requires an explicit Settings toggle and displays a coral warning inside the confirmation bar.
- **Preview Before You Delete:** Inspect images (Coil 3), real video frame thumbnails (`ThumbnailUtils` / `MediaMetadataRetriever`), audio, documents, and folders **in-app** before selecting or deleting — or jump straight to your **Gallery / default viewer** or **File Manager** via `FileProvider`.
- **No Root Required:** Works out of the box in **Standard** mode on Android 8.0 through Android 16. Optional **Shizuku** and opt-in **Root** unlock deeper capabilities while enforcing the exact same safety denylists.

---

## The 4 Flagship Modes

### 1. Smart Clean *(Default Landing)*
*Cosmic Violet → Neon Magenta*
- Interactive **3D Liquid Glass Orb** and 3 live telemetry rings (**Storage**, informational **Memory** with no fake boost CTA, and **Battery / Thermal**).
- **Orbital Dual-Ring Scanner** with live tabular byte odometer, throttled LTR-isolated path ticker, staggered stage checklist cards, and instant cancellation (no bouncing linear progress bars).
- **5 Real Scan Stages:**
  1. **System & App Caches** — Logs, `.tmp`/`.temp`, tombstones, thumbnails, and bottom-up empty folder pruning (respecting `.nomedia`).
  2. **Orphaned Corpses** — Cross-checks leftover directories against installed packages across **all** accessible user, Work Profile, and Dual/Clone App profiles so active work/cloned apps are never flagged.
  3. **Social & Messenger Cleaner** — Separates regenerable caches from opt-in sent media/voice notes across WhatsApp, WhatsApp Business, Telegram, Signal, Instagram, TikTok, Discord, Messenger, Snapchat, and Viber. **Active encrypted chat databases and key files are hard-blocked.**
  4. **Obsolete APKs & Forgotten Large Files** — Compares APK `packageName` and `versionCode` against installed apps (`Installed`, `Older`, `Newer/Backup`, `Uninstalled`, `Corrupted`). All APKs and large old files remain **opt-in**.
  5. **Exact Duplicates & Extracted Archives** — 3-stage pipeline (exact size grouping → 64 KB head+tail SHA-256 → full streaming SHA-256). **Strict keep-one invariant:** users can never select every copy in a duplicate group.
- **Quarantine Vault:** Browse quarantined items with thumbnails, remaining retention days, in-app preview, **Restore** (with conflict handling), **Delete Now**, and **Empty Vault**. Automated 30-day pruning runs via `WorkManager`.

### 2. Apps
*Royal Indigo → Electric Orchid*
- Instant search, **8 filter pills** (`All`, `User`, `System`, `Bloatware`, `Disabled`, `Sideloaded`, `Unused 30d+`, `Unused 90d+`), and **7 sort modes**.
- Real installed app icons cached in a bounded LRU memory cache (`AppIconCache` on `Dispatchers.IO`).
- **App Detail Dialog:** Copyable LTR package ID, version/SDK/installer metadata, 4-segment storage bar (`APK / Splits`, `App Data`, `Cache`, `External`), sensitive permission chips, and **Inspect Files** preview.
- **APK & Split-APK Backup:** Export single `.apk` or zipped `.apks` split bundles with SHA-256 verification.
- **Strict 2-Step Safe Uninstall:**
  1. Confirm uninstall (with optional *"Save APK backup first"* checkbox).
  2. Verify removal via `PackageManager` (if the user cancels Android's dialog, leftover hunting is skipped) — then present any detected leftovers with **all items unchecked** and a **separate confirmation**.
- **Batch Uninstall & Reversible System Debloater:** Curated offline UAD-tier catalog (`Recommended`, `Advanced`, `Expert`, and hard-blocked `Critical`), App Freezer (`pm disable-user`), **Restore Center** (`cmd package install-existing` / `pm enable`), and JSON Debloat Profile export.

### 3. Storage Lens
*Space Cyan → Ultraviolet Orchid*
- Multi-volume switcher (**Internal Storage**, **SD Card**, **USB OTG**) with honest **Hardware vs User Space vs System/Reserved** accounting and live `ACTION_MEDIA_EJECT` hot-unplug cancellation.
- **Parallel Symlink-Safe Walker** powered by `Os.lstat()` tracking `(st_dev, st_ino)` inodes, canonicalizing `/sdcard`, preventing mount-boundary loops, and using physical block allocation (`st_blocks * 512`) so sparse/cloud stubs are not inflated.
- Interactive **Sunburst** (with tap-to-zoom wedge hit-testing) and **Bubbles** visualizations.
- **5 Explorer Tabs:** `Visual Map`, `Folders`, `Large Files`, `File Types`, `Untouched (90d+)`.
- Liquid Glass breadcrumbs, real media thumbnails, in-app preview + **Gallery / File Manager** launchers, **Share** via `FileProvider`, **Whitelist / Exclude**, and **Move to Trash**.

### 4. System Health & Repair
*Protection Sky → Emerald Pulse*
- **Package & Runtime Integrity:** Checks critical providers (`WebView`, `Google Play Services`, `Play Store`, `Download Manager`) and flags legacy target APIs (`< 28`).
- **Storage & MediaStore Health:** Honest `< 10%` warning / `< 5%` critical free-space checks, stale `MediaStore` entry counter, safe `MediaScannerConnection` re-indexing, and honest `fstrim` availability.
- **Battery & Thermal Diagnostics:** Temperature (`°C`), voltage (`mV`), instantaneous wattage estimate, health status, cycle count (API 34+), and thermal status.
- **Privacy & Special-Access Audit:** Surfaces non-system apps holding sensitive permissions (`Overlay`, `Unknown Apps`, `All Files`, `SMS`, etc.), OS security patch date, and informational Developer Options / USB Debugging status with 1-tap system Settings deep-links.
- **ART / DexOpt Optimizer *(Shizuku / Root)*:** Triggers Android's official `cmd package compile -m speed-profile -f` with an honest warming/charging advisory.
- **Official System Shortcuts:** Direct links to Storage Manager, Battery Usage, Security, and Wireless/DNS Settings.

---

## Progressive Privileges (No Root Required)

Super Android adapts cleanly to the privilege tier available on your device. **Root is completely optional and disabled by default.**

| Capability | Standard *(Default)* | Shizuku / Wireless ADB *(UID 2000)* | Root *(`libsu`, Opt-In)* |
| --- | :---: | :---: | :---: |
| Shared Storage Scan, Duplicates, APKs | Full | Full | Full |
| Storage Lens (Internal / SD / OTG) | Shared storage | + `/Android/data` & `/Android/obb` | + `/data/data` |
| Clear All App Caches | Guided / Optional Accessibility helper | Instant (`pm trim-caches`) | Instant |
| App Uninstall | System dialog | Silent batch uninstall | Silent batch uninstall |
| APK / Split-APK Backup | Full | Full | Full |
| Reversible System Debloater & Freezer | View & App Info | Full (`--user 0` / `install-existing`) | Full |
| ART / DexOpt `speed-profile` Compile | Info only | Full | Full |
| `fstrim` Flash Maintenance | Unavailable (honest) | Conditional / OEM-dependent | Direct |
| Hard-Blocked Path & Package Denylists | **Enforced** | **Enforced inside `UserService`** | **Enforced** |

---

## Optical Liquid Glass Engine (`:core:liquidglass`)

A 3-tier adaptive pipeline automatically selects the best rendering quality for your device (with manual override in Settings: `Auto` / `Ultra Liquid` / `Balanced Blur` / `Classic Frost` / `Battery Saver`):

| Tier | Condition | Pipeline |
| --- | --- | --- |
| **Tier A — Full Liquid Glass** | API 33+, non-Low-RAM, Battery Saver off, Reduce Motion off | Custom **AGSL `RuntimeShader`** with SDF rounded-rect/capsule bevel geometry, Snell-inspired rim refraction, subtle `±1.2px` chromatic RGB dispersion, gyroscope-coupled specular rim highlights (`Sensor.TYPE_ROTATION_VECTOR`), touch-origin radial flare, and `1.5%` micro-grain dithering |
| **Tier B — Frosted Optical** | API 31–32 or Reduce Motion | Optical gradient frost with multi-stop directional specular rim and touch flare |
| **Tier C — Classic Frost** | API 26–30, Low-RAM, or Battery Saver | Zero expensive blur passes; calibrated obsidian/porcelain gradients and crisp `1dp` top specular rim |
| **High-Contrast Opaque** | System or manual High-Contrast mode | Disables nebula gradients, refraction, and glows; opaque surfaces with `2dp` borders |

Additional guarantees include an **Adaptive Luminance Contrast Guard** (`>= 4.5:1` WCAG AA target), a **Frame Budget Governor** that dynamically scales shader intensity on sustained drops, and automatic lifecycle pausing in `ON_PAUSE` / `ON_STOP`.

---

## Safety Invariants

All guards live in the pure Kotlin `:core:domain` module and are enforced again inside the privileged `ShizukuUserService` (defense in depth):

- **Hard-Blocked Paths:** OS/firmware mounts (`/system`, `/system_ext`, `/vendor`, `/product`, `/odm`, `/apex`, `/boot`, `/recovery`, `/proc`, `/sys`, `/dev`, `/data/system`, `/data/misc/keystore`, `/data/knox`, etc.), essential shared-storage roots (`DCIM`, `DCIM/Camera`, `Pictures`, `Movies`, `Music`, `Documents`, `Download`, `Android`, `Android/data`, `Android/obb`, `Android/media`), active encrypted messenger databases (`msgstore.db*`, `wa.db*`, `*.crypt12/14/15`, `signal.db*`, `key`), symlinks, traversal segments (`..`), and Super Android's own Quarantine Vault and APK Backup folders.
- **Hard-Blocked Packages:** Critical Android system packages plus **dynamic runtime guards** resolving the active default Home Launcher, IME keyboard, Dialer, SMS app, WebView provider, and Super Android itself.
- **Typed AIDL IPC:** `ISuperPrivilegedService` accepts strictly typed RPC calls — never raw shell strings — validating package names against a strict regex and using `ProcessBuilder` argument arrays.

See [docs/SAFETY_POLICY.md](docs/SAFETY_POLICY.md) for the complete safety specification.

---

## Architecture & Module Graph

```mermaid
flowchart TD
    app[":app<br/>Adaptive Shell, Service, Baseline Profile"]
    bench[":benchmark<br/>Macrobenchmark"]

    f_sc[":feature:smartclean"]
    f_apps[":feature:apps"]
    f_stor[":feature:storage"]
    f_hlth[":feature:health"]
    f_set[":feature:settings"]

    c_ds[":core:designsystem"]
    c_lg[":core:liquidglass"]
    c_data[":core:data"]
    c_int[":core:android-interop"]
    c_priv[":core:privilege"]
    c_dom[":core:domain<br/>Pure Kotlin JVM"]

    app --> f_sc & f_apps & f_stor & f_hlth & f_set
    bench -.-> app

    f_sc & f_apps & f_stor --> c_ds & c_data & c_int & c_priv
    f_hlth --> c_ds & c_int & c_priv
    f_set --> c_ds & c_data & c_priv

    c_ds --> c_lg & c_dom
    c_data --> c_lg & c_dom
    c_int --> c_dom
    c_priv --> c_dom
```

| Module | Responsibility |
| --- | --- |
| `:app` | Entry point, Hilt graph, adaptive shell (`FloatingCapsuleDock` on phones, `LiquidGlassSidebar` on tablets/foldables), `SuperOperationService`, `foss`/`full` flavors, `baseline-prof.txt` |
| `:core:liquidglass` | AGSL shaders, 3-tier rendering engine, gyroscope tilt hook, `FrameBudgetGovernor`, `AdaptiveLuminanceGuard` |
| `:core:designsystem` | Obsidian Cosmic & Porcelain Crystal themes, tabular typography, `HapticEngine`, `OrbitalDualRingScanner`, `MediaPreviewComponents`, EN + AR RTL strings |
| `:core:domain` | Pure Kotlin JVM models, path/package safety policies, corpse matcher, duplicate pipeline, APK/messenger/archive classifiers, debloater catalog |
| `:core:android-interop` | `Os.lstat` symlink-safe walker, storage/package/battery/usage/MediaStore interop, opt-in `AccessibilityCacheHelperService` |
| `:core:privilege` | `PrivilegeCoordinator`, `ISuperPrivilegedService.aidl`, `ShizukuUserService`, opt-in Root (`libsu`) |
| `:core:data` | Room database & DAOs, DataStore preferences, `QuarantineVaultEngine`, `QuarantineExpiryWorker` |
| `:feature:*` | Strict MVI feature modules (`smartclean`, `apps`, `storage`, `health`, `settings`) |
| `:benchmark` | Cold startup Macrobenchmark harness |

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for additional notes.

---

## Tech Stack

| Layer | Libraries / Versions |
| --- | --- |
| **Toolchain** | Kotlin `2.1.20` · AGP `8.13.2` · Gradle `8.13` · KSP `2.1.20-2.0.1` · Java 17 target |
| **UI & Media** | Jetpack Compose BOM `2025.05.00` · Material 3 · WindowSizeClass · Coil `3.1.0` |
| **DI & Storage** | Hilt `2.56.2` · Room `2.7.1` · DataStore Preferences `1.1.4` · WorkManager `2.10.1` |
| **Concurrency** | Kotlin Coroutines `1.10.1` · `kotlinx.collections.immutable` `0.3.8` · Serialization JSON `1.8.0` |
| **Privileges** | Shizuku `13.1.5` (`api` & `provider`) · `libsu` `6.0.0` (`core` & `service`) |
| **Quality** | `ktlint` (`12.2.0`) · `detekt` (`1.23.8`) · Android Lint · JUnit 4 · Turbine · MockK · Macrobenchmark |

### Build Flavors
- **`foss` *(default)*:** Strictly zero `INTERNET` and zero `ACCESS_NETWORK_STATE` permissions in the merged manifest.
- **`full`:** Optional distribution flavor with `.full` application ID suffix.

---

## Building & Verification

### Prerequisites
- **JDK 17 or 21**
- **Android SDK** with `platforms;android-36` and `build-tools;36.0.0` (or `36.1.0`)

### Clone & Build

```bash
git clone https://github.com/mostafa-hashem/super-android.git
cd super-android

# Linux / macOS
./gradlew :app:assembleFossDebug
./gradlew :app:assembleFossRelease

# Windows PowerShell
.\gradlew.bat :app:assembleFossDebug
.\gradlew.bat :app:assembleFossRelease
```

### Run Quality Checks & Unit Tests

```bash
./gradlew ktlintCheck detekt lintFossDebug
./gradlew :core:domain:test :core:liquidglass:testDebugUnitTest :core:designsystem:testDebugUnitTest \
          :core:privilege:testDebugUnitTest :core:data:testDebugUnitTest \
          :feature:smartclean:testDebugUnitTest :feature:apps:testDebugUnitTest
```

### Verify 16KB Page-Size Alignment

```bash
"$ANDROID_HOME/build-tools/36.0.0/zipalign" -c -P 16 4 app/build/outputs/apk/foss/release/app-foss-release.apk
```

> **Test Safety:** Automated tests strictly use synthetic in-memory data and disposable temp directories — never real user files or apps. See [docs/TEST_FIXTURES.md](docs/TEST_FIXTURES.md).

---

## Localization & Accessibility

- **English & Arabic (RTL):** Full string parity in `values/strings.xml` and `values-ar/strings.xml` (including Arabic plural forms `zero`/`one`/`two`/`few`/`many`/`other`) with per-app language switching (`AppCompatDelegate.setApplicationLocales`).
- **BiDi Isolation:** File paths, package IDs, version strings, and byte sizes are wrapped with `BidiFormatter` inside LTR-isolated spans.
- **Typography & Scaling:** Tabular numerals (`fontFeatureSettings = "tnum"`) prevent layout jitter during live counters; honors system font scaling up to `200%`.
- **TalkBack & Motion:** Semantic roles, polite live regions for destructive confirmations, High-Contrast mode, and automatic respect for `ANIMATOR_DURATION_SCALE == 0`.

---

## Contributing

Contributions are welcome! Please follow these guidelines:
1. Keep all code, comments, KDoc, documentation, and commit messages in **English**.
2. Never add ads, analytics, telemetry, network permissions to `foss`, or fake "booster" features.
3. Put every user-facing string in both `values/strings.xml` and `values-ar/strings.xml`.
4. Enforce path and package safety policies for any filesystem or package mutation.
5. Ensure `./gradlew ktlintCheck detekt lintFossDebug` and unit tests pass before opening a PR.

---

## Author

Built by **Mostafa Hashem** — [GitHub Repository](https://github.com/mostafa-hashem/super-android) · [Portfolio](https://mostafa-hashem-portfolio.pages.dev/)

---

## License

This project is open source. Add your preferred `LICENSE` file (e.g., `GPL-3.0-or-later` or `Apache-2.0`) to the repository root before publishing your first release.
