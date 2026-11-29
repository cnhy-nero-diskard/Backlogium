# Remote launch design

## Context

The archived `add-desktop-agent` change established a version 1 LAN API with a pinned certificate,
signed requests, replay protection, and a complete Steam installation report. Android retains the
last successful report for display. That report can outlive the desktop's current reachability.

The live-status repository reads the configured Steam account with `GetPlayerSummaries`. It exposes
a shared live state that can retain its last value on failure or begin with a rehydrated session.
Its ordinary idle checks may have stopped by the time the player taps Play on Desktop.

## Goals / Non-Goals

Keep the operation limited to launching fully installed Steam apps through the paired Windows
agent, and give the player a clear result even when the LAN is their only connection. Wake-on-LAN,
scheduling, other desktop controls, streaming, and desktop-local running-game detection are outside
this change. The existing engine remains responsible for sessions, playtime, and XP.

## Decisions

### 1. Authorize using the same complete scan used for reporting

Use a fresh `steam.Scan` result for each authenticated launch. The existing scanner checks that the
manifest's AppID agrees with its filename and that its flags indicate a fully installed app. It
also returns an error if any configured library cannot be read or parsed. A file existence check
would admit incomplete installations and let reporting and launch disagree.

Use the same registry-resolved Steam root for the scan and invocation. The Windows host
implementation invokes the absolute path to `steam.exe` directly with `-applaunch` and the decimal
AppID. No shell, protocol handler, or caller-supplied launch options are involved. Host-side Steam
settings still apply. A successful process start means Steam was invoked, and the agent releases
the process handle promptly.

### 2. Add a version 1 capability and signed POST

The authenticated `GET /v1/hello` response adds an optional `supportsLaunch` boolean. The new
agent sets it to true. A missing value defaults to false on Android. Keep `version: 1`, the
existing pairing response, and existing credentials. The older Android JSON decoder already
ignores unknown fields.

`POST /v1/launch` accepts exactly one JSON field, `appId`, a positive unsigned 32-bit integer.
Use a bounded body and reject duplicate or unknown fields, missing or out-of-range values, and
trailing JSON. Authenticate the exact method, target, and body bytes using the existing durable
replay protection before invoking anything. Android signs the bytes it actually sends and uses
the existing pin, timeout, and no-redirect configuration, with retries disabled.

| Result | Representation |
| --- | --- |
| Steam invocation started | HTTP 202 with JSON status `accepted` |
| Definitive refusal | JSON status `refused` with a reason of `invalid_request` (400), `not_installed` (409), `installation_unavailable` (503), `invocation_failed` (503), or `nonce_persistence_failed` (503) |
| Pairing or signature rejected | Existing HTTP 401 behavior |
| Launch route absent on a verified agent | HTTP 404. Invalidate launch support and refresh identity. |
| Outcome unknown | Timeout, connection loss, or an unexpected response after the request might have been delivered |

If the agent cannot durably record the authenticated launch nonce, it returns
`nonce_persistence_failed` before calling the launch handler. It never bypasses durable replay
protection to invoke Steam.

Before dispatch, a proven connection or identity failure updates availability without entering
the unknown-outcome state. After possible delivery, the client requires a recognized response to
claim that the agent refused. A lost acknowledgement never causes a second POST. Use the existing
local `agent.log` for authenticated launch decisions. Log typed outcomes and validated AppIDs and
omit credentials, signing headers, and raw request bodies.

### 3. Separate current launch eligibility from dated installation display

Refresh through `AgentRepository` when game detail becomes visible or the app returns to it. While
a launch-capable desktop's detail remains visible, schedule a refresh every 30 seconds. Reuse the
repository's in-flight refresh and address recovery. A paired desktop that is unavailable or
still running the older agent can be checked again from game detail. Do not start a detail
refresh loop for an unpaired app or while the detail is hidden.

Use authenticated hello and a successful installation report from the current pairing as the
eligibility check. A report loaded from disk only serves the existing dated installation surface.
A successful check is eligible for 45 seconds on the elapsed-time clock, and a newly observed
failure invalidates it immediately. An in-progress refresh can leave a still-current result usable. At
submission, verify the in-memory eligibility and pairing again. The agent independently rescans
before invoking Steam. An installation refusal refreshes the display through a read-only request.

Reuse the dated installation line in game detail. The launch control distinguishes checking,
unavailable report, unreachable or untrusted desktop, and update required. Only a current
successful report can establish that the game is absent for launch eligibility.

### 4. Keep one attempt in memory for each game and pairing

Reserve an attempt atomically at submission, before starting I/O. An application-scoped owner
keeps the attempt through navigation and configuration changes, and game detail observes its
state. Release the reservation after a definitive refusal, unknown result, or completed presence
check. Unpairing or replacing the desktop clears its local attempts and cancels outstanding
observation. A request already dispatched may still complete on the host.

Show **Sending launch request** during the POST and **Launch requested · Checking Steam** after
acknowledgement. An acknowledgement remains visible when the presence check ends. Use **Steam
reports this game running** for a match, **Steam did not show this game running during the check**
after usable observations without a match, **No internet connection to check Steam** when the
phone lacks internet, and **Couldn't check Steam presence** when no usable account observation was
available. A refusal and an unknown outcome are separate request results. A player can initiate
another attempt once the reservation is released and current availability permits it.

### 5. Check fresh account presence for a bounded window

On acknowledgement, start a two-minute elapsed-time window. While foregrounded, request a
live-status check immediately and at ten-second intervals until a fresh match or the deadline.
Reuse the shared fetch and serialization path in `LiveStatusRepository` so the existing recording
of observations is preserved. Expose whether a check made a usable observation, alongside its
account, app identity, and timing. Keep ordinary live-status behavior on failures. A retained
value or a request already in progress before acknowledgement cannot resolve the launch check.

A successful observation for the same account and game establishes current account presence.
Steam can report a game that was already running or that started on another machine. Game detail
uses account-level wording in both cases and ordinary live status continues independently.

If validated internet is unavailable, the app can end the check with the no-internet result
without making a Steam call. Otherwise, transient fetch errors can recover on the next check. If
the deadline passes without a match, use the no-match result only if a usable account observation
was made. Missing credentials or an observation for a replacement account cannot supply a match.
A presence field Steam withholds is subject to the same visibility limits as ordinary live status.

Pause these checks when the app backgrounds. On return, resume only for the remaining elapsed
time or settle the expired attempt. The check creates no background work, does not enable Live
Monitor, and does not persist across process death. Ordinary late presence can still update the
app's running-game display without changing the expired launch result.

## Risks / Trade-offs

- Steam can open a launcher, prompt for login, apply an update, or refuse to start the game after
  invocation. The UI preserves acknowledgement and describes only the presence it observed.
- A desktop can sleep or its installation can change between refresh and submission. Eligibility
  expires, and the request itself can return a newer outcome. The host never uses the phone's
  cached installation report to authorize launch.
- Steam library data can be temporarily unreadable. The installation check fails closed while
  the player can still see the last dated report.
