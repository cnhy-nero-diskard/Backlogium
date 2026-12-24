# wishlist

## Purpose

Defines the app's wishlist capability: retrieving the player's Steam wishlist, observing and
recording game prices over time, presenting wishlisted games in the Library, and surviving
wishlist or price unavailability without affecting the rest of the app.

## Requirements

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

### Requirement: A price is rankable only when its evidence is complete
An entry SHALL be rankable only when its latest observation has a nonblank Steam-formatted price,
a nonnegative final amount encoded as a JSON integer within range, and a recognized three-letter
ISO 4217 currency code after trimming and locale-independent uppercasing. Zero SHALL require
explicit provenance. An unrankable observation SHALL still display its usable Steam-formatted
price. The system SHALL NOT derive an amount from formatted text or synthesize a formatted price.

#### Scenario: Explicit zero with display evidence is rankable
- **WHEN** Steam explicitly reports numeric final zero with a nonblank formatted price and a valid currency
- **THEN** the observation sorts as zero within that currency and freshness group

#### Scenario: Legacy zero has no provenance
- **WHEN** a retained observation contains numeric zero but was written before explicit-zero provenance existed
- **THEN** it keeps its original date and nonblank Steam-formatted display, if present, but is not rankable until a new observation supplies provenance

#### Scenario: Numeric-only zero is not a price or known absence
- **WHEN** Steam reports final zero but the formatted final price is missing, null, empty, or whitespace
- **THEN** the lookup is unresolved, no zero or unavailable price is invented, and the last stored observation is not replaced

#### Scenario: Invalid final remains displayable but unrankable
- **WHEN** Steam supplies a nonblank formatted final price but the final amount is absent, null, a wrong JSON type (including a quoted number), negative, fractional, or outside the supported integer range
- **THEN** that dated formatted observation is displayed in the Not comparable group, with no numeric amount borrowed from an older observation

#### Scenario: Price decoding isolates apps within a batch
- **WHEN** a valid JSON response contains an app with a wrong-type final field and a usable formatted price, and another app with complete price evidence
- **THEN** the first app gets a dated displayable observation with unknown amount and the second app gets its own rankable observation
- **AND** unrecognizable entries leave only their own earlier observations in place

#### Scenario: Invalid currency does not form a currency group
- **WHEN** Steam supplies a nonblank formatted final price but its currency is blank, malformed, or not a valid ISO 4217 code after normalization
- **THEN** the dated formatted observation is displayed in the Not comparable group and is not assigned to a currency group

#### Scenario: A newer displayable observation supersedes an older rankable amount
- **WHEN** a newer observation has a usable formatted price but no rankable amount or currency
- **THEN** the newer observation supplies the displayed price and sort state; the older amount is not used for either the current price or sorting

#### Scenario: Definitive no-price data supersedes an older price
- **WHEN** Steam successfully returns the explicit empty `data: []` no-price result
- **THEN** the result is a dated unavailable observation, not a zero, and no older amount is used for sorting

### Requirement: Price sorting compares observed payable amounts
Both price modes SHALL show rankable current prices first, rankable retained prices next, and
all unrankable entries last, including those with no observation. Within each priced group the system SHALL
compare Steam's observed final payable amounts in numeric minor units within the same normalized
currency. Currency order SHALL be fixed across sort directions, and the system SHALL NOT convert
currencies.

#### Scenario: Freshness and unrankable groups are always labeled
- **WHEN** a price order is shown, including a wishlist with one currency or one priced group
- **THEN** each nonempty group is labeled in every density: `Current prices — <currency code>`, `Previously observed prices — <currency code>`, or `Not comparable`
- **AND** entries in Not comparable retain their distinct displayed states, such as unavailable, never observed, or a dated formatted-only price

#### Scenario: Discounted and regular prices sort by what was payable
- **WHEN** USD 40.00 discounted to USD 8.00 and a full-price USD 9.00 are both current
- **THEN** the USD 8.00 entry comes first in ascending order and the USD 9.00 entry comes first in descending order

#### Scenario: Different currencies form separate groups
- **WHEN** comparable observations carry two or more currency codes
- **THEN** the currency groups appear in ascending currency-code order in both price modes, with amounts ordered only within each currency and freshness group

#### Scenario: Zero and missing amounts sort differently
- **WHEN** an entry has an explicit payable zero and others have no price, have never been checked, or lack a reliable numeric amount or currency
- **THEN** a displayable explicit zero sorts with comparable prices and the other entries follow the priced groups in either direction while retaining their distinct display states

