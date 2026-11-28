package com.example.backlogium.domain

import com.example.backlogium.domain.WishlistSaleCountdown.Urgency
import org.junit.Assert.assertEquals
import org.junit.Test

class WishlistSaleDeadlineTest {
    private val hour = 3_600_000L
    private val end = 100 * hour
    private val deadline = WishlistSaleDeadline(end, 1, "fixture", "US", "sub/221672")

    @Test fun urgencyChangesAtTheInclusiveBoundaries() {
        val soon = end - 72 * hour
        val imminent = end - 24 * hour + 1

        assertEquals(Urgency.NONE, deadline.countdownAt(soon - 1).urgency)
        assertEquals(soon, deadline.nextCountdownChangeAt(soon - 1))
        assertEquals(Urgency.SOON, deadline.countdownAt(soon).urgency)
        assertEquals(Urgency.SOON, deadline.countdownAt(imminent - 1).urgency)
        assertEquals(imminent, deadline.nextCountdownChangeAt(imminent - 1))
        assertEquals(Urgency.IMMINENT, deadline.countdownAt(imminent).urgency)
    }

    @Test fun countdownUsesHoursUntilTheFinalHour() {
        val lastHour = end - hour
        assertEquals(60L, deadline.countdownAt(lastHour - 60_000).minutesLeft)
        assertEquals(lastHour + 1, deadline.nextCountdownChangeAt(lastHour))
        assertEquals(59L, deadline.countdownAt(lastHour + 1).minutesLeft)
    }
}
