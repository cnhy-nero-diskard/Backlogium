# Proposal

## Why

Settings' four broad destination groups have accumulated long forms and repeated status copy. Players need shorter routes to routine controls, a visible way back, and clear access to active work, consent, errors, and troubleshooting.

## What Changes

- Put a compact Steam account entry above task-oriented sections for Preferences, Connectivity & data, and Application.
- Use Material 3 preference rows and focused pages for cloud connection, historical acquisition and re-filing, backups and snapshots, and other complex operations. Keep titles and back affordances accessible during scrolling.
- Give each control one canonical destination. Add localized Settings search that opens those destinations directly and respects build and runtime availability.
- Inventory controls, dialogs, effects, and busy states before relocating them. Preserve working operations, permission and consent flows, credential masking, unsaved rule drafts, and direct entry points.
- Show compact progress and dependable recovery actions, and carry the desktop pairing keyboard behavior through the new layout with the separately tracked #232 fix.
- Show the connected player's Steam profile link and saved library stats in Library & games.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-settings` — task navigation, search, relevant feedback, settings ownership, and operation parity.
- `app-ui` — Settings entry paths from unconfigured screens and the Match Center shortcut in its new location.

## Impact

Settings overview and detail Compose screens, nested navigation, localized string resources, the existing control inventory, and Settings tests and visual baselines. The Settings graph continues to own the existing shared operation state and effects. The task-based layout takes ownership of the existing wishlist storefront control under Library & games when it ships.

Series `uiPolish`, position 3. The prerequisite `issue222-uipolish1-enhancement-app-ui-polish-minor` supplies the floating navigation, insets, and app-wide feedback patterns. [#232](https://github.com/cnhy-nero-diskard/Backlogium/issues/232) owns the keyboard fix and is an acceptance dependency for the desktop pairing screen.

Source [#234](https://github.com/cnhy-nero-diskard/Backlogium/issues/234). The shared direction is tracked in [#222](https://github.com/cnhy-nero-diskard/Backlogium/issues/222).
