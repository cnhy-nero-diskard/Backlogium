## ADDED Requirements

### Requirement: Sale deadline lookups use Steam storefront evidence
By default the wishlist SHALL use the storefront country Steam reports for an anonymous Store request when checking sale deadlines. The player SHALL be able to override the storefront or return to Auto under Account & sync. The app SHALL retain the ordinary price result when storefront detection or exact package verification fails.

#### Scenario: Steam reports an anonymous storefront
- **WHEN** Auto is selected and Steam reports a valid country in its anonymous Store metadata
- **THEN** the deadline lookup uses that country and confirms price and deadline for a unique exact package

#### Scenario: The player chooses a storefront
- **WHEN** the player saves a valid country override or switches back to Auto
- **THEN** the next wishlist opening refreshes prices under the selected policy

### Requirement: Wishlist discounts disclose their verified expiration
The wishlist SHALL show the local expiration date and time and a countdown in every density for a current discount with a verified deadline for the same regional purchase offer. A current discount without verified, fresh deadline evidence SHALL show “Sale end unknown”.

#### Scenario: A verified discount has time left
- **WHEN** a current discounted price has a verified deadline for its exact purchase offer and storefront
- **THEN** the date and time are visible on the entry along with the time left
- **AND** the countdown uses days and hours or hours alone, and minutes below one hour

#### Scenario: A sale is ending soon
- **WHEN** there are 24 to 72 hours inclusive before a verified sale ends
- **THEN** the entry shows an orange “Ends soon” label alongside the countdown

#### Scenario: A sale has less than a day left
- **WHEN** there are less than 24 hours before a verified sale ends
- **THEN** the countdown uses red and conveys the remaining time as accessible text in every density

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

#### Scenario: The purchase package includes additional content
- **WHEN** the store's exact purchase package includes the wishlisted app and additional games or DLC
- **THEN** the system can show the deadline when the regional package quote and its membership are verified

#### Scenario: Many wishlisted games are discounted
- **WHEN** the discounted entries span multiple request batches
- **THEN** sale-date checks are batched and successful checks from an earlier batch remain usable when a later batch fails