#### Scenario: Retained prices remain usable offline
- **WHEN** a price ages outside the freshness window or the wishlist opens with retained observations offline
- **THEN** the last observed payable amount sorts in the retained group with its original date and retained status visible in every density
- **AND** an earlier discount is presented as historical and the earlier list price is not substituted as today's price

#### Scenario: Equal amounts sort consistently
- **WHEN** two entries share a price within a group, or both lack rankable prices
- **THEN** their relative order is determined by Steam priority with unprioritized entries last, then ascending date added, then ascending Steam app ID in either price direction

### Requirement: Prices are requested without asserting an unverified region
The system SHALL NOT derive a store region or currency from the player's public profile location,
which is a community setting and not the payment-derived Steam Store Country. Where an explicit
store-country setting exists, the system SHALL request prices in it; otherwise it SHALL omit the
region from the request and let Steam resolve one.

#### Scenario: An explicit store country is configured
- **WHEN** a store-country setting exists
- **THEN** prices are requested for that region and presented in its currency

#### Scenario: No explicit store country
- **WHEN** no store-country setting exists, whatever the profile's location says
- **THEN** no region is asserted in the request, and whatever region Steam resolves is used

#### Scenario: Prices displayed as Steam formats them
- **WHEN** a price is shown
- **THEN** it uses the formatted representation Steam supplies for that region rather than one the
  app composes

### Requirement: The absence of a price is a distinct state
Where Steam reports no price for an app, the system SHALL present that the price is unavailable and
SHALL NOT render it as zero, blank, or otherwise resembling a price. The system SHALL NOT assert a
reason for the absence that the price data does not establish.

#### Scenario: A free-to-play game
- **WHEN** a wishlisted app has no price data
- **THEN** the entry shows that no price is available rather than a zero or empty value

#### Scenario: Absence is not failure
- **WHEN** an app returns no price data while the request itself succeeded
- **THEN** this is treated as a known absence, not as a lookup failure to be retried

#### Scenario: Mixed results in one request
- **WHEN** prices are requested for several apps together and some have no price
- **THEN** the apps that do have prices are unaffected, and the response is not discarded

#### Scenario: No invented explanation
- **WHEN** a price is unavailable
- **THEN** the app does not claim the game is free, unreleased, or region-locked unless it has
  established which

### Requirement: A shown price is always dated
The system SHALL store the last observed price and its observation time for each wishlisted game.
The wishlist SHALL label a retained price “Previous price” with its original observation date.
A current price SHALL be displayed without an observation-date label.

#### Scenario: Freshly refreshed
- **WHEN** prices have just been refreshed
- **THEN** the entries show current prices without a repeated observation-date label

#### Scenario: Offline
- **WHEN** the section is opened with no network
- **THEN** the last observed prices remain available, and retained prices display their original date

#### Scenario: Refresh fails
- **WHEN** a price refresh fails
- **THEN** previously observed prices and their original dates remain available

#### Scenario: Never observed
- **WHEN** a wishlisted game has no observed price
- **THEN** no price is claimed for it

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

### Requirement: Price observations accumulate over time
The system SHALL record each observed price for each wishlisted game, retaining prior observations
rather than overwriting them, and SHALL sample prices periodically so that history does not depend
on the player opening the section.

#### Scenario: An observation is recorded
- **WHEN** a price is observed for a wishlisted game
- **THEN** it is recorded alongside when it was observed, without replacing earlier observations

#### Scenario: Sampling without viewing
- **WHEN** the player has not opened the section for some time
- **THEN** prices have continued to be sampled periodically

#### Scenario: Sampling stays off the interactive path
- **WHEN** prices are sampled periodically
- **THEN** the sampling does not run as part of a foreground sync and does not delay any
  interactive operation

#### Scenario: History is not surfaced yet
- **WHEN** the player views a wishlist entry
- **THEN** recorded history is not presented and no price-drop alert is issued

### Requirement: An owned wishlist entry is not presented as wanted
The system SHALL treat a wishlist entry the player personally owns as no longer wanted, without
waiting for Steam to remove it from the wishlist. Family-shared access alone SHALL leave the app
eligible for wishlist presentation, game-price refresh, bundle discovery and the wishlisted status in bundle contents.

#### Scenario: A wishlisted game has been purchased
- **WHEN** a wishlist entry matches a game in the player's personally owned library
- **THEN** the wishlist omits it from wanted games and identifies it as owned in bundle contents

