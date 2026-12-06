# Proposal

## Why

Wishlist shoppers need to know when a game discount ends and whether a Steam bundle offers a better
purchase. Finish the verified expiry work in [issue #171](https://github.com/cnhy-nero-diskard/Backlogium/issues/171)
and bring bundles into the wishlist as requested in [issue #241](https://github.com/cnhy-nero-diskard/Backlogium/issues/241).

## What Changes

- Use exact game purchase offers for countdowns, date and urgency, with “Sale end unknown” when the deadline is unresolved. Complete the live source check and keep verified expired quotes dated and retained through the next refresh.
- Discover regional Steam bundles for wishlisted games at any game price. Show bundles from lowest to highest verified price, with discounts beside the amount. Expanded contents identify owned and wishlisted titles and link each title to Steam.
- Use the same Auto or country override for sale evidence and bundles. Cache bundle results by identity and storefront so retained quotes keep their original country and date.
- Keep family-shared games eligible for wishlist prices and bundles until the player personally owns them. Show the basis of public quotes and compare prices only when Steam supplies comparable offers.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `wishlist` gains verified sale expiry that survives a refresh and regional bundle discovery, pricing, and presentation.

## Impact

Effective-price sorting shipped in `issue171-enhancement-wishlist-price-sort-minor`, and countdown
implementation merged in [PR #228](https://github.com/cnhy-nero-diskard/Backlogium/pull/228).
This change builds on those game offers and the storefront destination in
`issue234-uipolish3-enhancement-settings-navigation-minor`. Bundle discovery adds public Steam
StoreBrowse lookups, an additive local cache and a detail row in the Library wishlist.

Ownership-aware totals, a local bundle watchlist and alerts, price history, a Bundle Deals
view, and purchase optimization are follow-up milestones.
