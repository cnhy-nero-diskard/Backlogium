# Backlogium — agent orientation

Offline-first Android companion for a Steam library: playtime, achievements,
rarity, completion estimates, quests, and streaks as one local progression system.

`README.md` describes *what the project is*. This file covers *how to work in it*.

Read [AGENTS.md](AGENTS.md) before starting local Android emulators or running
instrumented tests. It defines the GPU-verified launcher and explicit device targeting.

## Source of truth for behaviour

**`openspec/specs/` is normative, not the code.** One spec per capability lives
there — `steam-sync`, `live-status`, `gamification`, `cloud-presence-poller`, and
others; `ls openspec/specs/` is the current list. When behaviour is in question,
read the spec before inferring intent from an implementation.

**Specs win over tests and implementation.** If a test disagrees with a normative
spec, treat the spec as authoritative and propose a spec change before changing
behaviour. A test that intentionally encodes known-incorrect behaviour must say so
in a comment and name the change that will make it correct.

```
openspec/specs/<capability>/spec.md      current agreed behaviour
openspec/changes/<name>/                 in-flight work (proposal, design, specs, tasks)
openspec/changes/archive/<date>-<name>/  completed work, with the reasoning that produced it
```

Archived `design.md` files are the decision record: alternatives considered and
rejected, and why. They are frequently the fastest way to understand *why* something
is the way it is — check them before assuming a design is accidental.

### Workflow

Changes are proposed, applied, and archived through the `opsx` skills
(`/opsx:propose`, `/opsx:apply`, `/opsx:archive`, `/opsx:explore`). Do not edit
`openspec/specs/` directly as part of implementation work — behaviour changes go
through a change with a delta spec, which is then synced on archive.

Read the change-naming guidance in [OpenSpec project context](openspec/config.yaml)
before scaffolding a new change.

### Chat replies during OpenSpec work

These apply to every `opsx` / `openspec-*` stage, explore above all, and override
skill text that says to visualize freely, open multiple threads, or not be brief.
Investigate as deeply as needed, but keep the reply small.

- **About 150 words.** Go longer only when the user asks for detail.
- **Answer first, in plain English.** Say what someone using the app would notice.
  Name files, classes, or requirements only when the user needs them to act.
- **One topic per reply.** Mention other open threads in one line at most.
- **At most one diagram or table**, and only when it replaces text.
- **One decision at a time, understandable on its own.** Assume nothing earlier was
  read: say what is being decided, what each option costs, and which you recommend.
- **Don't ask what you can decide.** If a choice is purely technical and easy to
  reverse, make it and say so in one line.

## Build systems

| Path | Toolchain | Command |
|---|---|---|
| `app/`, `gamification/` | Gradle / Kotlin | `./gradlew assembleDebug` |
| `functions/` | npm / TypeScript, Node 22 | `npm --prefix functions run build` |
| `agent/` | Go | `cd agent && go build ./...` |

The three builds are independent. Keep `agent/` out of both the Gradle and functions build graphs.

The desktop agent's LAN API reports its identity and Steam installations. Pairing updates
the agent's local credentials. The sole desktop command launches a fully installed Steam
application after a fresh, complete installation scan.

`tools/` holds dependency-free repository scripts, including the Node 22 HLTB dataset
validator and merger. It has no install step and runs independently of all three builds.

```bash
./gradlew assembleDebug                              # Android debug APK
./gradlew :gamification:test :app:testDebugUnitTest  # unit tests
npm --prefix functions run build                     # typecheck + compile functions
node tools/hltb-dataset/merge.mjs --check tools/hltb-dataset/dataset.json  # dataset gate
firebase deploy --only functions,firestore:rules     # deploy cloud side
```

## Invariants worth not breaking

**Repositories expose domain models.** Room entities and DAO projections stay inside `data/`. Nothing
under `ui/` imports a storage type — no `data.local.entity.*`, no `SettingsDataStore`
in a ViewModel. DAO projections are included in the same check. Verifiable (matching on `import` skips prose mentions in KDoc, and
`--exclude-dir` skips the documented exception below):

```bash
grep -rn "^import .*\(data\.local\.entity\|data\.local\.dao\|SettingsDataStore\)" \
  app/src/main/java/com/example/backlogium/ui/ --exclude-dir=diagnostics
```

Two deliberate exceptions:

- `HltbCandidate` (`data.hltb`) crosses the boundary as a plain serializable class,
  because it is exactly the shape the review surface needs.
