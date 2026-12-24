# Proposal

## Why

Steam can report about 30 minutes of play at once, while the app checks about every 15 minutes. The app treats the larger increase as impossible and records the excess as estimated play with no session times. This is one of the main causes of the high estimated share reported in [issue #244](https://github.com/cnhy-nero-diskard/Backlogium/issues/244).

## What Changes

- Place an increase that is up to one 30-minute Steam step larger than the gap between checks in a session with approximate times. This needs no cloud data, so it also covers play that Steam presence can't show.
- Keep the session clear of play already recorded for that game and of the previous day, and go back no more than one step. Minutes that don't fit stay estimated.
- Apply the same rule automatically to estimates recorded earlier. Credited minutes, dates, XP, levels, quests and streaks don't change.
- Count only play without session times as estimated. Sessions with approximate times keep their approximate-start qualifier.

Run against a recent backup, these rules lower the estimated share from 48% to about 40% for November and from 23% to about 9% for December 1–24.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `playtime-recovery`: Add the reporting-step rule, its bounds, and its use on earlier estimates. Unknown-time fallback applies to what the rule can't place.
- `steam-sync`: Session synthesis uses the reporting-step rule before unknown-time fallback.
- `cloud-presence-reader`: Minutes left over by cloud evidence follow the recovery rules, including the new one. Cloud reads are not reduced.
- `derived-data-provenance`: Define which minutes an estimated amount counts.

## Impact

- Source issue: [#244](https://github.com/cnhy-nero-diskard/Backlogium/issues/244). Prerequisite changes: none.
- This is the first, smaller part of the issue, which stays open. Keeping cloud evidence longer, matching it differently, re-reading cloud history, and the proposed "Reconcile playtime history" action are not included.
- Affected Android code: the playtime planner and its commit mapping, late-evidence reconciliation, the after-quit check, the sync worker, and playtime provenance.
- No change to UI files, the database schema, the backup format, network requests, or cloud functions.
- Earlier estimates become separate sessions beside the recorded ones, so past months show more sessions with a slightly lower average length.
