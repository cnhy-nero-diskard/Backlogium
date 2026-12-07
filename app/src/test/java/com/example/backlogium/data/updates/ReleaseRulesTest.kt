package com.example.backlogium.data.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseRulesTest {
    @Test
    fun newerReleaseWithMatchingChecksumIsOfferable() {
        val update = release("v1.8.0").toAvailableUpdate(installedVersionCode = 1_007_000L)

        assertEquals("v1.8.0", update?.tag)
        assertEquals("1.8.0", update?.versionName)
        assertEquals("app-release.apk.sha256", update?.checksumUrl?.substringAfterLast('/'))
    }

    @Test
    fun equalAndOlderReleasesAreNotOfferable() {
        assertNull(release("v1.7.0").toAvailableUpdate(1_007_000L))
        assertNull(release("v1.6.9").toAvailableUpdate(1_007_000L))
    }

    @Test
    fun draftsPrereleasesInvalidTagsAndMissingAssetsAreNotOfferable() {
        assertNull(release("v1.8.0", draft = true).toAvailableUpdate(1L))
        assertNull(release("v1.8.0", prerelease = true).toAvailableUpdate(1L))
        assertNull(release("release-1.8.0").toAvailableUpdate(1L))
        assertNull(release("v1.8.0", includeApk = false).toAvailableUpdate(1L))
        assertNull(release("v1.8.0", includeChecksum = false).toAvailableUpdate(1L))
    }

    @Test
    fun historyUsesNumericPredecessorsAndIncludesPublishedReleasesWithoutInstallAssets() {
        val catalog = listOf(
            release("v2.1.0", includeApk = false),
            release("v1.21.1"),
            release("v2.10.0", draft = true),
            release("v2.0.0"),
            release("v3.0.0", prerelease = true),
            release("v1.22.0", includeChecksum = false),
            release("v1.21.0"),
            release("v2.1.0"),
            release("v1.21.9"),
            release("hltb-dataset-v99"),
        ).publishedAppReleases()

        assertEquals("v2.1.0", catalog.first().release.toAvailableUpdate(1L)?.tag)
        val history = catalog.releaseHistory(1_021_000L, 2_001_000L)
        assertEquals(listOf("v2.1.0", "v2.0.0", "v1.22.0", "v1.21.9", "v1.21.1"), history.map { it.tag })
        assertEquals(
            listOf(ReleaseChange.MINOR, ReleaseChange.MAJOR, ReleaseChange.MINOR, ReleaseChange.PATCH, ReleaseChange.PATCH),
            history.map { it.change },
        )
        assertEquals("v1.21.0", history.last().previousTag)
    }

    @Test
    fun oneNewerReleaseRemainsVisibleWithOrWithoutAKnownPredecessor() {
        val current = release("v1.9.0")
        val next = release("v1.10.0")
        val withPredecessor = listOf(current, next).publishedAppReleases().releaseHistory(1_009_000L, 1_010_000L)
        val withoutPredecessor = listOf(next).publishedAppReleases().releaseHistory(1_009_000L, 1_010_000L)
        assertEquals("v1.10.0", withPredecessor.single().tag)
        assertEquals(ReleaseChange.MINOR, withPredecessor.single().change)
        assertNull(withoutPredecessor.single().change)
    }

    @Test
    fun savedDeferralsAndAnnouncementsAreScopedToTheirVersions() {
        val older = release("v1.8.0").toAvailableUpdate(1L)
        val newer = release("v1.9.0").toAvailableUpdate(1L)
        assertFalse(AppUpdateState(available = older, declinedTag = "v1.8.0").canAnnounce("v1.8.0"))
        val state = AppUpdateState(available = newer, declinedTags = setOf("v1.8.0"), announcedTags = setOf("v1.7.0"))
        assertTrue(state.canAnnounce("v1.9.0"))
        assertFalse(state.copy(available = older).canAnnounce("v1.8.0"))
    }

    @Test
    fun automaticChecksUseTwentyHourGuardButManualChecksAlwaysRun() {
        val now = 100L * 60L * 60L * 1_000L
        val justChecked = now - 19L * 60L * 60L * 1_000L
        val due = now - 21L * 60L * 60L * 1_000L

        assertFalse(UpdateCheckPolicy.shouldRun(justChecked, now, force = false))
        assertTrue(UpdateCheckPolicy.shouldRun(due, now, force = false))
        assertTrue(UpdateCheckPolicy.shouldRun(justChecked, now, force = true))
    }

    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
        includeApk: Boolean = true,
        includeChecksum: Boolean = true,
    ) = GitHubReleaseDto(
        tagName = tag,
        name = "Backlogium $tag",
        body = "Notes for $tag",
        draft = draft,
        prerelease = prerelease,
        assets = buildList {
            if (includeApk) {
                add(
                    GitHubReleaseAssetDto(
                        name = "app-release.apk",
                        browserDownloadUrl = "https://example.test/app-release.apk",
                        size = 10L,
                    ),
                )
            }
            if (includeChecksum) {
                add(
                    GitHubReleaseAssetDto(
                        name = "app-release.apk.sha256",
                        browserDownloadUrl = "https://example.test/app-release.apk.sha256",
                        size = 64L,
                    ),
                )
            }
        },
    )
}
