## ADDED Requirements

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

## MODIFIED Requirements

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
The system SHALL refresh wishlist membership and game prices when the section is opened, unless the
last successful membership read and every applicable game-price observation are within their
documented freshness windows; an entry without a current game-price observation is stale. Repeated
navigation within those windows does not re-request those data. This freshness gate SHALL apply only
to membership and game-price requests; bundle discovery SHALL follow its independent eligibility
rules. Fresh prices alone SHALL NOT suppress a membership refresh while the last membership read did
not succeed.

#### Scenario: Opening with stale prices
- **WHEN** the section is opened and the retained prices are older than the freshness window
- **THEN** prices are refreshed

#### Scenario: Opening with fresh prices
- **WHEN** the last successful membership read and every applicable game-price observation are within their freshness windows
- **THEN** no further membership or game-price request is made and the still-fresh prices are shown as current

#### Scenario: Fresh game prices do not suppress eligible bundle discovery
- **WHEN** membership and game prices are fresh, but bundle discovery has unchecked or stale entries ready for refresh, or unresolved entries whose transient-failure backoff has elapsed
- **THEN** opening the section runs a bounded bundle pass independently, prioritizing unchecked or stale entries
- **AND** the bundle pass stays within its time budget and does not retry entries whose backoff has not elapsed
- **AND** entries not reached or still unresolved retain their cached results and remain eligible on a later opening under the same backoff rules

#### Scenario: Fresh bundle results do not suppress stale membership or game-price refresh
- **WHEN** bundle results for the selected storefront remain fresh, but wishlist membership or game-price evidence is stale
- **THEN** opening refreshes the stale membership or game-price data without re-requesting the still-fresh bundle results
- **AND** if the price refresh verifies a component-price change that invalidates a bundle quote, only the affected bundle result becomes eligible for refresh under its own freshness, backoff, and time-budget rules

#### Scenario: A failed membership read is retried
- **WHEN** the last wishlist read failed but the retained prices were observed successfully
- **THEN** opening the section retries the wishlist read rather than treating the section as fresh

#### Scenario: Requests are batched
- **WHEN** prices are refreshed for a wishlist of many games
- **THEN** they are requested together rather than one request per game

#### Scenario: A partial refresh is partial, not total failure
- **WHEN** prices are requested in several groups and one group fails
- **THEN** the successful groups are retained and only the failed group's prices remain at their
  previous values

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
