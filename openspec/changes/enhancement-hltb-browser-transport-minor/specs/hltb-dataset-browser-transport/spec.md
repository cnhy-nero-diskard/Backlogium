# Spec Delta

## Purpose

Lets the maintainer-run HLTB dataset tools read HowLongToBeat through a locally installed Firefox when plain HTTP is refused, without disguising automation or defeating interactive verification.

## ADDED Requirements

### Requirement: The browser transport is explicitly selected
The refresh and discovery tools SHALL use plain HTTP unless the maintainer explicitly selects the Firefox transport. Dry runs and offline inspection SHALL NOT start a browser.

#### Scenario: No transport option
- **WHEN** the maintainer runs refresh or discovery without selecting a transport
- **THEN** HLTB requests use the existing plain-HTTP transport and no browser process is started

#### Scenario: Dry run with the Firefox transport selected
- **WHEN** a dry run is requested with the Firefox transport
- **THEN** Steam scope is resolved, no browser is started, and no HLTB request is made

#### Scenario: Firefox is not available
- **WHEN** the Firefox transport is selected and no usable Firefox executable is found
- **THEN** the run is blocked before any HLTB request with a sanitized `browser-unavailable` category

### Requirement: Firefox runs with an isolated tool-owned profile
The transport SHALL start a new visible Firefox instance on a dedicated profile kept in the tool's ignored private state. It SHALL NOT read, copy, or reuse the owner's everyday browser profiles or cookies.

#### Scenario: Owner's Firefox is already open
- **WHEN** the owner has their normal Firefox running during a run
- **THEN** the tool starts a separate instance on its own profile and does not attach to or modify the owner's instance

#### Scenario: Profile persists between runs
- **WHEN** a later run starts
- **THEN** it reuses the same tool-owned profile, and that profile lives only under the ignored private state directory

### Requirement: HLTB reads execute inside the browser's HLTB page
Every HLTB request under the Firefox transport SHALL be issued from a tab showing the HowLongToBeat site, with the browser's own identity, cookies, and same-origin context. The tool SHALL NOT set a user agent or copy browser cookies into another HTTP client.

#### Scenario: Direct game page read
- **WHEN** refresh observes an HLTB ID through the Firefox transport
- **THEN** the page is read by a same-origin request from the HLTB tab and is validated by the same identity and length rules as plain HTTP

#### Scenario: Discovery search
- **WHEN** discovery initializes a search session and searches through the Firefox transport
- **THEN** the init and search requests are made from the HLTB tab with the browser's own user agent, and session credentials appear only on the search request

### Requirement: Steam access never passes through the browser
Under every transport, Steam library reads and the Steam Web API key SHALL stay in the tool process. They SHALL NOT be sent to, executed in, or stored by the browser or its profile.

#### Scenario: Refresh with the Firefox transport
- **WHEN** a Firefox-transport refresh resolves owned libraries
- **THEN** the Steam requests are made by the tool directly, and the browser profile contains no Steam key, SteamID, or Steam response

### Requirement: The challenge clears without assistance or not at all
On start, the transport SHALL open the HLTB homepage and wait a bounded time for Firefox to clear any challenge by itself. A tab still challenged after the wait, or one asking for interactive verification, SHALL stop HLTB work with `challenge-response`. The tool SHALL NOT interact with challenge content.

#### Scenario: Challenge clears by itself
- **WHEN** the homepage shows a non-interactive challenge that Firefox completes within the wait bound
- **THEN** HLTB requests proceed from that tab

#### Scenario: Challenge does not clear
- **WHEN** the tab still shows a challenge after the wait bound
- **THEN** no HLTB request is made, the run checkpoints and reports `challenge-response`, and the Firefox window remains visible for the owner

#### Scenario: Interactive verification appears
- **WHEN** the page asks for a CAPTCHA or other human verification
- **THEN** the tool does not click, type, or submit anything and stops with `challenge-response`

### Requirement: Clearance can be renewed a bounded number of times
When an in-tab HLTB response is a challenge, the transport SHALL reload the homepage and wait as on start, then retry that request once. Renewals SHALL be capped per run and count against the run's request and time budgets. When the cap is reached or renewal fails, HLTB work SHALL stop with `challenge-response`.

#### Scenario: Clearance expires mid-run
- **WHEN** a game-page read returns a challenge and the homepage clears again within the wait bound
- **THEN** the same read is retried once and the run continues

#### Scenario: Renewal cap reached
- **WHEN** a challenge occurs after the per-run renewal cap is used
- **THEN** no further HLTB requests are made and remaining work is reported as failed or unattempted

### Requirement: The browser transport paces requests conservatively
Under the Firefox transport, consecutive HLTB requests SHALL start at least a fixed minimum interval apart. The interval SHALL be longer than plain HTTP's and SHALL NOT be randomized to imitate human timing. Concurrency SHALL remain one.

#### Scenario: Consecutive game reads
- **WHEN** two HLTB reads are made in a Firefox-transport run
- **THEN** the second starts no sooner than the configured minimum interval after the first

#### Scenario: Interval set below the floor
- **WHEN** the maintainer requests a spacing below the transport's floor
- **THEN** option validation fails before any request

### Requirement: The transport does not conceal automation
The transport SHALL NOT alter or hide the browser's automation indicators or fingerprint, solve CAPTCHAs, rotate proxies or network identities, or retry with altered identities after a denial.

#### Scenario: Site refuses automated browsers
- **WHEN** HLTB refuses the browser because it is under remote control
- **THEN** the run stops with `challenge-response` or `access-denied` and no evasive measure is attempted

### Requirement: The browser is torn down with the run
The transport SHALL close the Firefox instance it started when a run completes, is blocked, fails, or is interrupted. A challenge stop is the exception: the tool SHALL leave the window open for inspection and stop controlling it. The transport SHALL NOT close any browser it did not start.

#### Scenario: Run completes
- **WHEN** a Firefox-transport run writes its candidate and report
- **THEN** the Firefox instance it started is closed

#### Scenario: Run is interrupted
- **WHEN** the maintainer interrupts a Firefox-transport run
- **THEN** the run checkpoints its observations and the Firefox instance it started is closed

### Requirement: Browser diagnostics stay private and sanitized
Reports and errors SHALL describe browser outcomes only by sanitized category. They SHALL NOT include page content, cookies, profile paths, executable paths, or remote-control endpoints.

#### Scenario: Browser fails to start
- **WHEN** Firefox exits or its control connection fails before clearance
- **THEN** the public output contains only a category such as `browser-unavailable` without paths, ports, or process output
