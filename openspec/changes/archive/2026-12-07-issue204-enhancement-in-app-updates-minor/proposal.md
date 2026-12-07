# Proposal

## Why

Players who skip app releases see only the target’s notes, and a completed upgrade has no in-app recap. Give players a clear path from discovery through installation and first launch, and make completion-times dataset availability discoverable on request. [Issue #204](https://github.com/cnhy-nero-diskard/Backlogium/issues/204)

## What Changes

- Check asynchronously on cold launch in eligible builds and reuse the existing daily and manual discovery paths. Deduplicate requests and announcements by version.
- Show a shared update preview with every published app release since the installed version, newest first, and accessible Major, Minor, or Patch labels. Keep the actions and download progress visible while the notes scroll.
- Leave a deferred update reachable through a temporary Settings banner that opens the existing About & updates destination and its preview in one action. Use the verified Android install flow for downloads, confirmation, and retries.
- Present the installed release’s What’s New once after onboarding, including after an official APK is installed outside Backlogium. Bundle the release’s validated notes for offline viewing and give What’s New priority over a newer update preview.
- Offer an off-by-default daily check for the HowLongToBeat dataset. A versioned notification opens Completion times, where the player can choose to download and apply the dataset.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-updates` covers shared discovery and announcements, release-history previews, and post-install acknowledgment.
- `app-settings` covers the temporary update banner, About & updates status, and Completion times discovery and download controls.
- `release-packaging` covers packaging the same validated structured notes with the APK and as a GitHub release asset.
- `hltb-dataset` covers opt-in periodic availability checks using the dataset release series and explicit verified acquisition.

## Impact

The change affects the Android updater, shell and Settings navigation, WorkManager discovery, notifications, the HLTB repository, and release APK assembly. It builds on the archived `improve-release-presentation`, `issue234-uipolish3-enhancement-settings-navigation-minor`, and `decouple-hltb-fetching` changes.
