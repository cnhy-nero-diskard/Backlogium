package com.example.backlogium.ui.collections

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Collection
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.repo.AccountDataWriteGuard
import com.example.backlogium.data.repo.CollectionMembershipRepository
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionSort
import com.example.backlogium.domain.CollectionSummary
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import com.example.backlogium.ui.util.HapticIntent
import com.example.backlogium.ui.util.HapticPlayer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Exercises the overview and dialog with real local membership and visibility changes. */
@RunWith(AndroidJUnit4::class)
class CollectionRouletteBehaviorTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()
    private val restoration = StateRestorationTester(compose)

    private lateinit var database: BacklogiumDatabase
    private lateinit var actions: CollectionMemberActionsViewModel
    private var collectionId = 0L
    private val showOverview = mutableStateOf(true)
    private val operable = mutableStateOf(true)
    private val opened = mutableListOf<Long>()
    private val intents = mutableListOf<HapticIntent>()
    private var moved = 0
    private var allowQueueWrite = true

    @Before fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(compose.activity, BacklogiumDatabase::class.java).build()
        val dao = database.collectionDao()
        collectionId = dao.insert(Collection(name = "Weekend", mode = CollectionMode.ORDERED_QUEUE,
            sort = CollectionSort.MANUAL_SEQUENCE, createdAt = 1))
        val names = listOf("Alpha", "Beta", "Private title", "Finished game")
        names.forEachIndexed { index, name -> database.gameDao().upsert(Game(index + 1L, name, "", 0, 0, 0)) }
        (1L..5L).forEach { dao.addMember(collectionId, it) }
        database.hiddenGameDao().upsertAll(listOf(HiddenGame(3, 1)))
        dao.setMemberDone(collectionId, 4, true)
        val identity = object : AccountDataWriteGuard {
            override suspend fun capture() = "fixture"
            override suspend fun check(steamId: String) { check(steamId == "fixture" && allowQueueWrite) }
        }
        actions = CollectionMemberActionsViewModel(
            CollectionMembershipRepository(database, identity, RoomDatabaseTransactionScope(database)),
        )
    }

    @After fun close() { database.close() }

    @Test fun largeTextActionsAndDisclosuresAreReachableAndSpinIsSilent() {
        val before = runBlocking { database.collectionDao().getMembers(collectionId) }
        showCollection(fontScale = 2f)
        openRoulette()
        inDialog("Beta").assertIsDisplayed()
        inDialog("Chosen from 2 games").assertIsDisplayed()
        inDialog("1 game marked done was excluded.").assertExists()
        inDialog("2 hidden or unavailable games were excluded.").assertExists()
        inDialog("Private title").assertDoesNotExist()
        inDialog("The previous pick was excluded for this spin.").assertDoesNotExist()
        for (label in listOf("Open game", "Move next", "Spin again", "Close")) {
            inDialog(label).assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)
        }

        inDialog("Spin again").performClick()
        waitForDialogText("Chosen from 1 game")
        inDialog("Alpha").assertIsDisplayed()
        inDialog("The previous pick was excluded for this spin.").assertExists()
        inDialog("Open game").performClick()
        compose.waitUntil(timeoutMillis = 5_000) { opened == listOf(1L) }
        inDialog("Collection roulette").assertDoesNotExist()

        openRoulette()
        inDialog("Chosen from 2 games").assertIsDisplayed()
        inDialog("Spin again").performClick()
        waitForDialogText("Chosen from 1 game")
        compose.runOnIdle { showOverview.value = false }
        compose.onNodeWithText("Pick a random game").assertDoesNotExist()
        compose.runOnIdle { showOverview.value = true }
        openRoulette()
        inDialog("Chosen from 2 games").assertIsDisplayed()
        restoration.emulateSavedInstanceStateRestore()
        inDialog("Collection roulette").assertDoesNotExist()
        openRoulette()
        inDialog("Chosen from 2 games").assertIsDisplayed()
        inDialog("Close").performClick()
        compose.runOnIdle {
            assertTrue(intents.isEmpty())
            assertEquals(0, moved)
        }
        assertEquals(before, runBlocking { database.collectionDao().getMembers(collectionId) })
    }

    @Test fun oneEligibleGameKeepsThePickUntilItBecomesInvalid() {
        showCollection()
        openRoulette()
        runBlocking { database.hiddenGameDao().upsertAll(listOf(HiddenGame(1, 2))) }
        compose.waitUntil(timeoutMillis = 5_000) { runCatching { inDialog("Spin again").assertIsNotEnabled() }.isSuccess }
        inDialog("Beta").assertIsDisplayed()
        inDialog("Open game").assertIsDisplayed().assertHasClickAction()

        runBlocking { database.collectionDao().setMemberDone(collectionId, 2, true) }
        waitForDialogText("The collection changed. Spin again if more games are available.")
        inDialog("Open game").assertDoesNotExist()
        inDialog("Move next").assertDoesNotExist()
        inDialog("Beta").assertDoesNotExist()
        inDialog("Close").performClick()
        compose.onNodeWithText("Pick a random game").assertDoesNotExist()
        compose.runOnIdle {
            assertTrue(opened.isEmpty())
            assertTrue(intents.isEmpty())
            assertEquals(0, moved)
        }
    }

    @Test fun onlyCommittedQueueMovePlaysConfirmation() {
        showCollection()
        openRoulette()
        compose.runOnIdle { allowQueueWrite = false }
        inDialog("Move next").performClick()
        waitForDialogText("Could not move this game in the queue. Try again.")
        compose.runOnIdle { assertTrue(intents.isEmpty()) }
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), queueOrder())

        compose.runOnIdle { allowQueueWrite = true }
        inDialog("Move next").performClick()
        waitForDialogText("Moved to the next slot in the queue.")
        compose.runOnIdle { assertEquals(listOf(HapticIntent.Confirm), intents) }
        assertEquals(listOf(2L, 1L, 3L, 4L, 5L), queueOrder())

        inDialog("Move next").performClick()
        waitForDialogText("This game is already next in the queue.")
        compose.runOnIdle {
            assertEquals(listOf(HapticIntent.Confirm), intents)
            assertEquals(1, moved)
        }
    }

    @Test fun collectionChangeSupersedesQueueMoveFeedback() {
        showCollection()
        openRoulette()
        inDialog("Move next").performClick()
        waitForDialogText("Moved to the next slot in the queue.")

        runBlocking { database.hiddenGameDao().upsertAll(listOf(HiddenGame(2, 2))) }
        waitForDialogText("The collection changed. Spin again if more games are available.")
        inDialog("Moved to the next slot in the queue.").assertDoesNotExist()
        inDialog("Open game").assertDoesNotExist()
        inDialog("Move next").assertDoesNotExist()
    }

    @Test fun entryFollowsOperabilityAndNonQueueResultsHaveNoMoveAction() {
        runBlocking {
            val dao = database.collectionDao()
            val collection = checkNotNull(dao.getById(collectionId))
            dao.update(collection.copy(mode = CollectionMode.BASIC, sort = CollectionSort.NAME))
        }
        showCollection(mode = CollectionMode.BASIC)
        openRoulette()
        inDialog("Move next").assertDoesNotExist()
        inDialog("Close").performClick()
        compose.runOnIdle { operable.value = false }
        compose.onNodeWithText("Pick a random game").assertDoesNotExist()
        compose.runOnIdle { operable.value = true }
        openRoulette()
        inDialog("Close").performClick()
        runBlocking { database.collectionDao().delete(collectionId) }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText("Pick a random game")).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun showCollection(fontScale: Float = 1f, mode: CollectionMode = CollectionMode.ORDERED_QUEUE) {
        val sort = if (mode == CollectionMode.ORDERED_QUEUE) CollectionSort.MANUAL_SEQUENCE else CollectionSort.NAME
        val state = CollectionUiState(loading = false, isNew = false, collectionId = collectionId, mode = mode,
            banner = CollectionSummary.derive(mode, sort, null, emptyList(), LocalDate.of(2026, 12, 7)))
        val haptics = object : HapticPlayer {
            override fun play(intent: HapticIntent) { intents += intent }
        }
        restoration.setContent {
            BacklogiumTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    LaunchedEffect(actions) { actions.open(collectionId) }
                    val removal by actions.state.collectAsStateWithLifecycle()
                    if (showOverview.value) {
                        CollectionRoulette(collectionId, actions, operable.value && removal.ready,
                            onOpenGame = { opened += it }, onQueueMoved = { moved++ }, haptics = haptics,
                            nextIndex = { it - 1 },
                        ) { onPick ->
                            CollectionOverview(state, onCustomize = {}, onDeadlineChanged = {}, onDensityChanged = {},
                                onOpenGameDetail = { opened += it }, removal = removal, onRemoveMember = {},
                                onPickGame = onPick)
                        }
                    } else {
                        CollectionFormContent(state, CollectionFormActions())
                    }
                }
            }
        }
    }

    private fun openRoulette() {
        val pick = hasText("Pick a random game")
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(pick).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollAction()).performScrollToNode(pick)
        compose.onNode(pick).performClick()
        waitForDialogText("Collection roulette")
    }

    private fun inDialog(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    private fun waitForDialogText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText(text) and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun queueOrder() = runBlocking { database.collectionDao().getMembers(collectionId).map { it.appId } }
}
