# README screenshots

The four screens were captured in dark mode from a debug build of the
[`v2.0.0` tag](https://github.com/cnhy-nero-diskard/Backlogium/tree/v2.0.0)
on a GPU-verified Android 17 emulator. The [sample backup](sample-backup.json)
uses real Steam game titles and public cover art. Its account, playtime,
achievements, completion estimates, and collections are illustrative.

## Restore the sample

1. Use a fresh emulator and a separate checkout for the capture build. In that
   checkout's `local.properties`, set the Android SDK path and add this demo
   identity to seed the debug build.

   ```properties
   steam.apiKey=00000000000000000000000000000000
   steam.steamId=76561190000000000
   ```

2. Start the [GPU-verified emulator](../test-emulator.md) and set `ANDROID_SERIAL`
   to the serial it reports. From the capture checkout, install the debug build.

   ```bash
   ./gradlew :app:installDebug -Pandroid.injected.device.serial="$ANDROID_SERIAL"
   ```

3. From this branch, push the backup to the emulator.

   ```bash
   adb -s "$ANDROID_SERIAL" push docs/screenshots/sample-backup.json /sdcard/Download/Backlogium-Sample.json
   ```

4. In the **v2.0.0 capture build**, open **Settings → Data & privacy → Data & Backup →
   Import backup** and pick `Backlogium-Sample.json` from Downloads. In builds with task-based Settings, the path is **Settings → Storage & backups → Backups & snapshots → Import backup**.

The demo key is a placeholder. Importing the backup populates the local screens.
Its activity is dated November 2026. Use that calendar month in Analytics if
the activity has aged out of the rolling window.

## Capture

Open each screen from the bottom navigation and allow Steam artwork to load.
Use **Library tools → Display density → Compact grid** for Library. On Home,
scroll to the progress and collections cards. In History, expand one game
under the latest day. Save each screen and convert it to lossless WebP for the
README.

```bash
adb -s "$ANDROID_SERIAL" exec-out screencap -p > /tmp/backlogium-home.png
cwebp -lossless /tmp/backlogium-home.png -o docs/screenshots/home.webp
```
