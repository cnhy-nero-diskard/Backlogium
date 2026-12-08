# Figure provenance inventory

## Analytics

| Figure | Classification | Inputs and scope |
| --- | --- | --- |
| Period, trend, calendar, inspected day and game totals | Tracked | Canonical dated credits for visible games. Unlinked activity follows the local session start date. Funded activity follows its credited date. The placement split describes evidence for those same minutes. |
| Family Sharing subtotal | Tracked | Dated credits for games currently listed as Family Sharing. Historical quantity sources come from the stored evidence. |
| Most-played order, play mix, shares, averages, active days, and changes | Inferred | Ranked and compared from the displayed credits and date windows. Active-day averages divide by positive dated days. |
| Focus totals | Tracked | The credit or settings scope named by the figure. The current Focus view groups tracked minutes by today's visible Focus set. |
| Focus shares, quest outcomes and counts, lifetime streaks | Inferred | Shares use the labeled Focus and visible totals. Quest counts use stored outcomes from the applicable daily rule. Streaks use the app's stored streak progress. |
| Finished session count, average, median, longest and duration bands | Inferred | Finished positive-duration sessions selected by estimated local start. Unknown-time allocations cannot supply session shape. |
| Time of day, peak and weekday matrix | Inferred | Minutes bucketed by estimated local session start. Delayed Steam discovery can fall near an earlier check. Available post-play or cloud observations can improve the boundary. |
| Genre distribution and drift | Inferred | Dated credits apportioned among cached Steam genre tags, with unknown tags represented explicitly. Drift compares the applicable earlier period. |
| Achievement activity and period comparison | Inferred | Counts of Steam-dated unlocks and locally observed completion events in the respective windows. Dates with no qualifying evidence stay unknown. |
| Achievement tiers and rarity counts | Inferred | Applies app rarity tiers to the saved Steam percentage snapshots. Lifetime totals span available library history. |
| Global percentages in rarity details and records | Observed | Steam global unlock percentages saved at sync. An earned snapshot can differ from the current observation. |
| Records and momentum | Inferred | Records select extremes from dated credits, session shape, return gaps or stored rarity. Momentum ranks gains across two fixed seven-day periods of completed local days. |
| Minutes pending date placement | Tracked | Credited Steam minutes held outside the dated charts until a date can be assigned. |

## History

| Figure | Classification | Inputs and scope |
| --- | --- | --- |
| Day, game, session and funded-share amounts | Tracked | The same dated credits and active placement facts used by Analytics. Funded shares follow their frozen credited dates and appear in totals once. Unlinked session remainders follow local starts. |
| Dated recovery with unavailable clock time | Tracked | The credited amount comes from Steam's counter. The estimate explanation distinguishes the selected day's allocation from the recovered window total and names its attribution method. |
| Approximate session start | Inferred | The app's current session boundary, using the recorded timing contribution where available. |
| Focus credit | Tracked | The stored Focus amount or reconstructible dated credit, with each scope labeled. |
| Focus difference | Inferred | The arithmetic difference between the stored amount and reconstructible dated credit. |
| Daily quest status and achievement counts | Inferred | The stored outcome of the daily quest rule and the count of Steam-reported unlocks for the local date. |
| Unlock dates | Observed | Steam-reported unlock timestamps displayed as local dates when a timestamp is available. |

## Game detail and collection Personal Pace

| Figure | Classification | Inputs and scope |
| --- | --- | --- |
| Owned lifetime playtime and Steam last played | Observed | Steam's most recently synced lifetime counter or last-played time. The lifetime duration has no day-by-day distribution. |
| Imported and app-tracked playtime | Tracked | Frozen imported Steam quantity and canonical tracked minutes. Import transfer can change the split while preserving credited quantity. |
| Shared-game displayed total with a manual amount | Inferred | The app adds a user-entered estimate to tracked play. The tracked component stays Tracked and the manual component stays Inferred. |
| HLTB lengths and current Steam player count | Observed | The saved HowLongToBeat estimates and the latest successful Steam current-player observation, respectively. |
| Achievement percentage and unlock time | Observed | The current or saved earned Steam global percentage and the Steam-reported unlock timestamp. An earned percentage describes a snapshot taken at sync. |
| Achievement progress, rarity standing, tier, and XP | Inferred | Counts and app calculations using synced achievement state, rarity observations and the applicable XP rules. |
| Personal Pace, remaining work, horizon and deadline capacity | Inferred | Recent eligible tracked play and active-day frequency, the applicable HLTB basis minus credited play, and the available time through the deadline where applicable. Learning and missing input states limit the forecast. |
