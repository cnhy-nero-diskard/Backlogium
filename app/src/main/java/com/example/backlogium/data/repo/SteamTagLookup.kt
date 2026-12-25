package com.example.backlogium.data.repo

import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.domain.TagLookupResult
import com.example.backlogium.domain.TagSource
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Asks Steam for the tags of library games that have none, or whose tags are out of date. */
class SteamTagLookup @Inject constructor(
    private val cache: GameTagCacheDao,
    private val steam: SteamTagDataSource,
    private val settings: SettingsDataStore,
    private val time: TimeProvider,
) {
    /** Goes on until no game is due, so it also covers games that a sync adds in the meantime. */
    suspend fun run(onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }): TagLookupResult {
        val outdatedAt = time.nowMillis() - TAG_REFRESH_MILLIS
        val asked = mutableSetOf<Long>()
        var names: Map<Long, String>? = null
        while (true) {
            if (!isChosen()) return TagLookupResult.STOPPED
            val due = cache.dueForSteam(outdatedAt) - asked
            onProgress(asked.size, asked.size + due.size)
            if (due.isEmpty()) return TagLookupResult.FINISHED

            val tagNames = names ?: steam.tagNames() ?: return TagLookupResult.STEAM_UNREACHABLE
            names = tagNames
            delay(STEAM_REQUEST_SPACING_MILLIS)
            if (!isChosen()) return TagLookupResult.STOPPED
            val batch = due.take(MAX_STORE_ITEMS_PER_REQUEST)
            val answers = steam.tagsFor(batch, tagNames)
            if (answers == null || hasLostEveryTag(answers)) return TagLookupResult.STEAM_UNREACHABLE
            save(answers)
            asked += batch
        }
    }

    /**
     * True when no game has a tag, although at least one had some before. That is a fault at Steam and
     * not news about the games. Without earlier tags to compare with, a game may really have none.
     */
    private suspend fun hasLostEveryTag(answers: Map<Long, SteamTagAnswer>): Boolean {
        if (answers.values.any { it is SteamTagAnswer.Tags && it.tags.isNotEmpty() }) return false
        return answers.any { (appId, answer) -> answer is SteamTagAnswer.Tags && hadTags(appId) }
    }

    private suspend fun hadTags(appId: Long): Boolean {
        val saved = cache.find(TagSource.STEAM.key, appId)?.answerJson ?: return false
        return !SteamTagCodec.decodeOrNull(saved).isNullOrEmpty()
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
