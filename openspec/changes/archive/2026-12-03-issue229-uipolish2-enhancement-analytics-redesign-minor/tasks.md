# Tasks

## 1. Reorder the Analytics overview

- [x] 1.1 Capture current populated, quiet and empty Analytics fixtures in both themes, including an earlier month selection in the yearly chart and the current 360 dp large-text layout. Use realistic local data or synthetic fixtures with mixed credited and timed activity.
- [x] 1.2 Bring the period chooser, selected-period total and comparison, and trend into the first viewport at standard sizing. Reuse period navigation, represented bounds, and comparison rules. Verify all configured rolling and calendar choices, Earlier/Later/Current, empty and incomplete periods, refresh labeling, and wrapping at 360 dp and 130% text.
- [x] 1.3 Move Momentum below the selected period and trend details, with a compact learning and no-results state. Verify its completed-week date range does not change when the main period changes and capture the first viewport and Momentum empty state in both themes.

## 2. Unify trend and date inspection

- [x] 2.1 Bind the plotted bucket and day details to a single inspected date. Replace the independent-selection regression with cases for August versus December, an older bucket, a quiet bucket, a clipped first or last bucket, and eventual refresh or account replacement. Verify 30-day, 90-day and yearly trend scopes.
- [x] 2.2 Add compact accessible bucket and date controls and the on-demand calendar. Test date and group selection in both directions, month browsing, clear active/quiet/selected states, adjacent-day navigation through quiet dates in both directions, boundary actions, and keyboard or TalkBack access without chart gestures.
- [x] 2.3 Place the selected date's time, stored goal outcome, games and estimates directly below the trend. Show omitted dates on the daily time axis and in text. Test calendar and day navigation into a selected gap, including a leading or trailing gap, and toggle the filter both ways with that quiet date selected. Verify the exact date and accessible marker or zero-minute position, no neighboring highlight, missing outcome, estimated minutes and gap boundaries, and capture the selected-date and grouped-trend states at normal and enlarged text.

## 3. Consolidate insights and qualify evidence

- [x] 3.1 Combine play mix and Most Played into a single ranking with aligned amounts, shares, and remaining share. Verify tied ranks, hidden games, estimates, absent metadata, and selected-period scope.
- [x] 3.2 Combine session statistics, duration distribution and weekday/time-of-day patterns. Make matrix headers and textual equivalents readable. Test allocations without sessions, a mixed timing period, open and finalized evidence, and an overnight session with the existing start-date attribution.
- [x] 3.3 Give achievements, records, and lifetime figures distinct scope and reachable details. Label quest denominators, Focus membership basis, estimated totals, and unavailable coverage at their values. Verify relevant disclosure actions and actual denominators, and capture populated, mixed, and unavailable insights in both themes.

## 4. Verify the integrated Analytics screen

- [x] 4.1 Verify offline Android navigation and period/date coupling on the GPU-verified emulator with explicit device targeting. Compare before and after for 30-day, 90-day, yearly, quiet, mixed-evidence, missing-metadata, and empty windows, including 360 dp at 130% text and accessible navigation.
- [x] 4.2 Re-record affected Analytics and shared screenshot baselines in the implementation change. Run Roborazzi verification and the targeted Analytics window, selection, evidence, Compose, and Momentum regressions.
