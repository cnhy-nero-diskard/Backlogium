package com.example.backlogium.data.repo

import com.example.backlogium.data.hltb.HltbCandidate
import com.example.backlogium.data.hltb.HltbCandidateSource
import com.example.backlogium.data.hltb.HltbDataSource
import com.example.backlogium.data.hltb.HltbDirectLookupResult
import com.example.backlogium.data.hltb.HltbFailureClass
import com.example.backlogium.data.hltb.HltbGameLink
import com.example.backlogium.data.hltb.HltbMatcher
import com.example.backlogium.data.hltb.HltbQueryGenerator
import com.example.backlogium.data.hltb.classifyHltbFailure
import com.example.backlogium.data.local.dao.HiddenGameDao
import com.example.backlogium.data.local.dao.HltbDataDao
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbDataOrigin
import com.example.backlogium.data.local.entity.HltbMatchStatus
import com.example.backlogium.domain.TimeProvider
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A game awaiting manual match selection, with its retained candidates already deserialized.
 * [HltbCandidate] crosses the boundary as-is: it is a plain serializable class in `data.hltb`,
 * not a Room entity, and is exactly the shape the review surface needs.
 */
data class HltbReviewGame(
    val appId: Long,
    val candidates: List<HltbCandidate>,
    val matchStatus: HltbMatchState = if (candidates.isEmpty()) HltbMatchState.UNMATCHED else HltbMatchState.NEEDS_REVIEW,
    val revision: HltbMatchRevision,
)

/** Opaque snapshot token for a match row shown to a user before confirming a resolution. */
data class HltbMatchRevision(
    val fetchedAt: Long,
    val matchStatus: HltbMatchState,
    internal val candidatesJson: String?,
)

/** Result of a user-triggered broader HLTB search (user-triggered rescue). */
sealed interface BroaderResult {
    data class Success(val candidates: List<HltbCandidate>) : BroaderResult
    data object Exhausted : BroaderResult
    data class Failed(val failureClass: HltbFailureClass) : BroaderResult
    data object NotEligible : BroaderResult
}

/** Result of a manual HLTB link preview (non-persisting). */
sealed interface ManualLinkPreviewResult {
    data class Preview(val candidate: HltbCandidate) : ManualLinkPreviewResult
    data class Invalid(val reason: String) : ManualLinkPreviewResult
    data object NotFound : ManualLinkPreviewResult
    data class Failed(val failureClass: HltbFailureClass) : ManualLinkPreviewResult
}

/**
 * Owns HowLongToBeat lookups, name-match classification, and the local cache. All consumers
 * (goal tagging, batch refresh, review) go through here; none touch [HltbDataSource] directly.
 *
 * A lookup failure never overwrites or clears the affected game's cached row — failures are
 * surfaced by returning null so last-good data survives.
 *
 * Hidden games consume no remote work (add-hidden-games): [queryResult] is the single funnel
 * every live lookup passes through, so the individual and batch paths are both covered by one
 * check; [refreshSelection] removes them from the target set so progress totals describe the
 * visible work; [fetchForGame] returns the cached row without touching the dataset or network;
 * and [searchBroaderCandidates] reports [BroaderResult.NotEligible] without issuing requests.
 * Their cached rows are left exactly as they are — hiding destroys nothing — they simply stop
 * being refreshed. Unhiding restores normal treatment with no bookkeeping.
 */
