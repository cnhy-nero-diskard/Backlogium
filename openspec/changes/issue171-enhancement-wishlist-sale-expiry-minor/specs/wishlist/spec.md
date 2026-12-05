## ADDED Requirements

### Requirement: Sale deadline lookups use Steam storefront evidence
By default the wishlist SHALL use the storefront country Steam reports for an anonymous Store request when checking sale deadlines. The player SHALL be able to override the storefront or return to Auto through one canonical Settings control. Account & sync hosts it in the four-group layout. The task-based layout follows the destination defined by app-settings. The app SHALL retain the ordinary price result when storefront detection or exact package verification fails.

#### Scenario: Steam reports an anonymous storefront
- **WHEN** Auto is selected and Steam reports a valid country in its anonymous Store metadata
- **THEN** the deadline lookup uses that country and confirms price and deadline for a unique exact package

#### Scenario: The player chooses a storefront
- **WHEN** the player saves a valid country override or switches back to Auto
- **THEN** the next wishlist opening refreshes prices under the selected policy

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
The system SHALL refresh the wishlist and its prices when the section is opened, unless the
wishlist membership and the retained prices are both newer than a documented freshness window, so
that repeated navigation does not re-request. Fresh prices alone SHALL NOT suppress a refresh while
the last membership read did not succeed.

#### Scenario: Opening with stale prices
- **WHEN** the section is opened and the retained prices are older than the freshness window
- **THEN** prices are refreshed

#### Scenario: Opening with fresh prices
- **WHEN** the section is opened again shortly after a refresh in which the wishlist was read
- **THEN** no further request is made and the still-fresh prices are shown as current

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
