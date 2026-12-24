package com.example.backlogium.domain

/** An unknown fact can come from a row written before cloud contributions were recorded. */
enum class ContributionState { UNKNOWN, NONE, FULL, PARTIAL }

data class SessionCloudContribution(
    val recoveredSharedPlay: ContributionState = ContributionState.UNKNOWN,
    val timingInformedSteamPlay: ContributionState = ContributionState.UNKNOWN,
)

/** Evidence for minutes already credited. Timing amounts are subsets of the Steam quantity. */
data class PlaytimeProvenance(
    val steamMinutes: Long = 0,
    val localTimedMinutes: Long = 0,
    val cloudTimedMinutes: Long = 0,
    val cloudAdjustedMinutes: Long = 0,
    /** Credited minutes with no known session times. */
    val estimatedMinutes: Long = 0,
    val hasSharedCloudPlay: Boolean = false,
    val hasPartialCloudTiming: Boolean = false,
    val hasUnknownSource: Boolean = false,
) {
    operator fun plus(other: PlaytimeProvenance) = PlaytimeProvenance(
        steamMinutes = steamMinutes + other.steamMinutes,
        localTimedMinutes = localTimedMinutes + other.localTimedMinutes,
        cloudTimedMinutes = cloudTimedMinutes + other.cloudTimedMinutes,
        cloudAdjustedMinutes = cloudAdjustedMinutes + other.cloudAdjustedMinutes,
        estimatedMinutes = estimatedMinutes + other.estimatedMinutes,
        hasSharedCloudPlay = hasSharedCloudPlay || other.hasSharedCloudPlay,
        hasPartialCloudTiming = hasPartialCloudTiming || other.hasPartialCloudTiming,
        hasUnknownSource = hasUnknownSource || other.hasUnknownSource,
    )

    companion object {
        fun legacy(minutes: Long, contribution: SessionCloudContribution = SessionCloudContribution()): PlaytimeProvenance {
            if (minutes <= 0) return PlaytimeProvenance()
            val shared = contribution.recoveredSharedPlay
            val timing = contribution.timingInformedSteamPlay
            val knownShared = shared == ContributionState.FULL || shared == ContributionState.PARTIAL
            val fullyTimedSteam = timing == ContributionState.FULL && !knownShared
            return PlaytimeProvenance(
                steamMinutes = if (fullyTimedSteam) minutes else 0,
                cloudTimedMinutes = if (fullyTimedSteam) minutes else 0,
                hasSharedCloudPlay = knownShared,
                hasPartialCloudTiming = timing == ContributionState.PARTIAL ||
                    (timing == ContributionState.FULL && !fullyTimedSteam),
                hasUnknownSource = !fullyTimedSteam && shared != ContributionState.FULL,
            )
        }

        /** A share hosted by a session has times, even approximate ones, so it is not estimated. */
        internal fun timedSteam(minutes: Long, evidenceQuality: String?, hasSession: Boolean = true) = when (evidenceQuality) {
            PlaytimeEvidenceSource.LOCAL.name -> PlaytimeProvenance(steamMinutes = minutes, localTimedMinutes = minutes)
            PlaytimeEvidenceSource.CLOUD.name -> PlaytimeProvenance(steamMinutes = minutes, cloudTimedMinutes = minutes)
            "CLOUD_ADJUSTED" -> PlaytimeProvenance(steamMinutes = minutes, cloudAdjustedMinutes = minutes)
            PlaytimeEvidenceSource.ESTIMATE.name -> PlaytimeProvenance(
                steamMinutes = minutes, estimatedMinutes = if (hasSession) 0 else minutes,
            )
            else -> PlaytimeProvenance(steamMinutes = minutes)
        }

        internal fun allocatedSteam(minutes: Long, method: PlaytimeAllocationMethod, evidenceQuality: String? = null) =
            when (method) {
                PlaytimeAllocationMethod.EVIDENCE_INFORMED ->
                    timedSteam(minutes, evidenceQuality, hasSession = false)
                PlaytimeAllocationMethod.SINGLE_DAY_ESTIMATE,
                PlaytimeAllocationMethod.MULTI_DAY_ESTIMATE -> PlaytimeProvenance(
                    steamMinutes = minutes, estimatedMinutes = minutes,
                )
                else -> PlaytimeProvenance(steamMinutes = minutes)
            }
    }
}

internal fun Iterable<PlaytimeProvenance>.sumProvenance(): PlaytimeProvenance =
    fold(PlaytimeProvenance(), PlaytimeProvenance::plus)
