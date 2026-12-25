# Spec Delta

## ADDED Requirements

### Requirement: Tag time may overlap
Play insights SHALL credit all of a game's visible dated minutes to each of its tags. These amounts SHALL be described as time in games with that tag, and SHALL NOT be added together or presented as parts of a whole. Genre minutes SHALL keep being divided across genres.

#### Scenario: One game with several tags
- **WHEN** 60 minutes are recorded in a game tagged Open World, Story Rich and Fantasy
- **THEN** each of the three tags receives 60 minutes, and the period's total playtime is still 60 minutes

#### Scenario: Genre mix is unchanged
- **WHEN** game tags are turned on
- **THEN** the genre mix and genre drift show the same figures as before

### Requirement: Tag comparison uses the same games on both sides
The comparison SHALL cover owned, visible games whose tags are known from the chosen source. A tag's library share SHALL be the part of those games that have it, and its playtime share SHALL be the part of their visible dated minutes in the period spent in games that have it. The comparison SHALL state what each share is out of and what was left out.

#### Scenario: Some tags are unknown
- **WHEN** some owned games have unknown tags
- **THEN** those games and their minutes are left out of both shares, and the comparison states how many games and how much time that is

#### Scenario: Family Shared play
- **WHEN** the period includes Family Shared play
- **THEN** that time is left out of both shares, and the comparison states how much was left out

#### Scenario: Earlier period
- **WHEN** the selected period is in the past
- **THEN** the comparison says that the library share describes the library as it is now

### Requirement: Weak tag comparisons are withheld
Play insights SHALL withhold the comparison unless at least three owned games with known tags were played in the period, and known tags cover at least half of the owned games and at least half of their minutes. A tag that fewer than three owned games have SHALL be left out.

#### Scenario: Too little coverage
- **WHEN** fewer than half of the owned games have known tags
- **THEN** no share, difference or change is stated for any tag

#### Scenario: Rare tag
- **WHEN** only two owned games have a tag
- **THEN** that tag does not appear in the comparison, while tags with enough games still do

### Requirement: Participation tags are left out of the comparison
Tags that say how a game can be played, such as Singleplayer, Multiplayer, Co-op and PvP, SHALL be left out of the comparison, because they do not show how the player actually played. They SHALL remain available on game detail and in Library filters.

#### Scenario: Co-op game played alone
- **WHEN** a player spends the period in games tagged Co-op
- **THEN** the comparison makes no statement about co-op play, and Library can still filter by Co-op

### Requirement: A difference driven by one game is identified
When one game supplies more than half of a tag's minutes in the period, the comparison SHALL name that game and rank the tag after differences that no single game drives.

#### Scenario: One long game
- **WHEN** one open-world game accounts for most of the period's open-world minutes
- **THEN** the Open World row names that game, and it is listed after broader differences

#### Scenario: Only one-game differences
- **WHEN** every supported difference is driven by one game
- **THEN** the summary says that the difference comes mostly from that game and does not describe it as a wider habit

### Requirement: Changes in tag time use the same tags for both periods
When the selected and previous periods are comparable and both have enough tag coverage, play insights SHALL offer the change in a tag's playtime share in percentage points. Both periods SHALL use the chosen source's tags as they are now.

#### Scenario: Tags changed between the periods
- **WHEN** a game's tags were refreshed, or the player switched source, after the previous period ended
- **THEN** both periods are calculated with the current tags, so that alone creates no change

#### Scenario: Previous period is unsuitable
- **WHEN** the previous period is not comparable or has too little tag coverage
- **THEN** the selected period's shares are shown without a change
