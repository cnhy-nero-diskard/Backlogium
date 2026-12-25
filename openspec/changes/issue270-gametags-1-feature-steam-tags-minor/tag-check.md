# Tag check

This check compares Steam's player tags and Jev on the same games. It ran on 2026-12-24 against Steam's public store API and the Jev model `jev-1.16.0`. Results are written as right / wrong / missed.

## Method

- **Games.** 108 well-known games that are not in the shared completion-times dataset, plus the 273 games that are.
- **Labels.** Four attributes: Open World, Turn-Based, First-Person and Roguelike. The 108 games were labelled before their tags were fetched. The dataset games were judged for Open World only, and only where Steam lists that tag. Debatable cases were left out.
- **Steam.** Each game's strongest tags, with related tags grouped as in `design.md` decision 4.
- **Jev.** The game's name and Store short description, with one yes-or-no question for each tag. Both were sent as one text of two lines: `Game: <name>` and `Store description: <description>`.

## Steam results

| Tags used | 108 games, four attributes | Dataset games, Open World only |
|---|---|---|
| First 10 | 84 / 5 / 10 | 33 / 0 / 4 |
| **First 12** | **88 / 7 / 6** | **36 / 3 / 1** |
| First 15 | 93 / 9 / 1 | 37 / 8 / 0 |
| All 20 | 93 / 17 / 1 | 37 / 17 / 0 |

- Six of the seven wrong labels are Open World, on games such as Sekiro and Rise of the Tomb Raider.
- "First 10" looked perfect on the dataset games, then let five wrong Open World tags through on the other 108.
- Tags were present for 272 of the 273 dataset games and all 108 others. In a separate look at 22 games no longer on sale, 15 had tags and 7 were refused.
- Asking as a US, German, Japanese, Philippine or Brazilian store page never changed a game's tags or their order. Germany refused 7 games that the US answered, and Japan refused 3.
- All 35 alternative editions tried had tags under their own app ids.

## Jev results

| What Jev was given | Counted from 50% sure | Counted from 70% sure |
|---|---|---|
| **Name and description** | 91 / 2 / 3 | **89 / 0 / 5** |
| Name only | 92 / 1 / 2 | 87 / 1 / 7 |
| Description with the title hidden | 74 / 16 / 20 | 58 / 1 / 36 |
| Name, description and Steam's first 12 tags | 94 / 3 / 0 | 90 / 1 / 4 |

- On the dataset games, 70% found 33 of the 37 open-world games and none of the 17 wrong ones.
- Jev recognised Undertale, Inscryption and Buckshot Roulette as turn-based, which Steam's tags miss.
- The name alone works almost as well as the name with a description, so Jev already knows these famous games. That does not hold for recent games, as shown below. Hiding the title stands in for games it does not know. At 70% it then stays careful but misses more than a third.
- Asking all questions at once was as accurate as asking only these four.
- Asked twice, 17 of 487 tags changed.
- A game took about 1,150 tokens, or about $0.005 per 100 games at $0.042 per million tokens. Four requests at a time finished 108 games in 7 seconds.
- On the free `GET /v1/models` request, a valid key returns HTTP 200 and an invalid one 401. TypeSafe's documentation does not say how used-up credit is reported.

## Missing descriptions and recent games

These checks were added later the same day. The first table shows where Steam gives a game's short description.

| Games | In the answer for 100 games | Only on the game's own store page | Nowhere |
|---|---|---|---|
| 380 of the games above (Steam refused one) | 363 | 17 | 0 |
| 10 games no longer on sale | 6 | 2 | 2 |

- The 17 include Half-Life, Portal and BioShock. In the Jev results above they were asked by name alone. Asked with the description from their store page, they scored 15 / 0 / 0.
- The two without any description are Deadpool and Duke Nukem 3D: Megaton Edition. Steam returned no tags for them either.
- One of the 17 store page descriptions contained HTML character codes.

TypeSafe does not say when Jev's knowledge ends. Eighteen games released from September 2025 to November 2026 were asked by title alone, with invented titles as a baseline. The answers suggest that it ends roughly between September 2025 and January 2026. Three of these games got a wrong tag, and were asked again with and without their description:

| Game | Wrong tag | Title only | With the description |
|---|---|---|---|
| MECCHA CHAMELEON | Platformer | 0.80 | 0.06 |
| Escape From Duckov | First-Person | 0.76 | 0.58 |
| Megabonk | Top-Down | 0.73 | 0.78 |

