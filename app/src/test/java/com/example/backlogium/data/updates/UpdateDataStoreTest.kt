package com.example.backlogium.data.updates

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateDataStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val job = Job()
    private lateinit var preferences: DataStore<Preferences>

    @Before
    fun setUp() {
        preferences = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
            folder.root.resolve("app_updates.preferences_pb")
        }
    }

    @After
    fun tearDown() = runBlocking { job.cancelAndJoin() }

    @Test
    fun legacyCheckTimeMigratesToAnAttemptAndKeepsTheOfferAndDeferral() = runTest {
        preferences.edit { prefs ->
            prefs[longPreferencesKey("last_check_at")] = 100L
            prefs[stringPreferencesKey("declined_tag")] = "v1.8.0"
            prefs[stringPreferencesKey("available_tag")] = "v1.8.0"
            prefs[stringPreferencesKey("available_version_name")] = "1.8.0"
            prefs[longPreferencesKey("available_version_code")] = 1_008_000L
            prefs[stringPreferencesKey("available_release_name")] = "Backlogium 1.8.0"
            prefs[stringPreferencesKey("available_release_notes")] = "Offline notes"
            prefs[stringPreferencesKey("available_apk_name")] = "app.apk"
            prefs[stringPreferencesKey("available_apk_url")] = "https://example.test/app.apk"
            prefs[stringPreferencesKey("available_checksum_url")] = "https://example.test/app.apk.sha256"
        }

        val store = UpdateDataStore(preferences)
        val migrated = store.state.first()
        assertEquals(100L, migrated.lastAttemptAtMillis)
        assertEquals(null, migrated.lastCheckAtMillis)
        assertEquals(null, migrated.lastCheckOutcome)
        assertEquals("v1.8.0", migrated.declinedTag)
        assertEquals("Offline notes", migrated.available?.releaseHistory?.single()?.legacyNotes)

        store.recordCheck(200L, "v1.8.0", null)
        store.recordAttempt(300L)
        val confirmed = store.state.first()
        assertEquals(300L, confirmed.lastAttemptAtMillis)
        assertEquals(200L, confirmed.lastCheckAtMillis)
        assertEquals(UpdateCheckOutcome.NO_UPDATE, confirmed.lastCheckOutcome)
        assertEquals(null, confirmed.available)
    }

    @Test
    fun installedReleaseClearsOnlyTheObsoleteOfferAndCallbackState() = runTest {
        val store = UpdateDataStore(preferences)
        val selected = AvailableUpdate("v1.8.0", "1.8.0", 1_008_000L, "Release", "", "app.apk",
            "https://example.test/app.apk", "https://example.test/app.apk.sha256")
        val newer = selected.copy(tag = "v1.9.0", versionName = "1.9.0", versionCode = 1_009_000L)
        store.markInstallStarted(selected, sessionId = 42)
        store.recordCheck(10L, newer.tag, newer)
        store.markInstallPending(newer.tag)
        assertEquals(UpdateInstallStatus.Started(selected.tag), store.state.first().installStatus)

        store.markInstallPending(selected.tag)
        assertEquals(selected, store.state.first().installTarget)
        assertEquals(42, UpdateDataStore(preferences).state.first().installSessionId)
        store.clearAvailableThrough(selected.versionCode)
        val state = store.state.first()
        assertEquals(UpdateInstallStatus.Idle, state.installStatus)
        assertEquals(null, state.installSessionId)
        assertEquals(null, state.installTarget)
        assertEquals(newer, state.available)
    }

    @Test
    fun onboardingExitBaselinesAFreshInstallAndLaterAndroidUpgradeStaysPendingUntilAcknowledged() = runTest {
        val store = UpdateDataStore(preferences)
        val original = InstalledPackageInfo("1.8.0", 1_008_000, emptySet(), 10, 10)
        assertEquals(null, store.observeInstalledRelease(original, hasPriorSetup = false, onboardingComplete = false))
        assertEquals(null, store.observeInstalledRelease(original, hasPriorSetup = true, onboardingComplete = true))
        val newer = original.copy(versionName = "1.9.0", versionCode = 1_009_000, lastUpdateTimeMillis = 20)
        assertEquals("v1.9.0", store.observeInstalledRelease(newer, hasPriorSetup = true, onboardingComplete = true))
        val restarted = UpdateDataStore(preferences)
        assertEquals("v1.9.0", restarted.observeInstalledRelease(newer, hasPriorSetup = true, onboardingComplete = true))
        restarted.acknowledgeInstalledRelease("v1.9.0")
        assertEquals(null, UpdateDataStore(preferences).observeInstalledRelease(
            newer.copy(lastUpdateTimeMillis = 30), hasPriorSetup = true, onboardingComplete = true,
        ))
    }

    @Test
    fun legacyReplacementIsRecognizedOnlyWithPriorLocalSetupAndWaitsForOnboarding() = runTest {
        val store = UpdateDataStore(preferences)
        val installed = InstalledPackageInfo("1.8.0", 1_008_000, emptySet(), 10, 20)
        assertEquals(null, store.observeInstalledRelease(installed, hasPriorSetup = true, onboardingComplete = false))
        assertEquals("v1.8.0", store.observeInstalledRelease(installed, hasPriorSetup = true, onboardingComplete = true))
    }

    @Test
    fun rolloutWithoutPriorSetupAndFailedInstallerHandoffDoNotQualify() = runTest {
        val store = UpdateDataStore(preferences)
        val installed = InstalledPackageInfo("1.8.0", 1_008_000, emptySet(), 10, 20)
        val target = AvailableUpdate("v1.9.0", "1.9.0", 1_009_000, "Release", "", "app.apk",
            "https://example.test/app.apk", "https://example.test/app.apk.sha256")
        assertEquals(null, store.observeInstalledRelease(installed, hasPriorSetup = false, onboardingComplete = false))
        assertEquals(null, store.observeInstalledRelease(installed, hasPriorSetup = true, onboardingComplete = true))
        store.markInstallStarted(target, sessionId = 42)
        assertEquals(null, store.observeInstalledRelease(installed, hasPriorSetup = true, onboardingComplete = true))
        store.markInstallFailed(target.tag, "Canceled")
        assertEquals(null, store.observeInstalledRelease(installed, hasPriorSetup = true, onboardingComplete = true))
    }

    @Test
    fun structuredPresentationSurvivesStateRoundTripAndLegacyBodyIsSanitized() = runTest {
        val notes = ReleaseNotesPresentation(
            schemaVersion = ReleaseNotesContract.SCHEMA_VERSION,
            tag = "v1.8.0",
            sections = listOf(
                ReleaseNoteSection("features", "Features", listOf("A readable update.")),
            ),
        )
        val update = AvailableUpdate(
            tag = "v1.8.0",
            versionName = "1.8.0",
            versionCode = 1_008_000L,
            releaseName = "Backlogium 1.8.0",
            releaseNotes = "## Changed\n* fix: Keep offline progress by @user",
            apkName = "Backlogium-1.8.0.apk",
            apkUrl = "https://example.test/app.apk",
            checksumUrl = "https://example.test/app.sha256",
            structuredNotes = notes,
            history = listOf(
                ReleaseHistoryEntry("v1.8.0", "v1.7.0", structuredNotes = notes),
                ReleaseHistoryEntry("v1.7.0", legacyNotes = "## Changed\n* Reading offline"),
            ),
            historyComplete = true,
        )
        val store = UpdateDataStore(preferences)

        store.recordCheck(1L, update.tag, update)

        val restored = store.state.first().available
        assertNotNull(restored)
        assertEquals(notes, restored?.structuredNotes)
        assertEquals("Keep offline progress", restored?.releaseNotes)
        assertEquals(true, restored?.historyComplete)
        assertEquals(notes, restored?.releaseHistory?.first()?.structuredNotes)
        assertEquals("Reading offline", restored?.releaseHistory?.last()?.legacyNotes)
    }
}
