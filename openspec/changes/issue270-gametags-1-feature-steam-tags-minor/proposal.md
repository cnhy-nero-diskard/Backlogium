# Proposal

Source issue: [#270](https://github.com/cnhy-nero-diskard/Backlogium/issues/270). It uses Jev only to tag games. The other Jev ideas in [#196](https://github.com/cnhy-nero-diskard/Backlogium/issues/196) stay parked. This is the first change in the `gameTags` series and has no prerequisite changes. Its id names Steam because the plan started with that source alone.

## Why

Store genres are too broad to answer "which of my games are turn-based?" or "do I play the kinds of games I own?". Tags can answer both. Steam publishes its players' tags free and without a key, so they are the standard source. Jev, an AI model from TypeSafe, judges games differently, and a player who prefers that can use it instead.

## What Changes

- Add a **Game tags** page in Settings, off on fresh installs and after upgrades. The player picks one source, Steam or Jev, and tags are looked up in the background.
- Make Jev an optional sidegrade. A player who connects their own TypeSafe key can use it in place of Steam's tags and can switch back. Steam never needs Jev, and the two are never mixed.
- Explain what each source sends, to whom, what it costs and who pays before it is used. Check a Jev key before saving it, keep it encrypted on the device, and show the number of games and the estimated cost before any credit is spent.
- Ask Jev about a game only with its Store description, because from the name alone it guesses on games it does not know. A game without a description stays unknown.
- Keep saved tags when the player turns tags off or switches source, so nothing is paid for twice. Disconnecting Jev deletes its key and its tags.
- Let the player ask Jev again, for one game or for all of them, after showing the number of games and the estimated cost. New games can get weak answers, which would otherwise stay for good. The app never asks again by itself and does not promise better tags.
- Count the tokens Jev has used on this device, with the current key and in total, and show them with an estimated cost.
- Include Jev's saved answers in backups, so a reinstall or a new phone does not mean paying again. The key, the chosen source and Steam's tags stay out. A restore keeps newer answers and never starts a paid lookup.
- Show a game's tags on game detail as a compact, expandable list that says who judged them. Library's tag list and the Analytics comparison say so too.
- Let Library filter by tags: games with any or all of the chosen tags, and games without a tag.
- Add one expandable Analytics comparison of each tag's share of the player's owned games with its share of their playtime. It shows the contributing games, what each share is out of, and how many games have no tag information.
- Treat games without tag information as unknown, never as lacking a tag.
- Keep Store genres, the genre mix and Steam sync as they are. Older backups still restore.

### The two sources

| | Steam (standard) | Jev (optional sidegrade) |
|---|---|---|
| Who judges the tags | Steam's players | An AI model, from the game's name and Store description |
| What the player needs | Nothing | Their own TypeSafe key with credit |
| Cost | Free | About half a US cent per 100 games, each time they are asked about |
| Possible tags | About 300 in the games checked | 43 fixed tags |
| Check on 108 well-known games | 88 right, 7 wrong, 6 missed | 89 right, 0 wrong, 5 missed |
| Weak point | Open World was wrong 6 times out of 35 | Misses more on games it does not know, and can be wrong about recent ones |

`tag-check.md` has the method, the limits and the labels behind these figures.

### IGDB comes later

IGDB stays planned as another optional sidegrade, in its own change. Testing it needs the client ID and client secret of a Twitch application, which are not available yet. The design leaves room for a third source.

### Differences from the issue

- #270 combines sources under one shared vocabulary. Using one source at a time makes that vocabulary and its merge rules unnecessary.
- #270 asks for a study of about 200 hand-labelled games before anything ships. This change relies on a smaller check whose labels no person has reviewed yet.
- #196 sketches a server that holds one shared Jev key. This change follows #270 instead: each player uses their own key, sent from the phone straight to TypeSafe.
- Correcting a wrong tag by hand is left for a later change, together with a list for checking Jev's tags.

## Capabilities

### New Capabilities

- `game-tags`: Optional tags for library games: which source is used, which tags count, how they are looked up, paid for and kept, and what an unknown result means.

### Modified Capabilities

- `app-ui`: Adds tag filters to Library and its active filters, a tag summary and asking Jev again to game detail, and the tag comparison to Analytics.
- `play-insights`: Adds how tag time is counted, compared and withheld.
- `app-settings`: Adds the Game tags page to the main list, connecting Jev, asking it again about all games, and the tokens it has used.
- `backup-restore`: Adds Jev's saved answers to backups, and the rules for restoring them.

## Impact

- **Steam requests:** asks for tags through `IStoreBrowseService/GetItems`, which the wishlist already uses, and adds `IStoreService/GetTagList` for tag names. Neither needs the player's key. A 273-game library takes four requests per refresh.
- **Jev requests:** adds `https://api.typesafe.ai`, with one request per game, only after the player connects it and confirms the cost. Descriptions come from `GetItems` and, for about 1 in 20 games, from one `appdetails` request each, which genre lookups already use.
- **Storage:** one new Room table, taking the database from version 62 to 64, at less than 1 KB per game and source. Jev's token counts are six numbers in a small file of their own.
- **Backups:** one optional section of about 0.8 MB per 1,000 games. The answers for 5,000 games take an eighth of the 32 MiB import limit, and they are left out if only they would push a backup over it. The format version stays the same.
- **Credentials:** one new entry in the encrypted store. Debug builds can fill in the key field from `local.properties`. Release builds contain no key.
- **App code:** `data/remote`, `data/local`, `data/credentials`, `data/repo`, `data/backup`, `work`, and the game detail, Library, Analytics and Settings screens. `:gamification`, `functions/` and `agent/` are untouched.
- **Screenshots:** baselines for the changed screens are re-recorded in the same change.
- **Release:** a minor 2.x release, as the issue suggests.
