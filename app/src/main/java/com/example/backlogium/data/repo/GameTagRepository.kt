package com.example.backlogium.data.repo

import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.data.local.entity.GameTagCache
import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.SystemTimeProvider
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagLookupStatus
import com.example.backlogium.domain.TagRenewal
import com.example.backlogium.domain.TagSource
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.work.TagEnrichmentScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional tags for library games (issue270-gametags-1). Only this class knows where they come
 * from: screens, filters and insights get [GameTags] from the source the player chose, never a mix.
 */
@Singleton
class GameTagRepository @Inject constructor(
    private val cache: GameTagCacheDao,
    private val settings: SettingsDataStore,
    private val scheduler: TagEnrichmentScheduler,
    private val time: TimeProvider = SystemTimeProvider(),
) {
    val source: Flow<TagSource> = settings.tagSourceFlow

    /**
     * The chosen source's tags by app id. A game that is missing has unknown tags. Turning tags off
     * or switching source deletes nothing, so this is also what hides the other tags at once.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val tags: Flow<Map<Long, GameTags>> = source.flatMapLatest { source ->
        savedTags[source]?.latest ?: flowOf(emptyMap())
    }

    private val savedTags = listOf(TagSource.STEAM, TagSource.JEV).associateWith(::SavedTags)

    @OptIn(ExperimentalCoroutinesApi::class)
    val status: Flow<TagLookupStatus> = source.flatMapLatest { source ->
        if (source == TagSource.OFF) return@flatMapLatest flowOf(TagLookupStatus())
        combine(
            scheduler.work, settings.tagLookupProblemFlow, cache.observeLastLookupAt(source.key),
            if (source == TagSource.JEV) cache.observeJevOnHold() else flowOf(false),
        ) { work, problem, lastLookupAt, isOnHold ->
            TagLookupStatus(source, work, problem, lastLookupAt, isOnHold)
        }
    }

    /**
     * Saves the choice before ending the running lookup, so its last answer is never shown. Requests
     * for new answers end first: the player confirmed their cost for the choice that ends here. So
     * does a hold, because choosing Jev has a confirmation of its own: the player agreed to pay for
     * [confirmedGames], and Jev is not asked about more than that.
     */
    suspend fun choose(source: TagSource, confirmedGames: Int = 0) = withContext(NonCancellable) {
        cache.dropRequests()
        if (source == TagSource.JEV) confirmCost(confirmedGames)
        settings.setTagSource(source)
        if (source == TagSource.OFF) scheduler.cancel() else scheduler.restart()
    }

    /** Follow-up to a Steam sync, which may have added games. */
    suspend fun lookUpAfterSync() {
        val needsPlayer = settings.tagLookupProblemFlow.first()?.needsPlayer == true
        if (source.first() != TagSource.OFF && !needsPlayer) scheduler.ensureEnqueued()
    }

    /** The player wants to go on after a refusal, with the same key or a new one. */
    suspend fun tryAgain() = withContext(NonCancellable) {
        settings.clearTagLookupState()
        scheduler.startNext(skipBreak = true)
    }

    /**
     * Looks up games that have just become due, even if a running lookup is already past them. A break
     * that TypeSafe asked for comes first: asking earlier would only be refused again.
     */
    suspend fun lookUpNext() = scheduler.startNext(skipBreak = false)

    /** The player has agreed to pay for this many games. They wait for another confirmation if more are due. */
    suspend fun confirmCost(games: Int) = cache.confirmDueForJev(games, time.nowMillis() - TAG_REFRESH_MILLIS)

    /** The source asked the running lookup for a break. */
    fun continueLookupAfter(waitMillis: Long) = scheduler.continueAfter(waitMillis)

    suspend fun recordLookup(source: TagSource, result: TagLookupResult) {
        if (result != TagLookupResult.STOPPED) {
            settings.setTagLookupProblem(source, result.takeIf { it != TagLookupResult.FINISHED })
        }
    }

    /**
     * One source's tags for all readers together. Every screen with games reads them, and Home does so
     * once per collection. Reading and decoding a large library's answers for each would be slow.
     *
     * The query runs from the first reader to the last. The next one starts over, so nobody gets what
     * an earlier reader left behind. `shareIn` would forget that only a moment later.
     */
    private inner class SavedTags(private val source: TagSource) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private var readers = 0
        private var shared = MutableStateFlow<Map<Long, GameTags>?>(null)
        private var query: Job? = null

        val latest: Flow<Map<Long, GameTags>> = flow {
            val tags = join()
            try {
                emitAll(tags.filterNotNull())
            } finally {
                leave()
            }
        }

        @Synchronized private fun join(): Flow<Map<Long, GameTags>?> {
            if (readers++ == 0) {
                val tags = MutableStateFlow<Map<Long, GameTags>?>(null)
                shared = tags
                query = scope.launch {
                    cache.observeAnswers(source.key).conflate().collect { rows ->
                        tags.value = rows.mapNotNull { row -> row.toDomain(source)?.let { row.appId to it } }.toMap()
                        // A lookup can save many answers per second. The library need not be rebuilt for each one.
                        delay(MIN_UPDATE_SPACING_MILLIS)
                    }
                }
            }
            return shared
        }

        @Synchronized private fun leave() {
            if (--readers == 0) query?.cancel()
        }
    }

    private companion object {
        const val MIN_UPDATE_SPACING_MILLIS = 500L
    }
}

/** An unreadable answer leaves the game's tags unknown. */
private fun GameTagCache.toDomain(source: TagSource): GameTags? {
    val answer = answerJson ?: return null
    val checkedAt = answeredAt ?: return null
    return when (source) {
        TagSource.STEAM -> SteamTagCodec.decodeOrNull(answer)?.let { ranked ->
            GameTags(source, SteamTagRules.reported(ranked), SteamTagRules.implied(ranked), checkedAt)
        }
        TagSource.JEV -> JevAnswerCodec.decodeOrNull(answer)?.let { judged ->
            val renewal = when {
                askAgainAt != null -> TagRenewal.WAITING
                declinedAt != null -> TagRenewal.NO_NEW_ANSWER
                else -> null
            }
            GameTags(source, JevTagRules.reported(judged), checkedAt = checkedAt, renewal = renewal)
        }
        TagSource.OFF -> null
    }
}

/** How Steam's answer is stored: every tag it gave, in its order. */
internal object SteamTagCodec {
    private val serializer = ListSerializer(SteamTag.serializer())

    fun encode(tags: List<SteamTag>): String = Json.encodeToString(serializer, tags)

    fun decodeOrNull(json: String): List<SteamTag>? = try {
        Json.decodeFromString(serializer, json)
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
