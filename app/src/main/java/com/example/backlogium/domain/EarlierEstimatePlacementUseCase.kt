package com.example.backlogium.domain

import com.example.backlogium.data.backup.DatabaseTransactionScope
import com.example.backlogium.data.backup.PassThroughTransactionScope
import com.example.backlogium.data.local.dao.PlaytimeRecoveryDao
import com.example.backlogium.data.local.dao.SessionDao
import com.example.backlogium.data.local.entity.PlaytimeRecoveryJournal
import com.example.backlogium.data.local.entity.RecoveryEvidenceQuality
import com.example.backlogium.data.local.entity.RecoveryJournalStatus
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.data.local.entity.TimedContributionPlacement
import com.example.backlogium.data.local.entity.UnknownTimeAllocation
import com.example.backlogium.data.local.recovery.PlaytimeRecoveryIdentity
import com.example.backlogium.data.repo.PlaytimeRecoveryCommitMapper
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

/**
 * Applies the reporting-step rule to unknown-time minutes that were stored before the rule existed
 * or came from a restored backup.
 *
 * Placed minutes become their own session. Existing rows keep their boundaries because a backup
 * identifies a session by them: changing one would let an older backup add the old copy again.
 * Minutes and dates don't move, so there is nothing to recompute. The stored rows alone decide what
 * is left, so repeated runs change nothing.
 */
@Singleton
class EarlierEstimatePlacementUseCase @Inject constructor(
    private val recoveryDao: PlaytimeRecoveryDao,
    private val sessionDao: SessionDao,
    private val time: TimeProvider,
    private val transaction: DatabaseTransactionScope = PassThroughTransactionScope,
) {
    /**
     * Place every qualifying estimate of [account], one transaction per increase. The caller holds
     * the shared sync/account barrier.
     *
     * @return how many increases changed.
     */
    suspend fun placeWhileLocked(account: String): Int =
        recoveryDao.shortWindowEstimates(account, PlaytimeAttributionPlanner.SHORT_GAP_MILLIS)
            .count { candidate ->
                try {
                    transaction.run { place(account, candidate.contributionId) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Its transaction rolled back, so the estimate is intact. A stored graph this
                    // optional pass can't convert must not stop every later sync.
                    false
                }
            }

    private suspend fun place(account: String, contributionId: String): Boolean {
        if (recoveryDao.activeAccount() != account) return false
        val contribution = recoveryDao.contribution(contributionId) ?: return false
        val previous = contribution.windowStartAt ?: return false
        val zone = contribution.zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: return false
        val date = Instant.ofEpochMilli(contribution.windowEndAt).atZone(zone).toLocalDate().toString()

        val estimates = recoveryDao.activeAllocations(contributionId)
        if (estimates.isEmpty() || estimates.any { it.protected || it.pendingDate || it.date != date }) return false
        val estimatedMinutes = estimates.sumOf { it.minutes }
        val recipe = recoveryDao.recipe(contributionId)
        if (recipe != null && (recipe.pending || recipe.materializedMinutes != estimatedMinutes)) return false
        if (recoveryDao.wasEverPending(contributionId)) return false

        val gameShares = recoveryDao.activeTimedPlacementsForGame(account, contribution.appId)
        val shares = gameShares.filter { it.contributionId == contributionId }
        val sessions = sessionDao.sessionsForGame(contribution.appId)
        val sessionsById = sessions.associateBy { it.id }
        val step = PlaytimeAttributionPlanner.placeReportingStep(
            previous = previous,
            observedAt = contribution.windowEndAt,
            zone = zone,
            increaseMinutes = contribution.authorizedMinutes,
            leftoverMinutes = Math.toIntExact(estimatedMinutes),
            evidenceStartAt = shares
                .filter { it.evidenceQuality != RecoveryEvidenceQuality.ESTIMATE }
                .mapNotNull { share -> fundedSpan(share, share.sessionId?.let(sessionsById::get))?.startAt }
                .minOrNull(),
            // Stored estimates don't keep a targeted check's known end of play.
            knownEndAt = null,
            recordedPlay = sessions.map { it.recordedSpan() } + detachedSpans(gameShares, sessionsById),
        ) ?: return false

        val now = time.nowMillis()
        val revision = Math.addExact(contribution.revision, 1L)
        val template = estimates.first()
        val hidden = estimates.any { it.hiddenAtCredit }
        val goal = estimates.any { it.goalAtCredit }
        val sessionId = sessionDao.insert(
            Session(
                appId = contribution.appId,
                startAt = step.startAt,
                endAt = step.endAt,
                minutes = step.minutes,
                open = false,
            ),
        )
        val identity = PlaytimeRecoveryCommitMapper.structuredEvidenceIdentity(
            PlaytimeAttributionPlanner.REPORTING_STEP_EVIDENCE_ID, step.startAt, step.endAt,
        )
        fun timedId(evidenceIdentity: String?, creditedDate: String, hostId: Long?) =
            PlaytimeRecoveryIdentity.timedPlacementId(
                contributionId, revision, evidenceIdentity, creditedDate, hostId,
            )
        val stepShare = TimedContributionPlacement(
            placementId = timedId(identity, date, sessionId),
            contributionId = contributionId,
            account = account,
            appId = contribution.appId,
            revision = revision,
            sessionId = sessionId,
            minutes = step.minutes.toLong(),
            creditedDate = date,
            zone = zone.toString(),
            evidenceIdentity = identity,
            evidenceQuality = RecoveryEvidenceQuality.ESTIMATE,
            hiddenAtCredit = hidden,
            goalAtCredit = goal,
            createdAt = now,
        )
        val keptShares = shares.map {
            it.copy(
                placementId = timedId(it.evidenceIdentity, it.creditedDate, it.sessionId),
                revision = revision,
                createdAt = now,
            )
        }
        val leftover = (estimatedMinutes - step.minutes).takeIf { it > 0 }?.let { minutes ->
            template.copy(
                placementId = PlaytimeRecoveryIdentity.allocationPlacementId(contributionId, revision, date),
                revision = revision,
                minutes = minutes,
                hiddenAtCredit = hidden,
                goalAtCredit = goal,
                createdAt = now,
            )
        }

        recoveryDao.supersedeTimedPlacementsUpTo(contributionId, revision)
        recoveryDao.supersedeAllocationsUpTo(contributionId, revision)
        recoveryDao.deleteRecipe(contributionId)
        recoveryDao.insertTimedPlacements(keptShares + stepShare)
        recoveryDao.insertAllocations(listOfNotNull<UnknownTimeAllocation>(leftover))
        recoveryDao.advanceRevision(contributionId, revision)
        recoveryDao.upsertJournal(
            PlaytimeRecoveryJournal(
                operationId = PlaytimeRecoveryIdentity.journalOperationId(
                    contributionId, contribution.revision, PlaytimeAttributionPlanner.REPORTING_STEP_EVIDENCE_ID,
                ),
                contributionId = contributionId,
                account = account,
                appId = contribution.appId,
                priorRevision = contribution.revision,
                currentRevision = revision,
                affectedDatesCsv = date,
                replacedPlacementIdsCsv = estimates.map { it.placementId }.sorted().joinToString(","),
                replacedRecipeJson = null,
                // No minute or date moved, so no derived value is owed.
                derivedStatus = RecoveryJournalStatus.FINALIZED,
                payloadJson = null,
                createdAt = now,
                updatedAt = now,
            ),
        )
        check(recoveryDao.validateGraph(contributionId)) {
            "placing an earlier estimate broke conservation for $contributionId"
        }
        return true
    }
}
