# Tasks

Steam's tags and the shared screens come first (groups 1 to 5). Jev is added last, so it can be held back without affecting them.

## 1. Tag data

- [x] 1.1 Read Steam's tags from `GetItems` and their names from `GetTagList`: add the response fields, the new call, and a request builder for up to 100 app ids as described in design decision 5. Verify with unit tests on saved sample responses that tags keep Steam's order, names are trimmed, a refused game differs from a game with no tags, and an empty response is a failure.
- [x] 1.2 Add the Steam tag rules as pure functions keyed by Steam's tag ids: first 12, broad genre words, related tags and participation tags (design decisions 3, 4 and 12). Verify with unit tests for a 13th-ranked tag, a genre word, every related group in both directions, and a game whose tags are all genre words.
- [x] 1.3 Add `game_tag_cache`, its DAO, migration 62 to 63 and the exported schema (design decision 2). Verify with DAO tests for two sources saved side by side, lookup order, 30-day freshness for Steam only, the wait after a refusal, hidden games and removal with the game, and by running `MigrationTest` on a local emulator as `AGENTS.md` describes.
- [x] 1.4 Add `GameTagRepository` and join its domain `GameTags` into `LibraryGame`. Verify with unit tests that a failed batch keeps earlier batches and older tags, unknown differs from none, only the chosen source's tags are returned, and turning tags off hides saved tags at once. Run the storage-import check from `CLAUDE.md` and confirm it reports nothing new.

## 2. Choosing a source

- [x] 2.1 Store the chosen source, `off` by default. Verify with unit tests that a fresh install and an existing settings file both read as off, and that a backup neither contains nor changes the choice or Steam's saved tags.
- [x] 2.2 Add `TagEnrichmentWorker` and its scheduler: start when a source is chosen and after a successful sync while one is chosen, stop when tags are turned off, and remove saved tags when the account changes. Verify with tests that nothing is requested while tags are off, a failed lookup does not change the sync result, an answer that arrives after turning tags off is not shown, turning tags on again asks only for missing or outdated games, and an account change empties the table.
- [x] 2.3 Add the Game tags page with Off and Steam, its explanation and lookup state, a row in Library & games, a Settings search entry and a Privacy & permissions link. Verify with `SettingsPresentationTest`, `SettingsNavigationContractTest` and a UI test covering off, running, ready and failed.
- [x] 2.4 Add the tag table and job to `docs/architecture-map.md` beside the genre ones. Verify that every name in the document matches the code.

## 3. Game detail

- [x] 3.1 Show the tag group below genres with its source and an in-place action for the remaining tags. Verify with UI tests for many tags, few tags, no tags, unknown tags, tags turned off, enlarged text and the screen reader's expanded state.
- [x] 3.2 Add game tags to About these numbers with the date of the last check. Verify with a unit test that the entry appears only when the game shows tags.

## 4. Library filters

- [x] 4.1 Add included tags, excluded tags and the any/all choice to `LibraryFilters`, including chips, clear all, the empty-result reason and the owned-only rule for wishlist counts. Verify in `LibraryFiltersTest`: any, all, exclude, a general tag, unknown tags, a genre combined with a tag, removing "Match all tags", and turning tags off or switching source while a tag filter is active.
- [x] 4.2 Add the tag picker sheet with counts, search, and include and exclude buttons. Verify with UI tests that search keeps choices outside the results, each tag has one state, states are announced, and filters are kept or cleared with the Library visit.
- [x] 4.3 Show the one-line explanation when tags are off or not saved yet. Verify with a UI test that it opens the Game tags page and does not turn tags on.

## 5. Analytics comparison

- [x] 5.1 Calculate both shares, left-out games and minutes, coverage limits, one-game differences and the change since the previous period as pure functions. Verify with unit tests for each scenario in the `play-insights` delta, and confirm that the existing genre allocation tests pass unchanged.
- [x] 5.2 Add the comparison section with its source, its searchable list of all supported tags, the detail for one tag and its About these numbers entry. Verify with UI tests for collapsed, expanded, withheld, one-game-only and tags turned off, and that both shares and the difference are available as text.

