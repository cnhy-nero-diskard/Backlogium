package com.example.backlogium.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.example.backlogium.data.local.entity.GameTagCache
import kotlinx.coroutines.flow.Flow

@Dao
interface GameTagCacheDao {

    /** The source's saved answers. Games it was never asked about, or only refused, are absent. */
    @Query("SELECT * FROM game_tag_cache WHERE source = :source AND answeredAt IS NOT NULL")
    fun observeAnswers(source: String): Flow<List<GameTagCache>>

    @Query("SELECT * FROM game_tag_cache WHERE source = :source AND answeredAt IS NOT NULL ORDER BY appId")
    suspend fun answers(source: String): List<GameTagCache>

    @Query(
        "SELECT MAX(MAX(COALESCE(answeredAt, 0), COALESCE(declinedAt, 0))) FROM game_tag_cache " +
            "WHERE source = :source AND (answeredAt IS NOT NULL OR declinedAt IS NOT NULL)",
    )
    fun observeLastLookupAt(source: String): Flow<Long?>

    @Query("SELECT * FROM game_tag_cache WHERE source = :source AND appId = :appId")
    suspend fun find(source: String, appId: Long): GameTagCache?

    /**
     * Saves a new answer. It replaces the previous one and settles an earlier refusal, a request to
     * ask again and a hold. Nothing is written for a game that has left the library in the meantime.
     */
    @Query(
        "INSERT OR REPLACE INTO game_tag_cache (source, appId, answerJson, answeredAt, declinedAt, askAgainAt) " +
            "SELECT :source, appId, :answerJson, :answeredAt, NULL, NULL FROM games WHERE appId = :appId",
    )
    suspend fun saveAnswer(source: String, appId: Long, answerJson: String, answeredAt: Long)

    /** Records that the source gave no usable answer. An earlier answer stays in use. */
    @Query(
        "INSERT INTO game_tag_cache (source, appId, declinedAt) " +
            "SELECT :source, appId, :declinedAt FROM games WHERE appId = :appId " +
            "ON CONFLICT(source, appId) DO UPDATE SET " +
            "declinedAt = excluded.declinedAt, askAgainAt = NULL, isOnHold = 0",
    )
    suspend fun saveRefusal(source: String, appId: Long, declinedAt: Long)

    /** Saves a whole batch at once, so the library is refreshed once and not for every game. */
    @Transaction
    suspend fun saveBatch(source: String, answers: Map<Long, String>, refused: List<Long>, at: Long) {
        answers.forEach { (appId, answerJson) -> saveAnswer(source, appId, answerJson, at) }
        refused.forEach { saveRefusal(source, it, at) }
    }

    /**
     * Games to ask Steam about: first those without tags, then the oldest tags. An answer or refusal
     * from [outdatedAt] or earlier is due again, so a game that Steam always refuses is asked about
     * once per interval.
     */
    @Query(
        "SELECT games.appId FROM games " +
            "LEFT JOIN game_tag_cache AS tags ON tags.appId = games.appId AND tags.source = 'steam' " +
            "WHERE games.appId NOT IN (SELECT appId FROM hidden_games) " +
            "AND (tags.answeredAt IS NULL OR tags.answeredAt <= :outdatedAt) " +
            "AND (tags.declinedAt IS NULL OR tags.declinedAt <= :outdatedAt) " +
            "ORDER BY tags.answeredAt IS NOT NULL, tags.answeredAt, games.appId",
    )
    suspend fun dueForSteam(outdatedAt: Long): List<Long>

    /**
     * Games to ask Jev about: first those the player asked about again, then those without an
     * answer. A saved answer never expires, because a new one costs the player money.
     */
    @Query(
        "SELECT games.appId, games.name FROM $VISIBLE_GAMES_WITH_JEV AND $DUE_FOR_JEV " +
            "ORDER BY tags.askAgainAt IS NULL, tags.askAgainAt, games.appId",
    )
    suspend fun dueForJev(outdatedAt: Long): List<GameDueForJev>

