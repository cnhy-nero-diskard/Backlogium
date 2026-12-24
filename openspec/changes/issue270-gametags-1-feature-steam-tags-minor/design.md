# Design

## Context

See `proposal.md` for the motivation. These facts shape the approach:

- `SteamApi.getStoreItems` already calls `IStoreBrowseService/GetItems/v1` without a key, for wishlist names and artwork. The same endpoint returns tags when asked, strongest first.
- Store genres show the pattern to follow: `game_genre_cache`, `GameGenreRepository`, `GenreEnrichmentScheduler` and `GenreEnrichmentWorker`. Genres need one request per game, so they run in batches of 25 with 15-minute pauses. Tags need one request per 100 games.
- Genre lookups run automatically and have no switch. Issue #270 wants new sources off until chosen, so tags cannot ride along with genres.
- `GameRepository` joins genres into `LibraryGame`, which Library, game detail and Analytics all read.

### What was checked

All samples were fetched from Steam on 2026-12-24, without a key.

**Coverage.** Steam returned tags for 272 of the 273 games in the shared completion-times dataset, and for all 108 other games picked for the accuracy check. In a separate look at 22 games no longer on sale, 15 had tags and 7 were refused.

**Country.** The 273 games were requested for the US, Germany, Japan, the Philippines and Brazil. Every game answered for the US and another country had the same tags in the same order. Germany refused 7 games that the US answered, and Japan refused 3. No country answered a game that the US refused.

**Editions.** All 35 alternative editions tried, such as Skyrim, its Special Edition and its VR version, had tags under their own app ids. No matching between editions is needed.

**Terms.** [Steam's Web API terms](https://steamcommunity.com/dev/apiterms) let an app show Steam data to its users for their personal use, up to 100,000 calls a day, and ask that users be told what is stored. The setting's explanation does that.

**Accuracy.** Tags were compared with labels for four attributes: Open World, Turn-Based, First-Person and Roguelike. Related tags were grouped as in decision 4.

| Tags used | 108 well-known games, four attributes | 273 dataset games, Open World only |
|---|---|---|
| First 10 | 84 right, 5 wrong, 10 missed | 33 right, 0 wrong, 4 missed |
| **First 12** | **88 right, 7 wrong, 6 missed** | **36 right, 3 wrong, 1 missed** |
| First 15 | 93 right, 9 wrong, 1 missed | 37 right, 8 wrong, 0 missed |
| All 20 | 93 right, 17 wrong, 1 missed | 37 right, 17 wrong, 0 missed |

Limits of this check:

- The AI assistant that drafted this change wrote the labels from general knowledge. No person has reviewed them.
- The 108 games are well known. Tags on lesser-known games may be worse.
- Games where the right label is debatable were left out.
- "First 12" was chosen after comparing nine rules on these same games, so its figures are probably a little flattering. "First 10" had looked perfect on the dataset games, then let five wrong Open World tags through on the other 108.
- Six of the seven wrong labels are Open World, on games such as Sekiro and Rise of the Tomb Raider.

## Goals / Non-Goals

**Goals:**

- Steam's tags work alone, with no account or key.
- A later source can take Steam's place without changes to Library, game detail or Analytics.
- A wrong or missing tag does not quietly become a claim about the player.

**Non-Goals:**

- IGDB or Jev themselves, or merging tags from several sources.
- Correcting, adding or hiding tags by hand.
- A setup checklist step for game tags.
- Tags in Library text search, the collection add-game picker or smart collections, and tags that open a filter when tapped.
- The issue's later candidates: eras, session timing by attribute, completion rates, diversity and similar games.

## Decisions

### 1. One source at a time

The setting stores which source is chosen (`off` or `steam`) and appears as a switch while Steam is the only one. IGDB or Jev would each add a value, turning the switch into a choice.

`GameTagRepository` is the only code that knows the source. It exposes domain `GameTags`, and screens, filters and insights use nothing else. Each source gets its own table and its own rules, so switching back needs no new download and removing one source cannot damage another.

Rejected:

- *Merging sources under a shared vocabulary*, as the issue describes. It needs mapping tables, conflict rules and a labelled study before anything ships, and a merged tag cannot be traced to one source.
- *One shared table with a source column.* Tag ids, ranking and refresh rules differ by source, so the code would have to treat the rows differently anyway.

### 2. Save Steam's answer and apply the rules when reading

`game_steam_tag_cache` holds one row per game:

- `appId`: primary key, and a foreign key to `games` that deletes the row with its game.
- `tagsJson`: up to 20 tags with id, trimmed name and weight, or null when Steam has never given a usable answer.
- `checkedAt`: when Steam last answered for the game.
- `declinedAt`: when Steam last refused the game, or null.

The 12-tag limit, genre words and related tags are applied on read, so an app update can change a rule without a new lookup.

Names are saved with each game, as genres do. Saving only ids beside a separate name table would shrink a game from about 615 to 214 bytes, but adds a join and a second thing to keep fresh.

### 3. Use the first 12 tags

Twelve is the best balance in the table above. Limits based on a tag's weight (30%, 40% or 50% of the game's strongest tag) gave no better balance than position.

