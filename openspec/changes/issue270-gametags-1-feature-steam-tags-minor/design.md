# Design

## Context

See `proposal.md` for the motivation and `tag-check.md` for the measurements. These facts shape the approach:

- `SteamApi.getStoreItems` already calls `IStoreBrowseService/GetItems/v1` without a key, for wishlist names and artwork. The same endpoint returns a game's tags, strongest first, and its short description. The app reads neither today.
- Store genres show the pattern to follow: `game_genre_cache`, `GameGenreRepository`, `GenreEnrichmentScheduler` and `GenreEnrichmentWorker`. Genres need one request per game, so they run in batches of 25 with 15-minute pauses. Steam tags need one request per 100 games.
- Genre lookups run automatically and have no switch. Issue #270 wants new sources off until chosen, so tags cannot ride along with genres.
- `GameRepository` joins genres into `LibraryGame`, which Library, game detail and Analytics all read.
- `EncryptedCredentialStore` and the cloud connection page already show how to check a key before saving it, mask it and remove it.
- Syncs and backup restores only insert or update rows in `games`. A row is deleted only when a Family Shared game is removed or the account changes.
- Follow-up lookups such as genres are queued after every successful Steam library sync, so tag lookups would also start with the first sync after a restore.
- A backup above the 32 MiB import limit cannot be restored, and an automatic backup above it fails as a whole.

### What was checked

| 108 well-known games, four attributes | Right | Wrong | Missed |
|---|---|---|---|
| Steam, first 12 tags | 88 | 7 | 6 |
| Jev, counted from 70% | 89 | 0 | 5 |
| Jev with the title hidden, counted from 70% | 58 | 1 | 36 |

- **Steam's coverage.** Tags came back for 272 of the 273 games in the shared completion-times dataset and for all 108 others. They did not depend on the store country, and all 35 alternative editions tried had their own.
- **Jev on games it does not know.** The third row stands in for them. With a description but no title, Jev stays careful but misses more than a third. With only a title it guesses: three recent games got a wrong tag that way, and a description removed two of the three.
- **Descriptions.** Steam's answer for 100 games at a time had none for 17 of 380 games, including Half-Life and Portal. All 17 have one on their own store page. Asked with it, Jev scored 15 right, 0 wrong and 0 missed on them.
- **Limits.** The AI assistant that drafted this change wrote the labels, and no person has reviewed them. Only well-known games and four attributes were scored.

### Terms

