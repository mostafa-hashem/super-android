# Super Android Safety Policy

1. **Zero Snake Oil**: No RAM boosters, fake CPU coolers, placebo task killers, or fabricated junk sizes.
2. **Trash-First Default**: Deletion defaults to the 30-day reversible `QuarantineVaultEngine` with pre-flight free-space checking (`required * 1.15`), rollback on error, and explicit conflict handling on restore (`ASK` / `KEEP_BOTH_RENAME` / `SKIP`).
3. **Permanent Delete Guard**: Requires explicit toggle in Settings and displays a coral permanent-delete warning inside the inline confirmation bar.
4. **Hard-Blocked Paths**: OS partitions (`/system`, `/vendor`, `/product`, `/apex`, `/boot`, `/data/system`, etc.), essential shared-storage root directories (`DCIM`, `Pictures`, `Download`, `Android/data`, etc.), active encrypted messenger databases (`msgstore.db*`, `wa.db*`, `*.crypt12/14/15`, `signal.db*`, `key`), symlinks, traversal segments (`..`), and Super Android's own vault/backup directories.
5. **Hard-Blocked Packages & Dynamic Guards**: Critical Android packages, active default Home Launcher, active IME, Dialer, SMS, active WebView provider, and self package (`com.superandroid`).
6. **Defense in Depth**: Both `PathSafetyPolicy` and `PackageSafetyPolicy` are enforced in `:core:domain`, UI action planning, `ShizukuUserService` (UID 2000), and Root helper calls.
