package com.example.backlogium.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import com.example.backlogium.data.credentials.AccountChangeMarkerStore
import com.example.backlogium.data.credentials.JevKeyStore
import com.example.backlogium.data.diagnostics.RedactingTimingInterceptor
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.SettingsDataStore
import com.example.backlogium.data.local.dao.GameTagCacheDao
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.data.remote.JevApi
import com.example.backlogium.data.remote.SteamStorePageApi
import com.example.backlogium.data.remote.dto.JevAnswerDto
import com.example.backlogium.data.remote.dto.JevRequest
import com.example.backlogium.data.remote.dto.JevResponse
import com.example.backlogium.data.remote.dto.JevUsageDto
import com.example.backlogium.data.remote.dto.StoreAppData
import com.example.backlogium.data.remote.dto.StoreAppDetails
import com.example.backlogium.di.NetworkModule
import com.example.backlogium.domain.TagSource
import com.example.backlogium.work.TagEnrichmentScheduler
import com.example.backlogium.work.TagEnrichmentWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockWebServer
import org.robolectric.RuntimeEnvironment
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.Collections

/** The shipped store needs the Android Keystore, so `EncryptedCredentialStoreTest` runs on a device. */
internal class InMemoryJevKeyStore(var key: String? = null) : JevKeyStore {
    /** Thrown when a key is saved, like by a damaged Android Keystore. */
    var writeFailure: Exception? = null

    override suspend fun readJevKey() = key
    override suspend fun writeJevKey(key: String) {
        writeFailure?.let { throw it }
        this.key = key
    }
    override suspend fun clearJevKey() { key = null }
}

/** One file per test would add nothing here, and the app's file outlives Robolectric's temporary folders. */
internal class InMemoryPreferences : DataStore<Preferences> {
    private val mutex = Mutex()
    override val data = MutableStateFlow(emptyPreferences())
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        mutex.withLock { transform(data.value).also { data.value = it } }
}

/** The app's own client and JSON rules, with [server] in place of TypeSafe. */
internal fun jevApi(server: MockWebServer): JevApi = Retrofit.Builder()
    .baseUrl(server.url("/"))
    .client(NetworkModule.provideOkHttpClient(RedactingTimingInterceptor()))
    .addConverterFactory(NetworkModule.provideJson().asConverterFactory("application/json".toMediaType()))
    .build()
    .create(JevApi::class.java)

/** True when [text] contains six or more characters in a row from this key. */
internal fun String.leaksInto(text: String): Boolean = windowed(6).any { it in text }

internal object JevTestAnswers {
    /** TypeSafe's complete answer, with [probabilities] by question id and [others] for the rest. */
    fun answerJson(probabilities: Map<String, Double> = emptyMap(), others: Double = 0.02): String {
        val answers = JevTagQuestions.all.joinToString(",") {
            """"${it.id}":{"type":"noul","noul":${probabilities[it.id] ?: others}}"""
        }
        return """{"model":"jev-1.16.0","answers":{$answers},"usage":{"input_tokens":1150,"output_tokens":43}}"""
    }
}

/** TypeSafe with scripted replies. Records the name of every game it was asked about. */
internal class FakeJevApi : JevApi {
    val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val states: MutableList<String> = Collections.synchronizedList(mutableListOf())
    var reply: suspend (game: String) -> Response<JevResponse> = { answer() }

    /** The answer to a key check. */
    var keyStatus = 200

    override suspend fun checkKey(authorization: String): Response<Unit> =
        if (keyStatus == 200) Response.success(Unit) else Response.error(keyStatus, "".toResponseBody())

    override suspend fun ask(authorization: String, request: JevRequest): Response<JevResponse> {
        val game = request.state.lineSequence().first().removePrefix("Game: ")
        states += request.state
        asked += game
        return reply(game)
    }

