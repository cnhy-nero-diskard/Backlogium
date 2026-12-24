# Tasks

## 1. Tag data

- [ ] 1.1 Read tags from `GetItems` and names from `GetTagList`: add the response fields, the new call, and a request builder for up to 100 app ids as described in design decision 5. Verify with unit tests on saved sample responses that tags keep Steam's order, names are trimmed, a refused game differs from a game with no tags, and an empty response is a failure.
- [ ] 1.2 Add the tag rules as pure functions keyed by Steam's tag ids: first 12, broad genre words, related tags and participation tags (design decisions 3, 4 and 9). Verify with unit tests for a 13th-ranked tag, a genre word, every related group in both directions, and a game whose tags are all genre words.
- [ ] 1.3 Add `game_steam_tag_cache`, its DAO, migration 62 to 63 and the exported schema. Verify with DAO tests for lookup order, 30-day freshness, the wait after a refusal, hidden games and removal with the game, and by running `MigrationTest` on a local emulator as `AGENTS.md` describes.
- [ ] 1.4 Add `GameTagRepository` and join its domain `GameTags` into `LibraryGame`. Verify with unit tests that a failed batch keeps earlier batches and older tags, unknown differs from none, and turning tags off hides saved tags at once. Run the storage-import check from `CLAUDE.md` and confirm it reports nothing new.

## 2. Turning tags on and off

- [ ] 2.1 Store the chosen source, `off` by default. Verify with unit tests that a fresh install and an existing settings file both read as off, and that a backup neither contains nor changes the choice or the saved tags.
- [ ] 2.2 Add `TagEnrichmentWorker` and its scheduler: start when tags are turned on and after a successful sync while they are on, stop and clear when they are turned off, and clear when the account changes. Verify with tests that nothing is requested while tags are off, a failed lookup does not change the sync result, an answer that arrives after turning off is not saved, and an account change empties the table.
- [ ] 2.3 Add the Game tags setting to Library & games with its explanation and lookup state, a Settings search entry and a Privacy & permissions link. Verify with `SettingsPresentationTest`, `SettingsNavigationContractTest` and a UI test covering off, running, ready and failed.
- [ ] 2.4 Add the tag table and job to `docs/architecture-map.md` beside the genre ones. Verify that every name in the document matches the code.

## 3. Game detail

- [ ] 3.1 Show the tag group below genres with an in-place action for the remaining tags. Verify with UI tests for many tags, few tags, no tags, unknown tags, tags turned off, enlarged text and the screen reader's expanded state.
- [ ] 3.2 Add game tags to About these numbers with the date of the last check. Verify with a unit test that the entry appears only when the game shows tags.

## 4. Library filters

- [ ] 4.1 Add included tags, excluded tags and the any/all choice to `LibraryFilters`, including chips, clear all, the empty-result reason and the owned-only rule for wishlist counts. Verify in `LibraryFiltersTest`: any, all, exclude, a general tag, unknown tags, a genre combined with a tag, removing "Match all tags", and turning tags off while a tag filter is active.
- [ ] 4.2 Add the tag picker sheet with counts, search, and include and exclude buttons. Verify with UI tests that search keeps choices outside the results, each tag has one state, states are announced, and filters are kept or cleared with the Library visit.
- [ ] 4.3 Show the one-line explanation when tags are off or not saved yet. Verify with a UI test that it opens the Game tags setting and does not turn tags on.

## 5. Analytics comparison

- [ ] 5.1 Calculate both shares, left-out games and minutes, coverage limits, one-game differences and the change since the previous period as pure functions. Verify with unit tests for each scenario in the `play-insights` delta, and confirm that the existing genre allocation tests pass unchanged.
- [ ] 5.2 Add the comparison section, its searchable list of all supported tags, the detail for one tag and its About these numbers entry. Verify with UI tests for collapsed, expanded, withheld, one-game-only and tags turned off, and that both shares and the difference are available as text.

## 6. Whole-feature checks

- [ ] 6.1 Run `./gradlew :gamification:test :app:testDebugUnitTest` and `openspec validate issue270-gametags-1-feature-steam-tags-minor --strict`. Verify that both pass.
- [ ] 6.2 On a device with a real library, use the network inspector to verify that no tag request is made before tags are turned on, that turning them on makes one names request plus one per 100 games, that saved tags work in airplane mode, and that turning tags off removes them everywhere.
- [ ] 6.3 Have a person check the tags shown for 20 lesser-known games from that library against the games themselves, and record the wrong ones in the pull request. If more than one tag in ten is wrong, revisit the 12-tag limit before release.
- [ ] 6.4 Re-record the changed screens with `python3 scripts/record_screenshots.py`. Verify that the `Visual baseline check` workflow passes.

## Workflow follow-up

- Sync the specs and archive the change after review.
- Keep #270 open for the optional IGDB and Jev changes, and note there what this change delivered.
