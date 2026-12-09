package com.example.backlogium.ui.profile

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.work.WorkInfo
import androidx.work.WorkQuery
import coil.ImageLoader
import coil.compose.LocalImageLoader
import coil.intercept.Interceptor
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageRequest
import com.example.backlogium.test.SettingsDataStoreRule
import com.example.backlogium.ui.screenshot.ScreenshotTestActivity
import com.example.backlogium.ui.theme.BacklogiumTheme
import java.util.concurrent.CopyOnWriteArrayList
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

@RunWith(RobolectricTestRunner::class)
class PlayerProfileNoWorkScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ScreenshotTestActivity>()

    @Test
    fun viewingProfileRequestsAvatarWithNetworkCacheDisabled() {
        val requests = CopyOnWriteArrayList<ImageRequest>()
        val imageLoader = ImageLoader.Builder(compose.activity).components {
            add(Interceptor { chain ->
                requests += chain.request
                ErrorResult(null, chain.request, IllegalStateException("Fixture avatar is not cached"))
            })
        }.build()
        val profile = PlayerProfileFixtures.populated().let { state ->
            state.copy(hero = state.hero.copy(avatarUrl = "https://steamcommunity.com/avatar.jpg"))
        }

        try {
            compose.setContent {
                CompositionLocalProvider(LocalImageLoader provides imageLoader) {
                    BacklogiumTheme {
                        PlayerProfileContent(profile, onBack = {}, onIdentityVisibleChange = {}, onOpenGame = {})
                    }
                }
            }
            compose.waitUntil { requests.isNotEmpty() }

            assertEquals(
                CachePolicy.DISABLED,
                requests.single { it.data == "https://steamcommunity.com/avatar.jpg" }.networkCachePolicy,
            )
        } finally {
            imageLoader.shutdown()
        }
    }
}
