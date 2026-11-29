## 1. Agent skeleton

- [x] 1.1 Create `agent/` with `go.mod`, `cmd/backlogium-agent/main.go`, and a `.gitignore` for build output; confirm Gradle is unaffected by running `./gradlew assembleDebug`
- [x] 1.2 Add `agent/README.md` covering build, first run, autostart, the Windows Firewall prompt on the Private profile, and the SmartScreen warning for an unsigned binary — firewall first, since it is the most likely cause of "it does not appear"
- [x] 1.3 Define a `Host` interface for every OS-specific concern (locating Steam, path conventions, autostart, tray) with a Windows implementation, so no OS assumption reaches the protocol layer
- [x] 1.4 Add a tray icon exposing the agent's status, its address, local pairing and revocation controls, and quit
- [x] 1.5 Add autostart via a Startup-folder shortcut, installable and removable from the tray
- [x] 1.6 Write startup, Steam scan, and connection diagnostics to a local log file for tray and Startup runs. Document the log location in `agent/README.md` and exclude pairing codes, shared secrets, and authentication headers from the log.

## 2. Reading Steam's installation records

- [x] 2.1 Locate the Steam installation on Windows via the registry, behind the `Host` interface
- [x] 2.2 Parse `libraryfolders.vdf` defensively to enumerate every configured library root
- [x] 2.3 Parse `appmanifest_<appid>.acf` in each root for appid and size on disk
- [x] 2.4 Distinguish complete reports, successful empty reports, and failures. Fail the refresh if any configured library or manifest cannot be read or parsed.
- [x] 2.5 Add Go fixture tests for a malformed manifest, an unrecognised `libraryfolders.vdf` shape, an unreadable secondary library, and a genuinely empty library

## 3. Trust and transport

- [x] 3.1 Generate a self-signed certificate on first run and persist it beside the agent's state
- [x] 3.2 Display the full certificate fingerprint and a short-lived, single-use PIN from the tray. Rate-limit PIN attempts, persist one active secret, and invalidate it on local revocation or successful replacement.
- [x] 3.3 Sign the method, request target, body, timestamp, and nonce with HMAC-SHA256. Reject stale timestamps and record accepted nonces atomically and across restarts for the rest of the acceptance window.
- [x] 3.4 Expose pairing, `GET /v1/hello` for identity, machine name, and version, and `GET /v1/installed` for the report
- [x] 3.5 Test unsigned and modified requests, stale timestamps, replay across restarts, consumed and expired PINs, rejection of old secrets after revocation or replacement, and unknown operations
- [x] 3.6 Advertise `_backlogium._tcp` over mDNS, including the agent's identity so a discovered agent can be matched to a pairing

## 4. App-side client

- [x] 4.1 Add `data/agent/` with a discovery source using `NsdManager` and a manual-address path of equal standing
- [x] 4.2 Require the player to confirm the displayed certificate fingerprint before submitting the PIN over TLS to the verified endpoint. Pin the certificate and store the secret in `EncryptedCredentialStore`.
- [x] 4.3 Implement the signed client for `hello` and `installed`, refusing to proceed when the presented certificate does not match the pinned fingerprint
- [x] 4.4 Add a Room migration for installed entries and report metadata. Replace both atomically on a successful refresh, including for an empty report, and preserve the rest of the database.
- [x] 4.5 Add a repository exposing installed state as domain models, keeping entities inside `data/`
- [x] 4.6 Fetch on app foreground and on manual request; never treat an unreachable host as an error state of the app
- [x] 4.7 Test that a mismatched certificate prevents PIN submission and that fetch failures preserve dated state, including when a reachable desktop fails to produce a complete report

## 5. App surfaces

- [x] 5.1 Add Settings controls for discovery, manual entry, certificate verification, pairing, refresh, status, and unpairing
- [x] 5.2 Clear pairing credentials, cached state, and the active installation filter on local unpair, including offline. Test that a delayed response cannot restore the cache after unpairing or replacement.
- [x] 5.3 Show installed state and its confirmation date on game detail, and nothing at all when unpaired or never reported
- [x] 5.4 Add the ready-to-play filter for tracked owned and Family Shared games. Offer it after a successful report, including an empty one, and integrate it with existing active filters, no-matches recovery, and clear all.
- [x] 5.5 Verify that the filter composes with search and existing filters and preserves Library sort, grouping, and density

## 6. Documentation

- [x] 6.1 Add the third row to `CLAUDE.md`'s build table (`agent/`, Go, `go build`) and state that it is independent of both existing build systems
- [x] 6.2 Record in `CLAUDE.md` that the agent is read-only by design and that a command verb is a separate, later decision
- [x] 6.3 Note in `agent/README.md` that SteamOS is an open decision, and what would differ — immutable rootfs, persistence across system updates, autostart mechanism

## 7. Verification

Run builds and unit suites on the Mac. Use a hosted Windows runner for any native Windows
automated tests. Use the gaming PC only for the short hardware smoke checks below. Use
Windows OpenSSH over the private LAN to stage the Mac-built executable, run command-line
checks, and collect logs. Verify the tray, Startup, and phone pairing in the signed-in Windows
session. If SSH is unavailable, transfer the executable and logs manually.

- [x] 7.1 Run `go build ./...` and `go test ./...` in `agent/` on the Mac, then cross-build the Windows executable there
- [x] 7.2 Run `./gradlew :gamification:test :app:testDebugUnitTest` and `./gradlew assembleDebug` on the Mac
- [x] 7.3 Use the repository-boundary check in `CLAUDE.md` to confirm no new storage imports enter the UI
- [x] 7.4 Confirm no Firebase client dependency was added to `app/`
- [x] 7.5 Manually verify fingerprint confirmation and pairing, then restart the phone and host and confirm the pairing survives. Verify that the tray can revoke the host-side pairing.
- [x] 7.6 Manually verify the unreachable path: sleep the desktop, confirm installed state remains visible and dated, and that no failure alerts recur
- [x] 7.7 Verify manual entry when multicast is unavailable and direct connectivity is allowed. Confirm a blocked direct connection is shown as unreachable.
- [x] 7.8 Unpair while the desktop is offline. Verify that pairing controls remain available in Settings and the app's non-agent features work without a network.
- [x] 7.9 On the Windows PC, verify that Steam is found and installed games are reported, that the tray and Startup shortcut work in the signed-in session, and that the local diagnostics can be collected

The LAN smoke test used the Windows gaming PC and the Android emulator. The pairing
survived an Android guest reboot and a Windows agent restart from the Startup shortcut.
The tray revoked access and the app kept its last confirmation time while the port was
blocked. The physical Android phone discovered the agent, confirmed its fingerprint, and
paired. Both devices rebooted. Windows launched the agent from the Startup shortcut,
and the phone refreshed the report with its saved pairing.

Windows logged two sleep/wake cycles. The phone kept its dated report through both
outages, posted no failure notifications, and refreshed after wake. A separate
blocked connection confirmed that Ready to play still used the dated report on
the physical phone.
