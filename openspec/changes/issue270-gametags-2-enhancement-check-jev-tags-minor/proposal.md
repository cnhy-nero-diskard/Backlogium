# Proposal

Source issue: [#270](https://github.com/cnhy-nero-diskard/Backlogium/issues/270), which asks to "preserve personal corrections across refreshes". This is the second change in the `gameTags` series. It requires `issue270-gametags-1-feature-steam-tags-minor` (PR #280). Its specs have to be synced first, because this change modifies requirements that it adds.

## Why

Jev, the optional AI source for game tags, can be wrong about a game. So far the player can only ask it again and hope for a better answer. After trying game tags on their phone, the player asked for a way to check each of Jev's results and correct it.

Looking only for wrong tags would not be enough. On the 108 well-known games in the first change's accuracy check, all five known mistakes were tags that Jev had left out, and none was a tag it had given. A check therefore has to show what Jev almost said as well.

## What Changes

- Add a list for checking Jev's tags, opened from the Game tags page. Each game shows its tags and the ones that Jev left out although it considered them possible. Games with the least certain tags come first.
- Let the player confirm a game's tags in one step, or open the game to remove tags and add others from Jev's list.
- Offer the same check for a single game on its detail page, also for a game that Jev could not judge.
- Keep a checked game's tags as the player left them, whatever Jev answers later. The player can go back to Jev's tags for a game at any time.
- Use the checked tags wherever tags are shown, filtered or compared, and say "Checked by you" on the game instead of naming Jev.
- Stop asking Jev about checked games, so that the player does not pay for answers that would not be used.
- Keep checked tags when Jev is disconnected, and include them in backups.

Steam's tags cannot be checked this way. The player asked for this only for Jev, and Steam's tags come from a different list.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `game-tags`: Adds checking a game's tags, what checked tags replace, and leaving checked games out of Jev lookups. Adjusts the rules for the single source, lookups, weak tags, unknown tags, asking Jev again, disconnecting Jev and changing the Steam account.
- `app-ui`: Adds the list for checking Jev's tags and the check of one game. Adjusts game detail's tag group and its menu.
- `app-settings`: Adds the way from the Game tags page to the list, and leaves checked games out of asking Jev again.
- `backup-restore`: Adds checked tags to backups, and the rule for restoring them.

## Impact

- **Requests:** none are added. Jev already returns the probability of every tag, and the app already saves it. Jev is asked about fewer games than before.
- **Storage:** one new Room table with one small row per checked game, taking the database from version 64 to 65.
- **Backups:** one optional section of about 150 bytes per checked game, so 0.75 MB for 5,000 games. The import limit is 33.6 MB. The format version stays the same.
- **App code:** `data/local`, `data/repo`, `data/backup`, game detail, the Game tags page and one new screen. `:gamification`, `functions/` and `agent/` are untouched.
- **Screenshots:** the list, the check of a game, a checked game's tags and the Game tags page with Jev in use get baselines of their own. The existing ones show Steam's tags and stay as they are.
- **Release:** a minor 2.x release after the one with game tags. It can also ship together with it.
