package com.example.backlogium.data.backup

import com.example.backlogium.domain.GameSource
import com.example.backlogium.domain.SetSharedGamePlaytimeUseCase
import java.time.LocalDate
import java.time.ZoneOffset

/** One preflight problem: which record type and index failed, and why. */
data class BackupValidationProblem(
    val recordType: String,
    val index: Int,
    val detail: String,
)

sealed interface BackupValidationResult {
    data class Valid(val file: BackupFile) : BackupValidationResult
    data class Invalid(val problems: List<BackupValidationProblem>) : BackupValidationResult
}

/**
 * Full structural/semantic preflight over a parsed [BackupFile], with no database access
 * (design.md decision 1). Every category the merge used to discover mid-write — malformed
 * dates, implausible timestamps, broken relationships, malformed ids, out-of-range values,
 * duplicate natural keys — is checked here first, so an invalid file is rejected before any
 * write happens, with a message naming what failed and where (tasks.md 2.1-2.3).
 *
 * References are checked within the file only: a self-produced export always includes every
 * owned game and every collection it has members for, so an achievement or member pointing
 * outside the file's own `games`/`collections` lists is exactly the kind of broken relationship
 * this preflight exists to catch before the merge's foreign keys reject it mid-write.
 */
object BackupValidator {
    internal fun preferenceProblems(file: BackupFile): List<BackupValidationProblem> {
        val seen = mutableSetOf<Long>()
        return file.gamePreferences.orEmpty().mapIndexedNotNull { index, preference ->
            when {
                preference.appId <= 0 -> BackupValidationProblem("gamePreference", index, "appId must be positive")
                !seen.add(preference.appId) -> BackupValidationProblem("gamePreference", index, "duplicate appId ${preference.appId}")
                preference.artwork?.variant != null &&
                    com.example.backlogium.domain.GameArtworkVariant.fromToken(preference.artwork.variant) == null ->
                    BackupValidationProblem("gamePreference", index, "unsupported artwork variant")
                else -> null
            }
        }
    }

    /**
     * Plausibility window for any date/timestamp in a backup. Steam itself launched in 2003 and
     * this app cannot hold records predating the account it syncs, so anything earlier is
     * corruption rather than history. The upper bound is deliberately generous — it exists to
     * stop absurd values, not to police clock skew — and is a fixed constant rather than "today"
     * so validation stays pure and needs no [com.example.backlogium.domain.TimeProvider].
     */
    internal val EARLIEST_PLAUSIBLE_DATE: LocalDate = LocalDate.of(2003, 1, 1)
    internal val LATEST_PLAUSIBLE_DATE: LocalDate = LocalDate.of(2100, 1, 1)

