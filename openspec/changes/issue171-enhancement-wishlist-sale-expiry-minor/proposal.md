# Proposal

## Why

Wishlist prices show how much a discount saves, but shoppers need the offer's expiration date to decide when to buy. [Issue #171](https://github.com/cnhy-nero-diskard/Backlogium/issues/171) remains open after `issue171-enhancement-wishlist-price-sort-minor` shipped sorting independently.

## What Changes

- Show the local expiration date and time and a countdown for a current discount backed by verified offer-level evidence. Show “Sale end unknown” for current discounts without that evidence.
- Keep a dated last-seen price after expiry, and remove the old discount from current price groups and Deals first priority.
- Persist deadline evidence with its price observation and qualify the production source separately.
- Detect the anonymous storefront Steam selects by default and expose a manual storefront override and return to Auto at the canonical destination for the active Settings layout.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `wishlist` gains evidence-backed expiration dates and text-based countdown urgency.

## Impact

The expanded wishlist and its Library search results share the same sale display. Existing price observations remain readable after an additive Room migration. Production deadline ingestion requires a qualified source.
