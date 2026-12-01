# Proposal

## Why

Home, History, and Game Detail take too much reading to answer basic questions about the player's games. The restored-library audit also found incorrect credited dates and a clipped estimate sheet, and Game Detail has a sort icon with no action.

## What Changes

- Fix the credited date and scrolling in the shared estimate explanation first. Keep the allocation amount, observation window, and exact-time limits available on Home, History, and Analytics.
- Tighten Game Detail with a committed-state title-row heart, a live player count on the artwork, grouped Steam and hide actions, shorter rarity standing copy, and working achievement sort direction.
- Give Smart Collections concise captions, an accessible lock, and true artwork overflow. Make today's game breakdown compact and give the streak card a clear personal-best state.
- Make History easier to scan and navigate with Total Gametime, contextual help, a date finder, per-game share bars, concise session and recovery details, and a visible way to reveal an exact session from Cloud Activity.
- Give the five top-level destinations an inset floating navigation bar and use consistent spacing, typography, and action feedback across customer-facing screens.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-ui` — Game Detail, Home, History, shared estimate explanations, shell navigation, and action feedback.
- `smart-collections` — player-facing naming, read-only card treatment, and accessible membership overflow.

## Impact

Compose screens, local presentation models, strings, and visual and interaction baselines. Use the current local activity, achievement, and preference contracts for totals, XP, quest outcomes, hidden-game behavior, and offline operation.

Series `uiPolish`, position 1. This change establishes the shared shell and feedback patterns used by `issue229-uipolish2-enhancement-analytics-redesign-minor` and `issue234-uipolish3-enhancement-settings-navigation-minor`.

Source [#222](https://github.com/cnhy-nero-diskard/Backlogium/issues/222), including the [restored-library audit](https://github.com/cnhy-nero-diskard/Backlogium/issues/222#issuecomment-7249625320) and the three-game case absorbed from [#218](https://github.com/cnhy-nero-diskard/Backlogium/issues/218).
