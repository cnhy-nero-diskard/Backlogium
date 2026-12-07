---
name: adb-wireless
description: Pair, reconnect, and verify the user's Android phone over wireless ADB on their Mac. Use when the user invokes adb-wireless, provides a local pairing address and Wi-Fi pairing code, or asks to restore wireless debugging after toggling Developer options or when Android Studio cannot discover the phone.
compatibility: Requires a local shell on the Mac and Android SDK Platform-Tools (adb).
---

# Android wireless debugging on Mac

Invoke from the repository with the client’s native syntax:

| Client | Invocation |
| --- | --- |
| Claude Code, Cline, Copilot Chat in VS Code | `/adb-wireless <pairing-ip:port> <6-digit-code> [connect-ip:port]` |
| Copilot CLI | `Use /adb-wireless with <pairing-ip:port> <6-digit-code> [connect-ip:port]` |
| Codex | `$adb-wireless <pairing-ip:port> <6-digit-code> [connect-ip:port]` |
| OpenCode | `@adb-wireless <pairing-ip:port> <6-digit-code> [connect-ip:port]` |

The connect address is optional but lets the agent finish in one turn if discovery fails. Run ADB on the user's Mac, not in CI or a cloud session. If the local shell is unavailable or can't reach the phone, explain that limitation; don't bypass the client's permissions. Don't save the Wi-Fi pairing code to files or repeat it in your reply. Never ask for a phone unlock or banking PIN.

## Phone setup reminder

Ask only for what's missing. On the phone, re-enable **Developer options → Wireless debugging** and put both devices on the same trusted Wi-Fi.

1. On the **main Wireless debugging screen**, note **IP address & port**. This is the **connect address**. If the Mac is still listed under **Paired devices**, reconnecting may be enough.
2. If pairing is needed, open **Pair device with pairing code**. Send the **popup's IP address & port** and its **six-digit Wi-Fi pairing code**, and leave the popup open. The two ports are usually different and can change after toggling Wireless debugging. If the popup expires, reopen it and use both new values.

## Run on the Mac

1. Use `adb` from `PATH`, or find `platform-tools/adb` under `ANDROID_HOME`, `ANDROID_SDK_ROOT`, or `~/Library/Android/sdk`. Use the same executable throughout. If `adb pair` is unavailable, point the user to Android Studio’s SDK Manager to install or update Platform-Tools.
2. Check `adb devices -l`. If the requested phone is already online over Wi-Fi, report success. With only a known main-screen address, try `adb connect <connect-ip:port>` before asking for a pairing code. With a popup address and code, run `adb pair <pairing-ip:port> <code>` promptly. Use only the user's own phone and local endpoints. Validate the IP address, port (1–65535), and exactly six digits; keep leading zeros and pass values as literal arguments, never shell syntax.
3. After pairing, check `adb devices -l` for auto-connect. If needed, run `adb connect <connect-ip:port>` using the main-screen address. If none was provided, check `adb mdns services` for the `_adb-tls-connect._tcp` record matching the pairing GUID. If discovery is empty or ambiguous, report that pairing worked and ask for the main-screen **IP address & port**. Don't reuse the pairing port, guess ports, or try other devices.
4. Verify with `adb devices -l`. Only report **connected** if the matching wireless transport is in state `device`, not `offline` or `unauthorized`. Report its model and endpoint when available. In Android Studio, look in the **Run device dropdown**, not the Wi-Fi pairing dialog.

## If it fails

- **Pairing rejected or expired:** Ask for the fresh popup address and code together. If fresh pairing fails and the phone still lists a stale Mac entry, have the user forget just that entry under **Paired devices** and retry.
- **Paired but not connected:** Recheck the current main-screen address and port, same Wi-Fi, guest-network isolation, and VPN interference. Empty mDNS results don't rule out a direct connection. Don't request a new pairing code unless pairing needs to be redone.
- Don't reset ADB keys, wipe saved pairings, restart the ADB server, or disconnect unrelated devices in a routine reconnect. Don't change banking app settings or checks. This skill only connects the phone; it doesn't install or launch the app.
