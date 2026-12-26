# Tile & Error

Traditional mahjong solitaire for Android, with no adverts, lives or coins. By Titan EJ Studios.

A 60-board journey with picture scrolls to uncover, six classic boards, a daily board, a big board of the
week, zen mode and family challenges. It works fully offline.

**Download:** get the latest APK from [Releases](../../releases/latest).

## How it's put together

- `app/src/main/assets/index.html`: the whole game. Open it in a browser to try a change.
- `app/src/main/java/.../MainActivity.kt`: shows the game full screen.
- `GameBridge.kt`: what the game asks the phone for (vibration, sharing, reminder, backed-up progress).
- `Reminder.kt`: the optional daily reminder.
- `tests/`: checks that every journey deal can be cleared, and plays the app on a virtual phone.

Open the folder in Android Studio to build it yourself, or let GitHub do it: every pull request is built
and tested, and merging one with a version in its title (`v1.1.0: ...`) publishes a release.

Before the first release, add the signing key: [docs/signing.md](docs/signing.md).

Privacy policy: [PRIVACY.md](PRIVACY.md). Fonts: `app/src/main/assets/fonts/README.txt`.
