# Spec Delta

## MODIFIED Requirements

### Requirement: The wishlist is retrieved, and ordered by what is worth deciding on now
The system SHALL retrieve the player's Steam wishlist. The Wishlist tab SHALL offer Deals
first, Price low to high, and Price high to low in list and both grid densities. By default,
Deals first SHALL put entries currently observed to be discounted ahead of the others and
preserve Steam priority within each group. A retained discount SHALL NOT promote an entry. The app
SHALL NOT modify the Steam wishlist.

#### Scenario: Wishlist retrieved
- **WHEN** the player's wishlist is fetched successfully
- **THEN** its entries are available

#### Scenario: Ordering preserved within each group
- **WHEN** the player has assigned priorities in Steam and uses Deals first
- **THEN** Steam priority determines the order within the currently discounted group and within the remaining group

#### Scenario: A running discount comes first
- **WHEN** some entries are currently observed to be discounted
- **THEN** they appear ahead of the rest, in the player's own priority order among themselves

#### Scenario: A discount seen earlier does not come first
- **WHEN** an entry's discount ages outside the freshness window and the player uses Deals first
- **THEN** the entry returns to its place among the remaining entries in the player's priority order

#### Scenario: Wishlist sort is independent
- **WHEN** the player selects a wishlist price order
- **THEN** changing the order uses cached data and leaves owned-game ordering and Library text-search relevance intact

#### Scenario: Sort selection survives temporary presentation changes
- **WHEN** the player selects a wishlist order and switches between the Wishlist and Your games tabs, changes density, or enters and exits Library search
- **THEN** the selection is retained for the lifetime of the Library wishlist's presentation state, search results use relevance order while search is active, and the selected wishlist order resumes when search is cleared
- **AND** recreated presentation state starts at Deals first

#### Scenario: No editing
- **WHEN** the player views a wishlist entry
- **THEN** no operation is offered that would add to, reorder, or remove from the Steam wishlist

#### Scenario: Empty wishlist
- **WHEN** the player's wishlist contains no games
- **THEN** the Wishlist tab reports that it is empty, distinctly from being unavailable

### Requirement: Prices are refreshed on viewing, within a freshness window
The system SHALL refresh wishlist membership and game prices when the Wishlist tab is opened, unless the
last successful membership read and every applicable game-price observation are within their
documented freshness windows; an entry without a current game-price observation is stale. Repeated
navigation within those windows does not re-request those data. This freshness gate SHALL apply only
to membership and game-price requests; bundle discovery SHALL follow its independent eligibility
rules. Fresh prices alone SHALL NOT suppress a membership refresh while the last membership read did
not succeed.

#### Scenario: Opening with stale prices
- **WHEN** the Wishlist tab is opened and the retained prices are older than the freshness window
- **THEN** prices are refreshed

#### Scenario: Opening with fresh prices
- **WHEN** the last successful membership read and every applicable game-price observation are within their freshness windows
- **THEN** no further membership or game-price request is made and the still-fresh prices are shown as current

#### Scenario: Fresh game prices do not suppress eligible bundle discovery
- **WHEN** membership and game prices are fresh, but bundle discovery has unchecked or stale entries ready for refresh, or unresolved entries whose transient-failure backoff has elapsed
- **THEN** opening the Wishlist tab runs a bounded bundle pass independently, prioritizing unchecked or stale entries
- **AND** the bundle pass stays within its time budget and does not retry entries whose backoff has not elapsed
- **AND** entries not reached or still unresolved retain their cached results and remain eligible on a later opening under the same backoff rules

#### Scenario: Fresh bundle results do not suppress stale membership or game-price refresh
- **WHEN** bundle results for the selected storefront remain fresh, but wishlist membership or game-price evidence is stale
- **THEN** opening refreshes the stale membership or game-price data without re-requesting the still-fresh bundle results
- **AND** if the price refresh verifies a component-price change that invalidates a bundle quote, only the affected bundle result becomes eligible for refresh under its own freshness, backoff, and time-budget rules

#### Scenario: A failed membership read is retried
- **WHEN** the last wishlist read failed but the retained prices were observed successfully
- **THEN** opening the Wishlist tab retries the wishlist read rather than treating the wishlist as fresh

#### Scenario: Requests are batched
- **WHEN** prices are refreshed for a wishlist of many games
- **THEN** they are requested together rather than one request per game

#### Scenario: A partial refresh is partial, not total failure
- **WHEN** prices are requested in several groups and one group fails
- **THEN** the successful groups are retained and only the failed group's prices remain at their
  previous values

#### Scenario: Viewing owned games makes no wishlist request
- **WHEN** the player uses Library on Your games, including searching, without opening the Wishlist tab
- **THEN** no wishlist membership, game-price, or bundle request is made on that account, and any
  cross-tab match count uses cached wishlist entries only

#### Scenario: Restored onto the Wishlist tab
- **WHEN** a retained Library visit resumes directly on the Wishlist tab
- **THEN** that counts as opening the tab, subject to the same freshness windows
