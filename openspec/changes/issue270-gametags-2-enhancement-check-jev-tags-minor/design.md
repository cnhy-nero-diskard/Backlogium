# Design

## Context

See `proposal.md` for the motivation. "The first change" is `issue270-gametags-1-feature-steam-tags-minor`. These facts shape the approach:

- Every Jev answer is saved with the probability of all 43 tags. What Jev almost said is therefore on the device already, and showing it needs no request.
- `SavedTags` in `GameTagRepository` is the only place where saved answers become `GameTags`. Game detail, Library and Analytics all read its result.
- The queries for the games that Jev is due to be asked about, for their number and for the hold after a restore share one condition.
- A game's row in `game_tag_cache` is replaced by each new answer and deleted when Jev is disconnected.
- Settings pages build all of their content at once. Match Center, which can hold many games, is a screen of its own.

### What was measured

Jev's saved answers about the 108 well-known games in the first change's `tag-check.md` were evaluated again. Nothing new was asked. "Known mistakes" covers the four attributes that were labelled there.

| Jev's probability | Tags per game | Known mistakes | Steam lists the same tag |
|---|---|---|---|
| 85% or more | 3.9 | 0 of 80 | 80% |
| 70% to 85% | 1.2 | 0 of 9 | 61% |
| 50% to 70%, left out | 1.3 | 2 of 3 | 35% |
| 30% to 50%, left out | 1.8 | 3 of 7 | 23% |
| Below 30%, left out | 34.7 | 0 of 313 | 2% |

- **Order.** Jev left out 34 tags that are among Steam's eight strongest for the game. With the games sorted by their least certain tag, the first fifth of the list holds 40% of them and the first two fifths hold 61%. A random order gives 20% and 40%. Sorting by the strongest left-out tag gives 31% and 56%. More complicated orders did no better.
- **Limits.** These games are famous, an AI assistant wrote the labels, and Steam's tags are only a rough second opinion. Among the recent games in `tag-check.md`, Jev also gave a wrong tag: Top-Down for Megabonk, at 78%.

## Goals / Non-Goals

**Goals:**

- A player can go through Jev's results game by game, and a game that is right takes one tap.
- What the player has decided never changes by itself and is never paid for again.
- Screens that only read tags need no change, except to say who judged them.

**Non-Goals:**

- Checking Steam's tags. They come from another list, and the player asked for this only for Jev.
- Tags in the player's own words. Every tag is one of Jev's 43.
- Changing one tag for many games at once. Library's tag filter already lists the games with a tag, and each of them leads to its check.
- Figures about how often Jev was right, and changing the 70% line because of them.
- Sending corrections to TypeSafe.

## Decisions

### 1. A checked game keeps its whole list of tags

Saving stores every tag that the game has at that moment, whether the player changed something or not. This list then replaces Jev's answer for the game. "Checked" means that there is such a list, so no other state has to be kept.

The price is that a checked game no longer gains from a better answer. The player can go back to Jev's tags for it, and can then ask Jev again as before.

Rejected: *saving only the tags that were changed*, on top of Jev's latest answer.

- A new answer could change a game that the player had found right. When the 108 games were asked about twice, 17 of 487 tags changed.
- A game that is right would leave nothing to save. Without a mark of its own, it would be back at the top of the list on every visit.
- Its tags would come partly from Jev and partly from the player, which one small line cannot say clearly.

### 2. Checked tags get a table of their own

`jev_tag_check` holds one row per checked game:

- `appId`: primary key. It is also a foreign key to `games` that deletes the row with its game.
- `tagsJson`: the ids of the tags that the game has. The list can be empty.
- `questions`: the version of Jev's question list. A later change to that list can tell from it which tags the player has not seen.
- `checkedAt`: when the player saved it. Restoring a backup compares it.

Ids that the app does not know are skipped when the row is read, and stay in it.

Rejected: *more columns in `game_tag_cache`*. Its rows are replaced by new answers and deleted on disconnect. An answer can be fetched again, but the player's work cannot.

### 3. Checks are applied where answers become tags

`SavedTags` combines both tables for Jev. The `GameTags` of a checked game hold the player's tags and the time of the check. They are sorted by Jev's probability where there is one. Filters, the comparison and game detail then follow by themselves.

Two places need care:

- `GameTags.checkedAt` is the time of the source's last answer today. It becomes `answeredAt`, and is null for a game that only the player has judged.
- The Game tags page counts answered games by the source of their tags. It has to count answers instead. Otherwise it would say that Jev has answered for a game that only the player has judged.

### 4. Checked games leave Jev's lookups

The shared condition of Jev's queries also excludes checked games, and so does the request to ask again about all games. The due games, their number, the estimated cost and the hold after a restore then still agree with each other. Saving a check also clears a waiting request for the game, so that going back to Jev's tags later does not start an old one.

