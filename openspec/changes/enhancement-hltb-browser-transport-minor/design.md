# Design

## Context

See `proposal.md` (Why).

The refresh and discovery CLIs already send every HLTB request through `RequestBudget.request()` in `refresh-network.mjs`. That method:
- takes `fetch` as an injected dependency
- enforces spacing, a 15-second timeout, a 5 MiB response cap, retries, the request limit, and the run-time budget
- maps responses to categories

It treats HTTP 401 and 403 as `access-denied`. A regex marks challenge pages, but it predates Fastly, so the Fastly interstitial (HTTP 200, `<title>Client Challenge</title>`, `/_fs-ch-…/` assets) falls through to `unrecognized-page` in `refresh-parser.mjs`.

`discovery-search.mjs` sends a fixed Chrome user agent on its own requests, to match Android's `ScrapingHltbDataSource`.

The tools must stay dependency-free under Node 22, with no install step (`tools/hltb-dataset/README.md`).

## Goals / Non-Goals

**Goals:**
- Swap the transport underneath `RequestBudget` and leave targeting, parsing, review gating, candidate, report, and merge code untouched.
- Make the transport fail closed. Anything it can't clear on its own becomes `challenge-response`.

**Non-Goals:**
- Headless mode, Chrome or Chromium support, or a Playwright/Selenium/geckodriver dependency.
- Hiding `navigator.webdriver`, stealth patches, user-agent overrides, jittered timing, proxy or IP rotation, or CAPTCHA solving.
- Reusing the owner's everyday Firefox profile, or importing its cookies.
- Any change to the Android app's HLTB transport.
- Running pages in parallel.

## Decisions

### Drive Firefox over WebDriver BiDi with Node's built-in WebSocket

Since Firefox 129, `firefox --remote-debugging-port=<p>` exposes WebDriver BiDi at `ws://127.0.0.1:<p>/session`. Node 22 has a global `WebSocket`. The BiDi surface the tool needs is small:
- `session.new`
- `browsingContext.getTree` or `create`
- `browsingContext.navigate`
- `script.callFunction` / `script.evaluate`
- `session.end` / `browser.close`

A roughly 150-line client covers all of it, with no third-party code.

Alternatives considered:
- **Playwright:** adds an npm dependency and ships its own patched Firefox rather than the locally installed one.
- **Selenium + geckodriver:** needs an extra binary and a dependency.
- **Chrome DevTools Protocol:** Firefox removed it.

### Launch the process directly with a dedicated profile

`browser-transport.mjs` spawns Firefox with:
- `--profile <stateDir>/firefox-profile`
- `--no-remote` and `--new-instance`
- `--remote-debugging-port=0`

It reads the chosen port from the `WebDriver BiDi listening on ws://…` line on stderr. With port 0 the OS picks a free port, so the tool doesn't race other processes for one. The spike must confirm that Firefox accepts port 0. If it doesn't, the launcher takes a free port by binding a Node `net` server to port 0, closing it, and passing that port to Firefox.

The Firefox executable is found from, in order:
1. `--firefox-path`
2. the `HLTB_FIREFOX` environment variable
3. the platform default (`/Applications/Firefox.app/Contents/MacOS/firefox` on macOS, otherwise `firefox` on `PATH`)

Alternative rejected: attaching to the owner's running Firefox. Its profile is locked, and attaching would give the script the owner's logged-in sessions.

A persistent tool profile keeps the clearance cookie between runs, which means fewer challenge round-trips for HLTB.

### Make one navigation, then fetch inside the tab

After `session.new`, the transport:
1. navigates one tab to `https://howlongtobeat.com/` with `wait: "complete"`
2. polls `document.title` and checks for challenge markers every 500 ms, up to `CLEARANCE_WAIT_MS` (30 s)

When the tab is clear, the transport exposes a `fetch`-compatible function to `RequestBudget`. Each call runs `script.callFunction` in that tab. The function calls `fetch(url, { method, body, headers: <non-UA headers>, redirect: "error", credentials: "same-origin" })`, reads the body, refuses to read past 5 MiB, and returns `{ status, headers: { "retry-after": … }, text }`. The adapter wraps that result in a minimal Response-like object (`status`, `headers.get`, `text()`) so the budget code keeps a single path.

Fetching inside the tab instead of navigating to each game page means:
- HLTB serves the HTML document only, with no images, ads, or scripts. That is lighter for HLTB and faster for the run.
- `__NEXT_DATA__` is present in the server HTML either way.
- The existing parser and identity checks apply unchanged.

The adapter accepts only `https://howlongtobeat.com/` URLs. It throws `invalid-request` before touching the browser for any other URL, so Steam requests can't be routed through it by mistake. `RequestBudget` keeps `globalThis.fetch` for requests of kind `steam`.

