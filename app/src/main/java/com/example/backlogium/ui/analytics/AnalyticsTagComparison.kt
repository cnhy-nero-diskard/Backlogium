package com.example.backlogium.ui.analytics

import com.example.backlogium.data.repo.LibraryGame
import com.example.backlogium.domain.DatedCreditedTotal
import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.GameTag
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagSource
import kotlin.math.abs

/**
 * How a tag's share of the owned games compares with its share of the time played in them. Both
 * shares are out of the same games: owned, visible, and with known tags.
 */
data class AnalyticsTagComparison(
    val source: TagSource,
    /** Every owned, visible game, and the period's minutes in them. */
    val ownedGames: Int,
    val ownedMinutes: Long,
    /** Those whose tags are known, which is what the shares are out of. */
    val knownGames: Int,
    val knownMinutes: Long,
    /** Family Shared play in the period. It is left out of both shares. */
    val sharedMinutes: Long,
    /** Why no difference is stated, or null when [tags] are supported. */
    val gap: AnalyticsTagGap? = null,
    /** Every supported tag. Those driven by one game come last, and the largest differences first. */
    val tags: List<AnalyticsTagShare> = emptyList(),
) {
    val unknownGames: Int get() = ownedGames - knownGames
    val unknownMinutes: Long get() = ownedMinutes - knownMinutes

    /** The differences worth naming. One that rounds to nothing is none. */
    val leading: List<AnalyticsTagShare> get() = tags.filter { abs(it.difference) >= SMALLEST_DIFFERENCE }

    companion object {
        const val SMALLEST_DIFFERENCE = 0.05
    }
}

enum class AnalyticsTagGap {
    /** Fewer than half of the owned games have known tags. */
    FEW_GAMES_WITH_TAGS,

    /** Fewer than three owned games with known tags were played in the period. */
    FEW_GAMES_PLAYED,

    /** Known tags cover less than half of the time. */
    LITTLE_TIME_WITH_TAGS,

    /** No tag is on three owned games. */
    NO_COMMON_TAG,
}

data class AnalyticsTagShare(
    val tag: GameTag,
    /** Owned games with this tag. */
    val games: Int,
    val libraryPercent: Double,
    /** Time in owned games with this tag. Tags overlap, so these minutes never add up. */
    val minutes: Long,
    val playPercent: Double,
    /** The period's minutes in each game with this tag, most first. */
    val played: List<AnalyticsTagGame>,
    /** Change in [playPercent] since the previous period in percentage points, or null if withheld. */
    val change: Double?,
) {
    /** In percentage points. Positive means played more than owned. */
    val difference: Double get() = playPercent - libraryPercent

    /** The one game that supplies more than half of the time, or null. */
    val drivenBy: Long? get() = played.firstOrNull()?.takeIf { it.minutes * 2 > minutes }?.appId
}

data class AnalyticsTagGame(val appId: Long, val minutes: Long)

/** Fewer games than this say something about those games rather than about a habit. */
private const val MIN_TAG_GAMES = 3

/**
 * [previous] is null when the periods cannot be compared. Both periods use the tags as they are now,
 * and [tags] from another source count as unknown, for example right after the player switched.
 */
internal fun deriveTagComparison(
    source: TagSource,
    library: List<LibraryGame>,
    tags: Map<Long, GameTags>,
    selected: List<DatedCreditedTotal>,
    previous: List<DatedCreditedTotal>?,
): AnalyticsTagComparison {
    val owned = library.filter { it.source == GameSource.STEAM_OWNED }.map { it.appId }
    val shared = library.filter { it.source == GameSource.FAMILY_SHARED }.map { it.appId }.toSet()
    // Co-op, PvP and the like say how a game can be played, not how this player did.
    val tagsByGame = owned.mapNotNull { id ->
        tags[id]?.takeIf { it.source == source }?.let { id to it.matching.filterNot(GameTag::isParticipation) }
    }.toMap()
    val period = TaggedPlay.of(selected, owned, tagsByGame.keys)
    val withheld = AnalyticsTagComparison(
        source, owned.size, period.ownedMinutes, tagsByGame.size, period.knownMinutes,
        sharedMinutes = selected.minutesByGame().filterKeys(shared::contains).values.sum(),
    )
    if (tagsByGame.size * 2 < owned.size) return withheld.copy(gap = AnalyticsTagGap.FEW_GAMES_WITH_TAGS)
    period.gap()?.let { return withheld.copy(gap = it) }

    val before = previous?.let { TaggedPlay.of(it, owned, tagsByGame.keys) }?.takeIf { it.gap() == null }
    val gamesByTag = tagsByGame.entries.flatMap { (id, gameTags) -> gameTags.map { it to id } }
        .groupBy({ it.first.id }, { it })
    val supported = gamesByTag.values.filter { it.size >= MIN_TAG_GAMES }.map { tagged ->
        val games = tagged.map { it.second }
        val played = games.mapNotNull { id -> period.minutes[id]?.let { AnalyticsTagGame(id, it) } }
            .sortedWith(compareByDescending(AnalyticsTagGame::minutes).thenBy { it.appId })
        val playPercent = period.percentIn(games)
        AnalyticsTagShare(
            tag = tagged.first().first,
            games = games.size,
            libraryPercent = games.size * 100.0 / tagsByGame.size,
            minutes = played.sumOf { it.minutes },
            playPercent = playPercent,
            played = played,
            change = before?.let { playPercent - it.percentIn(games) },
        )
    }
    if (supported.isEmpty()) return withheld.copy(gap = AnalyticsTagGap.NO_COMMON_TAG)
    return withheld.copy(
        tags = supported.sortedWith(
            compareBy<AnalyticsTagShare> { it.drivenBy != null }
                .thenByDescending { abs(it.difference) }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.tag.label },
        ),
    )
}

/** One period's play in owned games. [minutes] holds only games whose tags are known. */
private class TaggedPlay(val minutes: Map<Long, Long>, val ownedMinutes: Long) {
    val knownMinutes: Long = minutes.values.sum()

    fun percentIn(games: List<Long>): Double = games.sumOf { minutes[it] ?: 0L } * 100.0 / knownMinutes

    fun gap(): AnalyticsTagGap? = when {
        minutes.size < MIN_TAG_GAMES -> AnalyticsTagGap.FEW_GAMES_PLAYED
        knownMinutes * 2 < ownedMinutes -> AnalyticsTagGap.LITTLE_TIME_WITH_TAGS
        else -> null
    }

    companion object {
        fun of(totals: List<DatedCreditedTotal>, owned: List<Long>, known: Set<Long>): TaggedPlay {
            val byGame = totals.minutesByGame().filterKeys(owned.toSet()::contains)
            return TaggedPlay(byGame.filterKeys(known::contains), byGame.values.sum())
        }
    }
}

private fun List<DatedCreditedTotal>.minutesByGame(): Map<Long, Long> =
    flatMap { it.minutesByGame.entries }.groupBy({ it.key }, { it.value })
        .mapValues { (_, minutes) -> minutes.sum() }.filterValues { it > 0 }
