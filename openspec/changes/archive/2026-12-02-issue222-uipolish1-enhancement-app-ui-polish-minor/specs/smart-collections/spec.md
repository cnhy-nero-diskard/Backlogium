# Spec Delta

## MODIFIED Requirements

### Requirement: Derived cards consistently explain their membership
Customer-facing headings, navigation, and accessibility text SHALL call the group Smart Collections. Cards SHALL put the title above the artwork and show a compact lock with an accessible explanation of immutable membership. Each card SHALL use a concise localized membership caption beginning with “You” in English. Cards and member lists SHALL use the same visible membership. Favorites and Played recently SHALL precede Quick wins, Never started, Almost done, Dropped, and Completed on Home and Collections. Rule details, read-only behavior, hide settings, empty suppression, and placement below custom collections SHALL remain.

#### Scenario: Card and contents agree
- **WHEN** a derived card is opened after a game is hidden or its membership changes
- **THEN** the card's accessible count, artwork, overflow, and resulting list reflect the same visible membership

#### Scenario: Existing derived rules remain intact
- **WHEN** the revised cards are displayed
- **THEN** each caption communicates the actual membership rule, and its full thresholds and completion disclosures remain reachable from the collection

#### Scenario: Some members do not fit
- **WHEN** a visible collection has more members than fit in the artwork showcase
- **THEN** its trailing tile uses darkened art from the next unshown member and displays +N for all members beyond the fully shown covers, including that member
- **AND** missing art uses a stable placeholder and the full collection count is available to assistive technology

#### Scenario: Every member fits
- **WHEN** all visible members fit in the showcase
- **THEN** the card omits the overflow tile and the former games-count and read-only text row while retaining its accessible count and lock explanation