    companion object {
        /** A complete answer that gives the game the tags with [ids]. */
        fun answer(vararg ids: String): Response<JevResponse> = Response.success(
            JevResponse(
                JevTagQuestions.MODEL,
                JevTagQuestions.all.associate { it.id to JevAnswerDto(if (it.id in ids) 0.9 else 0.1) },
                JevUsageDto(inputTokens = 1_150, outputTokens = 43),
            ),
        )

        fun error(status: Int, retryAfter: String? = null): Response<JevResponse> = Response.error(
            "".toResponseBody(),
            okhttp3.Response.Builder().code(status).message("").protocol(Protocol.HTTP_1_1)
                .headers(if (retryAfter == null) Headers.headersOf() else Headers.headersOf("Retry-After", retryAfter))
                .request(Request.Builder().url("https://api.typesafe.ai/").build()).build(),
        )
    }
}

/** Single Store pages. By default Steam shows none. */
internal class FakeStorePages : SteamStorePageApi {
    val asked = mutableListOf<Long>()
    var description: suspend (Long) -> String? = { null }

    override suspend fun page(
        appId: Long, filters: String, language: String, countryCode: String,
    ): Map<String, StoreAppDetails> {
        asked += appId
        val text = description(appId)
        return mapOf(appId.toString() to StoreAppDetails(text != null, StoreAppData(shortDescription = text)))
    }
}

/** Saves an answer that gives [game] the tags with [ids]. */
internal suspend fun GameTagCacheDao.saveJevAnswer(
    game: Long,
    vararg ids: String,
    at: Long,
    questions: Int = JevTagQuestions.VERSION,
    model: String = JevTagQuestions.MODEL,
) {
    val probabilities = JevTagQuestions.all.associate { it.id to if (it.id in ids) 0.9 else 0.1 }
    saveAnswer(TagSource.JEV.key, game, JevAnswerCodec.encode(JevAnswer(model, questions, probabilities)), at)
}

/** The real Jev lookup over one in-memory library, with Steam and TypeSafe replaced. */
internal class JevTestBed(val settings: SettingsDataStore) {
    private val context = RuntimeEnvironment.getApplication()
    val db: BacklogiumDatabase = tagTestDatabase()
    val cache: GameTagCacheDao = db.gameTagCacheDao()
    val time = TagTestTime()
    val steam = LibraryTagApi()
    val pages = FakeStorePages()
    val typeSafe = FakeJevApi()
    val keys = InMemoryJevKeyStore("the-key")

    /** The connected Steam account. */
    var account = "76561198000000000"
    val credentials = object : CredentialsProvider {
        override suspend fun currentCredentials() = CredentialsState.Configured("steam-key", account)
    }
    private val guard = RoomAccountDataWriteGuard(db, AccountChangeMarkerStore(context), credentials)
    val tags = GameTagRepository(cache, settings, TagEnrichmentScheduler(context), time)
    val usage = JevUsageCounter(InMemoryPreferences(), keys, time)
    val jev = JevRepository(keys, typeSafe, cache, tags, usage, time)
    val lookup = JevTagLookup(
        cache, GameDescriptionSource(steam, pages), JevTagDataSource(typeSafe, usage, time), keys, settings, guard,
        RoomDatabaseTransactionScope(db), time,
    )

    /** A library of [games], named "Game 1" and so on, with Jev as the chosen source. */
    suspend fun chooseJevFor(games: Iterable<Long>) {
        db.playerProfileDao().upsert(PlayerProfile(steamId = account))
        db.gameDao().upsertAll(games.map { tagTestGame(it) })
        settings.setTagSource(TagSource.JEV)
    }

    suspend fun saveAnswer(game: Long, vararg ids: String, at: Long = time.now, questions: Int = JevTagQuestions.VERSION) =
        cache.saveJevAnswer(game, *ids, at = at, questions = questions)

    /** The background job, with the lookups of both sources. */
    fun worker(): TagEnrichmentWorker = TestListenableWorkerBuilder<TagEnrichmentWorker>(context)
        .setWorkerFactory(object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, params: WorkerParameters) =
                TagEnrichmentWorker(
                    appContext, params, tags, SteamTagLookup(cache, SteamTagDataSource(steam), settings, time), lookup,
                )
        }).build()

    fun close() = db.close()
}
