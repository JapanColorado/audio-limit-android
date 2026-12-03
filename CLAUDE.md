# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Audio Limit (`dev.russell.audiolimit`): an Android app (Kotlin, Jetpack Compose / Material 3, single `app` module, minSdk 31) that tracks media playback per app and enforces LockMeOut-style limits — per-app, group, and total daily budgets plus time-of-day block windows.

## Commands

pixi tasks wrap `./gradlew` (the wrapper pins Gradle 8.11.1; pixi supplies JDK 21). Never run `./gradlew` outside pixi.

```sh
pixi run test          # JVM unit tests (domain logic)
pixi run lint          # ./gradlew lintDebug
pixi run build-debug   # assembleDebug; `build` = assembleRelease (minified, signed only if keystore.properties exists, else debug-signed)
pixi run run-debug     # install debug (appId dev.russell.audiolimit.debug) and launch
pixi run logs          # logcat tag AudioLimit
pixi run sessions      # dumpsys media_session: which apps have sessions and their states
```

## Releases

Every push to `main` that passes `.github/workflows/ci.yml` (the same checks as `pixi run check`) publishes a signed APK as a GitHub release tagged `v<versionName>`. Obtainium on the phone installs it. Pushes that touch only docs don't release. `versionCode` is the commit count and `versionName` is `<base>.<count>`: bump the base in `app/build.gradle.kts` by hand, never hard-code `versionCode`, and never rewrite `main`'s history. CI signs with the keystore in the repo secrets, which must stay the key the installed app was signed with (the workflow's `EXPECTED_CERT_SHA256` enforces this). The shared change → emulator → push loop is in `~/Projects/Android-Apps/CLAUDE.md`.

## Architecture

- **Manual DI**: `AppGraph` (built in `AudioLimitApp`) owns every long-lived object; reach it via `context.appGraph`.
- **Detection** (`tracking/`): `MediaListenerService` is a NotificationListenerService only for the grant that unlocks `MediaSessionManager.getActiveSessions()`. It registers a callback on every session and reports the set of packages in `STATE_PLAYING` to `PlaybackTracker`, which writes `usage_segment` rows (insert on start, extend `endMillis` every 10 s and on stop).
- **Evaluation** (`domain/`, pure + unit-tested): `RuleEvaluator` turns rules + today's usage into an `Evaluation` (which rules are blocking, until when). `Enforcer` keeps `evaluation: StateFlow` fresh on rule/settings/usage changes, screen-on, and a 15 s ticker that runs only while the screen is on.
- **Enforcement**: `MediaListenerService.enforce()` pauses (then stops, if ignored) any playing controller that `blockFor(pkg)` says is blocked. `BlockAccessibilityService` covers locked apps with `BlockActivity`, and while any lock is active bounces the user out of Settings/package-installer pages whose text mentions the app name. `AdminReceiver` is a policy-less device admin for uninstall friction; while device admin is active and any rule is frozen, the accessibility service also bounces the user off device admin pages (recognized by the admin's own strings) regardless of `protectSettings`, and `onDisableRequested` covers the confirmation with `BlockActivity`.
- **Usage days** start at `AppSettings.resetHour` (default 4 am). Always use `UsageDay` for day boundaries. Limit weekdays are judged by the day the usage day started; block windows by wall clock (overnight windows belong to their start day).
- **Locks**: every UI edit to rules/settings goes through `LockGuard`. While a rule is frozen (`RuleStatus.isFrozen`: blocking, or within the warn time of its limit once something has played today, until the next reset), `Loosening.reason()` must return null for the edit; while any rule is frozen, the reset hour and protections can't be relaxed, nor the warn time shortened. Don't add UI paths that write `RuleRepository`/`SettingsRepository` directly.
- TOTAL rules use `packages` as an *exclusion* list and only screen-block apps that have ever played media (`mediaPackages`), so they never lock the dialer etc.

## Database

Room, `AppDatabase.VERSION` = 1, schemas exported to `app/schemas/`. There is no destructive fallback: a schema change needs a real `Migration`.
