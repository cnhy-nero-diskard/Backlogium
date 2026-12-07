package com.example.backlogium.data.updates

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

interface InstalledReleaseHighlights {
    suspend fun pendingTag(hasPriorSetup: Boolean, onboardingComplete: Boolean): String?
    suspend fun notes(tag: String): ReleaseHistoryEntry
    suspend fun acknowledge(tag: String)
}

@Singleton
class InstalledReleaseRepository internal constructor(
    private val installedPackage: InstalledPackageInfoProvider,
    private val store: UpdateDataStore,
    private val api: GitHubReleaseApi,
    private val readEmbeddedNotes: suspend () -> String?,
) : InstalledReleaseHighlights {
    @Inject constructor(
        @ApplicationContext context: Context,
        installedPackage: InstalledPackageInfoProvider,
        store: UpdateDataStore,
        api: GitHubReleaseApi,
    ) : this(installedPackage, store, api, {
        withContext(Dispatchers.IO) {
            runCatching { context.assets.open("release-notes.json").use { it.readBoundedReleaseNotes() } }.getOrNull()
        }
    })

    override suspend fun pendingTag(hasPriorSetup: Boolean, onboardingComplete: Boolean): String? {
        val installed = runCatching { installedPackage.installed() }.getOrNull() ?: return null
        return store.observeInstalledRelease(installed, hasPriorSetup, onboardingComplete)
    }

    override suspend fun notes(tag: String): ReleaseHistoryEntry {
        val version = ReleaseVersion.parse(tag) ?: return ReleaseHistoryEntry(tag)
        val embedded = readEmbeddedNotes()?.let { parseStructuredReleaseNotes(it, tag) }
        if (embedded != null) return ReleaseHistoryEntry(tag, structuredNotes = embedded)

        val saved = store.state.first()
        val retained = (listOfNotNull(saved.retainedInstalledNotes) +
            saved.installTarget?.releaseHistory.orEmpty() + saved.available?.releaseHistory.orEmpty())
            .filter { it.tag == tag }
        retained.firstOrNull { it.structuredNotes?.validatedFor(tag) != null }?.let { return it }
        retained.firstOrNull { it.releaseNoteSections().isNotEmpty() }?.let { return it }

        return try {
            val release = api.releaseByTag(tag)
            if (release.tagName != tag || release.draft || release.prerelease) return ReleaseHistoryEntry(tag)
            api.loadStructuredNotes(release.toHistoryEntry(version)).also {
                if (it.releaseNoteSections().isNotEmpty()) store.retainInstalledNotes(it)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            ReleaseHistoryEntry(tag, notesRetryable = true)
        }
    }

    override suspend fun acknowledge(tag: String) = store.acknowledgeInstalledRelease(tag)
}