    /** Counts what [dueForJev] would return, so the player confirms exactly the games it covers. */
    @Query(
        "SELECT COUNT(CASE WHEN $DUE_FOR_JEV THEN 1 END) AS due, COUNT(tags.answeredAt) AS answered, " +
            "COUNT(CASE WHEN tags.answeredAt IS NOT NULL AND tags.declinedAt IS NOT NULL THEN 1 END) AS unchanged " +
            "FROM $VISIBLE_GAMES_WITH_JEV",
    )
    fun observeJevCounts(outdatedAt: Long): Flow<JevGameCounts>

    /** The player wants a new answer for this game. Only a saved answer can be replaced by one. */
    @Query("$ASK_JEV_AGAIN AND appId = :appId")
    suspend fun askJevAgain(appId: Long, at: Long)

    /** The same for every visible game. */
    @Query("$ASK_JEV_AGAIN AND appId NOT IN (SELECT appId FROM hidden_games)")
    suspend fun askJevAgainAboutAll(at: Long)

    /** Puts every game that is due for Jev on hold until the player confirms what they cost. */
    @Query(
        "INSERT INTO game_tag_cache (source, appId, isOnHold) " +
            "SELECT 'jev', games.appId, 1 FROM $VISIBLE_GAMES_WITH_JEV AND $DUE_FOR_JEV " +
            "ON CONFLICT(source, appId) DO UPDATE SET isOnHold = 1",
    )
    suspend fun holdDueForJev(outdatedAt: Long)

    @Query("SELECT EXISTS (SELECT 1 FROM $VISIBLE_GAMES_WITH_JEV AND tags.isOnHold = 1)")
    fun observeJevOnHold(): Flow<Boolean>

    @Query("UPDATE game_tag_cache SET isOnHold = 0 WHERE isOnHold = 1")
    suspend fun endJevHold()

    /**
     * The player has confirmed what [games] due games cost, which ends a hold. If more are due by now,
     * for example because a restore has just added some, all of them wait for another confirmation.
     */
    @Transaction
    suspend fun confirmDueForJev(games: Int, outdatedAt: Long) {
        endJevHold()
        if (countDueForJev(outdatedAt) > games) holdDueForJev(outdatedAt)
    }

    @Query("SELECT COUNT(*) FROM $VISIBLE_GAMES_WITH_JEV AND $DUE_FOR_JEV")
    suspend fun countDueForJev(outdatedAt: Long): Int

    /** Forgets what the player asked for or still had to confirm. Answers and refusals stay. */
    @Query("UPDATE game_tag_cache SET askAgainAt = NULL, isOnHold = 0 WHERE askAgainAt IS NOT NULL OR isOnHold = 1")
    suspend fun dropRequests()

    @Query("DELETE FROM game_tag_cache WHERE source = :source")
    suspend fun deleteSource(source: String)

    @Query("DELETE FROM game_tag_cache")
    suspend fun deleteAll()
}

/** A game to ask Jev about. Jev is given the name, so it comes along. */
data class GameDueForJev(val appId: Long, val name: String)

data class JevGameCounts(val due: Int, val answered: Int, val unchanged: Int)

private const val VISIBLE_GAMES_WITH_JEV =
    "games LEFT JOIN game_tag_cache AS tags ON tags.appId = games.appId AND tags.source = 'jev' " +
        "WHERE games.appId NOT IN (SELECT appId FROM hidden_games)"

/** An earlier refusal says nothing about the new request. */
private const val ASK_JEV_AGAIN =
    "UPDATE game_tag_cache SET askAgainAt = :at, declinedAt = NULL WHERE source = 'jev' AND answeredAt IS NOT NULL"

private const val DUE_FOR_JEV =
    "(tags.askAgainAt IS NOT NULL OR (tags.answeredAt IS NULL " +
        "AND (tags.declinedAt IS NULL OR tags.declinedAt <= :outdatedAt)))"
