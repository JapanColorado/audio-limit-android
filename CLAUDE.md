# CLAUDE.md

Audio Limit (`dev.russell.audiolimit`): an Android app (Kotlin, Jetpack Compose / Material 3, single `app` module, minSdk 31) that tracks media playback per app and enforces LockMeOut-style limits — per-app, group, and total daily budgets plus time-of-day block windows.

## Commands

pixi tasks wrap `./gradlew` (the wrapper pins Gradle 8.11.1; pixi supplies JDK 21). Never run `./gradlew` outside pixi.

```sh
pixi run check         # what CI runs: lint + unit tests
pixi run test          # JVM unit tests (domain logic)
pixi run build-debug   # assembleDebug; `build` = assembleRelease (minified, signed only if keystore.properties exists, else debug-signed)
pixi run run-debug     # install debug (appId dev.russell.audiolimit.debug) and launch
pixi run logs          # logcat tag AudioLimit
pixi run sessions      # dumpsys media_session: which apps have sessions and their states
```

Build, test, release and signing workflow: `~/Projects/Android-Apps/CLAUDE.md`.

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

## Manual test checklist (emulator)

1. Grant all access; play Spotify/YouTube → it appears on Today with the playing icon, time increases.
2. Create a 5 min app rule; at ~0–5 min left a warning notification appears; at the limit, playback pauses, a "Paused" notification appears.
3. Press play again → it's paused again within a second.
4. Open the app → lock screen with unlock time; "Go home" / back go to the launcher.
5. Edit the locked rule: raising the limit or deleting is refused; lowering it saves. The same holds from the moment the warning appears.
6. With a lock active, open Settings → Apps → Audio Limit → bounced to the lock screen. Settings → reset hour change refused.
7. Add a block window covering now on an unlimited rule → app is blocked immediately; ends at the window end.
8. With device admin on, "Protect settings while locked" off, and a rule inside its warning time: Settings → Device admin apps → Audio Limit → bounced to the lock screen ("Uninstall protection…").
