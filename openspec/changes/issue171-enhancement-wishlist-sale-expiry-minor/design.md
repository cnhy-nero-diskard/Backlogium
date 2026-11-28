# Design

## Context

The [price sort change](../archive/2026-11-28-issue171-enhancement-wishlist-price-sort-minor/design.md#storebrowse-source-check-record-2026-11-28) captured Steam StoreBrowse end times for packages and bundles. The batched appdetails response is still the source of the wishlist price and does not identify its purchase option or resolved storefront.

## Decisions

### Keep expiry on the price observation

Add optional deadline evidence to the append-only price observation, storing the end and validation times as UTC epoch milliseconds alongside the source, storefront and offer identifier. Existing rows start with no deadline. A replacement price starts with its own evidence. Keeping both in one row avoids borrowing a previous sale's expiry when an offer is repriced or the lookup is incomplete.

Reuse the wishlist's local expiry flow. Schedule emits at deadline freshness, expiry, urgency and displayed countdown boundaries. At zero, retain the original price and date and let the existing freshness grouping and Deals first sort move it out of the current group. Use the device's time zone for the date and time and the existing warning and error colors for urgency. Below one minute, display “<1m left”.

### Qualify live deadline ingestion separately

As of 2026-11-28 16:08 UTC, the public Steam pages for Outer Wilds in US and PH show a December 5 promotion for package 221672, and each page exposes the same package and UTC deadline in its embedded StoreBrowse cache together with the resolved country. Omitting the country lets the page resolve PH in this probe. Divinity: Original Sin 2 in PH shows the base package 207600 in its purchase box, while the embedded best purchase option is bundle 14169. This demonstrates why a best option or an amount match is insufficient. The page cache is an undocumented implementation detail with uneven package coverage. Valve's published Web API reference omits StoreBrowse. The documented IsThereAnyDeal API accepts a country and has nullable deal expiry and Steam app, package and bundle identifiers for lookup. It requires a separate API key, and the availability and correspondence of exact, fresh Steam offers remain unverified.

- Steam probe URLs were `https://store.steampowered.com/app/753640/?l=english&cc=us`, the same with `cc=ph` and with no `cc`, and `https://store.steampowered.com/app/435150/?l=english&cc=ph`.
- Inspect the purchase box's `subid`, adjacent sale text and `apppage-store-browse-cache` payload. The Divinity probe's base package displayed “Offer ends 30 November”. Outer Wilds' offer end was `1796493600` Unix seconds and the US and PH payable amounts were 1249 and 36247 in minor units.
- Sources are the [Valve Web API reference](https://partner.steamgames.com/doc/webapi) and the [IsThereAnyDeal API schema](https://github.com/IsThereAnyDeal/API/blob/master/dist/openapi.yaml).

IsThereAnyDeal's public records list Steam package 221672 for Outer Wilds and package 207600 for Divinity, with US and PH coverage. Its documented price response carries a shop, price, timestamp, nullable ISO date-time expiry and URL, while package lookup is separate. The price response alone cannot confirm which Steam package produced the deadline. The documented GG.deals price endpoint supports package lookups but returns price aggregates without expiration and does not list PH as a supported country. [Outer Wilds products](https://isthereanydeal.com/game/outer-wilds/products/), [Divinity package](https://isthereanydeal.com/product/018d9386-4f80-722b-a264-f60818c6e3f7/), [GG.deals Prices API](https://gg.deals/api/prices/).

The current appdetails path keeps its existing batch size and request cadence. Before wiring a production producer, confirm a supported source can supply the same regional price and exact offer together or supply an exact join key. Verify two storefronts, a bundle decoy, a no-country request, freshness and coverage bounds, and the offer through expiry. Keep requests bounded to wishlist refreshes. If evidence is absent or ambiguous, the date stays unknown. No country is inferred from the Steam profile or currency.
