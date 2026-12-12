package com.example.backlogium.ui.gamedetail

import com.example.backlogium.ui.gamedetail.GameDetailMenuAction.*
import org.junit.Assert.assertEquals
import org.junit.Test

class GameDetailMenuTest {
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
