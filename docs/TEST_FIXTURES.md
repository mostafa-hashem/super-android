# Synthetic Test Fixtures Guide

Never run destructive automated tests against real user photos, downloads, installed apps, or messenger data.

- `:core:domain` unit tests run purely in-memory on the JVM with synthetic paths, fake APK metadata, and stub hashers.
- `:core:data` `QuarantineVaultEngineTest` allocates isolated temporary directories via `kotlin.io.path.createTempDirectory()` and cleans them up in a `finally` block.
- Any future instrumentation tests must target disposable temp directories created under `context.cacheDir`.
