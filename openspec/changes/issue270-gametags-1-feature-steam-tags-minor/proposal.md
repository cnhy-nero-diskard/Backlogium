# Proposal

Source issue: [#270](https://github.com/cnhy-nero-diskard/Backlogium/issues/270). This is the first change in the `gameTags` series and has no prerequisite changes.

## Why

Store genres are too broad to answer "which of my games are turn-based?" or "do I play the kinds of games I own?". Steam publishes the tags its players give each game, free and without a key. They were present for 380 of the 381 games checked, so a useful first version needs no other provider.

## What Changes

- Add a **Game tags** switch in Settings, off on fresh installs and after upgrades. Turning it on looks up Steam's player tags for the library in the background and refreshes them every 30 days. Turning it off stops the lookups and removes the saved tags.
- Show a game's strongest tags on game detail as a compact, expandable list.
- Let Library filter by tags: games with any or all of the chosen tags, and games without a tag.
- Add one expandable Analytics comparison of each tag's share of the player's owned games with its share of their playtime. It shows the contributing games, what each share is out of, and how many games have no tag information.
- Treat games without tag information as unknown, never as lacking a tag.
- Keep Store genres, the genre mix, Steam sync and backups as they are.

### IGDB and Jev are optional sidegrades

Steam's tags are the standard source and never need IGDB or Jev. A later change can add either one as an alternative. A player who chooses it uses it in place of Steam's tags, with their own account, and can switch back. Tags from different sources are never mixed, so Steam-only players are not on a lesser version.

| Order | Source | To settle before it can be proposed |
|---|---|---|
| 1 | Steam player tags | Nothing; this change |
| 2 | IGDB | Whether a player's own Twitch credentials may be used from a phone app, and IGDB's rules on saving and crediting its data |
| 3 | Jev ([#196](https://github.com/cnhy-nero-diskard/Backlogium/issues/196), parked) | Whether a player's own key may be used from a phone app, and what Jev adds over Steam's tags on the same games |

Neither has been tried yet, so this change does not specify them.

### Differences from the issue

- #270 combines Steam and IGDB under one shared vocabulary. Using one source at a time makes that vocabulary and its merge rules unnecessary.
- #270 asks for a study of about 200 hand-labelled games before anything ships. This change relies on a smaller check, described with its limits in `design.md`.
- Correcting a wrong tag by hand is left for later.

## Capabilities

### New Capabilities

- `game-tags`: Optional tags for library games: where they come from, which ones are used, how they are looked up and kept, and what an unknown result means.

### Modified Capabilities

- `app-ui`: Adds tag filters to Library and its active filters, a tag summary to game detail, and the tag comparison to Analytics.
- `play-insights`: Adds how tag time is counted, compared and withheld.
- `app-settings`: Adds the Game tags setting.

## Impact

- **Steam requests:** asks for tags through `IStoreBrowseService/GetItems`, which the wishlist already uses, and adds `IStoreService/GetTagList` for tag names. Neither needs the player's key. A 273-game library takes four requests per refresh.
- **Storage:** one new Room table, taking the database from version 62 to 63, at about 0.6 KB per game.
- **App code:** `data/remote`, `data/local`, `data/repo`, `work`, and the game detail, Library, Analytics and Settings screens. `:gamification`, `functions/` and `agent/` are untouched.
- **Screenshots:** baselines for the changed screens are re-recorded in the same change.
- **Release:** a minor 2.x release, as the issue suggests.