#### Scenario: Steam has not yet updated
- **WHEN** the game remains on the Steam wishlist despite being personally owned
- **THEN** the app's presentation still reflects that it is owned

#### Scenario: Ownership arrives later
- **WHEN** a sync first reports a wishlisted game as personally owned
- **THEN** the section and bundle contents show its ownership without needing a wishlist refresh

#### Scenario: A wishlisted game is available through Family Sharing
- **WHEN** a game on the Steam wishlist is tracked as family-shared and is not personally owned
- **THEN** its entry can still receive prices and bundles, and its icon is marked as wishlisted in bundle contents
- **AND** Family Sharing does not count as ownership for bundle comparisons or purchase eligibility

### Requirement: Each entry links to its Steam store page
Every wishlist entry SHALL offer a link to that game's page on the Steam store.

#### Scenario: Opening a store page
- **WHEN** the player follows an entry's store link
- **THEN** that game's Steam store page opens, in the Steam app where it is installed and able to
  handle the link

#### Scenario: Link available without a price
- **WHEN** an entry has no price available
- **THEN** its store link is still offered

### Requirement: Wishlist unavailability is survivable
Where the wishlist cannot be retrieved, the system SHALL present an empty section explaining that
it is unavailable, SHALL leave every other part of the app unaffected, and SHALL NOT surface the
condition as an app failure.

#### Scenario: Wishlist is private
- **WHEN** the player's wishlist is not publicly readable
- **THEN** the section explains that it cannot be read, and nothing else in the app is affected

#### Scenario: Endpoint unavailable
- **WHEN** the wishlist endpoint cannot be reached or no longer answers as expected
- **THEN** the section reports it is unavailable, previously retained entries and prices remain
  visible with their dates, and no error is raised elsewhere

#### Scenario: No network
- **WHEN** the app has no network connectivity
- **THEN** the section shows retained entries and prices with their dates, and every other feature
  behaves exactly as it does today

#### Scenario: Never configured
- **WHEN** no Steam credentials are configured
- **THEN** the section is not presented at all

### Requirement: Wishlist offer lookups use Steam storefront evidence
The wishlist SHALL use one storefront selection for game deadline checks and bundle lookups. Auto SHALL use Steam's reported anonymous country. The player SHALL be able to override the country or return to Auto through the canonical Settings control. Account & sync hosts it in the four-group layout. The task-based layout follows app-settings. The ordinary game price SHALL remain usable when storefront detection or offer verification fails.

#### Scenario: Steam reports an anonymous storefront
- **WHEN** Auto is selected and Steam reports a valid country in its anonymous Store metadata
- **THEN** bundle lookups use that country, including for a wishlist with no game discounts
- **AND** any deadline check verifies its unique exact package in that country

#### Scenario: Auto cannot resolve a storefront
- **WHEN** Steam's anonymous storefront is unknown
- **THEN** the ordinary game price result remains usable
- **AND** bundle discovery stays unresolved and any bundle offers shown from the cache retain their original country and date

#### Scenario: The player chooses a storefront
- **WHEN** the player saves a valid country override or switches back to Auto
- **THEN** the next wishlist opening refreshes game prices and bundle data under the selected policy
- **AND** results known only for a previous country cannot supply the selected storefront's current bundle quote

#### Scenario: Settings layout changes
- **WHEN** the task-based Settings layout is present
- **THEN** the existing storefront control is available only at the destination defined by app-settings and retains the player's saved Auto or country selection

### Requirement: Wishlist discounts disclose their verified expiration
The wishlist SHALL show the local expiration date and time and a countdown in every density for a current discount with a verified deadline for the same regional purchase offer. A current discount without verified, fresh deadline evidence SHALL show “Sale end unknown”.

#### Scenario: A verified discount has time left
- **WHEN** a current discounted price has a verified deadline for its exact purchase offer and storefront
- **THEN** the date and time are visible on the entry along with the time left
- **AND** the countdown uses days and hours or hours alone, and minutes below one hour

#### Scenario: A sale is ending within two days
- **WHEN** there are 24 to 48 hours inclusive before a verified sale ends
- **THEN** the date and countdown use yellow text

#### Scenario: A sale has more than two days left
- **WHEN** there are more than 48 hours before a verified sale ends
- **THEN** the date and countdown use the default text color

#### Scenario: A sale has less than a day left
- **WHEN** there are less than 24 hours before a verified sale ends
- **THEN** the date and countdown use red and the countdown conveys the remaining time as accessible text in every density