- [Steam's Web API terms](https://steamcommunity.com/dev/apiterms) let an app show Steam data to its users for their personal use, up to 100,000 calls a day, and ask that users be told what is stored. The Game tags page does that.
- [TypeSafe's model page](https://docs.typesafe.ai/models) says that Jev is not trained on requests and guarantees `jev-1.16.0` until at least December 2028. Billing is per input token, and rate limits depend on the player's account. The pages read do not say how long requests are kept or whether phone apps may call the API directly.

## Goals / Non-Goals

**Goals:**

- Steam's tags work alone, with no account or key.
- A player can use Jev in place of Steam with their own key, sees the estimated cost before anything is sent, and never pays again for a saved answer unless they ask for a new one.
- Another source can be added later without changes to Library, game detail or Analytics.
- A wrong or missing tag does not quietly become a claim about the player.

**Non-Goals:**

- IGDB. Testing it needs the client ID and client secret of a Twitch application, which are not available yet. It would add a third source with its own requests and rules.
- Merging tags from several sources, or using Jev for anything other than tags.
- Correcting, adding or hiding tags by hand, and a list for checking Jev's tags. Corrections have to be stored, kept when Jev answers again and backed up, so they belong in a change of their own.
- A setup checklist step for game tags.
- Tags in Library text search, the collection add-game picker or smart collections, and tags that open a filter when tapped.
- The issue's later candidates: eras, session timing by attribute, completion rates, diversity and similar games.

## Decisions

### 1. One source at a time

The setting stores `off`, `steam` or `jev`. `GameTagRepository` is the only code that knows which. It exposes domain `GameTags`, and screens, filters and insights use nothing else. Switching source clears active tag filters, because each source has its own list of tags.

Rejected: *merging sources under a shared vocabulary*, as the issue describes. It needs mapping tables, conflict rules and a labelled study before anything ships, and a merged tag cannot be traced to one source.

### 2. One table with each source's answer, and rules applied when reading

`game_tag_cache` holds one row per source and game:

- `source` and `appId`: primary key. `appId` is also a foreign key to `games` that deletes the row with its game.
- `answerJson`: the source's answer, or null when it has never given a usable one. Steam's holds up to 20 tags with id, trimmed name and weight. Jev's holds the probability for each question, the model, and the version of the question list.
- `answeredAt`: when the source last answered for the game.
- `declinedAt`: when the source last refused the game or, for Jev, when no description was found for it, or null.
- `askAgainAt`: when the player asked for a new answer that has not arrived yet, or null. Only Jev uses it.
- `isOnHold`: whether a restore left the game for Jev to look up and the player has not confirmed the cost yet (decision 14).

An answer takes less than 1 KB. The limits, genre words and related tags are applied on read, so an app update can change them without a new lookup or another charge. Turning tags off or switching source changes the setting and clears `askAgainAt` and `isOnHold`. The answers stay for later.

All readers of the tags share one running query and its decoded result. Home alone reads the library once per collection, and each answer from Jev holds 43 probabilities.

Rejected:

- *One table per source.* The queries would be the same, and a third source would need another migration.
- *Saving only the tags that pass the limit.* Changing a limit would need a new lookup, and with Jev a new payment.

### 3. Steam: use the first 12 tags

Twelve gave the best balance among the limits tried. Limits based on a tag's weight (30%, 40% or 50% of the game's strongest tag) were no better than position.

Twelve broad genre words are then dropped: Action, Adventure, Casual, Early Access, Free to Play, Indie, Massively Multiplayer, Racing, RPG, Simulation, Sports and Strategy. That leaves a median of 10 usable tags per game, and none for 1 of the 380 games.

### 4. Steam: related tags count as their general tag

| General tag | Also counted from |
|---|---|
| Turn-Based | Turn-Based Combat, Turn-Based Strategy, Turn-Based Tactics |
| Roguelike | Roguelite, Action Roguelike, Roguelike Deckbuilder, Traditional Roguelike |
| Co-op | Online Co-Op, Local Co-Op, Co-op Campaign |
| Platformer | 2D Platformer, 3D Platformer, Precision Platformer, Puzzle Platformer |
| First-Person | FPS |
| Third Person | Third-Person Shooter |

Without this, the plain Turn-Based tag finds 12 of the 19 turn-based games in the check. With it, all 19 are found. The Turn-Based, Roguelike and First-Person groups were checked. The other three follow from what the words mean.

The general tag is used for matching only. Game detail lists only what Steam reported. The groups, the genre words and the participation tags are fixed lists keyed by Steam's tag ids. Jev needs no groups, because each of its tags has its own question.

### 5. Steam: ask for 100 games at a time, always as a US store page

Each run makes one `GetTagList` request for names, then `GetItems` requests with up to 100 app ids, `include_tag_count: 20`, English and country `US`, 500 ms apart. `GetItems` needs a country and answers with an empty response without one. The wishlist sends the player's store country when it knows it. Tags use the US for everyone, because the country never changed a tag and no tested country answered more games.

Each batch is saved before the next one starts. A response that is missing, empty or unreadable is a failed lookup and is retried. A single game without a usable answer gets `declinedAt`, keeps any earlier tags, and is asked for again after 30 days.

An answer in which no game has a tag is a failed lookup too if at least one of the games has saved tags. Otherwise a fault at Steam would replace every saved tag with "none". Without saved tags to compare with, the answer is believed, because a game can really have no tags. A game that loses its last tag while it is the only one due is asked about again until a game with tags is due with it.

### 6. Jev: 43 yes-or-no questions, counted from 70%

For each game the app sends one `POST https://api.typesafe.ai/v1/systemone` request with the model `jev-1.16.0`, the game's name, its short Store description, and the 43 questions listed in `tag-check.md`. Jev returns the probability of a yes for each question.

- **The wording is the checked one.** The name and description go out as one text of two lines, `Game: <name>` and `Store description: <description>`. Another layout would need a new check.
- **The line is 70%.** From 50%, two wrong labels got through on the 108 games. From 70% none did, for two more misses. TypeSafe's documentation suggests the same line for a yes.
- **The version is pinned.** An alias such as `jev-latest` moves to newer models, which could shift answers around the 70% line.
- **The list is fixed.** Every question can be checked, and every game costs about the same.
- **Steam's tags are not sent.** They made no real difference in the check and would mix the two sources.

**A description is required.** Descriptions come from `GetItems` with `include_basic_info`, 100 games at a time, and are not saved. If a game has none there or is refused, the app asks for its own store page with `appdetails`, which genre lookups already use. It asks in English and for the US, 500 ms apart, and decodes the HTML character codes that this text can contain.

- **No description there either.** Jev is not asked. `declinedAt` is set, the game keeps its earlier answer or stays unknown, and the app looks again after 30 days, which is free. TypeSafe has refused nothing, so this never stops the lookup.
- **A request to Steam fails.** The game waits for the next run, and games that have a description are still asked about. An empty response counts as a failure, not as a missing description. Five failures in a row end the run, and Steam is named as the source that could not be reached.

Rejected:

- *Sending only the name.* Jev seems to know little about games released since late 2025, and then guesses from the title (`tag-check.md`).
- *Giving up when the first answer has no description.* About 1 in 20 games would get no tags, including Half-Life and Portal.

### 7. Jev: the player's own key, sent straight from the phone

The key is checked with `GET https://api.typesafe.ai/v1/models`, which uses no tokens and sends nothing about the library. It answered 200 for a valid key and 401 for an invalid one. Only the status counts, because the returned list names aliases and not the pinned version.

- The key becomes a new entry in `EncryptedCredentialStore`, which backups already leave out.
- It travels only in the `Authorization` header. The shared HTTP client logs a request's method, address, status and duration, never its headers.
- The background job reads the key when it runs. It is never part of the job's saved input.
- TypeSafe's error texts are neither logged nor shown, in case one repeats the key.
- Debug builds fill in the key field from `jevapikey` in `local.properties`. Release builds get an empty value, as they do for the Steam key. Connecting still takes a tap, so no key becomes active by itself.

Rejected:

- *A server with one shared key*, as #196 sketches. The maintainer would pay for everyone, and an optional extra would depend on a server.
- *A key shipped in the app.* Anyone could extract it.

### 8. Jev: confirm first, never repeat by itself, stop when refused

**Confirm.** Choosing Jev shows how many games have no answer yet and what they would cost. The estimate is 1,200 tokens per game at TypeSafe's standard $0.042 per million, rounded up to a cent, so 273 games show about 2 US cents. Games that turn out to have no description are part of that number but are never charged, and the text says so. The price is built into the app and can go out of date, so the text calls it an estimate. The confirmation also covers games added later, which cost about a cent per 200.

**Save each answer.** Four games are asked about at a time, and each answer is saved as it arrives, so a stopped or cancelled job loses at most four paid answers. Before saving, the job checks that Jev is still connected and the account is the same, so a late answer cannot return after a disconnect or an account change.

**Send no more than was confirmed.** Every confirmation passes on the number of games it stated. If more are due when it takes effect, all of them are put on hold and the page asks again with the new number. This matters when a restore adds games at that moment (decision 14).

**Ask again on request.** New games can get weak answers, and those would otherwise stay for good. The player can ask for a new answer for one game from its banner menu, or for every answered game from the Game tags page. Both open the same confirmation, which says "less than 1 US cent" for a single game.

- Confirming sets `askAgainAt` on the chosen rows and starts the job. It fetches the current Store descriptions and uses the app's current questions and model.
- A new answer replaces the old one and clears the mark in one write. Until then the old answer stays in use.
- After a temporary failure the mark stays, so the confirmed request goes on later. If TypeSafe refuses only that game, or Steam no longer has a description for it, its mark is cleared and the old answer stays. If TypeSafe refuses the key or the account, the marks wait until the player acts.
- Turning tags off or switching source clears every mark. An app update sets none.
- Both actions need a saved answer. Without one there is nothing to replace: the ordinary lookup covers the game, or tries it again 30 days after a refusal or a missing description.
- New tags are often the same as before, so the outcome is said in words. Game detail follows a request it saw waiting until Jev has answered again or gave no new answer. The Game tags page counts the games whose latest request brought no new answer.

The action for one game sits in the banner menu and not beside the tags, because a game without any strong tag shows no tag group, and that is the game most likely to need it.

The text promises nothing. Asked twice with the same model and descriptions, only 17 of 487 tags changed (`tag-check.md`). So it says that tags may stay the same, and that asking again mostly helps after an app update with a newer model or after a game's Store description has changed.

Rejected: *asking again automatically* for games with few tags or after an update. That would spend the player's credit without their decision.

**Stop when refused.**

| TypeSafe's reply | What the app does |
|---|---|
| 429, 529, another server error, or no reply | Pauses, follows `Retry-After` if it is sent, and retries with growing delays. After five failures in a row the job ends and runs again later. A requested pause of more than a minute ends the job at once, and the next one starts when it is over. Asking again in the meantime starts no earlier job. |
| 400, 413 or 422 | Goes on with the other games. The refused game keeps its earlier answer, or stays unknown and is asked about again after 30 days. Five in a row count as a refusal of all requests and stop the job. Those games are marked as refused as well. |
| 200, but without a usable answer to every question | Nothing is saved. The game counts as refused, like the row above, because the request may have been charged and asking again at once could be charged again. |
| 401 | Stops and says that the key is no longer accepted. |
| Any other refusal | Stops and asks the player to check their key and credit. |

TypeSafe does not document how it reports used-up credit. The last row covers any status, and five runs in a row that end with 429 and no new answer count as a refusal too. The reason for stopping is saved, and no Jev lookup starts while it is set. Replacing the key or trying again clears it, and also ends a requested pause. A refusal of a key that has been replaced in the meantime is ignored.

Rejected: *leaving five games refused in a row due*, so that trying again covers them. They come first in every run. Five games that are always refused would make every attempt fail, and eight would keep new games from ever getting an answer. The price of marking them is that they wait 30 days even if the fault was not theirs.

**Unreadable key.** Android can lose the key that encrypts saved credentials, and the TypeSafe key then reads as absent. Jev stays chosen, because the player's confirmation still stands. The page asks for the key, and saving one goes on with the lookup. Nothing about this is stored: it follows from Jev being chosen without a readable key, so it ends by itself if the key can be read again. Encrypting a new key can fail for the same reason. That is reported beside the key field.

**Account change.** Jev turns off, because the confirmation covered the previous library. The key stays, because it belongs to the player's TypeSafe account and not to Steam.

### 9. One background job, separate from genres

`TagEnrichmentWorker` has one unique work name, so switching source replaces a running job. It runs when the player chooses a source or asks Jev again, and after a successful library sync while a source is chosen. It needs a connection, and it retries with increasing delays. It is separate from the genre job because it can be switched off and its requests work differently.

One run covers every eligible game. For 1,000 games, Steam takes 11 requests. Jev takes 10 requests to Steam for descriptions, about 45 more for single store pages, and 1,000 to TypeSafe. At the speed measured on a computer, 108 games in 7 seconds, that is about a minute and a half. Android stops a background job after ten minutes, and the next run then goes on with the remaining games.

Turning tags off or switching source saves that choice first, then cancels the job. The repository shows only the chosen source, so a late answer is never visible. These requests belong to no sync, so they carry no sync-run scope, like Store genre requests.

### 10. Unknown is its own state

`LibraryGame.tags` is null when tags are unknown, and has no entries when the source reports none.

An included tag needs a game known to have it. An excluded tag removes only games known to have it. Showing a game with unknown tags is the smaller mistake, because hiding it would lose a game without a trace. The filter sheet states how many games have no tag information.

### 11. Tags get their own filter sheet

The Library filter sheet already holds the game filters and a searchable genre list. One row there opens a second sheet with search, the any/all choice, and separate include and exclude buttons on each tag. A library can easily have more than 200 Steam tags, and a second long list in the same sheet would bury the genres.

When the player includes two or more tags and requires all of them, a "Match all tags" chip joins the active filters. Removing it goes back to any.

Rejected: one button that moves a tag through unused, included and excluded with each tap. The next state is not visible in advance.

### 12. Compare owned games with time in owned games

Family Shared games are left out of both sides. The app learns about a shared game only when it is played or added by hand, so counting shared games would make the library look more like the player's habits than it is. Leaving them out of only one side would distort the difference. This follows the existing Analytics rule that a game is left out of a metric that is undefined for it. Their time is stated beside the comparison and still counts in the other Analytics totals.

The coverage limits copy genre drift's rule of three games and half of the minutes, and add half of the owned games because the library share depends on them too. "More than half of a tag's minutes" for a one-game difference is a starting value, not a measured one.

These participation tags are left out: Singleplayer, Multiplayer, Co-op, Online Co-Op, Local Co-Op, Co-op Campaign, Local Multiplayer, 4 Player Local, Split Screen, Asynchronous Multiplayer, PvP, PvE and Team-Based. Jev's list has none of them.

The section sits below genre insights in the period highlights panel and uses the same expandable header. It uses text rows rather than a pie or stacked chart, because overlapping shares have no whole.

### 13. Explanations stay in the existing panels

"About these numbers" gains one entry on game detail for the tags and one in Analytics for the comparison. Steam's tags are Observed, because they are a source report. Jev's are Inferred, because they are estimates. The comparison is Inferred for both. The tag group, the comparison and Library's tag list each name their source once in small plain text. No badges are added beside tags or figures.

Game detail says "Chosen by Steam's players". The tag list and the collapsed comparison say "Tags from Steam's players", because in the tag list "chosen" also describes the player's own filter: the line below it can read "No tags chosen". In the tag list the line opens the Game tags page. The chips of active filters stay without a source, because each was picked in that list.

### 14. Backups carry Jev's answers and nothing else about tags

Jev's answers were paid for, so a backup includes them whichever source is chosen. Steam's tags are free to look up again, and the chosen source and the key belong to the device. `askAgainAt` stays out too, because restoring it would start a paid lookup.

**Format.** An optional `jevAnswers` section holds each game's app id, the time as ISO-8601, the model, the question list's version and the probability for each question id. The format version stays the same, as it did for `achievementCompletions`. Older backups simply have no such section, and the current decoder already skips sections it does not know.

**Size.** One answer adds 838 bytes, measured on the 108 checked games. The import limit of 32 MiB is 33.6 MB.

| Backup | Without Jev | With Jev's answers |
|---|---|---|
| 5,000 games, the estimate the limit was based on | about 8.5 MB | about 12.7 MB |
| 1,000 games and 25,000 recovery contributions, restored in a scale test | 23.5 MB | 24.4 MB |
| 3,000 games and 100,000 recovery contributions, stress test | 84.7 MB | 87.2 MB |

Large libraries fit: the answers for 5,000 games take an eighth of the limit. Long play history is what fills a backup. The estimate in the first row is older than recovery contributions, which take about 0.8 MB per 1,000. The stress test is over the limit with or without Jev. That is an existing limit and not part of this change.

If Jev's answers alone would push a backup over the limit, it is written without them and the player is told. An optional extra must not stop the backup of play history, which cannot be looked up again.

Rejected: *saving bare numbers in list order*, at 208 bytes per game. It saves little beside the history, and every old answer would depend on the exact order of an old list.

**Restore.** Answers merge inside the existing import transaction, after the games they belong to. The later `answeredAt` wins, and a tie keeps the device's answer.

**No paid lookup.** The first Steam sync after a restore would start the tag job, and the job would ask Jev about every game without an answer. So the last step of the import puts every visible game that is due for Jev on hold. It looks at all visible games, because a restore also replaces the list of hidden games. While any game is on hold, no Jev lookup starts, and a running one stops before its next requests. The Game tags page shows the number of games and the estimated cost, and lookups go on once the player confirms. If no game is due, nothing is held and lookups go on by themselves.

The hold is a column of the tag table, written in the same transaction as the restored games. The two are saved together or not at all, so closing the app in between leaves no gap, and a failed restore holds nothing.

**Whichever source is chosen.** The hold is also set while tags are off or Steam is chosen, where it has no effect. The player can choose Jev while an import is running, and the import cannot know that in advance. Choosing Jev ends an earlier hold and then checks the confirmed number, as decision 8 describes. So the games are held if the choice comes before the end of the import, and counted if it comes after.

A hold ends with the player's confirmation, a new answer or refusal for the game, another choice of source, disconnecting Jev, or an account change. Trying again after a refusal or replacing the key does not end it.

Rejected: *the same saved stop as a refusal*. One saved reason cannot say that the key was refused and that a restore is waiting. It would also have to be set before the merge and corrected after it.

### 15. Game tags sits in the main Settings list

The page was first linked from Library & games. The player who tried it found that one step too many, and the page has grown with Jev's connection and its token use. It is now an entry of its own under Preferences. Library & games no longer links to it, so that there is one way through the menus. Privacy & permissions, Settings search, Library's filters and game detail still lead to it. The entry has no status line, because Settings shows one only when something needs attention.

Rejected: *the choice of source inside Library & games*. The explanations, the key, the lookup state and the token use would fill most of that page.

### 16. Jev's tokens are counted as replies arrive

TypeSafe reports `usage.input_tokens` and `usage.output_tokens` with each successful reply. `JevTagDataSource`, the only code that asks Jev, adds them up before it looks at the answer. So an incomplete answer counts, and so does one that is not saved because Jev was disconnected meanwhile. Both may have been charged.

- **Two sums.** One is for the saved key and one for all keys, each with the date since which it was counted. A different key starts its own sum at zero. Entering the saved key again does not. If the saved key can no longer be read, the app cannot tell whether the entered one is the same, and starts again. A reply is compared with the saved key while its tokens are written, so a late reply to a replaced key counts only in total.
- **A file of its own.** A lookup gets several replies a second. In the settings file, each write would wake up every screen that reads a setting. A table would need another migration for six numbers.
- **What clears it.** Nothing in the app does. The sums belong to the player's TypeSafe account and this device, so they survive a disconnect and a change of Steam account, and stay out of backups.
- **The cost is an estimate.** TypeSafe charges only for input tokens. The app uses the standard price of $0.042 per million, as in decision 8. Until the end of 2026 TypeSafe charges half of that, so the figure can be twice the real charge. The page points to the TypeSafe console for the actual one.
- **It can be too low.** A reply that never arrives cannot be counted, for example when the job is stopped or the connection is lost halfway. That is at most four requests each time. Lookups from before this count, or on another device, are missing as well, so the page gives the dates.
- **A failed write is ignored.** An answer that has been paid for must not be lost because its tokens could not be saved.

Rejected:

- *An estimate from the number of saved answers.* It would miss repeated requests, and count answers that were restored from a backup.
- *Showing the remaining credit.* TypeSafe's API documentation offers no request for it.

## Risks / Trade-offs

- [Steam can change or withdraw these endpoints without notice, as it did with the old wishlist endpoint] → Tags are optional and isolated, saved tags keep working, and the page says when Steam cannot be reached.
- [Some Steam tags are wrong, Open World most of all] → Weak tags are left out and Steam players are named as the source. The limit is one constant, and changing it needs no new lookup.
- [Jev misses more on games it does not know, and can be wrong about recent ones even with a description, such as Top-Down for Megabonk] → It is never asked by name alone, unsure answers are left out, and the app says that an AI judged the tags and can be wrong.
- [The check was small and labelled by an AI assistant] → A person checks both sources on a real library before release (task 7.4).
- [Jev learns which games are in the player's library] → It is off by default, the page and the confirmation say what is sent, and no Steam ID or play history goes with it.
- [TypeSafe can change its price, limits or terms] → The cost is called an estimate, a refusal stops the lookup, and Steam's tags never depend on TypeSafe.
- [A later app version may change the question list and leave games with older answers] → The list's version is saved with each answer, and the player can ask again. That change has to decide how older answers are used until then.
- [A new answer can be worse than the one it replaces] → Only a complete answer replaces an old one, and the confirmation says that asking again may not improve the tags.
- [Overlapping shares can be misread as a split of the player's time] → The section says that shares overlap, and nothing adds them up.
- [Another branch may also claim database version 63 or 64] → Renumber these migrations when merging.

## Migration Plan

Migration 62 to 63 only adds an empty table, and 63 to 64 adds its `isOnHold` column. They are separate because builds of this branch with version 63 may already be installed. Nothing is fetched until the player chooses a source. After upgrading, they see only the new Settings page, its Privacy & permissions link and one line in Library filters. For one player, turning tags off hides the feature at once. For everyone, a later release can stop reading the table without another migration.