A running lookup reads the due games again for each batch of up to 100. A game that is checked in between can still be answered once, for a small fraction of a cent. That answer is saved and changes nothing on screen.

Game detail says "Jev has answered again" when a waiting request is gone. It must not say so when the request ended because of a check.

Rejected: *asking about checked games as before*. The player would pay for answers that they never see.

### 5. The list shows what Jev left out from 30%

All five known mistakes lie between 34% and 68%. From 30%, a game has three left-out tags on average and seven at most. From 50% there would be only one on average, but three of the five mistakes would be missing. Tags below 30% are offered in the check of the game, without a probability.

The probability is shown as a percentage, such as "Shooter 64%". Words such as "likely" would hide how close a tag is to the 70% line.

### 6. Games with the least certain tags come first

Games without any tag lead the list, because something is most likely missing there. The others follow by their least certain tag. This was the best of the simple orders, but it only brings likely mistakes forward. The list therefore holds every answered game and never says that the rest is right.

The order is worked out when the list opens, and then stays. A running lookup must not move a game that the player is about to tap. Confirming hands over the tags that were shown, so an answer that arrives in that moment is never confirmed unseen.

### 7. One check for both places, saved on purpose

The list and game detail open the same sheet with all 43 tags as checkboxes in three groups: the game's tags, those it does not have although Jev gave them at least 30%, and the rest. "Save tags" stores them, and closing the sheet stores nothing. Both places say beforehand that a checked game keeps its tags and that Jev is no longer asked about it.

In the list, "Tags are right" saves a game in one tap without opening it. A short message then offers "Undo".

The sheet also links to the game's Steam page. The list can contain games that the player has never started, and a name alone is not enough to judge them.

Rejected:

- *Saving every tap.* Trying a tag and taking it back would already mark the game as checked.
- *Changing tags directly in the list.* With about eight tags per game, a stray tap while scrolling is easy to make and hard to notice.

### 8. The list is a screen of its own

It opens from a card on the Game tags page, as Match Center does from Completion times, and builds its rows only as they come into view.

Rejected: *one game at a time, like Match Center*. There, every game needs a choice between candidates. Here, most games are right and can be confirmed at a glance.

### 9. Game detail leads to the check from two places

The banner menu offers it for every game while Jev is chosen. A small action beside the tags opens the same sheet, because that is where a player notices a wrong tag. The menu alone would take a step more, and the action alone would miss games without tags.

### 10. "Checked by you" replaces Jev's name on the game

The line above a checked game's tags says "Checked by you", with or without changes, because the player has decided either way. About these numbers gets one entry with the date of the check. It is Inferred, like the existing "Your estimate" for manual playtime.

Library's tag list and the Analytics comparison keep the line "Tags from Jev, an AI model". They cover many games at once, and the Game tags page says how many of them are checked.

### 11. Checked tags outlast the connection to Jev

Turning tags off, switching source and disconnecting Jev all keep them. They come back together with Jev, because they use its list of tags. Only a change of Steam account deletes them, inside the existing reset and together with the library they belong to.

Rejected: *deleting them with Jev's answers*. Another lookup brings the answers of a whole library back for a cent or two. Nothing brings back the player's own work.

### 12. Backups

An optional `jevTagChecks` section holds the app id, the time as ISO-8601, the list version and the tag ids. An entry takes about 150 bytes, and 600 with all 43 tags. The format version stays the same, as it did for `jevAnswers`, and older versions of the app skip the section.

Entries merge inside the existing import transaction. They come after the games and before the games that are due for Jev are put on hold. If a backup is too large with Jev's answers, only those are left out. The checked tags stay, because nothing else can bring them back.

Going back to Jev's tags leaves no trace, so restoring an older backup makes the game checked again.

Rejected: *remembering discarded checks* for this case. It is rare, the game says "Checked by you", and one tap in its check discards it again.

## Risks / Trade-offs

- [The player confirms games without looking closely] → "Undo" follows each confirmation, and every checked game can be opened again or go back to Jev's tags.
- [A checked game misses a tag that a later app version adds to Jev's list] → The list version is saved with each check. The change that extends the list has to decide how the player learns about it.
- [Checked tags cannot be used without Jev, for example after the player has closed their TypeSafe account] → As long as Jev stays chosen, they work without a valid key. After a disconnect they stay in the app and in backups, and the confirmation says that they come back with Jev.
- [The order and the 30% line rest on well-known games and five known mistakes] → They only decide what is shown first. Every game and every tag can still be reached.
- [This change modifies requirements that are not in the main specs yet] → Task 1.1 compares them again once the first change is archived.
- [Another branch may also claim database version 65] → Renumber the migration when merging.

## Migration Plan

Migration 64 to 65 adds an empty table. Nothing changes until the player checks a game. If the feature has to be withdrawn, a later release can stop reading the table, and every game has Jev's tags again. A version of the app without this change skips the new backup section, so a restore there loses the checked tags and nothing else.
