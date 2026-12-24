package com.example.backlogium.ui.library

import com.example.backlogium.data.hltb.HltbFailureClass
import com.example.backlogium.data.repo.HltbMatchState
import com.example.backlogium.data.repo.HltbRefreshOutcome
import org.junit.Assert.assertEquals
import org.junit.Test

class HltbBatchSummaryTest {
    private val empty = HltbBatchSummary(0, 4, 0, 0, 0, 0, stopped = false)

    @Test
    fun `tallies every outcome kind, independent of the capped progress log`() {
        val summary = empty
            .plus(HltbRefreshOutcome.Refreshed(HltbMatchState.RESOLVED), done = 1, total = 4)
            .plus(HltbRefreshOutcome.Refreshed(HltbMatchState.NEEDS_REVIEW), done = 2, total = 4)
            .plus(HltbRefreshOutcome.NoMatch, done = 3, total = 4)
            .plus(HltbRefreshOutcome.Failed(HltbFailureClass.entries.first()), done = 4, total = 4)

        assertEquals(HltbBatchSummary(4, 4, 1, 1, 1, 1, stopped = false), summary)
    }

    @Test
    fun `uses the repository's total, which excludes hidden games`() {
        val summary = empty.plus(HltbRefreshOutcome.NoMatch, done = 1, total = 3)
        assertEquals(3, summary.total)
        assertEquals(1, summary.processed)
    }

    @Test
    fun `an unmatched refresh counts as no match`() {
        val summary = empty.plus(HltbRefreshOutcome.Refreshed(HltbMatchState.UNMATCHED), 1, 4)
        assertEquals(1, summary.noMatch)
        assertEquals(0, summary.matched)
    }
}
