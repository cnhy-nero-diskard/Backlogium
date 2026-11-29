## Context

Installed state is not available from any Steam Web API endpoint. It exists only on the host, as
`steamapps/libraryfolders.vdf` listing the library roots and an `appmanifest_<appid>.acf` per
installed app inside each. Reading it requires code on the machine.

Constraints that shape everything below:

- **Windows first.** SteamOS is explicitly an open decision, not a dropped one.
- **Awake-only.** No Wake-on-LAN. A sleeping host is simply unreachable, and the app says so.
- **Personal use.** No installer, no code signing, no update channel.
- **Same repo.** `settings.gradle.kts` includes only `:app` and `:gamification`, so a top-level
  `agent/` is invisible to Gradle exactly as `functions/` is.
- **Read-only reporting.** Pairing changes the agent's own credentials. The command channel is a
  later change.
- `EncryptedCredentialStore` already exists, Keystore-backed, holding the Steam key.
- The app must continue to work with no network and no cloud.

## Goals / Non-Goals

**Goals:**

- The app can show which tracked games were installed on the paired desktop at the last
  successful report.
- Pairing is a one-time act that survives reboots on both sides.
- A hostile device on the same Wi-Fi cannot impersonate the agent or forge its reports.
- LAN requests have no effect on Steam, its library, or system settings.
- Host-specific behaviour is isolated well enough that SteamOS is a later recompile.
- Settings offers pairing. Installation surfaces appear once the paired desktop has reported.

**Non-Goals:**

- Launching games. `add-remote-launch` adds the only verb that acts, on top of this foundation.
- Waking, sleeping, or otherwise controlling the host.
- Streaming, input forwarding, or anything resembling remote control.
- Multiple paired hosts. The protocol leaves room; v1 pairs one.
- Cloud relay or reachability from outside the LAN.
- Any use of Firestore.

## Decisions

### 1. Go, accepting a third language in the repo

The agent is a background process on a Windows desktop, and distribution dominates the choice. Go
produces a single static executable of a few megabytes with no runtime dependency, and
`GOOS=linux GOARCH=amd64` produces the SteamOS build from the same source when that decision is
made.

The alternative that preserves repo consistency is TypeScript, reusing `functions/`' toolchain.
Rejected: it requires either a preinstalled Node on the host or a single-executable bundle roughly
ten times the size, which reliably attracts Defender heuristics on an unsigned binary. That is
paying for repo tidiness with the user's install experience, on the machine least able to absorb
it. `.NET` was considered and rejected for making a SteamOS build materially harder — the opposite
of the property being preserved.

`functions/` already established that an independent toolchain can live in a sibling directory
without entering Gradle's build graph. This is the same pattern, not a new one.

### 2. Read-only first, as a security ordering rather than a scoping convenience

Splitting the agent from the launch verb is not only about change size. An agent that answers "what
is installed" has an attack surface consisting of information disclosure about a game library. An
agent that accepts "run this" is a remote execution primitive on a personal machine. Establishing
discovery, pairing, certificate pinning, and request signing against the harmless version means the
dangerous verb arrives on a trust model that has already been reviewed and used, rather than
arriving alongside it.

### 3. Verify the TLS certificate at pairing and sign report requests

Use HTTPS for LAN communication so the app can keep its existing cleartext policy.

- The agent generates and persists a self-signed certificate. The tray displays its full
  SHA-256 fingerprint and a short-lived, single-use PIN during a pairing session.
- The phone displays the fingerprint of the endpoint's certificate for the player to compare
  with the desktop. It submits the PIN only over TLS with the confirmed certificate, including
  if the connection is reopened between verification and submission. Discovery and manual
  addresses supply connection candidates. After pairing, the phone pins the verified certificate.
- Each authenticated request carries an HMAC-SHA256 over an unambiguous encoding of its HTTP
  method, request target, body, timestamp, and nonce. The agent checks the timestamp window and
  records nonce acceptance atomically before handling the request. It persists accepted nonces
  for the rest of that window so a restart still rejects a replay.

Comparing the fingerprint with the desktop establishes trust before the phone reveals the PIN.
Certificate pinning and request signatures then protect subsequent reports.

The phone can forget the pairing and clear its report while the desktop is offline. This clears
the phone's credentials immediately. Host-side revocation requires the local tray action or a
successful replacement pairing, either of which invalidates the old secret across restarts.

