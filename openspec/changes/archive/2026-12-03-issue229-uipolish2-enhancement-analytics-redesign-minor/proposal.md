# Proposal

## Why

Analytics buries the selected period and trend below repeated totals and an independently scoped Momentum card. In the yearly chart, highlighting August can leave the details on a date in December.

## What Changes

- Lead with the period control, one selected-period playtime summary and a comparable change when available, and the trend. Keep earlier, later, and current navigation close to the period and distinguish rolling durations from calendar periods.
- Keep the trend highlight and selected date in sync. Use compact navigation for weekly and monthly buckets, put the selected day's figures and games directly below the trend, and make the exact-date calendar available on demand.
- Consolidate game rankings and combine session counts and duration distribution with weekday and time-of-day patterns. Make achievements, records, fixed-week Momentum, and lifetime sections easy to distinguish.
- Put coverage, estimate, and quest denominator labels near the metric they qualify. Use readable unavailable states and an accessible explanation for detailed methodology.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-ui` — period-first Analytics layout, synchronized chart and date inspection, consolidated presentation, and evidence disclosure.

## Impact

Analytics Compose presentation, chart selection state, localized copy, and visual and interaction baselines. Continue to use the existing local snapshot, period bounds, and play-insights definitions for comparisons, rankings, timing, and attribution.

Series `uiPolish`, position 2. The prerequisite `issue222-uipolish1-enhancement-app-ui-polish-minor` supplies shared estimate disclosure, navigation, and feedback. The Analytics inspection state can be developed independently of Settings navigation.

Source [#229](https://github.com/cnhy-nero-diskard/Backlogium/issues/229). The shared direction is tracked in [#222](https://github.com/cnhy-nero-diskard/Backlogium/issues/222).