### Pacing is a per-transport floor in `RequestBudget`

The existing `lastStart + 1000` spacing becomes `lastStart + spacingMs`:
- plain HTTP: 1000 ms (unchanged)
- Firefox: default 6000 ms, with a 3000 ms floor
- `--min-spacing-seconds` sets the value, and anything below the floor fails option validation

The spacing is fixed rather than jittered. It exists to be polite to HLTB, not to imitate a human.

The default `--max-run-seconds` under the Firefox transport becomes 3600, because roughly 300 games at 6 seconds each can't fit in 900. An explicit value still wins.

### Challenge detection is shared, and renewal is bounded

A single `isChallengePage(text)` helper in `refresh-network.mjs` covers:
- the existing markers
- `<title>Client Challenge</title>`
- `/_fs-ch-`
- `<title>Just a moment`

`refresh-parser.mjs` imports the helper, so both layers agree.

Under plain HTTP, a challenge page stops the run as it does today. The report adds `hint: "transport-firefox-available"`.

Under the Firefox transport, a challenge response from an in-tab fetch triggers one renewal: the tab navigates to the homepage and waits through the clearance check again, then the request is retried once. `MAX_RENEWALS` is 3 per run. The renewal navigation counts against the request budget. A failed renewal, or one past the cap, sets `budget.stopped = "challenge-response"`.

To detect interactive verification, the transport looks for a known CAPTCHA frame or widget in the DOM:
- `iframe[src*="captcha"]`
- `iframe[src*="challenges.cloudflare.com"]`
- `[class*="captcha"]`

If one is present, the transport stops immediately without waiting out the clearance timeout. Either way, the tool never interacts with the page beyond reading it.

### Transport and spacing are excluded from the resume fingerprint

`optionFingerprint` keeps its current fields. `transport`, `minSpacingSeconds`, and `firefoxPath` are left out. That lets a plain-HTTP run stopped by `challenge-response` resume under `--transport firefox`, which is the main recovery path.

`maxRunSeconds` stays in the fingerprint as it is today. A resume that changes the default by switching transport therefore has to pass the original `--max-run-seconds` explicitly. The README documents this.

### Lifecycle and teardown

A `withBrowser(options, fn)` wrapper owns the whole lifecycle:
1. launch the process
2. connect and create the session
3. clear the challenge
4. run `fn(fetchAdapter)`
5. tear down in `finally`

On a normal finish, a block, or an error, teardown runs `browser.close`, then `SIGTERM`, then `SIGKILL` after 5 seconds.

On SIGINT, the CLI's existing checkpoint path runs first, then teardown.

On a `challenge-response` stop, the wrapper ends the BiDi session and leaves the process running, so the window stays open for inspection. It writes the process ID to `stateDir/firefox.pid`. The next run's launcher then terminates that orphaned instance only if its executable and `--profile` argument still match the tool's profile.

### Discovery user agent

When the transport is Firefox, `SearchSession` omits `User-Agent`, `Origin`, and `Referer` from its request headers. The browser supplies those itself, and `fetch` forbids setting them anyway. It still sends `Accept`, `Content-Type`, and the session headers. Plain-HTTP behaviour is unchanged.

## Risks / Trade-offs

- **Fastly refuses browsers under remote control** (`navigator.webdriver` is true, and Firefox shows the robot icon in the address bar). Then the transport never clears, and the run reports `challenge-response`. Mitigation: task 1 is a live spike against a few app IDs before anything else is built. If it fails, the change stops there and the IGDB alternative is reconsidered. Masking the signal is a non-goal.
- **HLTB may object to automated access even at this low volume.** Mitigations:
  - the transport is opt-in
  - the scope is the owner's own library only
  - requests are spaced 6 seconds apart with concurrency 1
  - every run is capped
  - the tool stops on any denial

  The tool documents that the maintainer is responsible for honouring HLTB's terms.
- **Firefox version drift in the BiDi protocol.** Mitigation: the client uses only stable, standardized BiDi commands and fails with `browser-unavailable` when one is rejected.
- **Unattended visible window.** A run can leave a window open on a challenge stop. That window is intentional and holds nothing secret: the profile is tool-owned, and Steam data never enters it.
- **Tests can't run a real browser in CI.** Mitigation: unit tests inject a fake BiDi socket and a fake process. The live check is a manual task recorded in the README.

## Migration Plan

This is additive and opt-in. Rollback means removing the flag, and the plain-HTTP behaviour stays as it is apart from the corrected challenge classification. No dataset, schema, or Android change is involved.

## Open Questions

- Whether 6 seconds is longer than needed. The live spike's timing can tune the default without changing the specs.
