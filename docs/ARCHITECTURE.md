# Super Android Architecture

Super Android is a 100% offline-first, multi-module Android application built with Kotlin 2.1, Jetpack Compose, AGSL `RuntimeShader` Liquid Glass, Hilt, Room, DataStore, Shizuku AIDL `UserService`, and optional Root (`libsu`).

Engineering conventions and agent rules live in [`.cursor/rules/rules.mdc`](../.cursor/rules/rules.mdc) and [`AGENTS.md`](../AGENTS.md).

## Module Graph
- `:app` — Minimal `MainActivity` and `SuperApplication`, `bootstrap/AppBootstrapper` ordered startup, `shell/SuperAppShell` adaptive edge-to-edge scaffold (`FloatingCapsuleDock` on phones, `LiquidGlassSidebar` on tablets/foldables) with `BackHandler`, `SuperOperationService`, and zero-`INTERNET` `foss` flavor guarantee.
- `:core:liquidglass` — 3-tier adaptive optical Liquid Glass engine (Tier A AGSL SDF/refraction/dispersion, Tier B frosted optical, Tier C zero-blur obsidian/porcelain frost, High-Contrast opaque), lifecycle-paused gyroscope tilt sensor, `FrameBudgetGovernor`, and `AdaptiveLuminanceGuard`.
- `:core:designsystem` — Obsidian Cosmic Glass & Porcelain Liquid Crystal palettes (including theme-aware `chartPalette`), tabular typography, `HapticEngine`, centralized `feedback/AppFeedback`, modular glass components (`BidiTextComponents`, `GlowingCtaButton`, `TelemetryGlassRing`, `OrbitalDualRingScanner`, `SafetyBadge`, `InlineCoralConfirmationBar`, `LiquidGlassBusyComponents`, `MediaOpenHelper`, `MediaThumbnail`, `MediaPreviewDialog`), and full EN/AR-RTL string parity.
- `:core:domain` — Pure Kotlin JVM module (zero Android imports): safety policies, multi-profile corpse matcher, 3-stage duplicate pipeline with keep-one invariant, APK classifier, messenger rules engine, archive matcher, perceptual dHash/blur comparator, and UAD-tier debloater catalog.
- `:core:android-interop` — `Os.lstat` symlink-safe parallel walker, `StorageStatsManager`, `PackageManager` multi-profile inventory, `BatteryManager`, `MediaStore`, and opt-in `AccessibilityCacheHelperService`.
- `:core:privilege` — Unified `PrivilegeCoordinator` + Shizuku AIDL `UserService` (`ISuperPrivilegedService`) + opt-in Root (`libsu`) with defense-in-depth denylist enforcement and binder-death recovery.
- `:core:data` — Room DB (`SuperDatabase`), DataStore preferences, `QuarantineVaultEngine` (atomic rename fast-path, `.nomedia` marker, 256 KB single-pass fallback, pre-flight space check, rollback, conflict-safe restore), and `QuarantineExpiryWorker`.
- `:feature:smartclean`, `:feature:apps`, `:feature:storage`, `:feature:health`, `:feature:settings` — Strict MVI feature modules organized uniformly as:
  - `<Feature>Contract.kt` (enums, `@Immutable` state, effects)
  - `<Feature>ViewModel.kt` (thin coordinator)
  - `<Feature>Screen.kt` (thin screen entry)
  - `data/` (scanners, executors, repositories, diagnostics collectors)
  - `ui/` (focused section, row, toolbar, and dialog composables)
- `:benchmark` — Macrobenchmark startup harness.