    private val EARLIEST_PLAUSIBLE_MILLIS: Long =
        EARLIEST_PLAUSIBLE_DATE.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    private val LATEST_PLAUSIBLE_MILLIS: Long =
        LATEST_PLAUSIBLE_DATE.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun validate(file: BackupFile): BackupValidationResult {
        val problems = mutableListOf<BackupValidationProblem>()
        problems += preferenceProblems(file)
        problems += deadlineArchiveProblems(file)
        if (file.formatVersion !in 1..BackupFile.CURRENT_FORMAT_VERSION) {
            problems += BackupValidationProblem("file", 0, "unsupported formatVersion ${file.formatVersion}")
        }
        file.sessions.forEachIndexed { index, session ->
            if (file.formatVersion == 1 && session.cloudContribution != null) {
                problems += BackupValidationProblem("session", index, "v1 cannot contain cloudContribution")
            }
            if (file.formatVersion >= 2 && session.cloudContribution == null) {
                problems += BackupValidationProblem("session", index, "v${file.formatVersion} requires cloudContribution")
            }
        }
        if (file.formatVersion < 3 && file.recovery != null) {
            problems += BackupValidationProblem(
                "file", 0,
                "v${file.formatVersion} cannot contain recovery sections",
            )
        }
        if (file.formatVersion >= 3) {
            BackupRecoveryValidator.validate(file, problems)
        }
        val gameAppIds = file.games.mapTo(mutableSetOf()) { it.appId }
        val collectionIds = file.collections.mapTo(mutableSetOf()) { it.id }

        file.games.forEachIndexed { index, game ->
            if (game.appId <= 0L) {
                problems += BackupValidationProblem("game", index, "malformed appId ${game.appId}")
            }
            // Null means an older backup predates the field and stays valid; a carried value
            // must match the write-path bound enforced by SetSharedGamePlaytimeUseCase, or a
            // malformed-but-parseable backup could persist an estimate the UI/use case rejects.
            game.manualSharedMinutes?.let { manual ->
                if (manual < 0 || manual > SetSharedGamePlaytimeUseCase.MAX_MANUAL_SHARED_MINUTES) {
                    problems += BackupValidationProblem(
                        "game", index,
                        "manualSharedMinutes $manual out of range " +
                            "0..${SetSharedGamePlaytimeUseCase.MAX_MANUAL_SHARED_MINUTES}",
                    )
                }
            }
            // A nonzero manual estimate is meaningful only for FAMILY_SHARED, so an
            // app-produced backup never pairs any other source with it. Null (a legacy backup
            // predating the field) is valid only with a null/0 value: source predates
            // manualSharedMinutes in this repository, so a backup old enough to lack source is
            // necessarily also old enough to lack manualSharedMinutes. Unrecognized source names
            // carry no forward-compat claim on this field either, so an inconsistent pair is
            // rejected rather than silently normalized by the merge.
            if ((game.manualSharedMinutes ?: 0) != 0 && game.source != GameSource.FAMILY_SHARED.name) {
                problems += BackupValidationProblem(
                    "game", index,
                    "manualSharedMinutes ${game.manualSharedMinutes} inconsistent with source " +
                        "${game.source}: nonzero manual playtime is valid only for " +
                        GameSource.FAMILY_SHARED.name,
                )
            }
            // Range, not just parseability, for the same class of reason the achievement unlock
            // times get it: these three are compared against recency windows, and an
            // impossible-but-parseable value would either badge a game forever (a future arrival
            // never leaves the window) or assert an arrival in 1970 that no sync ever corrects,
            // since a poll writes `firstSeenAt` once and never again.
            listOf(
                "firstSeenAt" to game.firstSeenAt,
                "lastPlayedAt" to game.lastPlayedAt,
                "returnedToPlayAt" to game.returnedToPlayAt,
            ).forEach { (field, value) ->
                val millis = value?.toEpochMilliOrNull()
                when {
                    value == null -> Unit
                    millis == null -> problems += BackupValidationProblem(
                        "game", index,
                        "unparseable $field '$value'",
                    )
                    millis !in EARLIEST_PLAUSIBLE_MILLIS..LATEST_PLAUSIBLE_MILLIS ->
                        problems += BackupValidationProblem(
                            "game", index,
                            "$field '$value' outside the supported range " +
                                "$EARLIEST_PLAUSIBLE_DATE..$LATEST_PLAUSIBLE_DATE",
                        )
                }
            }
        }

        file.sessions.forEachIndexed { index, session ->
            val startAt = session.startAt.toEpochMilliOrNull()
            when {
                startAt == null ->
                    problems += BackupValidationProblem("session", index, "unparseable startAt '${session.startAt}'")
                startAt < 0L ->
                    problems += BackupValidationProblem("session", index, "implausible negative startAt")
                startAt < EARLIEST_PLAUSIBLE_MILLIS || startAt > LATEST_PLAUSIBLE_MILLIS ->
                    problems += BackupValidationProblem(
                        "session", index,
                        "startAt '${session.startAt}' outside the supported range " +
                            "$EARLIEST_PLAUSIBLE_DATE..$LATEST_PLAUSIBLE_DATE",
                    )
                session.endAt != null -> {
                    val endAt = session.endAt.toEpochMilliOrNull()
                    when {
                        endAt == null ->
                            problems += BackupValidationProblem("session", index, "unparseable endAt '${session.endAt}'")
                        endAt < startAt ->
                            problems += BackupValidationProblem("session", index, "endAt precedes startAt")
                        // An in-range start does not constrain the end: without this, a session
                        // starting today could claim to end in year 9999.
                        endAt > LATEST_PLAUSIBLE_MILLIS ->
                            problems += BackupValidationProblem(
                                "session", index,
                                "endAt '${session.endAt}' outside the supported range " +
                                    "$EARLIEST_PLAUSIBLE_DATE..$LATEST_PLAUSIBLE_DATE",
                            )
                    }
                }
            }
        }

        file.dailyProgress.forEachIndexed { index, day ->
            val parsed = runCatching { LocalDate.parse(day.date) }.getOrNull()
            when {
                parsed == null ->
                    problems += BackupValidationProblem("dailyProgress", index, "unparseable date '${day.date}'")
                // Parseability alone is not enough: GamificationUpdater.compute() expands the
                // calendar from the earliest stored day through today, so a syntactically valid
                // but absurd date (year 0001) would commit and then drive a recompute over
                // hundreds of thousands of days — which the pending-recompute recovery would
                // faithfully retry on every subsequent launch.
                parsed < EARLIEST_PLAUSIBLE_DATE || parsed > LATEST_PLAUSIBLE_DATE ->
                    problems += BackupValidationProblem(
                        "dailyProgress", index,
                        "date '${day.date}' outside the supported range " +
                            "$EARLIEST_PLAUSIBLE_DATE..$LATEST_PLAUSIBLE_DATE",
                    )
            }
        }

        file.achievements.forEachIndexed { index, achievement ->
            if (achievement.appId !in gameAppIds) {
                problems += BackupValidationProblem(
                    "achievement", index,
                    "references absent game ${achievement.appId}",
                )
            }
            achievement.unlockedAt?.let { unlockedAt ->
                val unlockedAtMillis = unlockedAt.toEpochMilliOrNull()
                // Range, not just parseability: BackupMergeEngine.importedWins() compares this
                // against the local unlock, so an impossible-but-parseable timestamp (1970) reads
                // as "earlier" and permanently replaces a protected rarity snapshot. Ordinary
                // syncs deliberately never refresh a frozen snapshot, so nothing repairs that
                // afterwards — it has to be refused here.
                if (unlockedAtMillis == null) {
                    problems += BackupValidationProblem(
                        "achievement", index,
                        "unparseable unlockedAt '$unlockedAt'",
                    )
                } else if (unlockedAtMillis !in EARLIEST_PLAUSIBLE_MILLIS..LATEST_PLAUSIBLE_MILLIS) {
                    problems += BackupValidationProblem(
                        "achievement", index,
                        "unlockedAt '$unlockedAt' outside the supported range " +
                            "$EARLIEST_PLAUSIBLE_DATE..$LATEST_PLAUSIBLE_DATE",
                    )
                }
            }
            achievement.snapshotPercent?.let { percent ->
                if (percent < 0.0 || percent > 100.0) {
                    problems += BackupValidationProblem(
                        "achievement", index,
                        "snapshotPercent $percent out of range",
                    )
                }
            }
        }

        val completionAppIds = mutableSetOf<Long>()
        file.achievementCompletions.forEachIndexed { index, completion ->
            if (completion.account.isBlank() || completion.account != file.identity.steamId64) {
                problems += BackupValidationProblem(
                    "achievementCompletion", index,
                    "account ${completion.account} does not match backup identity ${file.identity.steamId64}",
                )
            }
            when {
                completion.appId <= 0L -> problems += BackupValidationProblem(
                    "achievementCompletion", index, "malformed appId ${completion.appId}",
                )
                completion.appId !in gameAppIds -> problems += BackupValidationProblem(
                    "achievementCompletion", index, "references absent game ${completion.appId}",
                )
            }
            if (!completionAppIds.add(completion.appId)) {
                problems += BackupValidationProblem(
                    "achievementCompletion", index, "duplicate appId ${completion.appId}",
                )
            }
            val completedAt = completion.completedAt.toEpochMilliOrNull()
            when {
                completedAt == null -> problems += BackupValidationProblem(
                    "achievementCompletion", index,
                    "unparseable completedAt '${completion.completedAt}'",
                )
                completedAt !in EARLIEST_PLAUSIBLE_MILLIS..LATEST_PLAUSIBLE_MILLIS ->
                    problems += BackupValidationProblem(
                        "achievementCompletion", index,
                        "completedAt '${completion.completedAt}' outside the supported range " +
                            "$EARLIEST_PLAUSIBLE_DATE..$LATEST_PLAUSIBLE_DATE",
                    )
            }
        }

        val answeredByJev = mutableSetOf<Long>()
        file.jevAnswers.forEachIndexed { index, answer ->
            val answeredAt = answer.answeredAt.toEpochMilliOrNull()
            val problem = when {
                answer.appId <= 0L -> "malformed appId ${answer.appId}"
                answer.appId !in gameAppIds -> "references absent game ${answer.appId}"
                !answeredByJev.add(answer.appId) -> "duplicate appId ${answer.appId}"
                answeredAt == null -> "unparseable answeredAt '${answer.answeredAt}'"
                // The later answer wins the merge, so one from the far future could never be replaced.
                answeredAt !in EARLIEST_PLAUSIBLE_MILLIS..LATEST_PLAUSIBLE_MILLIS ->
                    "answeredAt '${answer.answeredAt}' outside the supported range " +
                        "$EARLIEST_PLAUSIBLE_DATE..$LATEST_PLAUSIBLE_DATE"
                answer.probabilities.values.any { it !in 0.0..1.0 } -> "probability outside 0..1"
                else -> null
            }
            if (problem != null) problems += BackupValidationProblem("jevAnswer", index, problem)
        }

        file.excludedSharedGames.forEachIndexed { index, excluded ->
            if (excluded.appId <= 0L) {
                problems += BackupValidationProblem(
                    "excludedSharedGame", index, "malformed appId " + excluded.appId,
                )
            }
            val excludedAt = excluded.excludedAt.toEpochMilliOrNull()
            when {
                excludedAt == null ->
                    problems += BackupValidationProblem(
                        "excludedSharedGame", index,
                        "unparseable excludedAt '" + excluded.excludedAt + "'",
                    )
                excludedAt !in EARLIEST_PLAUSIBLE_MILLIS..LATEST_PLAUSIBLE_MILLIS ->
                    problems += BackupValidationProblem(
                        "excludedSharedGame", index,
                        "excludedAt '" + excluded.excludedAt + "' outside the supported range " +
                            EARLIEST_PLAUSIBLE_DATE + ".." + LATEST_PLAUSIBLE_DATE,
                    )
            }
        }

        // Hidden entries carry no foreign key by design (a hide outlives a game leaving the
        // library), so only the app id and the timestamp are checkable. An unparseable hiddenAt is
        // refused rather than silently stored as an epoch-zero hide date (add-hidden-games).
        file.hiddenGames.forEachIndexed { index, hidden ->
            if (hidden.appId <= 0L) {
                problems += BackupValidationProblem(
                    "hiddenGame", index,
                    "malformed appId ${hidden.appId}",
                )
            }
            val hiddenAtMillis = hidden.hiddenAt.toEpochMilliOrNull()
            if (hiddenAtMillis == null) {
                problems += BackupValidationProblem(
                    "hiddenGame", index,
                    "unparseable hiddenAt '${hidden.hiddenAt}'",
                )
            } else if (hiddenAtMillis !in EARLIEST_PLAUSIBLE_MILLIS..LATEST_PLAUSIBLE_MILLIS) {
                problems += BackupValidationProblem(
                    "hiddenGame", index,
                    "hiddenAt '${hidden.hiddenAt}' outside the supported range " +
                        "$EARLIEST_PLAUSIBLE_DATE..$LATEST_PLAUSIBLE_DATE",
                )
            }
        }
        file.collectionMembers.forEachIndexed { index, member ->
            if (member.collectionId !in collectionIds) {
                problems += BackupValidationProblem(
                    "collectionMember", index,
                    "references absent collection ${member.collectionId}",
                )
            }
        }

        file.collectionMembers
            .groupBy { it.collectionId }
            .forEach { (collectionId, members) ->
                members.groupBy { it.appId }
                    .filterValues { it.size > 1 }
                    .forEach { (appId, duplicates) ->
                        val index = file.collectionMembers.indexOf(duplicates.first())
                        problems += BackupValidationProblem(
                            "collectionMember", index,
                            "duplicate appId $appId within collection $collectionId",
                        )
                    }
            }

        return if (problems.isEmpty()) {
            BackupValidationResult.Valid(file)
        } else {
            BackupValidationResult.Invalid(problems)
        }
    }

    private fun String.toEpochMilliOrNull(): Long? = runCatching { iso8601ToEpochMilli() }.getOrNull()
}
