# Design

## Context

Analytics already has one bounded local snapshot for the window and its comparisons, and a separate fixed-week Momentum source. The current Compose trend tracks the exact date and grouped bucket separately. In the offline audit, selecting August in the year chart highlighted August while the day inspector still described December 2. The existing accessibility regression test encodes those independent selections.

## Goals / Non-Goals

- Make window, trend, and exact-date inspection readable in the first part of the screen with equivalent touch, keyboard, and screen-reader actions.
- Keep the selected-period snapshot authoritative for figures and use the existing play-insights definitions for recorded play, timing availability, comparisons, and quest coverage.

## Decisions

### Put period, summary, and trend in reading order

Use a short period chooser with a readable date range and compact earlier, later, and current actions. Draw the trend directly after a compact overview of total and eligible comparison. Use the existing bounds and comparability logic, including equal elapsed spans when required and suppression for incomplete or nonpositive baselines. Keep represented bounds and comparison labels attached to the snapshot they describe while a new period loads. Retain featured-game identity and fallback wherever a leading-game insight appears. Putting Momentum above the period controls would keep a fixed scope in the wrong part of the screen. Move it after the trend and inspected day, with a compact empty state and its own dates.

### Derive the highlighted bucket from an inspected date

Keep a single valid local date for the displayed snapshot and derive the daily highlight or enclosing weekly or monthly bucket from it. When a player selects a bucket, preserve the date if it belongs to that bucket, otherwise choose its most recent active date, falling back to the latest represented quiet date. The calendar can pick any represented exact date and updates the trend and inspector together. Compact previous and next bucket actions are an alternative to precise touch and the current column of bucket buttons. Day actions step to adjacent represented dates, including quiet dates, and stay within the selected bucket in grouped mode. Calendar selection can move directly to another bucket.

Make the selected bucket range and total readable near the chart. Put the selected day's time, stored goal outcome, and game split immediately underneath. Open the calendar on demand and let month browsing leave selection alone until an exact date is chosen. Preserve an inspected date across a refresh when it still belongs to the displayed snapshot, and clear stale selection on account change. A quiet represented date remains inspectable with a zero recorded total, while unavailable quest evidence has its own label.

### Use the same dated evidence for trends and disclosures

Draw daily bars for shorter spans, calendar-week aggregates for 90 days, and calendar-month aggregates for a year. Aggregates keep the represented portion of partial buckets. The active-days-only option affects daily plotting only. Show omitted intervals on the time axis and in accessible text. When the inspected date is inside an omitted interval, label its exact date with a selected-gap marker on the axis and leave neighboring bars unselected, including for leading and trailing gaps. Direct chart selection acts on plotted marks. Toggling the filter moves the indicator between the gap and the selected day's zero-minute axis position while the inspected date and its details stay in place. Use represented dates for day navigation and its boundary controls in either mode.

Use the shared estimate disclosure at the affected total or game value. Keep session metrics restricted to their current timing and eligibility rules. A timing section can still be unavailable when the chart and game totals include credited play. Expose what each quest denominator represents, including available outcomes and missing coverage, and preserve the distinction between current Focus membership and historical quest credit.

### Consolidate the existing insight presentations

Use the existing canonical play-mix ranking for one Most Played list with aligned minutes, shares, and a remaining share. Place session counts and durations, duration distribution, and weekday/time-of-day patterns together. Keep matrix headings aligned with values and expose the same data in readable text for accessibility. Give windowed achievements and records a named disclosure and keep current/longest streaks and all-time rarity in their own lifetime section. Use separate presentation blocks only when their evidence or scope differs.

Use one chart-led playtime panel with an estimate segment in each affected trend bar. Make the game ranking a proportional bar chart and show the session heatmap beside the session metrics on the main screen. Group genre, achievement, and record disclosures beneath one visible date range. Keep evidence details attached to their values and make icon actions accessible by name.

Use a donut for genre mix and a centered bar chart for changes in genre share. Keep Unknown separate from the smaller tagged genres and put exact minutes, full breakdowns, and coverage rules in the info dialog.

## Risks / Trade-offs

- Bounds, chart highlight, and details may update in different frames → Test year and 90-day cross-bucket changes, rapid period changes, and retained snapshots during refresh.
- Dense values or unlocalized period labels can consume the first viewport → Exercise 360 dp at 130% text, and verify first-load period and trend at standard sizing in both themes.
- Consolidation can erase meaningful differences in eligibility → Use allocation-only, quiet, mixed, missing-metadata, and empty windows to verify coverage labels and existing attribution.