@Singleton
class HltbRepository @Inject constructor(
    private val dataSource: HltbDataSource,
    private val hltbDataDao: HltbDataDao,
    private val datasetLookup: HltbDatasetLookup,
    private val hiddenGameDao: HiddenGameDao,
    private val json: Json,
    private val time: TimeProvider,
) {
    private val lookupLocks = ConcurrentHashMap<Long, Mutex>()

    /** Games flagged for manual match review, with their candidates; hidden games excluded. */
    val reviewQueue: Flow<List<HltbReviewGame>> = combine(
        hltbDataDao.observeNeedsReview(),
        hiddenGameDao.observeAll(),
    ) { rows, hiddenRows ->
        val hidden = hiddenRows.mapTo(mutableSetOf()) { it.appId }
        rows.filterNot { it.appId in hidden }
            .map { HltbReviewGame(it.appId, candidatesOf(it), it.matchStatus.toDomain(), it.toMatchRevision()) }
    }

    /** How many games await manual review — the Library's review badge (still review-only). */
    val reviewCount: Flow<Int> = reviewQueue.map { it.size }

    /** Match-center actionable set: both NEEDS_REVIEW and UNMATCHED, for rescue; hidden excluded. */
    val matchCenterQueue: Flow<List<HltbReviewGame>> = combine(
        hltbDataDao.observeMatchCenter(),
        hiddenGameDao.observeAll(),
    ) { rows, hiddenRows ->
        val hidden = hiddenRows.mapTo(mutableSetOf()) { it.appId }
        rows.filterNot { it.appId in hidden }.map { row ->
            HltbReviewGame(row.appId, candidatesOf(row), row.matchStatus.toDomain(), row.toMatchRevision())
        }
    }

    /** Cache-over-dataset rows from one SQLite query and one transaction snapshot. */
    val allData: Flow<List<HltbData>> = hltbDataDao.observeAllWithDataset()

    suspend fun getForGame(appId: Long): HltbData? = hltbDataDao.getByAppId(appId)

    /**
     * Cache first, then the applied dataset, and only then the live source. A dataset hit is
     * materialized in the cache without contacting HowLongToBeat. Returns null only on lookup
     * failure.
     *
     * A hidden game costs no work: the cached row is returned as-is without consulting the
     * dataset (which would write) or the network, so hiding never creates a row and unhiding
     * restores the normal cache → dataset → network order (add-hidden-games).
     */
    suspend fun fetchForGame(appId: Long, name: String): HltbData? = withGameLookupLock(appId) {
        if (hiddenGameDao.isHidden(appId)) return@withGameLookupLock hltbDataDao.getByAppId(appId)
        hltbDataDao.getByAppId(appId)?.let { return@withGameLookupLock it }
        datasetLookup.find(appId)?.let { datasetRow ->
            hltbDataDao.upsert(datasetRow)
            return@withGameLookupLock datasetRow
        }
        query(appId, name)
    }

    /**
     * Detail's explicit missing-time action: use a stored or dataset answer first, while allowing
     * a resolved mapping with no lengths to retry the live source. A stored review/no-match result
     * is returned as-is so navigation reflects the latest persisted actionable state.
     */
    suspend fun lookupForGame(appId: Long, name: String): HltbData? = withGameLookupLock(appId) {
        if (hiddenGameDao.isHidden(appId)) return@withGameLookupLock hltbDataDao.getByAppId(appId)

        val cached = hltbDataDao.getByAppId(appId)
        when {
            cached?.matchStatus == HltbMatchStatus.NEEDS_REVIEW ||
                cached?.matchStatus == HltbMatchStatus.UNMATCHED -> cached
            cached.hasCompletionLengths() -> cached
            cached?.origin == HltbDataOrigin.MANUAL -> refreshManualMatch(cached)
            cached != null -> query(appId, name)
            else -> {
                val datasetRow = datasetLookup.find(appId)
                if (datasetRow != null) {
                    hltbDataDao.upsert(datasetRow)
                    if (datasetRow.hasCompletionLengths()) datasetRow else query(appId, name)
                } else {
                    query(appId, name)
                }
            }
        }
    }

    /** Force a network lookup regardless of cache; never clears cache on failure. */
    suspend fun refresh(appId: Long, name: String): HltbData? = withGameLookupLock(appId) {
        query(appId, name)
    }

    /** Search and score candidates for a fresh pick without changing any stored HLTB row. */
    suspend fun searchCandidates(name: String): List<HltbCandidate> =
        HltbMatcher.scored(name, dataSource.search(name))

    /**
     * User-triggered broader search: only for an existing UNMATCHED game.
     * Runs variants sequentially with the fixed inter-request delay, reuses the HLTB
     * data-source session, merges and scores against the original title, and persists
     * successful results as NEEDS_REVIEW without changing the original fetch timestamp.
     * The persist step re-checks eligibility atomically at commit time, so a row resolved
     * or rewritten while the requests were in flight is left untouched and the stale
     * result is discarded as [BroaderResult.NotEligible]. On exhausted search or failure
     * the UNMATCHED row is preserved.
     *
     * A hidden game is [BroaderResult.NotEligible] without issuing any request: rescue is
     * only reachable from the match-center queue, which already excludes hidden games, so a
     * direct call must not bypass that exclusion (add-hidden-games). Unhiding restores
     * eligibility with no bookkeeping.
     */
    suspend fun searchBroaderCandidates(appId: Long, originalName: String): BroaderResult {
        if (hiddenGameDao.isHidden(appId)) return BroaderResult.NotEligible
        val existing = hltbDataDao.getByAppId(appId) ?: return BroaderResult.NotEligible
        if (existing.matchStatus != HltbMatchStatus.UNMATCHED) return BroaderResult.NotEligible

        val variants = HltbQueryGenerator.variants(originalName)
        if (variants.isEmpty()) return BroaderResult.Exhausted

        val collected = mutableListOf<HltbCandidate>()
        var lastFailure: HltbFailureClass? = null

        variants.forEachIndexed { index, query ->
            if (index > 0) delay(INTER_REQUEST_DELAY_MS)
            try {
                val raw = dataSource.search(query)
                if (raw.isNotEmpty()) {
                    // Score against original title, mark as BROADER_SEARCH
                    val scored = HltbMatcher.scoredBroader(originalName, raw)
                    collected += scored
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                lastFailure = classifyHltbFailure(failure)
                // continue to next variant; failure doesn't abort entire rescue unless no candidates found
            }
        }

        if (collected.isNotEmpty()) {
            val deduped = HltbMatcher.deduplicateBroader(collected)
            val scoredFinal = deduped.sortedByDescending { it.confidence }
            // Commit-time eligibility re-check, atomic with the write: a manual resolution or a
            // refresh/dataset write can land while the broader requests are in flight, and this
            // call's stale snapshot must never overwrite that newer state (e.g. demote a RESOLVED
            // row back to NEEDS_REVIEW). The conditional update touches only matchStatus and
            // candidatesJson, so fetchedAt and origin are preserved; 0 updated rows means the row
            // is no longer UNMATCHED and the stale result is discarded.
            val updated = hltbDataDao.markNeedsReviewWithBroaderCandidates(
                appId = appId,
                candidatesJson = json.encodeToString(CANDIDATE_LIST_SERIALIZER, scoredFinal),
            )
            if (updated == 0) return BroaderResult.NotEligible
            return BroaderResult.Success(scoredFinal)
        }

        // No candidates found: exhausted only when every broader query completed
        // successfully without candidates; any failure means the search did not
        // actually cover every variant, so it surfaces as Failed instead.
        val failure = lastFailure
        return if (failure == null) {
            BroaderResult.Exhausted
        } else {
            BroaderResult.Failed(failure)
        }
    }

    /**
     * Non-persisting manual-link preview: validates locally, performs direct-id lookup
     * through the data-source seam, and returns a MANUAL_LINK candidate for preview.
     */
    suspend fun previewLinkedCandidate(rawUrl: String): ManualLinkPreviewResult {
        val parsed = HltbGameLink.parse(rawUrl)
        if (parsed is HltbGameLink.ParseResult.Invalid) {
            return ManualLinkPreviewResult.Invalid(parsed.reason)
        }
        val valid = parsed as HltbGameLink.ParseResult.Valid
        return when (val result = dataSource.lookupById(valid.hltbId)) {
            is HltbDirectLookupResult.Success -> ManualLinkPreviewResult.Preview(
                result.candidate.copy(source = HltbCandidateSource.MANUAL_LINK),
            )
            is HltbDirectLookupResult.NotFound -> ManualLinkPreviewResult.NotFound
            is HltbDirectLookupResult.Failure -> ManualLinkPreviewResult.Failed(result.failureClass)
        }
    }

    /**
     * Resolve the exact actionable row version the user reviewed. A replaced candidate payload or
     * other newer match-center state makes this stale and returns false without writing anything.
     */
    suspend fun resolveMatch(
        appId: Long,
        chosen: HltbCandidate,
        expectedRevision: HltbMatchRevision,
    ): Boolean {
        val expectedStatus = when (expectedRevision.matchStatus) {
            HltbMatchState.NEEDS_REVIEW -> HltbMatchStatus.NEEDS_REVIEW
            HltbMatchState.UNMATCHED -> HltbMatchStatus.UNMATCHED
            HltbMatchState.NOT_COVERED, HltbMatchState.RESOLVED -> return false
        }
        return hltbDataDao.resolveMatchIfUnchanged(
            appId = appId,
            expectedMatchStatus = expectedStatus,
            expectedFetchedAt = expectedRevision.fetchedAt,
            expectedCandidatesJson = expectedRevision.candidatesJson,
            hltbId = chosen.hltbId,
            mainStoryMinutes = chosen.mainStoryMinutes,
            mainExtraMinutes = chosen.mainExtraMinutes,
            completionistMinutes = chosen.completionistMinutes,
            allStylesMinutes = chosen.allStylesMinutes,
        ) > 0
    }

    /** Explicit replacement path; serialize with refresh so this newer choice is written last. */
    suspend fun replaceMatch(appId: Long, chosen: HltbCandidate) = withGameLookupLock(appId) {
        val existing = hltbDataDao.getByAppId(appId)
        hltbDataDao.upsert(
            HltbData(
                appId = appId,
                hltbId = chosen.hltbId,
                mainStoryMinutes = chosen.mainStoryMinutes,
                mainExtraMinutes = chosen.mainExtraMinutes,
                completionistMinutes = chosen.completionistMinutes,
                allStylesMinutes = chosen.allStylesMinutes,
                fetchedAt = existing?.fetchedAt ?: time.nowMillis(),
                matchStatus = HltbMatchStatus.RESOLVED,
                candidatesJson = null,
                origin = HltbDataOrigin.MANUAL,
            ),
        )
    }

    /** Deserialize the retained review candidates for a flagged game. */
    private fun candidatesOf(data: HltbData): List<HltbCandidate> =
        data.candidatesJson?.let {
            runCatching { json.decodeFromString(CANDIDATE_LIST_SERIALIZER, it) }.getOrNull()
        } ?: emptyList()

    private fun HltbData.toMatchRevision() = HltbMatchRevision(
        fetchedAt = fetchedAt,
        matchStatus = matchStatus.toDomain(),
        candidatesJson = candidatesJson,
    )

    /**
     * Look up every game in an explicit [games] selection (appId → name), unconditionally — an
     * explicit selection expresses intent, so there is no age or dataset-coverage threshold that
     * could exempt a game from it. Requests are spaced by a fixed delay and reuse a single
     * resolved endpoint/token (held in the data source for the run).
     *
     * [onProgress] is invoked after each query with the running count, the game just processed,
     * and its outcome. A failed outcome carries its structured failure class rather than null.
     * The explicit outcome distinguishes a stored match, a genuine no-match, and a failed lookup;
     * no consumer above `data/` has to learn about `HltbMatchStatus`.
     *
     * Note it is only called from inside the loop: an empty selection reports nothing at all, so
     * a caller rendering progress must not read "no emissions yet" as a stalled run.
     *
     * Hidden games are excluded from [games] before anything else (add-hidden-games).
     */
    suspend fun refreshSelection(
        games: List<Pair<Long, String>>,
        onProgress: suspend (done: Int, total: Int, name: String, outcome: HltbRefreshOutcome) -> Unit =
            { _, _, _, _ -> },
    ): HltbBatchResult {
        // Hidden games are removed from the target set, not merely skipped inside the loop, so the
        // progress totals a caller renders describe the work actually being done.
        val hidden = hiddenGameDao.hiddenAppIds().toSet()
        val visible = if (hidden.isEmpty()) games else games.filterNot { it.first in hidden }
        var refreshed = 0
        var noMatch = 0
        var failed = 0
        val failureClasses = mutableSetOf<HltbFailureClass>()
        visible.forEachIndexed { index, (appId, name) ->
            if (index > 0) delay(INTER_REQUEST_DELAY_MS)
            val outcome = withGameLookupLock(appId) {
                queryResult(appId, name).outcome
            }
            when (outcome) {
                is HltbRefreshOutcome.Refreshed -> refreshed++
                HltbRefreshOutcome.NoMatch -> noMatch++
                is HltbRefreshOutcome.Failed -> {
                    failed++
                    failureClasses += outcome.failureClass
                }
            }
            onProgress(index + 1, visible.size, name, outcome)
        }
        return HltbBatchResult(
            attempted = visible.size,
            refreshed = refreshed,
            noMatch = noMatch,
            failed = failed,
            failureClasses = failureClasses,
        )
    }

    private suspend fun query(appId: Long, name: String): HltbData? {
        return queryResult(appId, name).row
    }

    /** Refresh lengths for the user's chosen HLTB id without re-running name matching. */
    private suspend fun refreshManualMatch(cached: HltbData): HltbData {
        val hltbId = cached.hltbId ?: return cached
        val candidate = try {
            when (val result = dataSource.lookupById(hltbId)) {
                is HltbDirectLookupResult.Success -> result.candidate
                HltbDirectLookupResult.NotFound -> return cached
                is HltbDirectLookupResult.Failure -> return cached
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            return cached
        }
        if (candidate.hltbId != hltbId ||
            (candidate.mainStoryMinutes == null && candidate.mainExtraMinutes == null &&
                candidate.completionistMinutes == null && candidate.allStylesMinutes == null)
        ) return cached

        val refreshed = cached.copy(
            mainStoryMinutes = candidate.mainStoryMinutes,
            mainExtraMinutes = candidate.mainExtraMinutes,
            completionistMinutes = candidate.completionistMinutes,
            allStylesMinutes = candidate.allStylesMinutes,
            fetchedAt = time.nowMillis(),
        )
        hltbDataDao.upsert(refreshed)
        return refreshed
    }

    private suspend fun <T> withGameLookupLock(appId: Long, block: suspend () -> T): T {
        val lock = lookupLocks.computeIfAbsent(appId) { Mutex() }
        return lock.withLock { block() }
    }

    private data class QueryResult(
        val row: HltbData?,
        val outcome: HltbRefreshOutcome,
    )

    private suspend fun queryResult(appId: Long, name: String): QueryResult {
        // A hidden game costs no requests. Reported as a no-match rather than a failure: nothing
        // went wrong, and a failure outcome would make a batch look like it hit a transport error.
        if (hiddenGameDao.isHidden(appId)) {
            return QueryResult(row = hltbDataDao.getByAppId(appId), outcome = HltbRefreshOutcome.NoMatch)
        }
        val candidates = try {
            dataSource.search(name)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            return QueryResult(
                row = null,
                outcome = HltbRefreshOutcome.Failed(classifyHltbFailure(failure)),
            )
        }

        val now = time.nowMillis()
        val row = when (val result = HltbMatcher.classify(name, candidates)) {
            is HltbMatcher.Classification.Resolved -> HltbData(
                appId = appId,
                hltbId = result.chosen.hltbId,
                mainStoryMinutes = result.chosen.mainStoryMinutes,
                mainExtraMinutes = result.chosen.mainExtraMinutes,
                completionistMinutes = result.chosen.completionistMinutes,
                allStylesMinutes = result.chosen.allStylesMinutes,
                fetchedAt = now,
                matchStatus = HltbMatchStatus.RESOLVED,
                candidatesJson = null,
                origin = HltbDataOrigin.AUTOMATIC,
            )

            is HltbMatcher.Classification.NeedsReview -> HltbData(
                appId = appId,
                fetchedAt = now,
                matchStatus = HltbMatchStatus.NEEDS_REVIEW,
                candidatesJson = json.encodeToString(CANDIDATE_LIST_SERIALIZER, result.candidates),
                origin = HltbDataOrigin.AUTOMATIC,
            )

            HltbMatcher.Classification.Unmatched -> HltbData(
                appId = appId,
                fetchedAt = now,
                matchStatus = HltbMatchStatus.UNMATCHED,
                candidatesJson = null,
                origin = HltbDataOrigin.AUTOMATIC,
            )
        }
        hltbDataDao.upsert(row)
        return QueryResult(
            row = row,
            outcome = when (row.matchStatus) {
                HltbMatchStatus.UNMATCHED -> HltbRefreshOutcome.NoMatch
                HltbMatchStatus.RESOLVED -> HltbRefreshOutcome.Refreshed(HltbMatchState.RESOLVED)
                HltbMatchStatus.NEEDS_REVIEW ->
                    HltbRefreshOutcome.Refreshed(HltbMatchState.NEEDS_REVIEW)
            },
        )
    }

    companion object {
        /** Fixed inter-request delay across a selection; conservative to avoid rate limiting. */
        const val INTER_REQUEST_DELAY_MS = 1_500L

        private val CANDIDATE_LIST_SERIALIZER = ListSerializer(HltbCandidate.serializer())
    }
}

private fun HltbData?.hasCompletionLengths(): Boolean = this?.let {
    it.mainStoryMinutes != null || it.mainExtraMinutes != null ||
        it.completionistMinutes != null || it.allStylesMinutes != null
} == true
