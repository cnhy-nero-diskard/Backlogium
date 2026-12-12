# Spec Delta

## MODIFIED Requirements

### Requirement: Request budgets bound retries and waiting
Requests SHALL have finite limits for concurrency, timeout, retries, and total request/wait time. Valid rate-limit instructions SHALL be respected within those limits; exhaustion SHALL be reported explicitly. Minimum request spacing SHALL depend on the transport: the Firefox transport uses its own longer floor. Browser start, clearance waits, and clearance renewals SHALL consume the same run budget.

#### Scenario: Rate-limit budget exhausted
- **WHEN** backoff would exceed the remaining run budget
- **THEN** the tool stops further requests and reports rate-limited or unattempted entries without marking them successful

#### Scenario: Clearance wait exceeds the remaining budget
- **WHEN** a Firefox-transport clearance wait would exceed the remaining run budget
- **THEN** the tool stops with budget exhaustion and reports remaining entries as unattempted

### Requirement: Resume preserves the original plan and observation times
The tool SHALL checkpoint a frozen target plan and completed observations so an interrupted run can resume without re-fetching completed entries. Resume SHALL require a compatible mode, mapping scope, source baseline, review-input content, and state version; incompatible state SHALL block rather than silently broaden scope. The HLTB transport SHALL NOT affect resume compatibility. Saved observations SHALL retain their actual fetch times. Failed and unattempted entries SHALL remain distinguishable from completed entries.

#### Scenario: Resume after interruption
- **WHEN** a compatible saved run contains completed entries and remaining targets
- **THEN** only remaining eligible work is requested and the saved successful observation times are unchanged

#### Scenario: Resume against a different baseline
- **WHEN** the dataset or reviewed mapping inputs no longer match the saved plan
- **THEN** resume is blocked and a new run or an explicit reviewed reconciliation is required

#### Scenario: Approval changes during a paused run
- **WHEN** a candidate-review artifact changes after its plan was frozen, including withdrawal of an approval
- **THEN** resume blocks before network requests or candidate replacement rather than using the former approval

#### Scenario: Resume under a different transport
- **WHEN** a run stopped by a plain-HTTP challenge is resumed with the Firefox transport and otherwise identical options
- **THEN** the resume is accepted, completed observations keep their fetch times, and only remaining entries are requested

## ADDED Requirements

### Requirement: Challenge pages are classified, not parsed
Under every transport, an HLTB response that is a bot-challenge page, including the Fastly "Client Challenge" interstitial, SHALL be classified as `challenge-response` and not as an unrecognized or malformed page. A plain-HTTP report stopped this way SHALL say that the Firefox transport is available.

#### Scenario: Fastly interstitial over plain HTTP
- **WHEN** a direct game-page read returns HTTP 200 with the Fastly "Client Challenge" page
- **THEN** the entry fails with `challenge-response`, further HLTB work stops, and the report points to the Firefox transport

#### Scenario: Ordinary page without game data
- **WHEN** a page without challenge markers lacks the recognized game data
- **THEN** it is still reported as `unrecognized-page`
