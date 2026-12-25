package com.example.backlogium.data.repo

import com.example.backlogium.data.backup.DatabaseTransactionScope
import com.example.backlogium.data.credentials.JevKeyStore
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.dao.GameDueForJev
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagSource
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** How a run ended. [waitMillis] is set when TypeSafe asked for a longer break than a run can take. */
data class JevLookupEnd(val result: TagLookupResult, val waitMillis: Long? = null)

/**
 * Asks Jev about library games that have no answer, and about those the player asked for again.
 * The player pays for every answer, so each one is saved as it arrives and is never asked for twice.
 */
class JevTagLookup @Inject constructor(
    private val cache: GameTagCacheDao,
    private val descriptions: GameDescriptionSource,
    private val jev: JevTagDataSource,
    private val keys: JevKeyStore,
    private val settings: SettingsDataStore,
    private val account: AccountDataWriteGuard,
    private val transaction: DatabaseTransactionScope,
    private val time: TimeProvider,
) {
    suspend fun run(onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }): JevLookupEnd {
        val steamId = unlessAccountChanged { account.capture() } ?: return JevLookupEnd(TagLookupResult.STOPPED)
        val run = Run(steamId, onProgress)
        val end = run.askAboutEveryDueGame()

        // TypeSafe does not say how it reports used-up credit. It could look like a rate limit that never ends.
        if (!run.isRateLimited || run.hasNewAnswer) {
            settings.clearJevRateLimitedRuns()
        } else if (settings.countJevRateLimitedRun() >= MAX_IN_A_ROW) {
            return JevLookupEnd(TagLookupResult.REFUSED)
        }
        return end
    }

    private inner class Run(
        private val steamId: String,
        private val onProgress: suspend (done: Int, total: Int) -> Unit,
    ) {
        var hasNewAnswer = false
            private set
        var isRateLimited = false
            private set

        /** Games that this run has settled or leaves to a later one, and all games it knows of. */
        private val handled = mutableSetOf<Long>()
        private var total = 0

        /** Refused games since the last answer. */
        private var refusedInARow = 0
        private var steamFailuresInARow = 0
        private var isAnyWaitingForSteam = false

        /** Goes on until no game is due, so it also covers games that a sync adds in the meantime. */
        suspend fun askAboutEveryDueGame(): JevLookupEnd {
            val outdatedAt = time.nowMillis() - TAG_REFRESH_MILLIS
            while (true) {
                if (keyIfAllowed() == null) return JevLookupEnd(TagLookupResult.STOPPED)
                val due = cache.dueForJev(outdatedAt).filter { it.appId !in handled }
                total = handled.size + due.size
                onProgress(handled.size, total)
                if (due.isEmpty()) return JevLookupEnd(
                    if (isAnyWaitingForSteam) TagLookupResult.STEAM_UNREACHABLE else TagLookupResult.FINISHED,
                )
                describeAndAsk(due.take(MAX_STORE_ITEMS_PER_REQUEST))?.let { return it }
            }
        }

        /** Null when the run can go on, here and below. */
        private suspend fun describeAndAsk(games: List<GameDueForJev>): JevLookupEnd? {
            delay(STEAM_REQUEST_SPACING_MILLIS)
            val described = descriptions.forMany(games.map { it.appId }) ?: return waitForSteam(games)
            steamFailuresInARow = 0
            ask(games.mapNotNull { game -> described[game.appId]?.let { DescribedGame(game, it) } })?.let { return it }

            for (game in games) {
                if (game.appId in described) continue
                delay(STEAM_REQUEST_SPACING_MILLIS)
                if (keyIfAllowed() == null) return JevLookupEnd(TagLookupResult.STOPPED)
                val page = descriptions.onStorePage(game.appId)
                if (page != StorePageDescription.Failed) steamFailuresInARow = 0
                val end = when (page) {
                    is StorePageDescription.Found -> ask(listOf(DescribedGame(game, page.text)))
                    StorePageDescription.Failed -> waitForSteam(listOf(game))
                    StorePageDescription.None -> {
                        // Jev would have to guess from the title, so it is not asked.
                        saveRefusal(game.appId)
                        handled += game.appId
                        null
                    }
                }
                if (end != null) return end
            }
            return null
        }

        private fun waitForSteam(games: List<GameDueForJev>): JevLookupEnd? {
            handled += games.map { it.appId }
            isAnyWaitingForSteam = true
            steamFailuresInARow++
            return JevLookupEnd(TagLookupResult.STEAM_UNREACHABLE).takeIf { steamFailuresInARow >= MAX_IN_A_ROW }
        }

        private suspend fun ask(games: List<DescribedGame>): JevLookupEnd? {
            val waiting = ArrayDeque(games)
            var failuresInARow = 0
            while (waiting.isNotEmpty()) {
                val key = keyIfAllowed() ?: return JevLookupEnd(TagLookupResult.STOPPED)
                // After a failure, a single request finds out whether TypeSafe answers again.
                val size = if (failuresInARow == 0) GAMES_AT_A_TIME else 1
                val round = List(minOf(size, waiting.size)) { waiting.removeFirst() }
                val replies = coroutineScope { round.map { async { askAndSave(key, it) } }.awaitAll() }
                round.zip(replies).forEach { (game, reply) ->
                    when (reply) {
                        is JevReply.Answered -> {
                            hasNewAnswer = true
                            handled += game.appId
                            refusedInARow = 0
                        }
                        JevReply.Unusable -> {
                            handled += game.appId
                            refusedInARow++
                        }
                        is JevReply.Unavailable -> waiting += game
                        JevReply.KeyRejected, JevReply.Refused -> Unit
                    }
                }
                onProgress(handled.size, total)

                val refusal = when {
                    JevReply.KeyRejected in replies -> TagLookupResult.KEY_REJECTED
                    JevReply.Refused in replies || refusedInARow >= MAX_IN_A_ROW -> TagLookupResult.REFUSED
                    else -> null
                }
                if (refusal != null) {
                    // The player may have replaced this key in the meantime. A new run is on its way then.
                    val isCurrent = keys.readJevKey() == key
                    return JevLookupEnd(if (isCurrent) refusal else TagLookupResult.STOPPED)
                }
                val unavailable = replies.filterIsInstance<JevReply.Unavailable>()
                if (unavailable.isEmpty()) {
                    failuresInARow = 0
                    continue
                }
                failuresInARow++
                val requested = unavailable.mapNotNull { it.retryAfterMillis }.maxOrNull()
                val isTooLong = requested != null && requested > LONGEST_PAUSE_MILLIS
                if (isTooLong || failuresInARow == MAX_IN_A_ROW) {
                    isRateLimited = unavailable.any { it.isRateLimit }
                    return JevLookupEnd(TagLookupResult.TYPESAFE_UNREACHABLE, requested.takeIf { isTooLong })
                }
                delay(requested ?: (FIRST_PAUSE_MILLIS shl (failuresInARow - 1)))
            }
            return null
        }

        private suspend fun askAndSave(key: String, game: DescribedGame): JevReply {
            val reply = jev.ask(key, game.name, game.description)
            when (reply) {
                is JevReply.Answered -> saveIfConnected {
                    cache.saveAnswer(TagSource.JEV.key, game.appId, JevAnswerCodec.encode(reply.answer), time.nowMillis())
                }
                JevReply.Unusable -> saveRefusal(game.appId)
                is JevReply.Unavailable, JevReply.KeyRejected, JevReply.Refused -> Unit
            }
            return reply
        }

        /**
         * Leaves the game alone for [TAG_REFRESH_MILLIS]. That includes the games whose refusals end the
         * run. Otherwise the next run would start with them and could never get past them.
         */
        private suspend fun saveRefusal(appId: Long) = saveIfConnected {
            cache.saveRefusal(TagSource.JEV.key, appId, time.nowMillis())
        }

        /** Checks and writes at once, so nothing late can outlive a disconnect or an account change. */
        private suspend fun saveIfConnected(save: suspend () -> Unit) = transaction.run {
            if (keys.readJevKey() != null && isSameAccount()) save()
        }

        /** Null once the player has ended the lookup or has to act before it can go on. */
        private suspend fun keyIfAllowed(): String? {
            val isAllowed = settings.tagSourceFlow.first() == TagSource.JEV &&
                settings.tagLookupProblemFlow.first()?.needsPlayer != true &&
                !cache.observeJevOnHold().first() && isSameAccount()
            return if (isAllowed) keys.readJevKey() else null
        }

        private suspend fun isSameAccount() = unlessAccountChanged { account.check(steamId) } != null
    }

    private class DescribedGame(game: GameDueForJev, val description: String) {
        val appId = game.appId
        val name = game.name
    }

    private suspend fun <T : Any> unlessAccountChanged(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IllegalStateException) {
        null
    }

    private companion object {
        const val GAMES_AT_A_TIME = 4

        /** After this many failures, refusals or rate-limited runs in a row, going on is pointless. */
        const val MAX_IN_A_ROW = 5
        const val FIRST_PAUSE_MILLIS = 2_000L
        const val LONGEST_PAUSE_MILLIS = 60_000L
    }
}
