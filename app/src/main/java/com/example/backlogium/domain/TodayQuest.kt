package com.example.backlogium.domain

import com.example.backlogium.data.repo.DayProgress
import com.example.backlogium.gamification.QuestMode
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * Today's quest as every surface presents it: the quest-mode minutes and the stored outcome.
 *
 * Shared by Home and the player profile so the two can never disagree about the same day. A
 * profile that re-derived the quest would be a second answer to a question Home already answers.
 */
data class DayQuestFields(
    val minutesPlayed: Int,
    val questMet: Boolean,
    /**
     * The day's credited activity has loaded but carries no quest outcome. Presented as "credit
     * unavailable" rather than as in progress, which would claim the quest is still open.
     */
    val creditUnavailable: Boolean = false,
)

/**
 * Resolve [today]'s row out of the stored per-day progress.
 *
 * A date with no stored row reads as zero and unmet, never as the nearest row that does exist:
 * absence of progress is itself the answer, and falling back to a neighbouring day is exactly the
 * bug this function was extracted to make testable — Home used to hold the previous day's values
 * past midnight because its date input never changed.
 */
fun dayQuestFields(
    days: List<DayProgress>,
    today: LocalDate,
    questMode: QuestMode = QuestMode.ANY,
): DayQuestFields {
    val row = days.firstOrNull { it.date == today.toString() }
    return DayQuestFields(
        minutesPlayed = (if (questMode == QuestMode.GOAL_ONLY) row?.goalMinutesPlayed else row?.minutesPlayed) ?: 0,
        questMet = row?.questMet ?: false,
    )
}

/**
 * Overlay the day's credited activity read on the stored row. The activity read is newer when
 * present; while it is still loading ([activity] null) the stored row stands.
 */
fun DayQuestFields.overlaidBy(activity: DailyActivity?, questMode: QuestMode): DayQuestFields {
    if (activity == null) return this
    return copy(
        minutesPlayed = (if (questMode == QuestMode.GOAL_ONLY) activity.storedFocusMinutes else activity.storedMinutes)
            ?.toInt() ?: minutesPlayed,
        questMet = activity.questMet ?: questMet,
        creditUnavailable = activity.questMet == null,
    )
}

/**
 * The account/date/zone key for today's activity read. An unconfigured account keys as blank so a
 * consumer can tell "no account" from "no read yet" without a nullable key.
 */
fun todayActivityKeys(
    account: Flow<String?>,
    calendar: Flow<Pair<LocalDate, ZoneId>>,
): Flow<DailyActivityKey> = combine(account, calendar) { id, (date, zone) ->
    DailyActivityKey(id.orEmpty(), date, zone)
}

/** Read one keyed day; a blank account reads as an empty day rather than querying Room. */
fun readTodayActivity(
    key: DailyActivityKey,
    observeDay: (LocalDate, String, ZoneId) -> Flow<DailyActivity>,
): Flow<DailyActivity> =
    if (key.accountId.isEmpty()) flowOf(DailyActivity(key.date, key.accountId, emptyList(), null, null))
    else observeDay(key.date, key.accountId, key.zone)
