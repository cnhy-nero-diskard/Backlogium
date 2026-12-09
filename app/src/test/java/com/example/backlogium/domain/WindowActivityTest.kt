package com.example.backlogium.domain

import com.example.backlogium.data.repo.DatedActivityLedgerSnapshot
import com.example.backlogium.data.repo.DayProgress
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shared window summary behind Analytics' period figures and the player profile's 30 days.
 * Both surfaces read these numbers off the same function, so its rules are pinned here once.
 */
class WindowActivityTest {

    private val today = LocalDate.of(2026, 12, 8)
    private val thirtyDays = AnalyticsWindow(today, AnalyticsWindowLength.THIRTY_DAYS)

    private fun ledger(earliest: LocalDate?, vararg totals: DatedCreditedTotal) =
        DatedActivityLedgerSnapshot(totals.toList(), emptyMap(), emptyList(), earliestCanonicalActivityDate = earliest)

    private fun total(date: LocalDate, minutes: Long, provenance: PlaytimeProvenance = PlaytimeProvenance()) =
        DatedCreditedTotal(date, minutes, mapOf(10L to minutes), mapOf(10L to provenance))

    @Test
    fun `thirty days end today and include it`() {
        val activity = windowActivity(thirtyDays, today, ledger(LocalDate.of(2026, 1, 1)), emptyList())

        assertEquals(LocalDate.of(2026, 11, 9), activity.bounds?.start)
        assertEquals(today, activity.bounds?.endInclusive)
        assertEquals(30, activity.days.size)
    }

    @Test
    fun `tracking that began inside the window clips its start`() {
        val began = LocalDate.of(2026, 12, 1)
        val activity = windowActivity(thirtyDays, today, ledger(began, total(began, 30)), emptyList())

        assertEquals(began, activity.bounds?.start)
        assertEquals(8, activity.days.size)
    }

    @Test
    fun `totals count minutes, active days and quest-met days over represented dates only`() {
        val estimated = PlaytimeProvenance(steamMinutes = 20, estimatedMinutes = 20)
        val activity = windowActivity(
            thirtyDays, today,
            ledger(
                LocalDate.of(2026, 1, 1),
                total(today, 45),
                total(today.minusDays(3), 20, estimated),
                // Outside the window: never counted, even when the ledger carries it.
                total(today.minusDays(40), 600),
            ),
            listOf(
                DayProgress(today.toString(), 45, 0, questMet = true),
                DayProgress(today.minusDays(3).toString(), 20, 0, questMet = false),
                DayProgress(today.minusDays(40).toString(), 600, 0, questMet = true),
            ),
        )

        assertEquals(65, activity.trackedMinutes)
        assertEquals(2, activity.activeDays)
        assertEquals(1, activity.questMetDays)
        assertEquals(20L, activity.provenance.estimatedMinutes)
    }

    @Test
    fun `no tracked history represents no dates`() {
        val activity = windowActivity(
            thirtyDays, today, ledger(earliest = today.plusDays(1)), emptyList(),
        )

        assertNull(activity.bounds)
        assertTrue(activity.days.isEmpty())
        assertEquals(0, activity.trackedMinutes)
    }
}