Twelve broad genre words are then dropped: Action, Adventure, Casual, Early Access, Free to Play, Indie, Massively Multiplayer, Racing, RPG, Simulation, Sports and Strategy. That leaves a median of 10 usable tags per game, and none for 1 of the 380 games.

### 4. Related tags count as their general tag

| General tag | Also counted from |
|---|---|
| Turn-Based | Turn-Based Combat, Turn-Based Strategy, Turn-Based Tactics |
| Roguelike | Roguelite, Action Roguelike, Roguelike Deckbuilder, Traditional Roguelike |
| Co-op | Online Co-Op, Local Co-Op, Co-op Campaign |
| Platformer | 2D Platformer, 3D Platformer, Precision Platformer, Puzzle Platformer |
| First-Person | FPS |
| Third Person | Third-Person Shooter |

Without this, the plain Turn-Based tag finds 12 of the 19 turn-based games in the check. With it, all 19 are found. The Turn-Based, Roguelike and First-Person groups were checked. The other three follow from what the words mean.

The general tag is used for matching only. Game detail lists only what Steam reported. The groups, the genre words and the participation tags are fixed lists keyed by Steam's tag ids.

### 5. Ask for 100 games at a time, always as a US store page

Each run makes one `GetTagList` request for names, then `GetItems` requests with up to 100 app ids, `include_tag_count: 20`, English and country `US`, 500 ms apart. `GetItems` needs a country and answers with an empty response without one. The wishlist sends the player's store country when it knows it. Tags use the US for everyone, because the country never changed a tag and no tested country answered more games.

Each batch is saved before the next one starts. A response that is missing, empty or unreadable is a failed lookup and is retried. A single game without a usable answer gets `declinedAt`, keeps any earlier tags, and is asked for again after 30 days.

These requests belong to no sync, so they carry no sync-run scope, like Store genre requests.

### 6. A separate background job

`TagEnrichmentWorker` has its own unique work name. It runs when the player turns tags on and after a successful sync while tags are on. It needs a connection, and it retries with increasing delays. It is separate from the genre job because it can be switched off and its requests work differently. One run covers every eligible game, so a 1,000-game library takes 11 requests.

Turning tags off saves that choice first, then cancels the job and clears the table. The repository exposes tags only while the choice is on, and the job checks the choice before each save, so a late answer is never visible.

### 7. Unknown is its own state

`LibraryGame.tags` is null when tags are unknown, and has no entries when Steam reports none.

An included tag needs a game known to have it. An excluded tag removes only games known to have it. Showing a game with unknown tags is the smaller mistake, because hiding it would lose a game without a trace. The filter sheet states how many games have no tag information.

### 8. Tags get their own filter sheet

The Library filter sheet already holds the game filters and a searchable genre list. One row there opens a second sheet with search, the any/all choice, and separate include and exclude buttons on each tag. A library can easily have more than 200 tags, and a second long list in the same sheet would bury the genres.

When the player includes two or more tags and requires all of them, a "Match all tags" chip joins the active filters. Removing it goes back to any.

Rejected: one button that moves a tag through unused, included and excluded with each tap. The next state is not visible in advance.

### 9. Compare owned games with time in owned games

Family Shared games are left out of both sides. The app learns about a shared game only when it is played or added by hand, so counting shared games would make the library look more like the player's habits than it is. Leaving them out of only one side would distort the difference. This follows the existing Analytics rule that a game is left out of a metric that is undefined for it. Their time is stated beside the comparison and still counts in the other Analytics totals.

The coverage limits copy genre drift's rule of three games and half of the minutes, and add half of the owned games because the library share depends on them too. "More than half of a tag's minutes" for a one-game difference is a starting value, not a measured one.

These participation tags are left out: Singleplayer, Multiplayer, Co-op, Online Co-Op, Local Co-Op, Co-op Campaign, Local Multiplayer, 4 Player Local, Split Screen, Asynchronous Multiplayer, PvP, PvE and Team-Based.

The section sits below genre insights in the period highlights panel and uses the same expandable header. It uses text rows rather than a pie or stacked chart, because overlapping shares have no whole.

### 10. Explanations stay in the existing panels

"About these numbers" gains one entry on game detail for game tags, as a Steam report, and one in Analytics for the comparison, as an app calculation. No badges are added beside tags or figures.

## Risks / Trade-offs

- [Steam can change or withdraw these endpoints without notice, as it did with the old wishlist endpoint] → Tags are optional and isolated, saved tags keep working, and the setting says when Steam cannot be reached.
- [Some tags are wrong, Open World most of all] → Weak tags are left out and Steam players are named as the source. The limit is one constant, and changing it needs no new lookup.
- [The accuracy check was small and labelled by an AI assistant] → A person checks tags on a real library before release (task 6.3).
- [Overlapping shares can be misread as a split of the player's time] → The section says that shares overlap, and nothing adds them up.
- [Another branch may also claim database version 63] → Renumber this migration when merging.

## Migration Plan

Migration 62 to 63 only adds an empty table. Nothing is fetched until the player turns tags on. After upgrading, they see only the new setting, its Privacy & permissions link and one line in Library filters. For one player, turning tags off removes the feature at once. For everyone, a later release can stop reading the table without another migration.
