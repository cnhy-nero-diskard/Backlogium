# Proposal

## Why

Wishlist shoppers use price and time left to decide when to buy. Effective-price sorting shipped in
`issue171-enhancement-wishlist-price-sort-minor` and the countdowns merged in [PR #228](https://github.com/cnhy-nero-diskard/Backlogium/pull/228).
[Issue #171](https://github.com/cnhy-nero-diskard/Backlogium/issues/171) remains open for live source qualification and verification of the first refresh after expiry.

## What Changes

- Show the local expiration date and time and a countdown for a current discount backed by verified offer-level evidence. Show “Sale end unknown” for current discounts without that evidence.
- Keep a dated last-seen price after expiry, including when the next refresh replays the expired quote. Only a current offer can return the entry to current price groups and Deals first priority.
- Persist deadline evidence with its price observation and qualify the production source separately.
- Detect the anonymous storefront Steam selects by default and expose a manual storefront override and return to Auto at the canonical destination for the active Settings layout.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `wishlist` gains evidence-backed expiration dates, accessible countdowns, and expiry that survives a refresh.

## Impact

The expanded wishlist and its Library search results share the same sale display. Existing price observations remain readable after an additive Room migration. Production deadline ingestion requires a qualified source.
