<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp" alt="" width="92" height="92">

# Backlogium

**An offline-first Android companion for your Steam backlog.**

Organize what you want to play, see what you’ve played, and track your progress
across Steam games from your phone.

[**Download the Android APK**](https://github.com/cnhy-nero-diskard/Backlogium/releases/latest)
· [2.0 release notes](https://github.com/cnhy-nero-diskard/Backlogium/releases/tag/v2.0.0)
· [Windows desktop setup](docs/desktop-agent-setup.md)

Requires Android 13 or newer.

</div>

## Screenshots

| Home | Library | History | Analytics |
| :---: | :---: | :---: | :---: |
| [<img src="docs/screenshots/home.webp" alt="Home with level, daily quest, streak, and collections" width="200">](docs/screenshots/home.webp) | [<img src="docs/screenshots/library.webp" alt="Steam library with cover art and Focus games" width="200">](docs/screenshots/library.webp) | [<img src="docs/screenshots/history.webp" alt="History with an expanded play session and quest results by day" width="200">](docs/screenshots/history.webp) | [<img src="docs/screenshots/analytics.webp" alt="Analytics with a 30-day play summary and weekly play momentum" width="200">](docs/screenshots/analytics.webp) |

Captured on an Android emulator running Backlogium 2.0 with a
[synthetic sample backup](docs/screenshots/sample-backup.json).
[Capture setup and restore steps](docs/screenshots/README.md).

## What you can do

- **Decide what to play.** Mark Focus games, build collections and queues, set
  deadlines, and use HowLongToBeat estimates or your Personal Pace forecast to
  plan around the time you have.
- **Track your progress.** Earn XP from playtime and rarity-weighted Steam
  achievements, check your daily quest and streak, and revisit sessions and
  unlocks in History.
- **See your play habits.** Compare periods in Analytics to see where your time
  went, which games you returned to, and how your activity changed.
- **Start a game from your phone.** New in 2.0, **Play on Desktop** sends a
  launch request for an installed Steam game to a paired Windows PC. The Android
  app reports when the PC accepts the request and when Steam sees the game
  running on your account. [Pair a desktop](docs/desktop-agent-setup.md)
- **Keep your progress on-device.** Browse synced data offline, download Steam
  artwork for offline use, and export or restore a local backup. The optional
  cloud presence poller can record Steam activity while your phone is asleep.
  [Cloud setup](functions/README.md)

## Get started

1. Download the signed APK from [GitHub Releases](https://github.com/cnhy-nero-diskard/Backlogium/releases/latest)
   and install it on Android.
2. Open Backlogium and enter your [Steam Web API key](https://steamcommunity.com/dev/apikey)
   and SteamID64 or Steam profile URL. Keep your Steam profile and game details
   public so Steam can return your library and playtime.
3. Run the initial sync from the guided setup or from Settings. You can also
   download Steam artwork and the shared HowLongToBeat dataset from either place.

For Windows pairing, keep your phone and PC on the same trusted home network.
The desktop guide covers building the agent, pairing, and checking installed
games. [Windows desktop setup](docs/desktop-agent-setup.md)

## Build from source

Open the repository root in Android Studio with Android SDK 36 and JDK 17 or
newer. The Android app is built with Kotlin and Jetpack Compose. The Windows
agent and the optional Firebase functions build independently.

```bash
./gradlew assembleDebug
./gradlew :gamification:test :app:testDebugUnitTest
```

On Windows, use `gradlew.bat`. See the
[emulator guide](docs/test-emulator.md) for connected checks and the
[visual regression guide](docs/visual-regression-screenshots.md) for screenshot tests.

Debug builds normally use `com.example.backlogium.debug`. When testing an older
branch on a device that already has a newer debug database, use a separate app ID
to keep both installations and their data intact:

```bash
export ANDROID_SERIAL='<device-serial>'
./gradlew :app:installDebug -PdebugInstance=wishlist -Pandroid.injected.device.serial="$ANDROID_SERIAL"
adb -s "$ANDROID_SERIAL" shell am start -n com.example.backlogium.debug.wishlist/com.example.backlogium.MainActivity
```

Choose a fresh instance name for each incompatible build. An isolated install
starts with its own empty app data. Release builds are unaffected.

## Project docs

- [Project status and open work](docs/project-status.md)
- [Architecture map](docs/architecture-map.md) and [screen reference](docs/ui-screens-descriptor.md)
- [OpenSpec capabilities](openspec/specs/) and [change history](openspec/changes/)
- [HowLongToBeat dataset tools](tools/hltb-dataset/)
- [Security policy](SECURITY.md) and [MIT license](LICENSE)
