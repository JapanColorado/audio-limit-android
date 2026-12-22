# Audio Limit

Tracks how long each app plays audio/media and locks apps once you hit a limit — in the spirit of LockMeOut.

## Features

- **Tracking**: per-app listening time, detected from media sessions (the same source as the media controls in the notification shade). Today view + 7-day history, with a usage day that resets at a configurable hour (default 4 am).
- **Rules**: daily limit for one app, a group of apps sharing a budget, or all audio (with exclusions); limits can apply only on chosen weekdays. Optional block windows (e.g. 11 pm–7 am) block regardless of usage.
- **Blocking**: blocked apps' playback is paused (and stopped if they ignore pause), and opening them shows a full-screen lock until the block lifts. Heads-up notification a configurable time before a limit (Settings → Warn before limit; default 5 min, or off).
- **Strictness**: a locked rule can only be tightened — no raising limits, removing apps/windows/days, or deleting — until it unlocks. The same freeze starts once a limit is within its warning time and holds until the daily reset, so you can't dodge the limit after being warned; the warning time itself can't be shortened then. While any lock is active you can't change the reset hour or turn off protections; the accessibility service bounces you out of system pages mentioning Audio Limit (App info, accessibility, notification access, device admin, uninstall dialog), and device admin blocks plain uninstall. Uninstall protection keeps you off the device admin pages by itself (even with settings protection off) for as long as any rule is locked or inside its warning time — the same span the in-app switch refuses — and a deactivation request that still gets through is covered by the lock screen.

## Install and build

Every push to `main` that passes CI publishes a signed APK on the [Releases page](https://github.com/JapanColorado/audio-limit-android/releases). To install it and get updates automatically, add `https://github.com/JapanColorado/audio-limit-android` as a GitHub source in [Obtainium](https://github.com/ImranR98/Obtainium).

To build it yourself you need [pixi](https://pixi.sh) (it supplies JDK 21) and an Android SDK at `~/.android/sdk`:

```sh
pixi run build        # release APK, signed with keystore.properties if present, else debug-signed
pixi run test         # JVM unit tests
```

`pixi task list` shows the rest. Release signing reads a gitignored `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).

## Setup on the phone

1. Install the APK (see above).
2. Open the app and follow the cards on the Today screen: notification access (required), accessibility service, device admin, notifications.
3. If a toggle is greyed out ("restricted setting"), go to App info → ⋮ → **Allow restricted settings**, then retry.

## Limitations

- Audio without a media session (some games, some web audio) isn't detected.
- "All audio" sums each app's time, so simultaneous playback counts twice.
- Rules that could never unlock are refused: block windows covering the whole week, windows with equal start and end, and limits under 5 minutes.
- Escape hatch if something goes wrong: reboot into safe mode (disables third-party accessibility services), then deactivate device admin and uninstall.

## How this was built

Built with [Claude Code](https://claude.com/claude-code), and most commits say so. I decide what to make, write the specification, review the changes and use the result every day.

## License

[MIT](LICENSE)