## 6. Jev

- [x] 6.1 Add the TypeSafe key to `EncryptedCredentialStore` with the free key check, replacing and disconnecting (design decision 7). Verify with `MockWebServer` tests for an accepted key, a rejected key and no connection, that a rejected replacement keeps the earlier key, and that a request log line and a backup contain no part of the key. Confirm that the release `BuildConfig` value is empty.
- [x] 6.2 Add the request for one game, the answer parser and the 70% rule, with the questions copied from `tag-check.md` into one versioned list. Verify with `MockWebServer` tests for the exact request body, answers at 69% and 70%, and an incomplete answer being treated as a failure. A test counts 43 questions with unique ids.
- [x] 6.3 Get each game's description from `GetItems` and, where that has none, from its own store page (design decision 6). Verify with tests for a description found only on the store page and one with HTML character codes; that a game without any description is never sent to TypeSafe, keeps an earlier answer, is checked again only after 30 days, and does not stop the job even five times in a row; and that a failed or empty store response leaves the game for a later run while other games are still asked about. Verify that genre requests are unchanged.
- [x] 6.4 Add Jev to the background job as described in design decisions 8 and 9. Verify with tests that an answered game is never asked about again after an interruption, an app update or switching source; that 429, 529 and lost connections are retried; that 401, 402 and 403 stop the job until the player acts; that a 422 skips only its own game, while five in a row stop the job; that five runs ending in 429 without a new answer stop it too; and that an answer arriving after a disconnect is not saved.
- [x] 6.5 Add Jev to the Game tags page: its explanation, connecting, the confirmation with game count and estimated cost, the stopped states, replacing the key, trying again and disconnecting. Extend Settings search and the Privacy & permissions summary. Verify with UI tests for each state, that cancelling the confirmation keeps the earlier choice, and that the saved key is shown only in masked form.
- [x] 6.6 Turn Jev off and keep its key when the account changes, inside the existing account-change transition. Verify with a test that nothing about the new library is sent before the player chooses Jev again, and that Steam stays chosen across the same change.
- [x] 6.7 Name Jev as the judge on game detail, in the comparison and in About these numbers. Verify with UI tests for both sources.
- [x] 6.8 Let the player ask Jev again about one game from its banner menu and about all answered games from the Game tags page (design decision 8). Verify with tests that nothing is sent before the confirmation, that the old answer stays until the new one is saved and after a failure or refusal, that an interrupted run goes on without asking about a renewed game again, that turning tags off or switching source drops waiting requests, and that an app update alone sends nothing. Verify with UI tests that the action also appears for a game without visible tags, that the count and cost are shown for one game and for all, and that the text makes no promise of better tags.
- [x] 6.9 Add Jev's answers to exports, automatic backups and imports (design decision 14). Verify with unit tests for a round trip, a backup without the section, a newer, an older and an equally old answer on the device, each invalid record in the `backup-restore` delta, and another account's backup. Check that a file contains no key, chosen source, Steam tags or waiting request.
- [x] 6.10 Hold Jev lookups after a restore until the player confirms (design decision 14). Verify with tests that a restore and the next Steam sync send nothing to TypeSafe while tags are off, while Steam is chosen and while Jev is chosen, including when the restore adds games, makes hidden games visible or is interrupted, and that lookups go on by themselves when no game is due for one.
- [x] 6.11 Keep backups within the import limit: add Jev's answers to the size estimate beside `MAX_IMPORT_BYTES`, and leave them out of a backup that only they would push over the limit. Verify with tests that a generated backup of 5,000 games with every Jev answer stays below the limit and imports, that the M tier of `RecoveryScaleBenchmarkTest` still does with Jev's answers added, and that a backup just under the limit without the answers is saved without them and says so, both automatically and by manual export.

## 7. Whole-feature checks

