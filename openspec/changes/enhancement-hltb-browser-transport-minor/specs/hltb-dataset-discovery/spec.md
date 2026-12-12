# Spec Delta

## MODIFIED Requirements

### Requirement: Search requests preserve bounded access behavior
Discovery SHALL preserve the refresh workflow's request spacing, concurrency, timeout, response-size, retry, and run-budget limits across Steam reads, session setup, endpoint discovery, and searches. Endpoint discovery SHALL remain same-origin and finitely bounded. HLTB access-denied or challenge responses SHALL stop further HLTB work without bypass or session-reset retries. The only exception is the explicitly selected Firefox transport, which may renew browser clearance within its bounded renewal rule.

#### Scenario: Access denial during initialization
- **WHEN** HLTB returns access denial or a challenge during session setup
- **THEN** no alternate endpoint, broader search, or later app request is attempted, and no browser is started unless the maintainer selected the Firefox transport for this run

#### Scenario: Rate limit exceeds remaining budget
- **WHEN** required Retry-After waiting exceeds the approved runtime budget
- **THEN** discovery stops within the budget and distinguishes failed work from apps never attempted

#### Scenario: Endpoint rotation
- **WHEN** the search fast path is absent without access denial or challenge evidence
- **THEN** only bounded same-origin endpoint discovery is attempted and all requests consume the existing budget

#### Scenario: Challenge under the Firefox transport
- **WHEN** a Firefox-transport search returns a challenge
- **THEN** at most the transport's bounded clearance renewal is attempted, and if it does not clear, discovery stops as for any other challenge

### Requirement: Discovery session requests share a consistent client contract
Discovery SHALL use a consistent client identity and same-origin request context for session initialization, public endpoint discovery, and search POSTs. Under plain HTTP that identity is the fixed aligned header set. Under the Firefox transport it is the browser's own identity, unmodified. Header alignment SHALL NOT introduce automatic header cycling, denial retries, or changes to Steam and direct-page refresh request defaults.

#### Scenario: Initialization followed by search
- **WHEN** discovery initializes a session and sends a search over plain HTTP
- **THEN** both requests use the same user agent, the HLTB origin and homepage referer, and appropriate accept headers, with session credentials confined to the search request

#### Scenario: Initialization followed by search in Firefox
- **WHEN** discovery initializes a session and sends a search through the Firefox transport
- **THEN** both requests come from the same HLTB tab with the browser's own user agent and no tool-supplied user agent, with session credentials confined to the search request

#### Scenario: Access denial with aligned headers
- **WHEN** an HLTB request returns access denial or a challenge
- **THEN** discovery stops without retrying with different headers, resetting the session, discovering another endpoint, or requesting another app