#### Scenario: Sale detail has its own area on the card
- **WHEN** a current discounted entry is shown in any wishlist density
- **THEN** its sale timing is shown in a distinct card footer below the title and price
- **AND** the section heading identifies wishlisted entries without repeating the Wishlisted label on every card

#### Scenario: Deadline is unresolved
- **WHEN** a current discount lacks fresh evidence for its exact offer and storefront
- **THEN** it shows “Sale end unknown” without a countdown or urgency color

### Requirement: Verified expiration applies to the matching price observation
The system SHALL store a verified UTC deadline with its source, validation timestamp, storefront, and offer ID on the corresponding price observation. Changes in deadline presentation and expiry SHALL be computed locally.

#### Scenario: A current discount expires
- **WHEN** the clock reaches the verified end instant
- **THEN** the price becomes a dated last-seen price, moves out of current price groups and loses Deals first priority
- **AND** its countdown and deadline label disappear

#### Scenario: An observation is retained
- **WHEN** a price ages out of the current window before its deadline
- **THEN** the retained price has no countdown, urgency, or active deadline claim

#### Scenario: Steam supplies a new price observation
- **WHEN** a refresh supplies a replacement price
- **THEN** only evidence verified for that observation can provide a deadline
- **AND** a failed refresh keeps the existing dated observation subject to its usual expiry and freshness rules

#### Scenario: A refresh replays the expired discount
- **WHEN** a price refresh returns the same discount for the same storefront after its verified deadline and the response cannot establish a current offer
- **THEN** the price keeps its original observation date and retained status
- **AND** it stays out of current price groups and Deals first priority

#### Scenario: A later offer repeats a previous amount
- **WHEN** Steam supplies fresh evidence of a current offer at the same amount as an expired observation
- **THEN** the current offer replaces the retained price and uses its own deadline evidence

#### Scenario: The purchase package includes additional content
- **WHEN** the store's exact purchase package includes the wishlisted app and additional games or DLC
- **THEN** the system can show the deadline when the regional package quote and its membership are verified

#### Scenario: Many wishlisted games are discounted
- **WHEN** the discounted entries span multiple request batches
- **THEN** sale-date checks are batched and successful checks from an earlier batch remain usable when a later batch fails

### Requirement: Bundle discovery verifies regional membership
The system SHALL automatically discover public Steam bundles for wishlisted apps in the selected storefront, regardless of game price. A current bundle listing SHALL have verified identity, regional availability and membership. Bundle lookup work SHALL be bounded, batched and independent of ordinary game-price freshness. Bundle eligibility SHALL use bundle-result freshness and transient-failure backoff, not game-price freshness, and each pass SHALL honor its own time budget.

#### Scenario: The game is at full price or has no reported price
- **WHEN** a wishlisted app with a full-price or unresolved game quote belongs to a verified, available bundle
- **THEN** the bundle is available on that wishlist entry

#### Scenario: A game belongs to multiple bundles
- **WHEN** Steam reports several available bundles whose regional contents include the wishlisted app
- **THEN** each distinct bundle appears once under that app

#### Scenario: A bundle contains several wishlisted games
- **WHEN** multiple wishlisted apps point to the same bundle in the selected storefront
- **THEN** discovery shares the same bundle identity and the refresh fetches the exact offer once per storefront context
- **AND** each game's presentation shows the same regional contents and quote

#### Scenario: A bundle changes by region
- **WHEN** a bundle is restricted or does not include the wishlisted app in the selected storefront
- **THEN** the bundle does not qualify as an available offer for that app in that storefront

### Requirement: Bundle observations survive incomplete refreshes
The wishlist SHALL retain the latest verified bundle results with their observation times in their own storefront and currency context. A completed empty result, an unavailable offer and an unresolved fetch SHALL be distinct states. Retained quotes SHALL show their original date and status.

#### Scenario: Discovery succeeds with zero eligible bundles
- **WHEN** a complete discovery confirms that a wishlisted app has no eligible bundles in the selected storefront
- **THEN** the entry has no bundle row and earlier associations for that storefront are retired

#### Scenario: Steam confirms an earlier offer is gone
- **WHEN** a later check confirms that a previously shown bundle was removed, restricted, or no longer contains the parent app
- **THEN** that offer is no longer counted or presented as available for the parent app in that storefront

