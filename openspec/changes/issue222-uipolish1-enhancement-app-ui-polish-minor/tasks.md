# Tasks

## 1. Repair shared estimate explanations

- [x] 1.1 Carry the credited date separately from the frozen observation window into the shared explanation. Verify single-day recovery spanning two observation dates, targeted dates, multi-day shares, and separately credited contributions with identical windows after restore.
- [x] 1.2 Make the explanation body scroll and keep dismissal reachable. Add a Compose regression for a long mixed estimate list and capture the before and after in History offline at normal and 150% text. Verify the same component from Home and Analytics.

## 2. Establish shell and feedback behavior

- [x] 2.1 Adapt the shell and five-item navigation to an inset capsule with a legible translucent fallback. Add route and selection regression coverage, including restoration after a pushed route and reachable final items on each tab.
- [x] 2.2 Check gesture and three-button navigation, large text, narrow width, offline status, and overlay or IME transitions on the emulator. Capture shell comparisons with scroll content underneath in both themes and verify the rendering cost of the glass treatment or its fallback.
- [ ] 2.3 Audit transient status rows across customer-facing screens. Apply the shared feedback rules and verify committed state presentation, one confirmation per action, and persistent error or operation progress across navigation.

## 3. Refine Game Detail

- [ ] 3.1 Move the icon-only favorite heart into the shared title row and implement its committed-state pop and reduced-motion behavior. Test successful offline persistence, pending repeats, failure/retry, and both full-screen and collection detail entries.
- [ ] 3.2 Put the player count on the banner, tighten metadata and genre spacing, place the Steam and hide actions together, and move the tracked/imported distinction into a compact disclosure. Shorten rarity placement copy. Verify missing art and count, valid zero, imported and shared play, conservative standing and rounding, long titles, and existing hide confirmation. Capture before and after for representative variants.
- [ ] 3.3 Align the achievement controls and enable direction changes using visit state. Test both sort keys and directions, mixed locked/unlocked order, unknown values and ties, filter changes, recreation and the default on a new visit. Verify the existing availability and empty-filter behavior.

## 4. Refine Home and Smart Collections

- [ ] 4.1 Update player-facing Smart Collections labels and all membership captions. Preserve full rule disclosure. Update both card callers and verify accessible lock state, 0/1/exact-fit/overflow counts, navigation and accessibility labels, missing art, and count changes after membership updates. Capture Home and Collections before and after.
- [ ] 4.2 Present today's human-readable total and compact tappable game rows with independently accessible estimate actions. Verify 0/1/3/many games, missing art, long names, estimates, mismatched totals, positive Focus, and offline collapse, scroll, and return. Capture the 182/126/7-minute fixture before and after.
- [ ] 4.3 Move the longest streak into the preceding row and emphasize a positive personal best. Capture tied, different and zero streak states and verify readability and accessibility with enlarged text.

## 5. Refine History and Cloud Activity

- [ ] 5.1 Put contextual measurement help in the History title and simplify collapsed day cards and expanded game summaries. Test that visible minutes, exact stored credits, Focus minutes, estimate actions and authoritative outcomes remain available, including a mismatch and progress-only date.
- [ ] 5.2 Implement the per-game bars outside the timeline gutter and the linked session presentation. Verify proportional widths and accessible values, zero/unknown omission, same-date funded shares, cross-date and unknown-time placement, long-title semantics, and the correct Game details target. Capture a scan of collapsed days and a busy mixed-recovery day before and after.
- [ ] 5.3 Add the Previous days date finder and tests for a loaded date, an older date needing a bounded read, and a date with no activity. Verify Back, valid expansion state, account safety, and local date boundaries.
- [ ] 5.4 Move Cloud Activity reader status within immediate reach, omit empty contribution groups, and add Show session with exact-row highlighting. Verify an older row, unavailable destination, mixed and partially known evidence, offline operation, and reduced motion. Capture the busy and empty views before and after.

## 6. Verify integrated presentation

- [ ] 6.1 Review light and dark captures, narrow and standard layouts, 150% text and localized long names. Exercise accessibility focus, independent provenance controls, and touch targets in the full shell. Use the repository's GPU-verified emulator launcher and explicit device targeting.
- [ ] 6.2 Re-record affected Roborazzi baselines alongside the UI changes and run verification. Run the targeted Compose and local presentation regressions for favorite, sort, overview, collection overflow, date finder, timeline bars, provenance, and shell navigation.
