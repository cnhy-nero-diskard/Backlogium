package com.example.backlogium.data.updates

internal data class PublishedAppRelease(
    val release: GitHubReleaseDto,
    val version: ParsedReleaseVersion,
)

internal fun Iterable<GitHubReleaseDto>.publishedAppReleases(): List<PublishedAppRelease> =
    filterNot { it.draft || it.prerelease }
        .mapNotNull { release -> ReleaseVersion.parse(release.tagName)?.let { PublishedAppRelease(release, it) } }
        .groupBy { it.version.versionCode }
        .toSortedMap(compareByDescending { it })
        .values
        .map { copies -> copies.firstOrNull { it.release.installAssets() != null } ?: copies.first() }

internal fun List<PublishedAppRelease>.releaseHistory(
    installedVersionCode: Long,
    targetVersionCode: Long,
): List<ReleaseHistoryEntry> = mapIndexedNotNull { index, (release, version) ->
    if (version.versionCode <= installedVersionCode || version.versionCode > targetVersionCode) {
        return@mapIndexedNotNull null
    }
    release.toHistoryEntry(version, previousTag = getOrNull(index + 1)?.version?.tag)
}

internal fun GitHubReleaseDto.toHistoryEntry(
    version: ParsedReleaseVersion,
    previousTag: String? = null,
) = ReleaseHistoryEntry(
    tag = version.tag,
    previousTag = previousTag,
    legacyNotes = sanitizeLegacyReleaseBody(body.orEmpty()),
    structuredNotesUrl = assets.firstOrNull {
        it.name == "Backlogium-${version.versionName}-release-notes.json" &&
            it.browserDownloadUrl.isNotBlank()
    }?.browserDownloadUrl,
)

/** Converts a GitHub response into an offerable release without doing network or Android work. */
fun GitHubReleaseDto.toAvailableUpdate(installedVersionCode: Long): AvailableUpdate? {
    if (draft || prerelease) return null
    val version = ReleaseVersion.parse(tagName) ?: return null
    if (version.versionCode <= installedVersionCode) return null

    val (apk, checksum) = installAssets() ?: return null
    val notes = toHistoryEntry(version)

    return AvailableUpdate(
        tag = version.tag,
        versionName = version.versionName,
        versionCode = version.versionCode,
        releaseName = name.orEmpty().ifBlank { version.versionName },
        releaseNotes = notes.legacyNotes,
        apkName = apk.name,
        apkUrl = apk.browserDownloadUrl,
        checksumUrl = checksum.browserDownloadUrl,
        structuredNotesUrl = notes.structuredNotesUrl,
    )
}

private fun GitHubReleaseDto.installAssets(): Pair<GitHubReleaseAssetDto, GitHubReleaseAssetDto>? {
    val apk = assets.firstOrNull {
        it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
    } ?: return null
    val checksum = assets.firstOrNull {
        it.name == "${apk.name}.sha256" && it.browserDownloadUrl.isNotBlank()
    } ?: return null
    return apk to checksum
}

fun shouldNotifyForUpdate(updateTag: String, declinedTag: String?): Boolean =
    updateTag != declinedTag

object UpdateCheckPolicy {
    const val AUTOMATIC_INTERVAL_MILLIS = 24L * 60L * 60L * 1_000L
    const val AUTOMATIC_GUARD_MILLIS = 20L * 60L * 60L * 1_000L

    /** Manual checks always run; the periodic worker uses the 20-hour guard. */
    fun shouldRun(lastAttemptAtMillis: Long?, nowMillis: Long, force: Boolean): Boolean {
        if (force || lastAttemptAtMillis == null) return true
        return nowMillis - lastAttemptAtMillis >= AUTOMATIC_GUARD_MILLIS
    }
}
