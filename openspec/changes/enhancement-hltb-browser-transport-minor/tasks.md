# Tasks

Commands used below:
- `TEST` = `node --test tools/hltb-dataset/test/` run under Node 22, the same dependency-free suite the README documents
- `GATE` = `node tools/hltb-dataset/merge.mjs --check tools/hltb-dataset/dataset.json`
- `LIVE` = a manual run against the owner's library, with `STEAM_WEB_API_KEY` set in the environment and a few `--app-id` values

## 1. Feasibility spike (stop here if it fails)

- [ ] 1.1 Write a throwaway script outside the repo, in the session scratchpad. It launches the local Firefox with `--no-remote --new-instance --profile <temp> --remote-debugging-port=0`, opens a WebDriver BiDi session through Node 22's `WebSocket`, navigates to `https://howlongtobeat.com/`, and polls `document.title`. Record:
  - whether Firefox accepts port 0
  - whether the challenge clears without any input, and how long it takes
  - whether an in-tab `fetch('/game/<id>')` for three known IDs returns HTML containing `__NEXT_DATA__`

  Verify by recording the findings in this change's `design.md` (Risks, plus the port-0 note). If the challenge never clears or asks for interactive verification, mark the change blocked in `proposal.md` and stop.

## 2. Shared challenge classification

- [ ] 2.1 Add `isChallengePage(text)` to `refresh-network.mjs` covering the existing markers plus `<title>Client Challenge</title>`, `/_fs-ch-` and `<title>Just a moment`. Use it in both `RequestBudget.request` and `parseGamePage`. Verify with new `TEST` cases:
  - a 200 Fastly interstitial yields `challenge-response` and stops the run
  - a page without markers and without `__NEXT_DATA__` still yields `unrecognized-page`
- [ ] 2.2 When a plain-HTTP run stops on `challenge-response`, add `hint: "transport-firefox-available"` to the refresh and discovery reports. Verify with `TEST` report snapshots and the README section on failure categories.

## 3. Options and pacing

- [ ] 3.1 Add these flags to `refresh-options.mjs` and the discovery option parser, and document them in both HELP texts:
  - `--transport http|firefox` (default `http`)
  - `--min-spacing-seconds <n>` (Firefox only, default 6, floor 3)
  - `--firefox-path <file>`

  Under Firefox, `--max-run-seconds` defaults to 3600 unless given. Verify with `refresh-options.test.mjs` cases for:
  - defaults
  - a spacing below the floor (`invalid-budget`)
  - a spacing used with `http` (`unexpected-option`)
  - an unknown transport
  - `--dry-run` with `--transport firefox` (accepted, starts no browser)
- [ ] 3.2 Make `RequestBudget` spacing come from options (`spacingMs`) instead of the fixed 1000 ms. Verify with an existing-style fake-clock `TEST` case that consecutive HLTB requests start at least `spacingMs` apart, and that plain HTTP stays at 1000 ms.
- [ ] 3.3 Leave `transport`, `minSpacingSeconds` and `firefoxPath` out of `optionFingerprint`. Verify with a `refresh-run.test.mjs` case: a run stopped by a plain-HTTP challenge resumes under `transport: firefox` (fake fetch), keeps completed observation times, and requests only the remaining IDs.

## 4. Firefox transport

- [ ] 4.1 Create `browser-transport.mjs` with:
  - Firefox executable resolution (flag, then the `HLTB_FIREFOX` environment variable, then the platform default)
  - process launch on `<stateDir>/firefox-profile`
  - parsing the BiDi endpoint from stderr, with the free-port fallback if the spike found port 0 unsupported
  - a minimal BiDi client: command IDs, result and error routing, a per-command timeout

  Verify with `TEST` cases using an injected fake spawn and a fake `WebSocket`. They cover a missing executable (`browser-unavailable`), Firefox exiting before printing an endpoint, and a rejected BiDi command, each with a sanitized category and no paths or ports in the error.
- [ ] 4.2 Implement the clearance wait:
  - navigate to the homepage
  - poll the title and markers every 500 ms up to 30 s, within the remaining budget
  - stop early on CAPTCHA or widget selectors

  Verify with fake-BiDi `TEST` cases for: clears on the third poll; never clears (`challenge-response`); interactive widget present (`challenge-response` without waiting out the timeout, and no input commands sent); wait longer than the remaining budget (`budget-exhausted`).
