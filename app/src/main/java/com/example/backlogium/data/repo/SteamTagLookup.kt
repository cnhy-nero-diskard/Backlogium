package com.example.backlogium.data.repo

import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.domain.TagSource
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** How one run of a tag lookup ended. */
enum class TagLookupResult {
    /** Every game that was due has an answer or a refusal. */
    FINISHED,

    /** A temporary problem. The answers so far are saved, and a later run goes on from there. */
    FAILED,

    /** The player chose something else in the meantime, so there is nothing left to do. */
    STOPPED,
}

/** Asks Steam for the tags of library games that have none, or whose tags are out of date. */
class SteamTagLookup @Inject constructor(
    private val cache: GameTagCacheDao,
    private val steam: SteamTagDataSource,
    private val settings: SettingsDataStore,
    private val time: TimeProvider,
) {
    suspend fun run(onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }): TagLookupResult {
        val due = cache.dueForSteam(outdatedAt = time.nowMillis() - TAG_REFRESH_MILLIS)
        if (due.isEmpty()) return TagLookupResult.FINISHED
        if (!isChosen()) return TagLookupResult.STOPPED
        val names = steam.tagNames() ?: return TagLookupResult.FAILED

        var done = 0
        for (batch in due.chunked(MAX_STORE_ITEMS_PER_REQUEST)) {
            onProgress(done, due.size)
            delay(STEAM_REQUEST_SPACING_MILLIS)
            if (!isChosen()) return TagLookupResult.STOPPED
            save(steam.tagsFor(batch, names) ?: return TagLookupResult.FAILED)
            done += batch.size
        }
        onProgress(done, due.size)
        return TagLookupResult.FINISHED
    }

    private suspend fun save(answers: Map<Long, SteamTagAnswer>) {
        val tags = mutableMapOf<Long, String>()
        val refused = mutableListOf<Long>()
        for ((appId, answer) in answers) when (answer) {
            is SteamTagAnswer.Tags -> tags[appId] = SteamTagCodec.encode(answer.tags)
            SteamTagAnswer.Refused -> refused += appId
        }
        cache.saveBatch(TagSource.STEAM.key, tags, refused, time.nowMillis())
    }

    private suspend fun isChosen() = settings.tagSourceFlow.first() == TagSource.STEAM
}

/** Steam's tags are refreshed, and a refused game is asked about again, after this long. */
internal const val TAG_REFRESH_MILLIS = 30L * 24 * 60 * 60 * 1000

internal const val STEAM_REQUEST_SPACING_MILLIS = 500L
