# Super Android Architecture

Super Android is a 100% offline-first, multi-module Android application built with Kotlin 2.1, Jetpack Compose, AGSL `RuntimeShader` Liquid Glass, Hilt, Room, DataStore, Shizuku AIDL `UserService`, and optional Root (`libsu`).

## Module Graph
- `:app` — Adaptive edge-to-edge scaffold (`FloatingCapsuleDock` on phones, `LiquidGlassSidebar` on tablets/foldables), `SuperOperationService`, zero-`INTERNET` `foss` flavor guarantee.
- `:core:liquidglass` — 3-tier adaptive optical Liquid Glass engine (Tier A AGSL SDF/refraction/dispersion, Tier B frosted optical, Tier C zero-blur obsidian/porcelain frost, High-Contrast opaque), lifecycle-paused gyroscope tilt sensor, `FrameBudgetGovernor`, and `AdaptiveLuminanceGuard`.
- `:core:designsystem` — Obsidian Cosmic Glass & Porcelain Liquid Crystal themes, tabular typography, `HapticEngine`, `OrbitalDualRingScanner`, `GlowingCircularCta`, `InlineCoralConfirmationBar`, and full EN/AR-RTL string parity.
- `:core:domain` — Pure Kotlin JVM module (zero Android imports): safety policies, multi-profile corpse matcher, 3-stage duplicate pipeline with keep-one invariant, APK classifier, messenger rules engine, archive matcher, perceptual dHash/blur comparator, and UAD-tier debloater catalog.
- `:core:android-interop` — `Os.lstat` symlink-safe parallel walker, `StorageStatsManager`, `PackageManager` multi-profile inventory, `BatteryManager`, `MediaStore`, and opt-in `AccessibilityCacheHelperService`.
- `:core:privilege` — Unified `PrivilegeCoordinator` + Shizuku AIDL `UserService` (`ISuperPrivilegedService`) + opt-in Root (`libsu`) with defense-in-depth denylist enforcement and binder-death recovery.
- `:core:data` — Room DB, DataStore preferences, `QuarantineVaultEngine` (pre-flight space check, rollback, conflict-safe restore), and `QuarantineExpiryWorker`.
- `:feature:smartclean`, `:feature:apps`, `:feature:storage`, `:feature:health`, `:feature:settings` — Strict MVI feature modules.
- `:benchmark` — Macrobenchmark startup harness.