- **`ui/diagnostics/` reads `DiagnosticsDao` directly** and renders `SyncRun`,
  `RequestBreakdown`, and `PresenceDecision` verbatim. This is a developer-facing
  debug surface whose whole purpose is to show the stored rows as stored — a
  parallel set of identical domain models plus an identity mapper would add a layer
  that can only ever misrepresent the thing being debugged. The exception is scoped
  to this package: it is not licence for product surfaces to reach past a repository.
  Writes still go through `SyncRunRecorder` (`data.diagnostics`), never the UI.

Known outstanding breach, not an exception: `ui/home/HomeViewModel.kt` imports the
`Collection` and `CollectionMember` entities because `CollectionRepository` exposes
them across its whole public API. The fix is to map at the repository boundary; it
is deferred because the collections UI surface is broad. The grep above reports it.

**Haptics have one authority.** `ui/util/Haptics.kt` owns every platform haptic constant and
`performHapticFeedback` call. UI surfaces name an intent from its closed vocabulary; they do not
reach the platform directly. Verify the boundary with:

```bash
grep -rn "performHapticFeedback\|LocalHapticFeedback\|VibrationEffect" app/src/main/java --exclude-dir=util
```

The command must produce no output: `--exclude-dir=util` intentionally omits the authority, so any
match indicates a platform haptic call outside `ui/util/`. Silence is the default: navigation, list
interaction, filtering, sorting, density changes, and newly added controls need no per-site
declaration. Haptics are reserved for the small set of earned or committed moments named by the
shared vocabulary, and never replace the visible result.

**A screen the goldens render and a re-recorded baseline ship together.** Editing `ui/home`,
`ui/library`, `ui/history`, `ui/analytics`, `ui/settings`, `ui/components`, `ui/theme`,
`res/values/strings.xml`, or a screenshot fixture changes pixels the tracked Roborazzi baselines
assert on. Re-record in the same change, or label the pull request `no-golden-change` when the edit
provably cannot move a rendered pixel — never in a later fix-up commit. The `Visual baseline check`
workflow enforces this. Record with `python3 scripts/record_screenshots.py`, which renders your last
commit in CI before you push it; `docs/visual-regression-screenshots.md` explains why not to record
locally.
A stale golden is not a cosmetic problem: it is the reason a branch can publish four consecutive red
runs before anyone looks, each costing a Gradle round-trip to diagnose.


**The on-device engine is the sole author of derived values.** Sessions, playtime,
XP, streaks, and levels are computed on the phone, in `:gamification`. The cloud
poller records raw observations and derives nothing. Two independent session
detectors would produce records with disagreeing boundaries that cannot be
deduplicated — this is a load-bearing constraint, not a stylistic preference.
For owned-game recovery, Steam cumulative minutes authorize quantity; validated
local/cloud timing evidence only places that quantity. Unknown-time allocations
and later placement corrections must conserve credited minutes. See
`openspec/specs/playtime-recovery/spec.md`.

**The app must work with no network and no cloud.** Cloud presence is additive. Android reads
raw observations through the authenticated HTTPS reader, never directly through
Firestore. Historical acquisition is bounded and user-started; applying the
complete range requires confirmation. The app must remain usable without it.

## Cloud poller specifics

A scheduled Cloud Function samples Steam presence every minute and appends game
transitions to Firestore. See `functions/README.md` for operations and
`openspec/specs/cloud-presence-poller/spec.md` for required behaviour.

Constraints that are expensive or impossible to reverse:

- **Firestore lives in `asia-southeast1` and that location is permanent.** The
  function must be deployed to the same region.
- **Retention is indefinite by design. Do not add a TTL policy.** Steam exposes no
  historical presence, so a deleted document is unrecoverable from any source.
- **Transition history writes happen only when `gameid` changes.** Every successful
  observation also advances `lastObservedAt` on the current-state document, but it
  does not append a transition. Persona state is recorded but never compared — Steam
  cycles idle accounts through away and snooze on its own, which previously filled
  the log with churn and split continuous sessions into fragments.
- **Firestore rules deny all client access.** The poller writes via the Admin SDK,
  which bypasses rules. The `readPresence` HTTPS endpoint authenticates its
  bearer token before querying through the Admin SDK; Android uses that endpoint.

## Secrets

- Steam API key on-device: `EncryptedCredentialStore`, Android Keystore-backed,
  seeded from git-ignored `local.properties`.
- Steam API key server-side: Secret Manager (`firebase functions:secrets:set`).
  Never in source, never in function environment config.
- Never commit `local.properties`, `functions/.env`, keystores, or backup files
  containing personal library data.
- The secret is pinned to a version — rotating it requires a redeploy, not just a
  new secret version.

## Conventions

- Match the surrounding code's comment density, naming, and idiom.
- Kotlin for the app and `:gamification`; TypeScript for `functions/`.
- Commit messages explain *why*, not just what. The reasoning behind a change
  should survive in git even when the conversation that produced it does not.