- The description took two of the three below the 70% line. Megabonk kept its wrong tag, so a description does not prevent every mistake.
- Escape From Duckov also lost a tag that fits it: Shooter fell from 0.86 to 0.64.
- Six of the games, released in September and November 2026, were also asked with their description. Of the 20 tags from 70%, 19 fit and one was debatable. First-Person, Top-Down and Tower Defense were among the tags missed.

## Limits

- The AI assistant that drafted this change wrote the labels from general knowledge. No person has reviewed them. Jev is also an AI model, so the two may share the same mistakes.
- Apart from the recent games, lesser-known games were not checked directly. The recent ones were judged by AI assistants too, and each was asked only once or twice.
- "First 12" was chosen after comparing nine rules on these games, so its figures are probably a little flattering.
- Only four of the 43 Jev questions were scored. The others were compared with Steam's tags, and the disagreements were read through for the questions that differed most.
- Wording matters. Exploration, Hack and Slash and Driving were dropped as too vague, and Pixel Graphics for being wrong on about a third of its games. Shooter and Choices Matter were reworded. A rewording of Third Person matched 81 of 108 games, so its first wording stayed.

## Jev questions

| Id | Tag | Question |
|---|---|---|
| `first_person` | First-Person | Is this game mainly played from a first-person view? |
| `third_person` | Third Person | Is this game mainly played from a third-person view that follows the character? |
| `top_down` | Top-Down | Is this game mainly played from a top-down or isometric view? |
| `side_view` | Side View | Is this game mainly played from a side view, like a 2D platformer? |
| `turn_based` | Turn-Based | Is this game's combat or main play turn-based? |
| `real_time_strategy` | Real-Time Strategy | Is this a strategy game where players command units or an empire in real time? |
| `tactical` | Tactical | Is planning and positioning a squad or units in battle a main part of this game? |
| `shooter` | Shooter | Is this a shooter, where the player aims and fires in real time? |
| `souls_like` | Souls-like | Is this a Souls-like game? |
| `stealth` | Stealth | Is staying undetected a main part of this game? |
| `bullet_hell` | Bullet Hell | Is dodging dense patterns of enemy projectiles a main part of this game? |
| `fighting` | Fighting | Is this a fighting game built around matches between fighters? |
| `card_game` | Card Game | Is playing cards or building a deck a main part of this game? |
| `tower_defense` | Tower Defense | Is this a tower defense game? |
| `puzzle` | Puzzle | Is solving puzzles a main part of this game? |
| `platformer` | Platformer | Is jumping between platforms a main part of this game? |
| `rhythm` | Rhythm | Is acting in time with music a main part of this game? |
| `open_world` | Open World | Is this an open-world game, where the player can roam one large world freely? |
| `sandbox` | Sandbox | Is this a sandbox game, where players mostly set their own goals? |
| `roguelike` | Roguelike | Is this game a roguelike or roguelite? |
| `metroidvania` | Metroidvania | Is this a Metroidvania? |
| `survival` | Survival | Is managing needs such as food, health or shelter to stay alive a main part of this game? |
| `crafting` | Crafting | Is gathering materials and crafting items a main part of this game? |
| `base_building` | Base Building | Is building and improving a base or settlement a main part of this game? |
| `management` | Management | Is running a city, business, colony or team a main part of this game? |
| `automation` | Automation | Is building automated production a main part of this game? |
| `choices_matter` | Choices Matter | Are story choices with lasting consequences a main feature of this game? |
| `story_rich` | Story Rich | Is a detailed story one of the main reasons to play this game? |
| `visual_novel` | Visual Novel | Is this a visual novel? |
| `mystery` | Mystery | Is investigating a mystery a main part of this game? |
| `comedy` | Comedy | Is this game mainly meant to be funny? |
| `horror` | Horror | Is this a horror game? |
| `fantasy` | Fantasy | Is this game set in a fantasy world? |
| `sci_fi` | Sci-fi | Is this a science-fiction game? |
| `post_apocalyptic` | Post-apocalyptic | Is this game set after the collapse of civilization? |
| `cyberpunk` | Cyberpunk | Does this game have a cyberpunk setting? |
| `space` | Space | Is this game set mainly in space or about space travel? |
| `zombies` | Zombies | Are zombies a main part of this game? |
| `historical` | Historical | Is this game set in a real historical period? |
| `war` | War | Is war or military combat the main subject of this game? |
| `crime` | Crime | Is crime the main subject of this game? |
| `anime` | Anime | Does this game have an anime art style? |
| `hand_drawn` | Hand-drawn | Does this game have hand-drawn art? |

## Labels for the 108 games

Steam app ids are in brackets.

