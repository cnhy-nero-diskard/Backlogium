package com.example.backlogium.data.repo

import com.example.backlogium.data.credentials.JevKeyStore
import com.example.backlogium.data.diagnostics.RedactingTimingInterceptor
import com.example.backlogium.data.remote.JevApi
import com.example.backlogium.di.NetworkModule
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockWebServer
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** The shipped store needs the Android Keystore, so `EncryptedCredentialStoreTest` runs on a device. */
internal class InMemoryJevKeyStore(var key: String? = null) : JevKeyStore {
    override suspend fun readJevKey() = key
    override suspend fun writeJevKey(key: String) { this.key = key }
    override suspend fun clearJevKey() { key = null }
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