- [ ] 4.3 Implement the in-tab fetch adapter through `script.callFunction`. It:
  - allows the HLTB origin only, rejecting other URLs with `invalid-request` before any BiDi call
  - drops `User-Agent`, `Origin` and `Referer`
  - sets `redirect: "error"`
  - caps the body at 5 MiB in the page
  - returns a Response-like object

  Verify with `TEST` cases for: a Steam URL refused; an oversized body giving `response-too-large`; status and `retry-after` passed through to the existing 429 handling.
- [ ] 4.4 Implement bounded renewal: on a challenge response under Firefox, re-navigate, clear, and retry once, up to 3 renewals per run, each counting against the request budget. Verify with fake-BiDi `TEST` cases: one renewal followed by success; a renewal that fails to clear; the fourth challenge stopping the run with remaining entries unattempted.
- [ ] 4.5 Implement `withBrowser` teardown:
  - `browser.close`, then `SIGTERM`, then `SIGKILL` after 5 s on completion, block, error, or SIGINT (after the checkpoint)
  - on a `challenge-response` stop, keep the window open and write `firefox.pid`
  - on the next launch, kill the orphan only if its command line matches the tool profile

  Verify with fake-process `TEST` cases for each path, including that a process whose command line doesn't match is left alone.

## 5. Wire the transport into the CLIs

- [ ] 5.1 Make `runRefresh` and `runDiscovery` construct `RequestBudget` with `fetch` from `withBrowser` for HLTB requests when `transport === "firefox"`. Steam requests keep `globalThis.fetch`. Dry runs and `--inspect` never call `withBrowser`. Verify with `TEST` cases confirming that:
  - a Firefox dry run starts no browser
  - a Firefox refresh sends no Steam URL or key to the fake adapter
  - candidate and report output are byte-identical to a plain-HTTP run given the same fake page bodies
- [ ] 5.2 Make `SearchSession` omit `User-Agent`, `Origin` and `Referer` under Firefox and keep the plain-HTTP header set unchanged. Verify `discovery-network.test.mjs` with one case per transport, checking that session credentials appear only on the search POST.
- [ ] 5.3 Check that reports and errors contain no profile paths, executable paths, ports, page bodies or cookies. Verify with a `TEST` case that runs a failing Firefox launch and a challenge stop, then searches the serialized report and stderr for the profile path, the executable path and `ws://`.

## 6. Documentation

- [ ] 6.1 Update `tools/hltb-dataset/README.md` to cover:
  - Firefox 129+ as a requirement for the transport
  - the flags and defaults
  - that a run can be left unattended, and that the window may stay open on a challenge stop
  - the tool-owned profile under `.local/`
  - resuming a plain-HTTP challenge stop with `--transport firefox` and the original `--max-run-seconds`
  - the things the transport refuses to do
  - that the maintainer is responsible for honouring HLTB's terms

  Also replace the "No access-control workaround is used" line. Verify that the documented commands run as written with `--help` and `--dry-run`.
- [ ] 6.2 Update the `hltb-dataset-refresh` skill guidance so that a `challenge-response` result suggests resuming with `--transport firefox`. Verify that the skill text names the exact flag and the resume form.

## 7. Integration checks

- [ ] 7.1 Run `TEST` and `GATE` under Node 22. Verify both pass, and that `cd agent && go build ./...` and `npm --prefix functions run build` are unaffected (no files under those paths changed).
- [ ] 7.2 `LIVE`: run `refresh.mjs --transport firefox --app-id <3 owned IDs>` in missing-only or refresh-all mode. Verify that:
  - the window opens, clears and closes
  - the report shows usable observations
  - `candidate.json` passes `GATE`
  - `dataset.json` is untouched
- [ ] 7.3 `LIVE`: run `discover.mjs --transport firefox --app-id <2 uncovered IDs>`. Verify that the review file contains ranked pending candidates and that the report shows no `sessionFailure`.

## Workflow follow-up

- Apply a full-library refresh through the existing review and `merge.mjs` flow only after 7.2 and 7.3 pass.
- Archive the change after review, syncing the three delta specs.