**Open World.** Yes: Morrowind (22320), Oblivion (22330), Mount & Blade: Warband (48700), Project Zomboid (108600), Far Cry 3 (220240), DayZ (221100), Dying Light (239140), Rust (252490), Mount & Blade II: Bannerlord (261550), Subnautica (264710), Grand Theft Auto V (271590), No Man's Sky (275850), Unturned (304930), Fallout 4 (377160), Ghost Recon Wildlands (460930), Skyrim Special Edition (489830), Satisfactory (526870), Dying Light 2 (534380), Assassin's Creed Origins (582160), Raft (648800), Assassin's Creed Odyssey (812140), Green Hell (815370), Valheim (892970), Grounded (962130), Horizon Zero Dawn (1151640), Elden Ring (1245620), Sons Of The Forest (1326470), Palworld (1623730), Spider-Man Remastered (1817070). Debatable: Borderlands (8980), FINAL FANTASY VII (39140), Wasteland 2 (240760), Space Engineers (244850), Stardew Valley (413150), Factorio (427520), Divinity: Original Sin 2 (435150), Prey (480490), NieR:Automata (524220), Dark Souls Remastered (570940), Wasteland 3 (719040), Baldur's Gate 3 (1086940), FINAL FANTASY (1173770), OCTOPATH TRAVELER II (1971650).

**Turn-Based.** Yes: Civilization V (8930), FINAL FANTASY VII (39140), XCOM: Enemy Unknown (200510), Wasteland 2 (240760), Darkest Dungeon (262060), XCOM 2 (268500), Civilization VI (289070), Divinity: Original Sin 2 (435150), Into the Breach (590380), Griftlands (601840), BATTLETECH (637090), Warhammer 40,000: Mechanicus (673880), Wasteland 3 (719040), Baldur's Gate 3 (1086940), Persona 4 Golden (1113000), FINAL FANTASY (1173770), Yu-Gi-Oh! Master Duel (1449850), Darkest Dungeon II (1940340), OCTOPATH TRAVELER II (1971650). Debatable: Total War: ROME II (214950), Total War: WARHAMMER II (594570).

**First-Person.** Yes: DOOM (1993) (2280), Quake (2310), Borderlands (8980), Mirror's Edge (17410), Morrowind (22320), Oblivion (22330), Alien: Isolation (214490), Far Cry 3 (220240), DayZ (221100), Dying Light (239140), Space Engineers (244850), Rust (252490), Subnautica (264710), No Man's Sky (275850), Unturned (304930), Deus Ex: Mankind Divided (337000), Rainbow Six Siege (359550), Fallout 4 (377160), Prey (480490), Skyrim Special Edition (489830), Satisfactory (526870), Dying Light 2 (534380), Deep Rock Galactic (548430), Raft (648800), Phasmophobia (739630), Green Hell (815370), Grounded (962130), Halo: The Master Chief Collection (976730), ULTRAKILL (1229490), Titanfall 2 (1237970), Battlefield V (1238810), Sons Of The Forest (1326470). Debatable: Mount & Blade: Warband (48700), Mount & Blade II: Bannerlord (261550), Grand Theft Auto V (271590), Dead by Daylight (381210).

**Roguelike.** Yes: The Binding of Isaac (113200), FTL: Faster Than Light (212680), Spelunky (239350), Rogue Legacy (241600), Risk of Rain (248820), Darkest Dungeon (262060), Spelunky 2 (418530), Into the Breach (590380), Griftlands (601840), Risk of Rain 2 (632360), Noita (881100), Hades II (1145350), Rogue Legacy 2 (1253920), Darkest Dungeon II (1940340). Debatable: none.

**None of the four:** Mass Effect (2007) (17460), Alice: Madness Returns (19680), Mass Effect 2 (24980), Trine 2 (35720), Dragon Age: Origins (47810), Europa Universalis IV (236850), Cities: Skylines (255710), Cuphead (268910), Stellaris (281990), Brawlhalla (291550), RimWorld (294100), Geometry Dash (322170), Hollow Knight (367520), Dark Souls III (374320), Ori and the Blind Forest (387290), Rise of the Tomb Raider (391220), Hearts of Iron IV (394360), Celeste (504230), Shadow of the Tomb Raider (750920), Age of Empires II: DE (813780), Sekiro (814380), Among Us (945360), Ori and the Will of the Wisps (1057090), Crusader Kings III (1158310), Jedi: Fallen Order (1172380), The Sims 4 (1222670), Mass Effect Legendary Edition (1328670), ARMORED CORE VI (1888160).