- [x] 7.1 Run `./gradlew :gamification:test :app:testDebugUnitTest` and `openspec validate issue270-gametags-1-feature-steam-tags-minor --strict`. Verify that both pass.
- [x] 7.2 On a device with a real library, use the network inspector to verify that no tag request is made before a source is chosen, that choosing Steam makes one names request plus one per 100 games, that saved tags work in airplane mode, and that turning tags off hides them everywhere.
- [x] 7.3 On the same device with a real TypeSafe key, verify that nothing goes to TypeSafe before the confirmation except the key check, that each game with a Store description is sent once, that switching to Steam and back sends nothing again, and that asking again about one game sends one request. Then export a backup, clear the app's data, restore it and connect Jev again: choosing Jev must count only games without an answer in the backup, and no game may be sent to TypeSafe again.
- [ ] 7.4 Have a person check both sources' tags for 20 lesser-known games from that library, including its most recent releases, against the games themselves, and record the wrong ones in the pull request. If more than one tag in ten from a source is wrong, revisit that source's limit before release.
- [x] 7.5 Describe the Game tags page, the tag filters, the tag group and the comparison in `docs/ui-screens-descriptor.md`. Verify that every label and path in it matches the app.
- [x] 7.6 Re-record the changed screens with `python3 scripts/record_screenshots.py`. Verify that `scripts/check_visual_baseline.py` accepts the branch. The `Visual baseline check` workflow runs it again on the pull request.
- [ ] 7.7 In the TypeSafe console, compare the charge for 7.3 with the estimate. The app stated about 2 US cents for 353 games. It sent 351, which come to about 1.7 cents at the 1,150 tokens per game measured in `tag-check.md`.

## 8. Fixes from the review of #280

- [x] 8.1 Mark every refused game, also when five in a row stop the job, and ignore a refusal of a key that has been replaced. Verify with tests that games which are always refused keep no other game from an answer, that a fifth refusal arriving together with an answer is remembered, and that 401, 402 and 403 for an earlier key do not stop the new one.
- [x] 8.2 Treat an answer from Steam without any tag as a failure if some of its games have saved tags. Verify with tests that saved tags stay and the lookup is retried, and that a game that really has no tags is still known to have none.
- [x] 8.3 Tie each confirmation to the number of games it stated, and hold games after every restore. Verify with tests that nothing is sent when Jev is chosen just before or during the merge, when an earlier hold is confirmed during it, and when Jev is asked again during it.
- [x] 8.4 Ask for a key that can no longer be read, and report one that cannot be saved. Verify with UI tests for both, including that entering the key again needs no new choice, and that game detail leads to the page meanwhile.
- [x] 8.5 Keep the job that waits for a requested pause when Jev is asked again. Verify with a test that it covers the new requests, and that a new key does not wait.
- [x] 8.6 Share one query between all readers of the tags. Verify with a test that simultaneous readers get the same result and a later reader gets the current one.

## 9. Changes after the player tried the page

- [x] 9.1 Move Game tags from Library & games to the main Settings list (design decision 15). Verify with UI tests that the list opens it, that Preferences keeps one heading, that Library & games no longer links to it, and that Privacy & permissions and search still do.
- [x] 9.2 Count the tokens that TypeSafe reports and show them on the Game tags page, for the saved key and in total, with dates and an estimated cost (design decision 16). Verify with tests that simultaneous replies are all counted, that incomplete answers and replies after a disconnect count, that failed requests do not, that another key starts at zero while the total goes on, that a late reply to an earlier key counts only in total, and that a failed write does not cost an answer.
- [x] 9.3 Name the source in Library's tag list and in the collapsed Analytics comparison (design decision 13). Verify with UI tests for both sources, and that the line in the tag list closes the filters and opens the Game tags page.
- [x] 9.4 Re-record the changed screens with `python3 scripts/record_screenshots.py`. Verify that `scripts/check_visual_baseline.py` accepts the branch.

## Workflow follow-up

- Sync the specs and archive the change after review.
- Keep #270 open for the optional IGDB change, and note there what this change delivered.
