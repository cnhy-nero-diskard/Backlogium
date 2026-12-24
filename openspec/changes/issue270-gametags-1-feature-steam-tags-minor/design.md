# Design

## Context

See `proposal.md` for the motivation and `tag-check.md` for the measurements. These facts shape the approach:

- `SteamApi.getStoreItems` already calls `IStoreBrowseService/GetItems/v1` without a key, for wishlist names and artwork. The same endpoint returns a game's tags, strongest first, and its short description. The app reads neither today.
- Store genres show the pattern to follow: `game_genre_cache`, `GameGenreRepository`, `GenreEnrichmentScheduler` and `GenreEnrichmentWorker`. Genres need one request per game, so they run in batches of 25 with 15-minute pauses. Steam tags need one request per 100 games.
- Genre lookups run automatically and have no switch. Issue #270 wants new sources off until chosen, so tags cannot ride along with genres.
- `GameRepository` joins genres into `LibraryGame`, which Library, game detail and Analytics all read.
- `EncryptedCredentialStore` and the cloud connection page already show how to check a key before saving it, mask it and remove it.
- Syncs and backup restores only insert or update rows in `games`. A row is deleted only when a Family Shared game is removed or the account changes.

### What was checked

| 108 well-known games, four attributes | Right | Wrong | Missed |
|---|---|---|---|
| Steam, first 12 tags | 88 | 7 | 6 |
| Jev, counted from 70% | 89 | 0 | 5 |
| Jev with the title hidden, counted from 70% | 58 | 1 | 36 |

- **Steam's coverage.** Tags came back for 272 of the 273 games in the shared completion-times dataset and for all 108 others. They did not depend on the store country, and all 35 alternative editions tried had their own.
- **Jev on unknown games.** The third row stands in for games that Jev does not know. It stays careful there but misses more than a third.
- **Limits.** The AI assistant that drafted this change wrote the labels, and no person has reviewed them. Only well-known games and four attributes were scored.

### Terms

