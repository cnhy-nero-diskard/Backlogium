## Why

`disclose-data-provenance` (archived 2026-12-08) put a "? Observed", "? Tracked" or "? Inferred" marker
under nearly every number in Game detail, History, Analytics, Today's quest breakdown and collection
pace. There are about 60 placements, many repeated on every row of a list. The markers now take up more
visual weight than the figures they describe, and the classification word tells a player little until
they open it. The player profile already solved the same problem with a single "About stats" panel.
This change applies that pattern to every other screen.

No source issue. There is no prerequisite change. This change amends the archived
`2026-12-08-disclose-data-provenance` and generalises the profile pattern from
`2026-12-09-issue170-feature-player-profile-minor`.

## What Changes

- Remove the per-figure marker (help icon + Observed/Tracked/Inferred word) from every figure.
- Each covered screen gets one accessible "About these numbers" action. It opens one scrollable panel
  with explanations grouped by the screen's sections, like the profile's "About stats".
- Qualifiers that change what a number means stay visible as plain inline text beside the figure, with
  no icon or tap target: estimated start, date pending, your estimate, Steam snapshot, HLTB estimate,
  the estimated portion of a total, and scope words such as lifetime or a comparison period.
- Facts that apply to the whole screen move into its panel. On Game detail these are the Steam sync time,
  the HLTB save time and the manual-estimate note. On Collection pace they are the deadline and capacity
  inputs. On Analytics they are the period's evidence mix.
- Per-row evidence breakdowns are no longer shown in a dialog for each row. The panel explains the
  mechanisms instead, and rows keep any estimated-portion qualifier. Existing cloud-contribution badges
  and reveals stay unchanged.
- Today's quest breakdown has no new action. Its existing details action carries the explanations.
- The Observed/Tracked/Inferred vocabulary is kept as the panel's classification language. It is not
  printed on figures.
- No change to calculations, stored evidence, attribution, refresh traffic, or cloud behaviour.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `derived-data-provenance`: disclosure moves from each figure to the screen. The vocabulary
  requirement now governs explanation copy, not visible markers. A screen-level panel becomes the
  required mechanism, and meaning-changing qualifiers must remain inline.
- `app-ui`: "Analytics and History use figure-specific provenance" becomes screen-level explanations
  with inline qualifiers. The Today's quest breakdown scenario no longer requires provenance beside each
  duration.

## Impact

- `ui/components/ProvenanceDisclosure.kt` is replaced by an inline qualifier and a screen-level panel
  component. All call sites under `ui/analytics`, `ui/history`, `ui/gamedetail`, `ui/collections` and
  `ui/components/DailyActivityDetails.kt` change.
- `res/values/strings.xml`: the marker and action strings go and panel headings are added. The existing
  `provenance_*_detail` explanations are reused.
- Tests: `ProvenanceDisclosureDeviceTest` is rewritten for the panel, and the affected screen tests and
  Roborazzi goldens are re-recorded in the same change.
- No storage, domain, worker, or cloud changes.
