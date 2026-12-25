# Tasks

## 1. Before starting

- [ ] 1.1 Once `issue270-gametags-1-feature-steam-tags-minor` is merged and its specs are synced, bring this branch up to date and compare each requirement under MODIFIED with the synced one. Carry over whatever has changed there. Verify that `openspec validate issue270-gametags-2-enhancement-check-jev-tags-minor --strict` passes and no longer says that an archive would refuse the change.

## 2. Saving and using checked tags

- [ ] 2.1 Add `jev_tag_check`, its DAO, migration 64 to 65 and the exported schema (design decision 2). Verify with DAO tests for saving, replacing, an empty list, discarding, removal with the game, and a save for a game that has left the library. Run `MigrationTest` on a local emulator as `AGENTS.md` describes.
- [ ] 2.2 Save and discard a check through a repository, and apply checks where answers become `GameTags` (design decisions 1 and 3). Verify with unit tests that a checked game has exactly the saved tags, with and without a Jev answer and after a new one; that Steam's tags are unaffected; that turning tags off and on keeps the checks; that an unknown tag id is skipped but kept; and that discarding returns to Jev's answer or to unknown. Run the storage-import check from `CLAUDE.md` and confirm that it reports nothing new.
- [ ] 2.3 Leave checked games out of Jev's lookups (design decision 4). Verify with tests that a checked game is neither sent nor counted in a first lookup, when asking again about all games and in the hold after a restore; that checking drops a waiting request, and going back to Jev's tags does not revive it; and that an answer arriving after a check does not change the game's tags. Confirm that the existing lookup and restore tests pass unchanged.
- [ ] 2.4 Keep checked tags when Jev is disconnected, and delete them in the account reset (design decision 11). Verify with tests for both, including connecting and choosing Jev again.
- [ ] 2.5 Add the table and its way into `GameTags` to `docs/architecture-map.md`. Verify that every name in the document matches the code.

## 3. Checking one game

- [ ] 3.1 Add the three groups of tags and their order as pure functions (design decisions 5 and 7). Verify with unit tests at 29%, 30%, 69% and 70%, for a checked game with a tag that the player removed, for a game without an answer, and that choosing a tag does not move it.
- [ ] 3.2 Add the check as a sheet with "Save tags", the way back to Jev's tags and the link to the Steam page. Verify with UI tests for an unchanged save, a corrected one, one without any tag, closing without saving, a checked game, a game without an answer, the state that a screen reader announces, and enlarged text.
- [ ] 3.3 Open the sheet from the banner menu and beside the tags, say "Checked by you" on a checked game, add the entry in About these numbers, and stop offering "Ask Jev again" for it (design decisions 9 and 10). Verify with UI tests for checked and unchecked games, a game without tags, Steam as the source and tags turned off, and that a request dropped by a check is not reported as a new answer.
- [ ] 3.4 Describe the check and the new line in `docs/ui-screens-descriptor.md`. Verify that every label in it matches the app.

## 4. The list

- [ ] 4.1 Add the order of the list as a pure function (design decision 6). Verify with unit tests that games without tags come first, that the least certain tag decides the rest, and that new answers do not move a game while the list is open.
- [ ] 4.2 Add the screen with both parts, their numbers, search, "Tags are right", "Undo" and opening a game. Verify with UI tests for each scenario of the list in the `app-ui` delta, and that an answer arriving between showing and confirming a game does not change what is saved.
- [ ] 4.3 Add the card with both numbers to the Game tags page, use the number of unchecked games for asking Jev again, count only real answers as answered, and extend the confirmation for disconnecting and the search terms. Verify with UI tests for some, all and no games checked, a refused key, an unreadable key, Steam as the source, and a game that only the player has judged.
- [ ] 4.4 Describe the list and the card in `docs/ui-screens-descriptor.md`. Verify that every label and path in it matches the app.

## 5. Backups

- [ ] 5.1 Add checked tags to exports, automatic backups and imports (design decision 12). Verify with unit tests for each scenario in the `backup-restore` delta, and that nothing goes to TypeSafe after a restore that brings only checked tags for a game.
- [ ] 5.2 Keep checked tags in a backup that leaves out Jev's answers because of its size. Verify with a test, and add a check for every game to the generated backup of 5,000 games to confirm that it stays below the import limit.

## 6. Whole-feature checks

- [ ] 6.1 Run `./gradlew :gamification:test :app:testDebugUnitTest :app:lintDebug` and the validation from 1.1. Verify that all of them pass.
- [ ] 6.2 On a device with a real library and saved Jev answers, check games from the list and from game detail. Use the network inspector to verify that checking sends nothing, and verify that Library's filters and Analytics follow and that the confirmation for asking Jev again leaves the checked games out. Close it without confirming, because a lookup costs the player money. Then export a backup, clear the app's data, restore it and verify that the checked games are back.
- [ ] 6.3 Add baselines for the list, the check of a game, a checked game's tags and the Game tags page with Jev in use, and record them with `python3 scripts/record_screenshots.py`. Verify that no existing baseline changes and that `scripts/check_visual_baseline.py` accepts the branch.

## Workflow follow-up

- Sync the specs and archive the change after review.
- Keep #270 open for the optional IGDB change, and note there what this change delivered.
