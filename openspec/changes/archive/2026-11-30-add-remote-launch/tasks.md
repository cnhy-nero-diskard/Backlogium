# Tasks

## 1. Windows agent and LAN protocol

- [x] 1.1 Implement the Windows host launch path using the same registry-resolved Steam root for a fresh complete scan and direct invocation. Test the exact executable and arguments, a fully installed app, incomplete and absent apps, unreadable libraries, and invocation failure.
- [x] 1.2 Add the signed `POST /v1/launch` and typed responses, including a pre-invocation refusal if the nonce cannot be persisted. Test that invalid bodies, wrong signatures, stale or replayed requests, persistence failure, and unexpected targets never invoke Steam. Verify a valid signed request invokes Steam once.
- [x] 1.3 Advertise `supportsLaunch` through authenticated hello while retaining version 1. Test that pairing, hello, and installed-state requests remain compatible and that launch is the only operation that acts on the desktop.
- [x] 1.4 Record authenticated launch decisions in the existing host log. Test that acknowledgement and refusal include the AppID and outcome. Describe the command boundary and log location in `agent/README.md` and update the agent invariant in `CLAUDE.md`.

## 2. Android client, availability, and request outcome

- [x] 2.1 Extend the paired client to use the existing pin and sign the exact POST body it sends. Test recognized outcomes, a lost response after delivery, and the absence of any automatic resend or redirect.
- [x] 2.2 Learn launch support from authenticated hello, default missing support to false, and track the freshness of successful checks in memory. Test upgraded and older agents, stale saved reports, invalidated eligibility after a failed refresh, and preservation of dated installation state.
- [x] 2.3 Recheck when game detail becomes visible or resumes and at the specified visible cadence. Test that an unpaired or hidden detail starts no refresh loop, that a paired desktop can be checked again, and that a sleeping desktop ages out without a queued POST.
- [x] 2.4 Reserve one in-memory attempt per pairing and AppID before network I/O. Test the sending, acknowledged, refused, and unknown states, duplicate taps and navigation, and clearing an attempt on unpair or replacement. Verify that retry requires a fresh tap and current eligibility.
- [x] 2.5 Invalidate launch support for an absent route and refresh installation state after a not-installed refusal. Test that these refreshes send read-only requests and can recover when the agent or report changes.

## 3. Foreground Steam account observation

- [x] 3.1 Expose the freshness, account, and result of live-status checks through the existing serialized fetch path. Test that retained or rehydrated state, a check begun before acknowledgement, and observations for another account cannot resolve an attempt. Preserve existing presence and session behavior.
- [x] 3.2 Run the bounded foreground check after acknowledgement even when Live Monitor is off. With a fake clock, test the immediate check, ten-second cadence, two-minute deadline, and a fresh account match. Verify that an already-running game only yields current account presence.
- [x] 3.3 Distinguish no match, no internet, and unavailable Steam presence or credentials. Test recovery after a transient error, background pause and foreground resume, and ordinary late presence leaving the prior attempt outcome intact.

## 4. Game detail

- [x] 4.1 Wire Play on Desktop to current eligibility. Verify the installed, uninstalled, unchecked, unavailable, unreachable, untrusted, and update-required states, along with the unchanged unpaired detail and existing dated installation line.
- [x] 4.2 Present sending, acknowledgement and Steam check progress, refusal, and unknown outcome. Verify reduced motion and the distinct account-match, no-match, no-internet, and unavailable-presence copy.
- [x] 4.3 Update the installed-game screenshot fixture to cover a launch-capable desktop and record its golden. Verify the new action and unchanged unpaired presentation with `:app:verifyRoborazziDebug`. Update the desktop setup guide with launch availability and the meaning of the two signals.

## 5. Integration verification

- [x] 5.1 Run `go build ./...`, `go test -race ./...`, `go vet ./...`, and `GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build ./...` in `agent/`.
- [x] 5.2 Run `./gradlew :gamification:test :app:testDebugUnitTest` and `./gradlew assembleDebug`.
- [x] 5.3 On Windows and Android with Live Monitor off, launch a fully installed game and verify request acknowledgement followed by account-scoped Steam presence. Verify the host gate still refuses a game removed after the phone's check and a non-Steam shortcut.
- [x] 5.4 Verify an already-paired older agent still reports installations and offers the update message. Upgrade it in place and verify launch becomes available without pairing again.
- [x] 5.5 Exercise an acknowledged invocation that never produces matching presence, then launch on a LAN without internet. Verify distinct messages in both cases and verify that sleeping and waking the PC never replays a request.

  Verified both messages on Android with the Windows agent. With Away Mode disabled in a
  temporary power plan, Windows recorded physical sleep and resume. After a launch tap during
  sleep, Android restored availability automatically on wake and the agent received zero launch
  POSTs across the test.