#### Scenario: Only part of discovery succeeds
- **WHEN** a bundle request fails, its response is incomplete, or the device is offline
- **THEN** successful results still update, and unresolved entries keep usable cached results with their original dates
- **AND** an unresolved entry without cached evidence is eligible for retry rather than being recorded as an empty result
- **AND** the wishlist and its game prices remain usable independently

#### Scenario: A cached bundle price is old
- **WHEN** a bundle quote is outside its freshness window or an observed component price change invalidates it
- **THEN** its last observed price is presented as retained and excluded from current price comparisons

### Requirement: Bundle pricing discloses its basis
A shown bundle quote SHALL provide its storefront and public price basis in the on-demand pricing details. The wishlist SHALL distinguish Complete the Set, Must Purchase Together and unresolved bundle type. The system SHALL show reference prices and discounts only when their basis is verified.

#### Scenario: Complete the Set pricing depends on ownership
- **WHEN** Steam supplies a public Complete the Set quote
- **THEN** the price is identified as public and the entry explains that the player's Steam total depends on personally owned items

#### Scenario: Must Purchase Together has eligibility rules
- **WHEN** Steam supplies a Must Purchase Together quote
- **THEN** the price is identified as the public set price and Steam is identified as the place to check personal eligibility

#### Scenario: Purchase evidence is incomplete
- **WHEN** a public listing and membership are verified but discount, type, or a payable amount is unresolved
- **THEN** the available verified details and Steam link remain usable, and missing pricing data is presented as unknown or unavailable with no invented price or savings

#### Scenario: Standing and temporary discounts have different scopes
- **WHEN** an observed bundle has a standing discount, temporary component offers, or both
- **THEN** any displayed discount identifies its basis, and no bundle sale countdown is inferred from those percentages or component deadlines
- **AND** only the matching game purchase offer supplies its own countdown and Deals first priority

### Requirement: Bundle comparisons use verified contents and comparable quotes
A price comparison SHALL use current, verified public offers for known contents in the same storefront and currency, with comparable numeric minor units.

#### Scenario: Equivalent game offer with additional content
- **WHEN** the bundle includes the complete game offer, verified additional content, and both prices are comparable
- **THEN** the row shows the price difference and describes the extra content as a public offer comparison

#### Scenario: Offers are not comparable
- **WHEN** the contents differ in unresolved ways or a quote is stale, missing, personalized, from another storefront or currency, or has unverified numeric units
- **THEN** the row omits the arithmetic comparison and still shows verified contents and public prices where available

### Requirement: Bundle details expand beneath the game
The wishlist SHALL offer a compact, accessible disclosure for verified bundle results in its list and both grid densities. Expanded details SHALL show each bundle's verified name, price information, typed content count and direct Steam bundle link where available. The game card stays the primary entry.

#### Scenario: A bundle contains games and DLC
- **WHEN** expanded bundle contents include games, editions, DLC, or other content
- **THEN** the count and labels distinguish standalone titles from other products
- **AND** DLC indicates its required base game when known
- **AND** each included title links to its Steam store page using its verified app ID

#### Scenario: A bundle includes owned or wishlisted titles
- **WHEN** the user expands the contents of a bundle
- **THEN** the icon for each owned or wishlisted title is highlighted and its status is available to accessibility services
- **AND** games and DLC whose exact app IDs are confirmed as personally owned have their names struck through

#### Scenario: A game has several bundle prices
- **WHEN** the player expands offers for a game
- **THEN** prices with verified numeric amounts in the bundle storefront are ordered from lowest to highest
- **AND** offers without a comparable amount follow the priced offers
- **AND** any verified discount appears beside the bundle price in the same layout as a game price with a distinct bundle color

#### Scenario: The player opens bundle details
- **WHEN** the player expands the row beneath a game
- **THEN** the bundle details appear with an independent, accessible Steam action for each bundle
- **AND** the disclosure communicates its expanded state independently of the game's Steam link

#### Scenario: The player toggles or switches bundle details
- **WHEN** the player opens or closes bundle details with system animations enabled
- **THEN** the panel expands or collapses from its top edge
- **AND** opening another game's details collapses the previous panel as the selected panel expands

#### Scenario: Only retained offers are known
- **WHEN** the game has usable cached bundle results but no verified current offers
- **THEN** the row indicates that those offers were previously observed

#### Scenario: The player sorts or searches the wishlist
- **WHEN** bundle data is present as the player changes the wishlist sort or uses Library search
- **THEN** game ordering still uses the selected order on game observations or search relevance as applicable
- **AND** any bundle details shown for a game remain attached to that game