- [Steam's Web API terms](https://steamcommunity.com/dev/apiterms) let an app show Steam data to its users for their personal use, up to 100,000 calls a day, and ask that users be told what is stored. The Game tags page does that.
- [TypeSafe's model page](https://docs.typesafe.ai/models) says that Jev is not trained on requests and guarantees `jev-1.16.0` until at least December 2028. Billing is per input token, and rate limits depend on the player's account. The pages read do not say how long requests are kept or whether phone apps may call the API directly.

## Goals / Non-Goals

**Goals:**

- Steam's tags work alone, with no account or key.
- A player can use Jev in place of Steam with their own key, sees the estimated cost first, and pays for each game once.
- Another source can be added later without changes to Library, game detail or Analytics.
- A wrong or missing tag does not quietly become a claim about the player.

**Non-Goals:**

- IGDB. Testing it needs the client ID and client secret of a Twitch application, which are not available yet. It would add a third source with its own requests and rules.
- Merging tags from several sources, or using Jev for anything other than tags.
- Correcting, adding or hiding tags by hand.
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
- `declinedAt`: when the source last refused the game, or null.

An answer takes less than 1 KB. The limits, genre words and related tags are applied on read, so an app update can change them without a new lookup or another charge. Turning tags off or switching source changes only the setting, and the rows stay for later.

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

### 6. Jev: 43 yes-or-no questions, counted from 70%

For each game the app sends one `POST https://api.typesafe.ai/v1/systemone` request with the model `jev-1.16.0`, the game's name, its short Store description, and the 43 questions listed in `tag-check.md`. Jev returns the probability of a yes for each question.

- **The line is 70%.** From 50%, two wrong labels got through on the 108 games. From 70% none did, for two more misses. TypeSafe's documentation suggests the same line for a yes.
- **The version is pinned.** An alias such as `jev-latest` moves to newer models, which could shift answers around the 70% line.
- **The list is fixed.** Every question can be checked, and every game costs about the same.
- **Steam's tags are not sent.** They made no real difference in the check and would mix the two sources.

Descriptions come from `GetItems` with `include_basic_info`, 100 games at a time, and are not saved. If that request fails, the lookup is retried later. If Steam answers without a description or refuses the game, only the name is sent.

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

### 8. Jev: confirm first, ask once, stop when refused

**Confirm.** Choosing Jev shows how many games have no answer yet and what they would cost. The estimate is 1,200 tokens per game at TypeSafe's standard $0.042 per million, rounded up to a cent, so 273 games show about 2 US cents. The price is built into the app and can go out of date, so the text calls it an estimate. The confirmation also covers games added later, which cost about a cent per 200.

**Ask once.** Four games are asked about at a time, and each answer is saved as it arrives, so a stopped or cancelled job loses at most four paid answers. Before saving, the job checks that Jev is still connected and the account is the same, so a late answer cannot return after a disconnect or an account change.

**Stop when refused.**

| TypeSafe's reply | What the app does |
|---|---|
| 429, 529, another server error, or no reply | Pauses, follows `Retry-After` if it is sent, and retries with growing delays. After five failures in a row the job ends and runs again later. |
| 400, 413 or 422 | Leaves that game unknown, goes on with the others, and asks about it again after 30 days. Five in a row count as a refusal. |
| 401 | Stops and says that the key is no longer accepted. |
| Any other refusal | Stops and asks the player to check their key and credit. |

TypeSafe does not document how it reports used-up credit. The last row covers any status, and five runs in a row that end with 429 and no new answer count as a refusal too. The reason for stopping is saved, and no Jev lookup starts while it is set. Replacing the key or trying again clears it.

**Account change.** Jev turns off, because the confirmation covered the previous library. The key stays, because it belongs to the player's TypeSafe account and not to Steam.

### 9. One background job, separate from genres

`TagEnrichmentWorker` has one unique work name, so switching source replaces a running job. It runs when the player chooses a source and after a successful sync while one is chosen. It needs a connection, and it retries with increasing delays. It is separate from the genre job because it can be switched off and its requests work differently.

One run covers every eligible game. For 1,000 games, Steam takes 11 requests. Jev takes 10 requests to Steam for descriptions and 1,000 to TypeSafe. At the speed measured on a computer, 108 games in 7 seconds, that is about a minute. Android stops a background job after ten minutes, and the next run then goes on with the remaining games.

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

"About these numbers" gains one entry on game detail for the tags and one in Analytics for the comparison. Steam's tags are Observed, because they are a source report. Jev's are Inferred, because they are estimates. The comparison is Inferred for both. The tag group and the comparison each name their source once in plain text. No badges are added beside tags or figures.

## Risks / Trade-offs

- [Steam can change or withdraw these endpoints without notice, as it did with the old wishlist endpoint] → Tags are optional and isolated, saved tags keep working, and the page says when Steam cannot be reached.
- [Some Steam tags are wrong, Open World most of all] → Weak tags are left out and Steam players are named as the source. The limit is one constant, and changing it needs no new lookup.
- [Jev misses more on games it does not know] → Unsure answers are left out rather than guessed, and the app says that an AI judged the tags and can be wrong.
- [The check was small and labelled by an AI assistant] → A person checks both sources on a real library before release (task 7.4).
- [Jev learns which games are in the player's library] → It is off by default, the page and the confirmation say what is sent, and no Steam ID or play history goes with it.
- [TypeSafe can change its price, limits or terms] → The cost is called an estimate, a refusal stops the lookup, and Steam's tags never depend on TypeSafe.
- [A later app version may change the question list and leave games with older answers] → The list's version is saved with each answer. That change has to decide how older answers are used.
- [Overlapping shares can be misread as a split of the player's time] → The section says that shares overlap, and nothing adds them up.
- [Another branch may also claim database version 63] → Renumber this migration when merging.

## Migration Plan

Migration 62 to 63 only adds an empty table. Nothing is fetched until the player chooses a source. After upgrading, they see only the new Settings page, its Privacy & permissions link and one line in Library filters. For one player, turning tags off hides the feature at once. For everyone, a later release can stop reading the table without another migration.
