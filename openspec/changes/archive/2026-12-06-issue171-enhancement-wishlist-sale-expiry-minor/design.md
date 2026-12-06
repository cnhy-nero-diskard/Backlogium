# Design

## Context

The [price sort change](../archive/2026-11-28-issue171-enhancement-wishlist-price-sort-minor/design.md#storebrowse-source-check-record-2026-11-28)
captured Steam StoreBrowse end times for packages and bundles. The batched appdetails response
supplies the wishlist game price. The deadline lookup corroborates it against a regional package.
Bundles use their own store IDs, purchase options and regional contents. Both features use the
player's existing storefront selection.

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

### Verify bundle identity and membership in batches

Reuse the StoreBrowse client for app-level bundle discovery and exact-bundle quotes. Resolve
the country from the existing override or anonymous Steam metadata, including when every
wishlist game is full price. The countryless game price read can still succeed independently.
The task-based Settings layout exposes the preference under Library & games. If Auto cannot
resolve the country, carry forward only dated cache data and preserve its country label.

Read `purchase_options` in batches for all wanted app IDs. An option with a positive
`bundleid` is a candidate. Deduplicate IDs across the batch and across games, then request the
exact `bundleid` items with purchase options and included items. Check exact identity
(`item_type: 2` and matching ID), visibility, successful status, and membership of the
wishlisted app in the returned regional contents. A package option for the same app can still
supply the game price or deadline under the existing package checks. Use the verified bundle
ID for the canonical Steam bundle link.

The public `bundlelist/{appid}` page corroborates discovery in the tested cases. Its embedded
page state uses the visitor's resolved country, including PH when the request supplied
`cc=us` in the probe. Treat it as source evidence for this design. The refresh uses batched
JSON lookups and avoids opening a listing page for every game.

Publish wishlist entries and game prices as they become available. Run bundle enrichment with
its own coalescing, freshness and retry policy on wishlist open. Use at most the tested
50 app IDs per discovery request, bound the exact-bundle request size and response body, and
give each pass a time budget. Keep successful batches when others fail. Use backoff for
transient failures, honoring any provider retry guidance. On subsequent openings, prioritize
unchecked or stale entries so a large wishlist can finish across passes. Expanding a row,
sorting, changing density and typing a search use cached results. The periodic price sampler
continues to sample game prices. Bundle work can proceed while the live sale-expiry check is pending.

### Keep public bundle observations scoped to their storefront

Store one shareable metadata identity per Steam bundle ID. Associate each wanted app with its
regional discovery result. Store the latest quote, eligibility and typed included contents
with the resolved country, verified currency when available, public price context and
observation time. Scope other provider differences such as realm or localized strings where
they affect the result. Equal currency codes can represent different countries and contents.
Publish old in-flight results only to the scope they requested. Join public cache data only
to the active player's wishlist.

A completed empty result retires earlier associations in that scope. A confirmed removal,
regional restriction or loss of membership retires the affected offer from the count of
available bundles. A failed or incomplete request preserves the last successful results and
their dates for the unresolved items. Use the wishlist's six-hour freshness window as an
upper bound on current bundle observations. Age out a quote earlier when Steam verifies a
component price change at a known instant for that quote. Partial or retained data can be
displayed with its status. The refresh records empty, unavailable and unresolved outcomes
independently. An additive Room migration brings existing installs up with an empty bundle
cache and preserves their game price history and storefront selection.

Source-based ownership checks drive wishlist visibility, the set of apps refreshed, and the
game-price freshness query. A tracked `FAMILY_SHARED` row represents access. A `STEAM_OWNED`
row is evidence of personal app ownership and hides the corresponding wanted entry. Use
this distinction when rendering ownership and wishlist status in bundle contents. Package and DLC license eligibility and
account-specific pricing are determined at Steam checkout. This uses the existing
`game-sources` classification. [Issue #240](https://github.com/cnhy-nero-diskard/Backlogium/issues/240)
tracks broader Steam Families discovery.

### Present the quote with its price basis and typed contents

Use Steam's formatted price with a public price label. For Complete the Set, explain that
Steam adjusts the total for items already owned. For Must Purchase Together, show the
set price and direct the player to Steam to check personal eligibility. Derive the type from
verified bundle data. Incomplete offers can still have a verified title, contents and link.
Distinguish an unavailable quote from zero, and leave unknown prices or discounts explicit.

Use the exact offer's reference basis and percentage when confirmed. The probe found separate
standing bundle, package promotion and combined fields. Only show a reference and
corresponding percentage when their basis is established and Steam permits that presentation.
Valve applies standing bundle discounts to current component package prices. Component
promotions can change the quote at different times. Countdown and Deals first stay tied to
the game's purchase offer. [Steamworks bundle rules](https://partner.steamgames.com/doc/store/application/bundles)

Use distinct app IDs with verified types to count games, DLC and other included content.
Show the parent game for DLC when known, and distinguish package or edition names from
individual titles. Highlight the icon of each owned or wishlisted title, including wanted titles
filtered out of the current Library search. Strike through game and DLC names when the exact app ID
is present in the personally owned library.

For price comparisons, use current public offers in the same storefront and confirmed ISO
currency. Normalize both providers' numeric amounts to a common scale before arithmetic.
`GetPriceStops` supplies a currency code for a known country. Preserve usable Steam-formatted
prices when the currency or numeric evidence is unresolved and omit arithmetic in that case.
To compare a bundle to a base purchase, corroborate the game amount with its exact package
and membership, including for full-price games. Reuse matching package evidence when the
countdown lookup has already obtained it. Show the public price difference only when the
bundle contains the full content of that purchase and the additional content is known.

### Put expansion beneath the game card

Use a separately focusable disclosure with an available count on the game card. In list
density the details flow underneath that game. In either grid density the open details span
the row below the tile group, so long bundle names and separate Steam links have space.
Order the bundle cards by verified amount within the selected storefront, with unranked quotes
at the end. The price uses a differently colored game-price capsule.
The price details action discloses the quote's storefront and basis.
Key the expanded item by app ID to preserve the association during sorting, search and density
changes. Panels expand and collapse from the top. Opening another game's details closes the previous
panel as the selected one opens. A cached-only row
identifies its offers as previously observed and shows dates on retained quotes.
Wishlist-only Library search results use the cached bundle details and retain game relevance
order. The app-ui contract handles overlap with a personally owned or family-shared result.

### Public bundle source checks on 2026-12-05

The credential-free sample at 11:00–11:04 UTC used
`https://api.steampowered.com/IStoreBrowseService/GetItems/v1/` with this URL-encoded
`input_json`, repeated with `country_code: "PH"`.

```json
{
  "ids": [
    {"appid": 1091500}, {"appid": 435150}, {"appid": 373420},
    {"appid": 753640}, {"appid": 1902490}
  ],
  "context": {"language": "english", "country_code": "US", "steam_realm": 1},
  "data_request": {
    "include_all_purchase_options": true,
    "include_best_purchase_option": true,
    "include_included_items": true
  }
}
```

The purchase options and included bundles matched for those apps. Cyberpunk returned
bundle 32470, both Divinity games returned 14169, Outer Wilds returned seven distinct
bundles, and Aperture Desk Job returned a successful item with zero bundle options.
The sampled bundle-list pages returned the same IDs for the base apps and an empty page for
Aperture Desk Job. An invalid app ID also returned an empty listing page.

Repeat the request with `bundleid` items for 32470, 14169, 14052 and 72377 to check the exact
offers. Use `include_related_items` in `included_item_data_request` for component
relationships, such as Phantom Liberty's parent app 1091500.

| Steam bundle | US public quote | PH public quote | Evidence |
| --- | ---: | ---: | --- |
| 32470, Cyberpunk 2077 Ultimate Edition | $33.10 | ₱1,434.37 | Must Purchase Together. One game and one DLC. Steam's PH page showed a reference of ₱3,898.00, a combined 63% discount and a standing 8% bundle rate. |
| 14169, Divinity Original Sin The Source Saga | $59.48 | ₱1,567.92 | Must Purchase Together. Two typed game IDs despite an aggregate count of three. The base games were full price and the bundle had a 30% standing discount. |
| 14052, Outer Wilds Soundtrack Edition | $14.83 | ₱441.40 | Complete the Set. A game and a soundtrack. The US and PH store pages agreed on the public totals. |
| 72377, Starless Expanse Bundle | $28.46 | ₱843.09 | Complete the Set. Two component expiry timestamps for the same bundle quote. |

Exact-bundle probes for Dying Light in US and DE verified both cross-region outcomes.
Bundle 49425 was restricted in DE. Bundle 87952 still had a German quote but its regional
contents omitted app 239140, so it would not qualify beneath that wishlisted game.

The 50-app PH discovery request with `include_all_purchase_options` returned 50 successful
items in 165,409 JSON bytes. StoreBrowse advertised a 120-second HTTP cache. Omitted country
returned no items. Valve's published Web API reference omits StoreBrowse, and the sample
establishes only the tested request size, freshness headers and coverage. The optional
enrichment path tolerates changed or unavailable responses.
[Valve Web API reference](https://partner.steamgames.com/doc/webapi)

`GetPriceStops/v1/` on the same service with `input_json={"country_code":"PH"}` returned
PHP. US, JP, CL and DE returned USD, JPY, CLP and EUR. For JP, the exact Divinity bundle
encoded ¥6,272 as 627200, and appdetails used the same scale for the component game prices.
This evidence supports the checked cases. Display Steam's strings and verify the scale
before doing comparisons in additional currencies.
