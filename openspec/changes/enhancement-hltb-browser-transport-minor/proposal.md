# Proposal

## Why

Since December 2026, HowLongToBeat serves a Fastly "Client Challenge" page to every request that doesn't come from a real browser engine. That includes the homepage, direct game pages, and the search API. A real browser passes the challenge invisibly, but the dataset scripts use plain Node `fetch` and receive no data. As a result, `refresh.mjs` and `discover.mjs` can no longer fill completion times for the owner's ~300-game library. Hand entry, the only remaining path, doesn't scale.

An earlier decision ruled out a browser workaround (`2026-11-17-add-reviewed-hltb-game-discovery`, `2026-11-17-fix-hltb-discovery-session`). It assumed denial was occasional and the plain-HTTP transport otherwise worked. That assumption no longer holds: the plain transport now gets nothing back. This change revisits the decision for the maintainer-run dataset tools only.

Source issue: none. Prerequisite changes: none.

## What Changes

- Add an opt-in `--transport firefox` mode to `tools/hltb-dataset/refresh.mjs` and `discover.mjs`. It starts the locally installed Firefox in a visible window with a dedicated, tool-owned profile and controls it over WebDriver BiDi. It needs nothing beyond Node 22's built-in `WebSocket` and `child_process`.
- In that mode, the tool opens the HowLongToBeat homepage in one tab and waits for Firefox to finish loading it normally. All HLTB reads then go through `fetch` calls made inside that tab, so they carry Firefox's own user agent, cookies, and TLS behaviour. Steam reads and the Steam key never pass through the browser.
- The mode is meant to run unattended: the owner can leave the machine while a run proceeds. Pacing is conservative and fixed, with a minimum gap of several seconds between HLTB requests. Every existing request, time, and retry budget still applies.
- The tool does not spoof fingerprints, hide automation signals, solve CAPTCHAs, rotate proxies, or import cookies from the owner's everyday Firefox profile. If the challenge doesn't clear within a bounded wait, or the page asks for interactive verification, the run stops, checkpoints, and reports `challenge-response`. The window stays open so the owner can see what happened, and the run can resume later.
- Plain-HTTP mode now recognizes the Fastly challenge page (`Client Challenge` title, `/_fs-ch-` assets) and stops with `challenge-response`. Today it misreports the page as `unrecognized-page`. In that case the report suggests the Firefox transport.
- A refresh run interrupted under one transport can be resumed under the other. The transport doesn't change the frozen plan or what counts as a valid observation.
- Parsing, identity validation, review gating, candidate/report output, and `merge.mjs` stay unchanged.

## Capabilities

### New Capabilities
- `hltb-dataset-browser-transport`: covers the maintainer-run Firefox transport for the HLTB dataset tools, including:
  - how Firefox is launched with an isolated profile
  - how the challenge is allowed to clear and how long the tool waits
  - in-tab request execution
  - fixed pacing
  - the stop-and-resume rule for challenges that don't clear
  - teardown
  - what the transport refuses to do

### Modified Capabilities
- `hltb-dataset-discovery`: *Search requests preserve bounded access behavior* and *Discovery session requests share a consistent client contract* currently forbid any browser workaround and require the fixed Chrome user agent. They change to allow the opt-in Firefox transport, which uses the browser's own identity, while keeping the stop-on-challenge rule and the ban on header cycling.
- `hltb-dataset-refresh`: *Request budgets bound retries and waiting* gains the transport-specific minimum spacing and the bounded challenge re-clearance. *Resume preserves the original plan and observation times* states that the transport is not part of resume compatibility.

## Impact

- **Code:** `tools/hltb-dataset/`:
  - new `browser-transport.mjs` containing the Firefox launcher, the BiDi client, and the in-tab fetch adapter
  - `refresh-network.mjs`, which gets an injected fetch, per-transport spacing, and Fastly challenge markers
  - `refresh-parser.mjs`, which gets Fastly challenge markers
  - `refresh-options.mjs` and `discover.mjs`, which get the new flags
  - `discovery-search.mjs`, which stops overriding the user agent under the browser transport
  - new tests
- **Runtime requirements:** Node 22 or later (already documented) and a local Firefox 129 or later. There are still no npm dependencies and no install step.
- **Private state:** a dedicated Firefox profile under the git-ignored `tools/hltb-dataset/.local/firefox-profile/`.
- **Docs:** `tools/hltb-dataset/README.md` and the `hltb-dataset-refresh` skill guidance.
- **Unaffected:** the Android app, its `ScrapingHltbDataSource`, `functions/`, and `agent/`. The app benefits only through the published dataset.
- **Risk:** Fastly may refuse browsers that are under remote control (Firefox reports `navigator.webdriver = true`). This change deliberately does not hide that signal, so if Fastly refuses, the transport fails cleanly with `challenge-response` rather than escalating. The first task is a live spike that checks this before the rest is built.
