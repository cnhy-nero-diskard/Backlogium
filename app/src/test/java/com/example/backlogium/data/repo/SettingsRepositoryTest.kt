package com.example.backlogium.data.repo

import com.example.backlogium.test.SettingsDataStoreRule
import org.junit.Rule

import com.example.backlogium.data.local.LiveSessionState
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.entity.Session
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.SmartCollectionId
import com.example.backlogium.domain.SmartCollectionVisibility
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SettingsRepositoryTest {
    @get:Rule val settingsFixture = SettingsDataStoreRule()


    @Test
    fun achievementWatchPreferencesPersistIndependentlyOfMonitorAndAlerts() = runTest {
        val repository = DataStoreSettingsRepository(SettingsDataStore(RuntimeEnvironment.getApplication()))
        assertEquals(com.example.backlogium.domain.AchievementWatchPreferences(), repository.achievementWatch.first())
        repository.setAchievementWatch(com.example.backlogium.domain.AchievementWatchPreferences(false, 30, false))
        assertFalse(repository.liveMonitorEnabled.first())
        assertEquals(com.example.backlogium.domain.AchievementWatchPreferences(false, 30, false), repository.achievementWatch.first())
        repository.setAchievementWatch(com.example.backlogium.domain.AchievementWatchPreferences(true, 30, false))
        assertTrue(repository.achievementWatch.first().enabled)
        assertFalse(repository.achievementWatch.first().alertsEnabled)
        assertEquals(30_000L, repository.achievementWatch.first().intervalMillis)
    }

    @Test
    fun liveMonitorEnabled_defaultsOff_andRepositoryForwardsItsWrite() = runTest {
        val dataStore = settingsFixture.create()
        val repository = DataStoreSettingsRepository(dataStore)

        assertFalse(dataStore.liveMonitorEnabledFlow.first())
        assertFalse(repository.liveMonitorEnabled.first())

        repository.setLiveMonitorEnabled(true)

        assertTrue(dataStore.liveMonitorEnabledFlow.first())
        assertTrue(repository.liveMonitorEnabled.first())
    }

    @Test
    fun profileIdentityVisible_defaultsShown_andAHiddenChoiceSurvivesReReadingTheStore() = runTest {
        val repository = DataStoreSettingsRepository(settingsFixture.create())
        assertTrue(repository.profileIdentityVisible.first())

        repository.setProfileIdentityVisible(false)

        // A fresh repository over the same backing file stands in for a relaunch.
        val reopened = DataStoreSettingsRepository(settingsFixture.create())
        assertFalse(reopened.profileIdentityVisible.first())
        val stored = settingsFixture.backingStore().data.first().asMap()
            .mapKeys { it.key.name }
        assertEquals(mapOf("profile_identity_visible" to false), stored)
    }

    @Test
    fun densityPreferences_defaultToList_andPersistIndependently() = runTest {
        val dataStore = settingsFixture.create()
        val repository = DataStoreSettingsRepository(dataStore)

        assertEquals(GameListDensity.LIST, repository.libraryDensity.first())
        assertEquals(GameListDensity.LIST, repository.collectionDensity.first())

        repository.setLibraryDensity(GameListDensity.GRID)
        repository.setCollectionDensity(GameListDensity.COMPACT_GRID)

        assertEquals(GameListDensity.GRID, repository.libraryDensity.first())
        assertEquals(GameListDensity.COMPACT_GRID, repository.collectionDensity.first())
    }

    @Test
    fun clearSharedGameAnnouncement_reachesDataStore_throughTheProductionRepository() = runTest {
        // Regression: DataStoreSettingsRepository previously left this call on the interface's
        // no-op default, so dismissal from the production repository never reached DataStore.
        val dataStore = settingsFixture.create()
        val repository: SettingsRepository = DataStoreSettingsRepository(dataStore)
        dataStore.setSharedGameAnnouncement(appId = 10L, name = "Game A", announcedAt = 1_000L)

        repository.clearSharedGameAnnouncement(10L)

        assertEquals(null, repository.sharedGameAnnouncement.first())
    }

    @Test
    fun sharedGameAnnouncement_queuesInsteadOfOverwriting() = runTest {
        // Regression: a single mutable slot let a second admission silently overwrite the first
        // game's cue before it was ever seen, which is exactly what "must never be silent" rules
        // out.
        val dataStore = settingsFixture.create()
        val repository: SettingsRepository = DataStoreSettingsRepository(dataStore)

        dataStore.setSharedGameAnnouncement(appId = 10L, name = "Game A", announcedAt = 1_000L)
        dataStore.setSharedGameAnnouncement(appId = 20L, name = "Game B", announcedAt = 2_000L)

        assertEquals(10L, repository.sharedGameAnnouncement.first()?.appId)

        repository.clearSharedGameAnnouncement(10L)

        assertEquals(20L, repository.sharedGameAnnouncement.first()?.appId)

        repository.clearSharedGameAnnouncement(20L)

        assertEquals(null, repository.sharedGameAnnouncement.first())
    }

    @Test
    fun sessionEndIsDurableAndClearsLiveSessionInTheSameRepositoryOperation() = runTest {
        val dataStore = settingsFixture.create()
        val repository = DataStoreSettingsRepository(dataStore)
        val sessionEnd = PlaySessionEnd(appId = 10L, endedAt = 2_000L, steamId = "account-a")

        repository.setLiveSession(appId = 10L, startedAt = 1_000L)
        repository.recordSessionEnd(sessionEnd, LiveSessionState())

        assertEquals(LiveSessionState(), repository.liveSession.first())
        assertEquals(listOf(sessionEnd), repository.pendingSessionEnds.first())

        repository.acknowledgeSessionEnd(sessionEnd)

        assertTrue(repository.pendingSessionEnds.first().isEmpty())
    }

    @Test
    fun cloudPresenceRefilingBackup_roundTripsAndGuardPersists() = runTest {
        val dataStore = settingsFixture.create()
        val repository = DataStoreSettingsRepository(dataStore)
        val original = Session(
            id = 7L,
            appId = 10L,
            startAt = 1_000L,
            endAt = 2_000L,
            minutes = 12,
            open = false,
        )
        val receipt = CloudPresenceRefilingReceipt(
            operationId = "operation-1",
            account = "account-a",
            startChoice = "CUSTOM_LOCAL_DATE",
            selectedStartAt = 100L,
            effectiveStartAt = 200L,
            throughAt = 500L,
            coveredStartAt = 220L,
            coveredEndAt = 480L,
            confirmedCutoffAt = 300L,
            zoneId = "America/Los_Angeles",
            pagesFetched = 2,
            transitionsFetched = 251,
            sessionsRefiled = 1,
            datesAffected = listOf("2026-07-25", "2026-07-26"),
            createdSessionIds = listOf(8L, 9L),
            transferredMinutesByAppId = listOf(CloudPresenceRefilingGameMinutes(440L, 12)),
            remainingImportedMinutesByAppId = listOf(CloudPresenceRefilingGameMinutes(440L, 3)),
        )
        try {
            repository.completeCloudPresenceRefiling(
                backup = CloudPresenceRefilingBackup(listOf(original), setOf(8L, 9L)),
                receipt = receipt,
            )

            assertTrue(repository.cloudPresenceRefilingApplied.first())
            assertEquals(
                CloudPresenceRefilingBackup(listOf(original), setOf(8L, 9L)),
                repository.cloudPresenceRefilingBackup(),
            )
            assertEquals(receipt, repository.cloudPresenceRefilingReceipt.first())
        } finally {
            repository.clearCloudPresenceRefiling()
        }
    }

    @Test
    fun smartCollectionVisibility_defaultsVisible_andPersistsAcrossRepositoryInstances() = runTest {
        val dataStore = settingsFixture.create()
        val repository = DataStoreSettingsRepository(dataStore)

        assertTrue(repository.smartCollectionVisibility.first().isVisible(
            com.example.backlogium.domain.SmartCollectionId.DROPPED,
        ))

        repository.setSmartCollectionVisibility(
            com.example.backlogium.domain.SmartCollectionVisibility(
                hidden = setOf(com.example.backlogium.domain.SmartCollectionId.DROPPED),
            ),
        )

        val reopenedRepository = DataStoreSettingsRepository(
            settingsFixture.create(),
        )
        assertFalse(reopenedRepository.smartCollectionVisibility.first().isVisible(
            com.example.backlogium.domain.SmartCollectionId.DROPPED,
        ))
        assertTrue(reopenedRepository.smartCollectionVisibility.first().isVisible(
            com.example.backlogium.domain.SmartCollectionId.QUICK_WINS,
        ))
    }

    @Test
    fun smartCollectionVisible_concurrentTogglesOfDifferentLists_bothSurvive() = runTest {
        // Regression: toggling used to read the shared hidden-id set and then write a whole
        // replacement, so two near-concurrent switches from the manage dialog could both read
        // the same old set and the slower write would silently discard the other toggle.
        val dataStore = settingsFixture.create()
        val repository: SettingsRepository = DataStoreSettingsRepository(dataStore)

        try {
            coroutineScope {
                launch { repository.setSmartCollectionVisible(SmartCollectionId.DROPPED, visible = false) }
                launch { repository.setSmartCollectionVisible(SmartCollectionId.QUICK_WINS, visible = false) }
            }

            val visibility = repository.smartCollectionVisibility.first()
            assertFalse(visibility.isVisible(SmartCollectionId.DROPPED))
            assertFalse(visibility.isVisible(SmartCollectionId.QUICK_WINS))
        } finally {
            // The DataStore delegate is a process-wide singleton, so the hidden ids would
            // otherwise leak into tests that assert the all-visible default.
            repository.setSmartCollectionVisibility(SmartCollectionVisibility())
        }
    }
}
