# Design

## Context

See proposal.md for the reason. Every disclosure today goes through `ui/components/ProvenanceDisclosure.kt`:

- `ProvenanceFigure` (about 45 entries) maps each figure to a classification (Observed, Tracked or
  Inferred), an explanation string and an optional qualifier.
- `ProvenanceDisclosure` and `ProvenanceDisclosureLayout` render the marker. The marker is a help icon,
  then the classification, the qualifier and the estimated portion, joined with " · ". Tapping it opens
  a dialog for that figure. The dialog can also list one row's `PlaytimeProvenance` breakdown and
  caller-supplied `details`.
- Call sites: Game detail (16), History (11), the Analytics files (about 30 in total),
  `DailyActivityDetails` (4) and Collection pace (2).

The player profile already uses the target pattern. `ProfileStatsAction` is a `TextButton` in the
title row that opens an `AlertDialog` with headed sections (`ProfileStatsSection`). Strings live in
`res/values/provenance.xml`. Most `provenance_*_detail` explanations stay valid unchanged.

## Goals / Non-Goals

**Goals:** stop printing the classification word and icon on figures, give each screen one panel,
reuse the existing explanation copy and figure inventory, and keep meaning-changing qualifiers legible.

**Non-Goals:** rewriting explanation copy beyond what grouping needs, changing the profile's "About
stats" label or content, adding a preference to hide qualifiers, or touching domain, storage, or
evidence computation.

## Decisions

### One shared component replaces the marker

The shared component has three parts:

- `ProvenanceFigure` stays as the figure inventory, with the same classification, explanation and
  qualifier.
- `FigureQualifier(figure, qualifier, evidence)` renders the qualifier as plain text in `labelSmall` /
  `onSurfaceVariant`. The text is the figure qualifier, then the caller qualifier, then the estimated
  portion, joined with the existing `provenance_marker` separator. The component renders nothing when
  there is no qualifier. It has no icon, no click target and no classification word. Its text merges
  into the figure's semantics, so a screen reader reads the value and qualifier together.
- `AboutTheseNumbers(sections)` is the profile's `TextButton` + `AlertDialog`, generalised. A
  `ProvenanceSection` has a heading and the figures and screen-wide detail lines under that heading.
  Each figure entry shows its title, then "Classification · qualifier", then its explanation. Inside one
  section, figures that use the same `ProvenanceFigure` are listed only once.

Mechanical rule for call sites: whatever followed the classification in the old marker becomes the
inline qualifier, and everything else moves to the panel. This keeps the change reviewable across ~60
sites without case-by-case copy decisions.

Alternatives rejected:
- *Keep a tap target on the figure itself, with no visible marker.* The affordance would be invisible
  and the accessibility semantics unexpected. The profile spec already forbids per-figure actions.
- *Keep markers only on caveated figures.* The user rejected this. The chip styling would stay.
- *Delete the explanations.* The user rejected this. Readers could no longer see the timing and
  snapshot caveats.

### Panels list only what the screen is showing

Each screen builds its sections from its current UI state: the figures it is rendering now, grouped by
the screen's own card or section headings. A Game detail page for an unowned game without HLTB data
does not explain HLTB. Building sections is a pure function of the state, so it can be unit-tested
without Compose.

| Screen | Action placement | Sections |
|---|---|---|
| Game detail | title row, right-aligned (profile pattern) | Playtime, Completion/HLTB, Achievements, XP |
| History | no new action: the title's existing measurement help sheet gains the sections (its `?` button is itself spec'd) | Playtime, Sessions, XP and quests, Achievements |
| Analytics | above the period content, end-aligned | One per card that is present |
| Collection pace | end of the pace card, after the confidence state, so learning/reliable/missing states keep leading | Pace (or Deadline forecast) |
| Home Today's quest | no new action: the existing details action gets a "How these were recorded" section | Today's figures |

### Per-row evidence moves to the panel in aggregate

Per-row `PlaytimeProvenance` dialogs go away. Two things replace them:

- A row keeps its estimated-portion qualifier inline.
- The panel states the mix for the scope it explains. That is the period total's evidence on Analytics
  (`state.playtimeProvenance`), the game's evidence on Game detail, and the day's on Today's quest.
  History explains mechanisms only, because its list spans many periods.

Per-session cloud-contribution badges and reveals stay unchanged and remain the per-row evidence
surface. Screen-wide `details` move into the matching panel section unchanged: the Game detail Steam
sync time and HLTB save time, and the Collection deadline inputs.

### Profile adopts the shared component

`ProfileStatsAction` becomes an `AboutTheseNumbers` call with the label "About stats" and its existing
three sections. Its visible output is identical, so the profile goldens should not move.

### Strings

Remove `provenance_action` and `provenance_accessibility`, the per-figure action and description. Add
`provenance_about` ("About these numbers") and the section headings. Keep the classification words,
`provenance_marker` and every `*_detail`. Do not reword any copy except where a detail string says
"this figure" and reads oddly in a list. Haptics stay silent: opening the panel is navigation.

## Risks / Trade-offs

- [A player no longer sees one session's exact credit/timing split] → The estimated portion stays
  inline, cloud badges stay, and the panel explains the mechanisms. Restoring a per-row breakdown would
  be a separate change.
- [The panel on Game detail or Analytics becomes long] → Only rendered figures are included,
  same-figure entries are de-duplicated, and the panel scrolls.
- [A qualifier that only made sense next to the classification word, such as "Steam" alone] → Check each
  qualifier against the goldens while re-recording. A qualifier that reads as noise moves to the panel
  instead.
- [Many goldens move at once] → Re-record in the same change, per the repository rule, and review the
  diffs screen by screen.

## Migration Plan

UI only. There is no data migration and rollback is a revert. Build the shared component first,
then migrate one screen at a time with its golden re-record. Delete `ProvenanceDisclosure` last, once
the grep for it returns only the new component.
