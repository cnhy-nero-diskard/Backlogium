package com.example.backlogium.ui.profile

import androidx.work.WorkInfo
import androidx.work.WorkQuery
import com.example.backlogium.test.SettingsDataStoreRule
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Opening the profile is reading. Collecting its state must start no sync, reconciliation,
 * recompute, Steam request, or cloud read, and the identity toggle must write only itself.
 *
 * The stack records every Steam call and runs on a test WorkManager, so these assertions show that
 * nothing was *requested* — a sync that was enqueued and then failed offline would still fail here.
 * The cloud reader is not reachable from the profile at all: no cloud type is among its inputs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlayerProfileNoWorkTest {
    @get:Rule val settingsFixture = SettingsDataStoreRule()

    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private lateinit var env: PlayerProfileTestEnvironment

    @Before fun setUp() {
        Dispatchers.setMain(main)
        env = PlayerProfileTestEnvironment(settingsFixture.create())
    }

    @After fun tearDown() {
        env.close()
        Dispatchers.resetMain()
        main.close()
    }

    @Test fun viewingTheProfileStartsNoWorkAndTogglingWritesOnlyThePreference() = runBlocking {
        env.configure(PlayerProfileViewModelTest.ACCOUNT)
        env.seedProfile(PlayerProfileViewModelTest.ACCOUNT)
        env.seedGame(10, "Owned")
        env.seedSession(10, env.today, 30)
        env.seedDay(env.today, 30, questMet = true)
        env.seedUnlock(10, "FIRST", env.nowMillis - 1_000L, 12.0)
        val profileBefore = env.db.playerProfileDao().get()
        val daysBefore = env.db.dailyProgressDao().getAllOrdered()
        val settingsBefore = settingsFixture.backingStore().data.first().asMap()

        val viewModel = env.profileViewModel()
        viewModel.uiState.ready {
            it.lifetime?.tracked is ProfileTracked.Since && it.highlights != null && it.hero.progression?.todayCounted == true
        }

        assertEquals(emptyList<String>(), env.steamCalls)
        assertEquals(emptyList<WorkInfo>(), allWork())
        assertEquals(emptyList<String>(), env.settingsWrites())
        assertEquals(profileBefore, env.db.playerProfileDao().get())
        assertEquals(daysBefore, env.db.dailyProgressDao().getAllOrdered())
        assertEquals(settingsBefore, settingsFixture.backingStore().data.first().asMap())

        viewModel.setIdentityVisible(false)
        viewModel.uiState.ready { !it.identityVisible }

        assertEquals(listOf("setProfileIdentityVisible"), env.settingsWrites())
        val settingsAfter = settingsFixture.backingStore().data.first().asMap().mapKeys { it.key.name }
        assertEquals(
            settingsBefore.mapKeys { it.key.name } + ("profile_identity_visible" to false),
            settingsAfter,
        )
        assertEquals(profileBefore, env.db.playerProfileDao().get())
        assertEquals(daysBefore, env.db.dailyProgressDao().getAllOrdered())
        assertEquals(emptyList<String>(), env.steamCalls)
        assertTrue(allWork().isEmpty())
    }

    private fun allWork(): List<WorkInfo> =
        env.workManager.getWorkInfos(WorkQuery.fromStates(WorkInfo.State.entries)).get()
}

/** Settings calls that are not reads: property getters, `read*`, and `is*` accessors excluded. */
internal fun PlayerProfileTestEnvironment.settingsWrites(): List<String> =
    settingsCalls.toList().filterNot { it.startsWith("get") || it.startsWith("read") || it.startsWith("is") }
