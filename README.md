# Tile & Error

Traditional mahjong solitaire for Android, with no adverts, lives or coins. By Titan EJ Studios.

A 120-level journey with picture scrolls to uncover, an endless road of made-up-as-you-go levels, Play (endless full boards with scores and combos), Tray (the same with a four-space tray), six classic boards, a daily board, a big board of the
week, zen mode and family challenges. It plays fully offline.

**Download:** get the latest APK from [Releases](../../releases/latest).

## How it's put together

- `app/src/main/assets/index.html`: the whole game. Open it in a browser to try a change.
- `app/src/main/java/.../MainActivity.kt`: shows the game full screen.
- `GameBridge.kt`: what the game asks the phone for (vibration, sharing, reminder, backed-up progress).
- `Reminder.kt`: the optional daily reminder.
- `app/src/github/.../Updater.kt`: checks this repo for a newer release and installs it. `app/src/play` is the Google Play
  version, which leaves this out because Play updates its own apps.
- `tests/`: checks that every journey deal can be cleared, and plays the app on a virtual phone.

Open the folder in Android Studio to build it yourself, or let GitHub do it: every pull request is built
and tested, and merging one with a version in its title (`v1.1.0: ...`) publishes a release.

For each release, add its version and a few short lines to `NEWS` in `index.html`: players see them once after updating.
The `## Release notes` part of the pull request is what the update pop-up shows.

Before the first release, add the signing key: [docs/signing.md](docs/signing.md).

Privacy policy: [PRIVACY.md](PRIVACY.md). Fonts: `app/src/main/assets/fonts/README.txt`.
