package com.example.backlogium.data.repo

import com.example.backlogium.data.credentials.JevKeyStore
import com.example.backlogium.data.credentials.maskCredential
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.data.remote.JevApi
import com.example.backlogium.domain.JevGames
import com.example.backlogium.domain.JevUsage
import com.example.backlogium.domain.TagSource
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** What TypeSafe said about a key that the player entered. */
enum class JevKeyCheck {
    ACCEPTED,
    REJECTED,

    /** The check could not be completed, which says nothing about the key. */
    UNREACHABLE,

    /** TypeSafe accepted the key, but it could not be encrypted or written on this device. */
    NOT_SAVED,
}

/** The player's connection to Jev, the AI model that can judge tags instead of Steam's players. */
@Singleton
class JevRepository @Inject constructor(
    private val keys: JevKeyStore,
    private val api: JevApi,
    private val cache: GameTagCacheDao,
    private val tags: GameTagRepository,
    private val counter: JevUsageCounter,
    private val time: TimeProvider,
) {
    private val savedKey = MutableStateFlow<String?>(null)

    /** The saved key with only its last characters readable, or null while Jev is not connected. */
    val maskedKey: Flow<String?> = savedKey.onStart { savedKey.value = keys.readJevKey()?.let(::maskCredential) }

    val games: Flow<JevGames> = flow { emitAll(cache.observeJevCounts(time.nowMillis() - TAG_REFRESH_MILLIS)) }
        .map { JevGames(due = it.due, answered = it.answered, unchanged = it.unchanged) }

    /** The tokens that TypeSafe has reported to this device. */
    val usage: Flow<JevUsage> = counter.usage

    /**
     * Saves [entered] once TypeSafe has accepted it. Until then an earlier key stays in place. If Jev
     * is in use, the lookup goes on with the new key.
     */
    suspend fun connect(entered: String): JevKeyCheck {
        val key = entered.trim()
        val result = check(key)
        if (result != JevKeyCheck.ACCEPTED) return result
        return withContext(NonCancellable) {
            val isNew = keys.readJevKey() != key
            if (!save(key)) return@withContext JevKeyCheck.NOT_SAVED
            if (isNew) counter.startKey()
            savedKey.value = maskCredential(key)
            if (tags.source.first() == TagSource.JEV) tags.tryAgain()
            JevKeyCheck.ACCEPTED
        }
    }

    /** The Android Keystore can throw checked and unchecked exceptions, so any failure counts. */
    private suspend fun save(key: String): Boolean = try {
        keys.writeJevKey(key)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Timber.w("The TypeSafe key could not be saved: %s", failure.javaClass.simpleName)
        false
    }

    /** The player has confirmed the cost of a new answer for one game. The saved one stays until then. */
    suspend fun askAgain(appId: Long) = askAgain { now -> cache.askJevAgain(appId, now) }

    /** The same for every visible game with an answer. [confirmedGames] includes games that are due anyway. */
    suspend fun askAgainAboutAll(confirmedGames: Int) = askAgain { now ->
        cache.askJevAgainAboutAll(now)
        tags.confirmCost(confirmedGames)
    }

    /** The player has confirmed the cost of the games that a restore left for Jev. */
    suspend fun goOnAfterRestore(confirmedGames: Int) = withContext(NonCancellable) {
        tags.confirmCost(confirmedGames)
        tags.lookUpNext()
    }

    private suspend fun askAgain(mark: suspend (Long) -> Unit) = withContext(NonCancellable) {
        if (tags.source.first() == TagSource.JEV) {
            mark(time.nowMillis())
            tags.lookUpNext()
        }
    }

    /**
     * Deletes the key and every answer from Jev. The key goes first, because an answer is saved only
     * while there is one: a late answer cannot return after its row was deleted.
     */
    suspend fun disconnect() = withContext(NonCancellable) {
        if (tags.source.first() == TagSource.JEV) tags.choose(TagSource.OFF)
        keys.clearJevKey()
        savedKey.value = null
        cache.deleteSource(TagSource.JEV.key)
    }

    /** Only the status is used. An error text could repeat the key, so it is dropped unread. */
    private suspend fun check(key: String): JevKeyCheck {
        // No key contains such characters, and a header cannot carry them.
        if (key.isEmpty() || key.any { it !in '!'..'~' }) return JevKeyCheck.REJECTED
        val status = try {
            api.checkKey(jevAuthorization(key)).code()
        } catch (_: IOException) {
            return JevKeyCheck.UNREACHABLE
        }
        return when (status) {
            in 200..299 -> JevKeyCheck.ACCEPTED
            401, 403 -> JevKeyCheck.REJECTED
            else -> JevKeyCheck.UNREACHABLE
        }
    }
}

internal fun jevAuthorization(key: String): String = "Bearer $key"
