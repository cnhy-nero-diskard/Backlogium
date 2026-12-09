# Spec Delta

## ADDED Requirements

### Requirement: Profile header opens the player profile
Wherever the shell profile header is shown, activating it SHALL open the player profile. The header SHALL be exposed to accessibility services as a single button whose label names the player profile, with a touch target that meets the app's minimum size. Activating it SHALL produce no haptic feedback.

#### Scenario: Opening the profile from a tab
- **WHEN** the player taps the profile header on Home, Library, History, Analytics, or Settings
- **THEN** the player profile opens as a pushed destination

#### Scenario: Opening the profile from a pushed destination
- **WHEN** the player taps the profile header on a pushed destination such as game detail
- **THEN** the player profile opens above that destination, and system Back returns to it

#### Scenario: Screen reader
- **WHEN** a screen reader focuses the profile header
- **THEN** it announces one button that opens the player profile, together with the persona name and presence currently shown, and activating it opens the profile

#### Scenario: Unsaved Settings draft
- **WHEN** the player taps the profile header while a Settings draft has unsaved or invalid edits
- **THEN** the profile opens above Settings, and the draft is intact when the player returns with system Back

#### Scenario: Header unchanged in every other respect
- **WHEN** the header is shown on any destination other than the player profile
- **THEN** its avatar, persona name, presence line, sync indicator, fallbacks, and absence of a level number are unchanged
