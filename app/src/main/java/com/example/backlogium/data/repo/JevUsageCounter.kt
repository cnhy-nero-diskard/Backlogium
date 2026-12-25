package com.example.backlogium.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.backlogium.data.credentials.JevKeyStore
import com.example.backlogium.domain.JevTokens
import com.example.backlogium.domain.JevUsage
import com.example.backlogium.domain.TimeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.jevUsageDataStore by preferencesDataStore(
    name = "jev_usage",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Adds up the tokens that TypeSafe reports with its replies, for the current key and for all keys.
 *
 * It has a file of its own because a lookup gets several replies a second, and each write to the
 * settings file would wake up every screen that reads a setting. The numbers belong to the player's
 * TypeSafe account and this device, so neither an account change nor a disconnect clears them.
 */
@Singleton
class JevUsageCounter internal constructor(
    private val preferences: DataStore<Preferences>,
    private val keys: JevKeyStore,
    private val time: TimeProvider,
) {
    @Inject constructor(@ApplicationContext context: Context, keys: JevKeyStore, time: TimeProvider) :
        this(context.jevUsageDataStore, keys, time)

    private val currentKey = Sum("key")
    private val allKeys = Sum("total")

    val usage: Flow<JevUsage> =
        preferences.data.map { JevUsage(currentKey = currentKey.read(it), allKeys = allKeys.read(it)) }

    /** A new key has been saved. It starts at 0, and the total goes on. */
    suspend fun startKey() = write {
        currentKey.clear(it)
        currentKey.add(it, JevTokens())
        allKeys.add(it, JevTokens())
    }

    /** Counts one reply to a request that was sent with [key]. */
    suspend fun count(key: String, tokens: JevTokens) = write {
        allKeys.add(it, tokens)
        // Checked during the write, so a late reply to a replaced key never counts for the new one.
        if (keys.readJevKey() == key) currentKey.add(it, tokens)
    }

    /** The tokens are used up already, so a cancelled lookup must still count them. A failure must not cost an answer. */
    private suspend fun write(change: suspend (MutablePreferences) -> Unit) = withContext(NonCancellable) {
        try {
            preferences.edit(change)
        } catch (failure: IOException) {
            Timber.w("Jev's token use could not be saved: %s", failure.javaClass.simpleName)
        }
        Unit
    }

    private inner class Sum(name: String) {
        private val input = longPreferencesKey("${name}_input")
        private val output = longPreferencesKey("${name}_output")
        private val since = longPreferencesKey("${name}_since")

        fun read(from: Preferences) = JevTokens(from[input] ?: 0, from[output] ?: 0, from[since])

        fun add(to: MutablePreferences, tokens: JevTokens) {
            to[input] = (to[input] ?: 0) + tokens.input
            to[output] = (to[output] ?: 0) + tokens.output
            to[since] = to[since] ?: time.nowMillis()
        }

        fun clear(from: MutablePreferences) {
            from.remove(input)
            from.remove(output)
            from.remove(since)
        }
    }
}
