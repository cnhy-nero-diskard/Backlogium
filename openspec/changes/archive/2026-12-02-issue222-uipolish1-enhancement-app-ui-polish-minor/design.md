# Design

## Context

Home, History, and Analytics share a recovery explanation. History's local projection already carries each allocation date, and funded timing records retain their host session IDs. Game Detail uses a shared list for the full route and collection overlay. The app shell currently places its Material navigation bar in Scaffold's bottom slot, so content stops before that bar.

The offline emulator audit used the published sample library with added synthetic activity. It reproduced the previous-day estimate label, the clipped estimate sheet at 150% text, and repeated 315-minute Home accounting. The ticket audit also covers a busy Cloud Activity view. See the [restored-library issue comment](https://github.com/cnhy-nero-diskard/Backlogium/issues/222#issuecomment-7249625320).

## Goals / Non-Goals

- Improve the default reading order of each screen and leave evidence available at the amount or action it explains.
- Keep the local ledger and gamification engine authoritative. The work is at the presentation and navigation boundaries and uses the existing visibility, account, and timing policies.
- Establish shared shell, typography, and feedback conventions that the Analytics and Settings proposals can adopt.

## Decisions

### Repair the shared estimate projection first

Carry the credited date from each allocation through the shared explanation alongside the frozen observation window and zone. Use it for single-day placement and targeted-date copy. Keep the multi-day window, recovered amount, and the displayed share distinguishable. Treat contribution identity, method, and single-day credited date as grouping inputs where the existing projection supplies them. Equal window dates and amounts can describe different contributions.

Give the explanation a bounded scrollable body and a reachable dismissal footer. This handles arbitrarily many entries at enlarged text. Omitting later entries would hide material evidence, and changing the observation date in the recovery model would lose useful provenance.

### Reuse the established Game Detail visit and actions

Move the favorite control into the shared title row. Keep the title flexible beside recency and other badges. Render pending, committed, and failed states from the existing favorite controller, and use the shared reduced-motion setting for a pop on a successful change during the visit. Preserve a retry on failure. Route Steam and hide through the existing actions and confirmation, with one action group that can wrap at large text. Place the existing transient Steam player count over banner art and use a legible scrim and artwork fallback. Make the imported/tracked distinction available in playtime detail. Retain the rarity ceiling, rounding, and population caveat alongside short placement copy.

Save achievement direction with the existing detail-visit lens. The two sort chips select the field. A newly selected field starts in its existing default direction, and the icon reverses that field's known values. Reversing the entire list would also reverse unknown-value placement and deterministic ties, so apply direction only to the known sort key.

### Put daily activity and collection membership ahead of explanations

Use the existing account/date-keyed daily activity projection for the Home summary and details. Give the game row a single detail action and the estimate control its own focus and touch target. Use already available art or a stable placeholder. Show exact credit, Focus amount, and discrepancies in a concise disclosure with a visible cue when totals differ. This keeps the default rows short while the accounting contract remains inspectable. Keep Home collapse, scroll, and return tied to the current account and date.

Use the shared Smart Collection card on Home and Collections. Supply enough artwork metadata for the next unshown member. Keep the overflow tile within the showcase and count every member after the fully shown covers, including the member pictured on that tile. One stable snapshot supplies the count, order, covers, and destination. Put full rules in the member view, and use resource-backed captions and a named lock in the card. The positive current-equals-longest check only affects streak presentation.

### Keep History date navigation bounded

Use the existing coherent dated projection and derive the game bar as the visible credited game minutes divided by the positive visible day total. Keep stored daily credit and the stored Focus figure distinct from that denominator. Group same-date funded shares with their known hosts and continue to keep cross-date shares on the credited date. Nest evidence and reconciliation under explicit controls so the timeline remains readable. A share may retain a different date from the session's approximate start.

Scroll to a loaded date using the History list state. For an older date outside the window, open a focused one-day result using the bounded local activity read, retaining the list state on return. Repeatedly expanding the loaded range could read years of unrelated data. Revalidate the account and game target for the selected date. Render empty and progress-only results distinctly.

Move reader status to the top of Cloud Activity, keep only populated contribution groups, and bind the visible Show session action to the exact date, game, and session. Reuse the current reveal target and scrolling behavior, with a brief highlight or a static treatment for reduced motion. Keep the unavailable fallback if the row disappears.

### Let content pass under the navigation capsule

Place the capsule over the top-level content in the shell. Apply the system inset once and give each scrollable destination a bottom content clearance that lets its final interactive row clear the capsule. Use the current destination as the source for selected state and bar visibility. Pushed routes use their ordinary system inset and Back behavior.

Use Material theme tokens and restrict the glass treatment to the capsule region. A real backdrop blur needs to sample the content behind the capsule. Blurring the bar itself also blurs its icons and text. Use a translucent tonal surface and scrim when backdrop blur is unavailable or costly. Test icon and selected-state clarity over both light and dark content. At large font scaling, prioritize complete accessible names, legible layout, and usable touch targets.

Prefer the heart's committed state and similar direct feedback for simple toggles. Use a single transient confirmation for suitable completed actions. Keep actionable failures, ongoing work, and persistent disclosures in context.

## Risks / Trade-offs

- Narrow layouts can force title, button, or tab wrapping → Verify long titles, localization, maximum text, touch targets, and clipping before batch capture.
- Funding and reconciliation may look like duplicate play → Assert the visible total and row amounts independently against the same canonical date, including mismatches and progress-only dates.
- A floating surface may obscure actions → Verify all five destinations, both system navigation modes, and return from pushed screens with real scrolling content.
