package com.example.backlogium.data.updates

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response

class InstalledReleaseRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val tag = "v1.8.0"
    private val installed = InstalledPackageInfo("1.8.0", 1_008_000, emptySet(), 1, 2)
    private val packageInfo = object : InstalledPackageInfoProvider {
        override fun installed() = installed
        override fun archiveSignerDigests(apk: File): Set<String>? = error("unused")
    }

    @Test
    fun exactPackagedNotesWinOffline() = runTest {
        val api = FixtureApi()
        val repository = InstalledReleaseRepository(packageInfo, store(), api) { json(tag) }
        val notes = repository.notes(tag)
        assertEquals("A packaged highlight.", notes.structuredNotes?.firstUserFacingItem())
        assertTrue(api.requests.isEmpty())
    }

    @Test
    fun mismatchedAssetFallsBackToExactRetainedStructuredOrLegacyNotes() = runTest {
        val store = store()
        val api = FixtureApi()
        val repository = InstalledReleaseRepository(packageInfo, store, api) { json("v1.9.0") }
        val offer = AvailableUpdate(tag, "1.8.0", installed.versionCode, "Release",
            "## Changes\n* fix: Read notes offline by @user", "app.apk",
            "https://example.test/app.apk", "https://example.test/app.apk.sha256")
        store.recordCheck(1L, tag, offer)
        store.clearAvailableThrough(installed.versionCode)
        assertEquals(listOf("Read notes offline"), repository.notes(tag).releaseNoteSections().single().items)

        val retained = requireNotNull(parseStructuredReleaseNotes(json(tag), tag))
        store.retainInstalledNotes(ReleaseHistoryEntry(tag, structuredNotes = retained))
        assertEquals(retained, repository.notes(tag).structuredNotes)
        assertTrue(api.requests.isEmpty())
    }

    @Test
    fun missingAndWrongTagNotesUseOnlyTheInstalledReleasesExactLookup() = runTest {
        val store = store()
        store.retainInstalledNotes(ReleaseHistoryEntry("v1.7.0", legacyNotes = "A prior release"))
        val api = FixtureApi()
        val repository = InstalledReleaseRepository(packageInfo, store, api) { null }
        val offline = repository.notes(tag)
        assertTrue(offline.notesRetryable)
        assertTrue(offline.releaseNoteSections().isEmpty())

        api.response = GitHubReleaseDto(tagName = "v1.9.0", body = "Another release")
        assertTrue(repository.notes(tag).releaseNoteSections().isEmpty())

        api.response = GitHubReleaseDto(tagName = tag, body = "## Notes\n* fix: Retain release notes")
        assertEquals(listOf("Retain release notes"), repository.notes(tag).releaseNoteSections().single().items)
        api.response = null
        assertEquals(listOf("Retain release notes"), repository.notes(tag).releaseNoteSections().single().items)
        assertEquals(listOf(tag, tag, tag), api.requests)
    }

    private fun TestScope.store() = UpdateDataStore(
        PreferenceDataStoreFactory.create(scope = backgroundScope) { folder.root.resolve("updates.preferences_pb") },
    )

    private fun json(tag: String) = """
        {"schema_version":1,"tag":"$tag","sections":[
          {"key":"features","title":"Features","items":["A packaged highlight."]}
        ]}
    """.trimIndent()

    private class FixtureApi : GitHubReleaseApi {
        val requests = mutableListOf<String>()
        var response: GitHubReleaseDto? = null

        override suspend fun releaseByTag(tag: String): GitHubReleaseDto {
            requests += tag
            return response ?: throw IOException("offline")
        }

        override suspend fun releases(perPage: Int, page: Int): List<GitHubReleaseDto> = error("unused")
        override suspend fun structuredNotes(url: String): Response<ResponseBody> = error("unused")
    }
}