### 4. mDNS discovery and manual entry

Offer manual host entry alongside discovery. It works when multicast is unavailable and the
devices can still connect directly. If network isolation blocks direct traffic, the app reports
that the address is unreachable.

### 5. Installed state is host-owned, cached, and always dated

The app stores the entries and confirmation time together in Room. A successful empty report
still has a confirmation time. A failed refresh preserves the previous entries and date. Each
surface shows the date the state was confirmed, including when the desktop is asleep.

Tie the cache and refresh results to the active pairing so a late response cannot restore a
removed pairing's report. A future migration may clear the re-fetchable cache tables while
preserving the rest of the database.

### 6. Match installation state to tracked games

Match the desktop's report to existing Library rows by Steam app ID. Owned and Family Shared
rows both get installation status. The existing game-source rules govern admission. The
ready-to-play filter composes with the Library's active filters and uses the same recovery
controls.

### 7. One host-specific interface, so SteamOS stays open

Everything that differs between Windows and SteamOS — locating the Steam installation, path
conventions, the autostart mechanism, and the tray integration — sits behind a single interface
with a Windows implementation. The wire protocol carries no Windows concepts.

The point is not to build SteamOS support now. It is to ensure the later decision is a package to
write, not a design to redo. SteamOS additionally has an immutable rootfs and update cycles that
remove software outside the home directory, so it will need its own persistence approach
regardless — which is precisely why it is a separate decision.

Develop and run the Go and Android unit suites on the Mac, and cross-build the Windows
executable there. Keep Steam parsing, pairing, and protocol tests runnable on macOS with
Steam file fixtures, temporary directories, and loopback connections. Use a hosted Windows
runner if automated tests need native Windows APIs. The gaming PC is reserved for short smoke
tests with its real Steam installation, the signed-in desktop session, and an Android phone.

Write smoke-test diagnostics to a local log file so a developer can collect them from tray and
Startup runs. Keep pairing codes, shared secrets, and authentication headers out of the logs.

Use Windows OpenSSH on the private LAN for remote smoke checks. Give the Mac key-based
access and verify the Windows host key at setup. During a test session, use SCP to copy the
Mac-built executable to the PC and collect its logs, and use SSH for short command-line checks.
Run tray, Startup, and phone pairing checks in the signed-in Windows session. If SSH is
unavailable, transfer the build and log manually. The desktop agent's protocol remains read-only.

### 8. No installer, no signing, given personal use

The binary is built with `go build` and started from the Startup folder. SmartScreen's unsigned-
binary warning on first run is accepted and documented in `agent/README.md` rather than paid for
with a signing certificate. Windows Firewall will prompt on first bind and must be allowed on the
Private profile; this is the single most likely cause of "it does not appear," so it is documented
first rather than last.

If distribution to anyone else ever happens, signing and an installer become real work — noted here
so the omission reads as a decision rather than an oversight.

## Risks / Trade-offs

- **A third toolchain raises the repo's onboarding cost.** → Contained the same way `functions/` is:
  independent build, own README, its own row in `CLAUDE.md`'s table, and no entanglement with the
  Gradle graph. An agent change never requires a Gradle build, or the reverse.

- **The agent runs unsigned and prompts on install.** → Accepted for personal use, documented
  prominently. It is the first thing a future distribution decision would have to revisit.

- **Pairing has a trust window.** The six-digit PIN authenticates the phone to the agent. The
  window is short, opened deliberately by the user at the host, and closes on success or timeout.
  Failed attempts are rate-limited.

- **Cached installed state can be wrong.** → Every surface dates it, and the ready-to-play filter
  is a convenience rather than a guarantee. The cost of being wrong is a game that needs
  downloading — recoverable, and visible the moment the player looks at the desktop.

- **mDNS on Android needs care.** `NsdManager` has a long history of platform quirks. → Manual entry
  is a peer path precisely so discovery problems degrade to mild inconvenience rather than a
  broken feature.

- **`libraryfolders.vdf` is an undocumented format that Valve has changed before.** → Parse
  defensively and treat a parse failure as "no report," never as "nothing installed." An empty
  report and a failed read must not be confusable, or a parser regression would silently empty the
  player's ready-to-play list.
