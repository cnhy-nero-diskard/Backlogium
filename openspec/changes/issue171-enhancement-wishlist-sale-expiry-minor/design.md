# Design

## Context

The [price sort change](../archive/2026-11-28-issue171-enhancement-wishlist-price-sort-minor/design.md#storebrowse-source-check-record-2026-11-28) captured Steam StoreBrowse end times for packages and bundles. The batched appdetails response is still the source of the wishlist price and does not identify its purchase option or resolved storefront.

## Decisions

### Keep expiry on the price observation

Add optional deadline evidence to the append-only price observation, storing the end and validation times as UTC epoch milliseconds alongside the source, storefront and offer identifier. Existing rows start with no deadline. A replacement price starts with its own evidence. Keeping both in one row avoids borrowing a previous sale's expiry when an offer is repriced or the lookup is incomplete.

Reuse the wishlist's local expiry flow. Schedule emits at deadline freshness, expiry, urgency and displayed countdown boundaries. At zero, retain the original price and date and let the existing freshness grouping and Deals first sort move it out of the current group. Use the device's time zone for the date and time. A separate card footer carries the expiry and countdown, with red text below 24 hours, yellow text from 24 through 48 hours, and the default text color above 48 hours. Below one minute, display “<1m left”. The price area leaves out the current observation date. Retained prices keep their original date in a “Previous price” label. The section heading identifies the games as wishlisted.

### Qualify live deadline ingestion separately

As of 2026-11-28 16:08 UTC, the public Steam pages for Outer Wilds in US and PH show a December 5 promotion for package 221672, and each page exposes the same package and UTC deadline in its embedded StoreBrowse cache together with the resolved country. Omitting the country lets the page resolve PH in this probe. Divinity: Original Sin 2 in PH shows the base package 207600 in its purchase box, while the embedded best purchase option is bundle 14169. This demonstrates why a best option or an amount match is insufficient. The page cache is an undocumented implementation detail with uneven package coverage. Valve's published Web API reference omits StoreBrowse. The documented IsThereAnyDeal API accepts a country and has nullable deal expiry and Steam app, package and bundle identifiers for lookup. It requires a separate API key, and the availability and correspondence of exact, fresh Steam offers remain unverified.

- Steam probe URLs were `https://store.steampowered.com/app/753640/?l=english&cc=us`, the same with `cc=ph` and with no `cc`, and `https://store.steampowered.com/app/435150/?l=english&cc=ph`.
- Inspect the purchase box's `subid`, adjacent sale text and `apppage-store-browse-cache` payload. The Divinity probe's base package displayed “Offer ends 30 November”. Outer Wilds' offer end was `1796493600` Unix seconds and the US and PH payable amounts were 1249 and 36247 in minor units.
- Sources are the [Valve Web API reference](https://partner.steamgames.com/doc/webapi) and the [IsThereAnyDeal API schema](https://github.com/IsThereAnyDeal/API/blob/master/dist/openapi.yaml).

IsThereAnyDeal's public records list Steam package 221672 for Outer Wilds and package 207600 for Divinity, with US and PH coverage. Its documented price response carries a shop, price, timestamp, nullable ISO date-time expiry and URL, while package lookup is separate. The price response alone cannot confirm which Steam package produced the deadline. The documented GG.deals price endpoint supports package lookups but returns price aggregates without expiration and does not list PH as a supported country. [Outer Wilds products](https://isthereanydeal.com/game/outer-wilds/products/), [Divinity package](https://isthereanydeal.com/product/018d9386-4f80-722b-a264-f60818c6e3f7/), [GG.deals Prices API](https://gg.deals/api/prices/).

The appdetails path keeps its existing batch size and request cadence. The qualification
sample checks both storefronts, a bundle decoy, a no-country request, freshness and coverage
bounds, and the offer through expiry. If evidence is absent or ambiguous, the date stays
unknown. No country is inferred from the Steam profile or currency.

### Exact package lookup probe (2026-11-28 16:29 UTC)

Steam's package endpoints can establish offer identity independently of the existing app-level
price. For each storefront, send one credential-free request to
`https://api.steampowered.com/IStoreBrowseService/GetItems/v1/` with this URL-encoded
`input_json`, substituting `PH` on the second run.

```json
{
  "ids": [{"packageid": 221672}, {"packageid": 207600}, {"bundleid": 14169}],
  "context": {"language": "english", "country_code": "US", "steam_realm": 1},
  "data_request": {"include_all_purchase_options": true, "include_best_purchase_option": true}
}
```

Select the item with `item_type: 1` and the exact package ID, then its purchase option with the
same `packageid` and no `bundleid`. Both exact packages reported one distinct future Unix-seconds
deadline. For each package and storefront, request
`https://store.steampowered.com/api/packagedetails?packageids=221672&cc=us`, substituting the
package ID and country. The package details listed exactly the expected app, returned the ISO
currency, and agreed with StoreBrowse on final and original minor units and percent discount.

| Package and app | US final / regular | PH final / regular | Discount | UTC end |
| --- | --- | --- | --- | --- |
| 221672, Outer Wilds (753640) | USD 1249 / 2499 | PHP 36247 / 72495 | 50% | 2026-12-05 18:00 |
| 207600, Divinity: Original Sin 2 (435150) | USD 1124 / 4499 | PHP 30998 / 123995 | 75% | 2026-11-30 18:00 |

The separate Divinity bundle 14169 was cheaper in both storefronts. An additional app-level
StoreBrowse probe found an Outer Wilds bundle with two different deadlines. The package ID and
item type therefore matter even when prices or some deadlines happen to agree. The successful
responses advertised a 60-second HTTP cache for package details and 120 seconds for StoreBrowse.
The package-details endpoint rejected a comma-separated pair with HTTP 400, even with
`filters=price`. StoreBrowse with no country returned an empty list, including with
`steam_realm: 1`. The multi-app appdetails request with
`filters=price_overview,packages,package_groups` also returned HTTP 400.

### Use exact package evidence with an Auto storefront

The Steam homepage, search page and Outer Wilds app page returned `country_code: PH` in
`data-userinfo` without a country parameter, account ID or API key. The anonymous appdetails
price used PHP. This is Steam's selected anonymous storefront. Signed-in purchasing country
comes from the account, so Settings offers a country-code override. Account & sync owns it
in the four-group layout. With the task-based Settings layout, the app-settings contract
assigns its sole destination. The active layout determines placement independently of
implementation or archive order. A saved override takes precedence over Auto. Changing
the selection invalidates the next-on-open refresh gate.

Auto leaves the ordinary price request anonymous and reads at most 96 KiB of the public
homepage when a discounted amount can be verified. The follow-up checks discounted entries in
batches of 50 in the resolved country. Each app needs a unique default purchase option with
matching initial and final amounts and discount, and a single future deadline. Auto checks the
currency and amounts with a batched appdetails read in the resolved storefront. An explicit
override already supplies the region of the initial price request.

A second StoreBrowse batch requests the exact package IDs with `include_included_items`. The
package must identify the wishlisted app as a member and corroborate the app purchase option's
price and deadline. A legitimate package can contain additional games or DLC. The app
displays the exact package's quote together with its own deadline. The ordinary price remains
usable when a check fails.

The lookups use first-party Steam endpoints outside the published Web API reference. Enrichment
has a ten-second coroutine budget and retains successful earlier batches. Reject explicitly
stale HTTP evidence and expired timestamps.
The measured cache headers are bounds on response caching. Live provider behavior through
expiry and coverage outside the tested storefronts remain part of source qualification.

The Android preview verified that saving PH and returning to Auto each updates the setting.
The next wishlist refresh under Auto displayed live expiration dates and countdowns.

The follow-up coverage check on 2026-11-28 found that the initial 24-app cap skipped 16 of 40
discounts. Five more were rejected because their purchase package included extra content.
A PH probe verified all 40 offers with the app quote, exact package quote, and package
membership batches. Steam listed DREDGE with the Blackstone Key DLC in package 1114568 and
Metal Gear Solid V: The Phantom Pain with Ground Zeroes and DLC in package 132479.
After installing the batched lookup, a fresh Android wishlist read under Auto stored verified
deadlines for all 40 current discounts in the sample.

### Follow the same package across expiry

At 11:00 UTC on 2026-12-05, repeat the exact-package probe above and request
`/api/appdetails?appids=435150,753640&filters=price_overview` on the Steam Store with
`cc=us`, `cc=ph` and no country. Both exact packages still listed their original apps.

| Exact package | US payable | PH payable | StoreBrowse deadline |
| --- | ---: | ---: | --- |
| Divinity: Original Sin 2 (207600) | USD 4499 | PHP 123995 | No active discount after 2026-11-30 18:00 UTC |
| Outer Wilds (221672) | USD 1249 | PHP 36247 | 2026-12-05 18:00 UTC, still active at probe time |

The Divinity bundle (14169) still advertised its 30% standing bundle rate. The no-country
appdetails request returned PHP, and StoreBrowse without a country returned zero items.
StoreBrowse advertised `max-age=120`, package details `max-age=60`, and appdetails
`max-age=3600`. All sent a contemporaneous `Date` and omitted `Age`. The November and December
Divinity observations bracket the expiry. A sample close to a subsequent live boundary is still
needed to measure how quickly the sources agree as their caches turn over.

The repository already projects a verified expired price as retained using the local clock.
The first refresh can replace it with a newly dated appdetails observation if Steam serves the
old discount while StoreBrowse has rolled over. Use the last verified observation for that
app and resolved storefront to recognize this case. Compare currency, amounts and discount and
check the response's freshness or corroborate the current purchase option. If the response
replays the old quote and its validity after expiry is unresolved, retain the previous amount
and date. A fresh regular quote or positive evidence of a current offer permits replacement,
including a later sale at the same price. Each replacement needs its own deadline evidence.
