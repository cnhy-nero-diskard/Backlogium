## MODIFIED Requirements

### Requirement: Debug builds are visibly distinguishable
The debug build SHALL be identified as `Backlogium Debug`, SHALL expose a debug-suffixed version name, and SHALL use a launcher icon with a high-contrast `DBG` badge. The badge geometry SHALL remain recognizable in adaptive, round, and monochrome or themed icon presentation so identification does not depend on color alone. The debug identity SHALL NOT alter the release label or launcher icon.

#### Scenario: Identify both apps in the launcher
- **WHEN** debug and release builds are installed together
- **THEN** the launcher presents the debug build with its debug label and badge while presenting the release build with its existing identity

#### Scenario: Identify a themed debug icon
- **WHEN** the device applies monochrome or themed launcher icons
- **THEN** the debug icon retains recognizable badge geometry distinct from the release icon

#### Scenario: Inspect the debug version
- **WHEN** the running debug build displays or reports its version name
- **THEN** the version name includes a debug suffix

## ADDED Requirements

### Requirement: Release icons render in every system presentation
The release launcher icon SHALL keep all of its artwork inside the adaptive-icon safe zone, SHALL provide a dedicated monochrome layer whose silhouette remains recognizable in themed icon presentation, and notifications SHALL use a dedicated single-colour small icon rather than the launcher icon.

#### Scenario: Launcher masks
- **WHEN** a launcher masks the icon to a circle, squircle or other supported shape
- **THEN** no part of the artwork is clipped

#### Scenario: Themed icons
- **WHEN** the device applies themed launcher icons
- **THEN** the icon shows a sharp single-colour silhouette of the artwork rather than a tinted copy of the colour image

#### Scenario: Notification small icon
- **WHEN** the app posts a notification
- **THEN** the status bar and notification header show the app's silhouette rather than a blank shape
