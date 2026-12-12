# Spec Delta

## MODIFIED Requirements

### Requirement: Wishlist section
The Library SHALL present the player's wishlisted games in a Wishlist tab beside a Your games tab,
with their artwork, name, current price, and any active discount. The wishlist SHALL be reachable in
one action from Library without displacing the owned-library lists: no wishlist content SHALL appear
within Your games. Wishlist entries SHALL be visually distinguishable from owned games so the two
are never mistaken for one another. Its entries SHALL follow the Library's own density control
rather than keeping a presentation of their own.

#### Scenario: Viewing the wishlist
- **WHEN** the player selects the Wishlist tab
- **THEN** their wishlisted games are listed with artwork, name, and price where one is available

#### Scenario: Focus leads Your games
- **WHEN** the player views Your games with a configured wishlist of any size
- **THEN** no wishlist entry, count, or header precedes or follows the owned sections, and Focus is
  the first section after Library's controls

#### Scenario: Tabs offered only with a wishlist source
- **WHEN** Steam credentials are not configured
- **THEN** Library shows no tab row and presents the owned library alone

#### Scenario: Independent scroll position
- **WHEN** the player scrolls one tab, switches to the other, and switches back
- **THEN** each tab resumes at its own previous position

#### Scenario: Discount shown
- **WHEN** a wishlisted game is discounted
- **THEN** the entry shows the discounted price and that a discount is active

#### Scenario: Discount at the densest layout
- **WHEN** the Library is at its most compact density
- **THEN** the discounted price is still shown, and the discount is conveyed by the price's own
  treatment rather than spelled out, while remaining available to assistive technology

#### Scenario: Not mistaken for owned games
- **WHEN** wishlist entries are presented
- **THEN** they are distinguishable from owned-library entries without relying on colour alone

#### Scenario: Density applies to the wishlist too
- **WHEN** the player changes the Library between its list and grid densities
- **THEN** wishlist entries change with it, and remain distinguishable from owned entries at every
  density, by whatever means that density affords

#### Scenario: Owned lists unaffected
- **WHEN** the wishlist tab exists
- **THEN** the owned-library lists, their sorting, grouping, density, and search behave exactly as
  they do today within Your games

#### Scenario: Owned-only controls stay with owned games
- **WHEN** the player views the Wishlist tab
- **THEN** genre, HLTB coverage, Family Shared, and ready-to-play filters and owned-game
  multi-select are not offered there, and any such filters active on Your games remain set for
  when the player returns

#### Scenario: Empty owned library does not hide the wishlist
- **WHEN** Steam credentials are configured, the wishlist has entries, and the owned library is empty
- **THEN** the Wishlist tab remains reachable while Your games still explains that no games have
  been loaded yet

#### Scenario: Wishlist games absent from library statistics
- **WHEN** any library count, completion figure, or analytic is computed
- **THEN** wishlisted games contribute to none of them

### Requirement: Wishlist matches in Library search
Library text search SHALL apply to the tab being viewed: owned and Family Shared games on Your games,
cached wishlist titles on Wishlist. When the other tab has matches for the same query, Library SHALL
show a labelled link stating how many, which switches to that tab with the query kept. A title in
both sources SHALL appear only on Your games. Search SHALL preserve owned-game ranking and grouping.

#### Scenario: Wishlist title matches
- **WHEN** a text query on Your games matches cached wishlist-only titles
- **THEN** a link states the number of wishlist matches, and selecting it opens the Wishlist tab
  with the same query applied, in list and both grid densities

#### Scenario: Owned title matches while on Wishlist
- **WHEN** a text query on the Wishlist tab matches owned or Family Shared games
- **THEN** a link states the number of matches in Your games and switches there with the query kept

#### Scenario: No matches elsewhere
- **WHEN** the other tab has no matches for the query
- **THEN** no cross-tab link is shown

#### Scenario: Owned and wishlist title overlap
- **WHEN** a Steam app ID appears in both owned/shared results and the cached wishlist
- **THEN** its owned/shared result retains the Library detail and tracking actions, and it is not
  counted or shown as a wishlist match

#### Scenario: Wishlist-only action
- **WHEN** the player opens a wishlist search result
- **THEN** its available store action is offered without owned-game tracking or collection controls

