package com.example.backlogium.ui.gamedetail

import com.example.backlogium.domain.GameTags
import com.example.backlogium.domain.TagRenewal
import com.example.backlogium.domain.TagSource
import com.example.backlogium.ui.gamedetail.GameDetailMenuAction.*
import org.junit.Assert.assertEquals
import org.junit.Test

class GameDetailMenuTest {
    @Test
    fun jevIsOfferedOnlyWithAnEarlierAnswerFromIt() {
        fun menu(tags: GameTags?, isStopped: Boolean = false) =
            gameDetailMenuItems(savedCover = false, isFocus = false, hidePending = false, jevAgainOffer(tags, isStopped))
                .filter { it.action == ASK_JEV_AGAIN || it.action == JEV_WAITING }
        fun fromJev(renewal: TagRenewal? = null) =
            GameTags(TagSource.JEV, emptyList(), checkedAt = 1, renewal = renewal)

        // Tags are off, or Jev has not answered for this game yet.
        assertEquals(emptyList<GameDetailMenuItem>(), menu(null))
        assertEquals(emptyList<GameDetailMenuItem>(), menu(GameTags(TagSource.STEAM, emptyList(), checkedAt = 1)))

        // A game without tags is the one most likely to need it.
        assertEquals(listOf(GameDetailMenuItem(ASK_JEV_AGAIN)), menu(fromJev()))
        assertEquals(listOf(GameDetailMenuItem(ASK_JEV_AGAIN)), menu(fromJev(TagRenewal.NO_NEW_ANSWER)))
        assertEquals(listOf(GameDetailMenuItem(JEV_WAITING, enabled = false)), menu(fromJev(TagRenewal.WAITING)))

        // Both lead to the page that says why lookups have stopped.
        assertEquals(listOf(GameDetailMenuItem(ASK_JEV_AGAIN)), menu(fromJev(), isStopped = true))
        assertEquals(listOf(GameDetailMenuItem(JEV_WAITING)), menu(fromJev(TagRenewal.WAITING), isStopped = true))
    }

    @Test
    fun menuItemsFollowCoverFocusAndHideState() {
        for (savedCover in listOf(false, true)) {
            for (isFocus in listOf(false, true)) {
                for (hidePending in listOf(false, true)) {
                    val expected = listOf(VIEW_ON_STEAM, ADD_TO_COLLECTION, if (isFocus) REMOVE_FROM_FOCUS else ADD_TO_FOCUS) +
                        listOfNotNull(CHANGE_COVER.takeIf { savedCover }) + listOf(ABOUT_NUMBERS, HIDE)
                    val items = gameDetailMenuItems(savedCover, isFocus, hidePending)
                    assertEquals(expected, items.map { it.action })
                    assertEquals(if (hidePending) expected.dropLast(1) else expected, items.filter { it.enabled }.map { it.action })
                }
            }
        }
    }
}
