# Super Android project rules

Read [.cursor/rules/rules.mdc](.cursor/rules/rules.mdc) and follow its task-to-rule map before editing. This repository adapts the owner's [agent rules](https://github.com/mostafa-hashem/agents-rules) to a multi-module native Android (Kotlin + Jetpack Compose + AGSL Liquid Glass) application.

- Keep pure business logic and safety policies inside `:core:domain` (zero Android or Compose imports), OS interop inside `:core:android-interop`, privilege backends inside `:core:privilege`, persistence/vault inside `:core:data`, shaders inside `:core:liquidglass`, and shared UI/tokens/feedback inside `:core:designsystem`.
- Follow strict MVI feature layout (`*Contract.kt`, `*ViewModel.kt`, `*Screen.kt`, `data/`, `ui/`). Keep `MainActivity` and `SuperApplication` minimal, delegating startup to `bootstrap/AppBootstrapper` and root chrome to `shell/SuperAppShell`.
- Keep all user-facing strings in `core/designsystem/src/main/res/values/strings.xml` and `values-ar/strings.xml` with full RTL/LTR bidi isolation (`LtrIsolatedText`), and keep developer comments, docs, and commits strictly in English (zero AI co-author trailers).
- Use semantic `SuperColorPalette` tokens (zero hardcoded `Color(0x...)` literals in feature screens), route transient feedback through `AppFeedback`, and use `OrbitalDualRingScanner` / `LiquidGlassBusyDock` (never stock `CircularProgressIndicator` / `LinearProgressIndicator`).
- Enforce safety-first cleanup: zero snake oil, trash-first `QuarantineVaultEngine`, permanent-delete coral warning, separate uninstall vs leftover confirmations, opt-in review items, duplicate keep-one invariant, symlink-safe traversal, and defense-in-depth denylists across Standard, Shizuku, and Root.
- Verify with `ktlintCheck`, `detekt`, `testDebugUnitTest`, `:core:domain:test`, and `:app:assembleDebug` (including the zero-`INTERNET` `foss` flavor).