#### Scenario: Owned-only filters with a query
- **WHEN** an owned-game genre, HLTB coverage, or Family Shared filter is active with a text query
- **THEN** wishlist titles are not counted toward the cross-tab link as if they satisfied that filter

#### Scenario: Wishlist read fails with cached entries
- **WHEN** the latest wishlist read fails but cached wishlist entries exist
- **THEN** matching cached entries remain searchable and countable, and the wishlist's unavailable
  or stale state remains distinguishable from a fresh result on the Wishlist tab

#### Scenario: Wishlist read fails without cached entries
- **WHEN** the wishlist cannot be read and has no cached entries
- **THEN** search does not claim there are no matching wishlist games; the Wishlist tab identifies
  wishlist unavailability separately from a no-match state

### Requirement: Library visit context retention
The system SHALL preserve the Library text query, selected genres, coverage-only and Family
Shared-only filters, the selected Your games or Wishlist tab, and each tab's current useful scroll
position during a Library visit. A pushed screen
opened from Library, including game detail or HLTB review, SHALL remain part of that visit. Switching
to another top-level tab or backgrounding the app SHALL start a five-minute absence interval. If
both happen, the earliest departure time SHALL govern; backgrounding SHALL NOT extend an interval
already running. Returning while less than five minutes have elapsed SHALL resume the visit. At
five minutes or later, the next Library presentation SHALL start a fresh visit on Your games with
those filters cleared and scroll reset to the top. A cold launch SHALL start a fresh visit. Library sort and
density preferences SHALL retain their existing persistence behavior.

#### Scenario: Return from a pushed screen
- **WHEN** the player opens game detail or HLTB review from a filtered Library and returns, regardless
  of time spent on that screen while the app remains foregrounded
- **THEN** the same query and filters remain active and the Library returns to the same useful scroll
  position when its prior content is still available

#### Scenario: Short tab departure
- **WHEN** the player switches away from Library and returns less than five minutes later
- **THEN** the query, filters, and useful scroll position are restored

#### Scenario: Tab departure reaches the threshold
- **WHEN** the player switches away from Library and returns five minutes or more later
- **THEN** the query and filters are cleared and Library opens at the top

#### Scenario: Short background departure
- **WHEN** the player backgrounds the app while in Library or a screen pushed from it, and resumes
  the Library visit less than five minutes later
- **THEN** the query, filters, and useful scroll position are restored

#### Scenario: Background departure reaches the threshold
- **WHEN** the player backgrounds the app while in Library or a screen pushed from it, and next sees
  Library five minutes or more later
- **THEN** the query and filters are cleared and Library opens at the top

#### Scenario: Backgrounding does not renew an earlier tab departure
- **WHEN** the player switches away from Library, later backgrounds the app, and returns to Library
  five minutes or more after the tab switch
- **THEN** a fresh Library visit starts even if less than five minutes have passed since backgrounding

#### Scenario: Repeated short departures
- **WHEN** the player returns to Library before expiry, then leaves it again
- **THEN** the next five-minute absence interval starts from the later departure

#### Scenario: Configuration recreation
- **WHEN** the device configuration recreates the current Library visit
- **THEN** the query, filters, scroll context, and any running absence interval remain unchanged

#### Scenario: Cold launch
- **WHEN** the app launches into a new process after a previous Library visit
- **THEN** Library starts with no transient query or filters and at the top, while saved sort and
  density preferences remain available

#### Scenario: Explicit clear
- **WHEN** the player uses a Library Clear control during an active visit
- **THEN** the selected query or filters clear immediately without waiting for visit expiry

#### Scenario: Items change during a retained visit
- **WHEN** Library content changes while the player is away and the visit has not expired
- **THEN** the retained query and filters apply to current content and the scroll position stays near
  the previously visible item when possible, or at the nearest valid position when that item is gone

#### Scenario: Selected tab resumes with the visit
- **WHEN** the player leaves Library from the Wishlist tab and returns before the visit expires
- **THEN** Library reopens on the Wishlist tab at its previous scroll position

#### Scenario: Fresh visit opens on Your games
- **WHEN** a fresh Library visit starts after expiry or a cold launch
- **THEN** Library opens on Your games, with Focus first
