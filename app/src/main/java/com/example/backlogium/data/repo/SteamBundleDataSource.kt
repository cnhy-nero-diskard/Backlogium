package com.example.backlogium.data.repo

import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

internal data class StoreBrowseFetch(val body: JsonObject?, val observedAt: Long, val retryAt: Long? = null)

@Singleton
class SteamBundleDataSource @Inject constructor(
    private val client: OkHttpClient,
    private val sales: SteamSaleDataSource,
    private val time: TimeProvider,
) {
    internal suspend fun detectCountry(): String? = sales.detectCountry()

    internal suspend fun currency(country: String): StoreBrowseFetch =
        read("GetPriceStops", buildJsonObject { put("country_code", country) }.toString())

    internal suspend fun items(ids: List<Long>, country: String, type: StoreBrowseItemType): StoreBrowseFetch =
        read("GetItems", offerRequest(ids, country, type))

    private suspend fun read(endpoint: String, input: String): StoreBrowseFetch =
        suspendCancellableCoroutine { continuation ->
            val url = STORE_BROWSE.newBuilder()
                .addPathSegment(endpoint).addPathSegment("v1").addPathSegment("")
                .addQueryParameter("input_json", input).build()
            val call = client.newCall(Request.Builder().url(url).build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resume(StoreBrowseFetch(null, time.nowMillis()))
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        val observedAt = time.nowMillis()
                        val retryAt = response.header("Retry-After")?.let { retryAt(it, observedAt) }
                        continuation.resume(StoreBrowseFetch(response.readJson(observedAt), observedAt, retryAt))
                    }
                }
            })
        }

    private fun Response.readJson(now: Long): JsonObject? {
        if (!isSuccessful || !headers.areFreshStoreBrowseHeaders(now)) return null
        val source = body ?: return null
        if (source.contentLength() > MAX_RESPONSE_BYTES) return null
        return try {
            val bytes = source.byteStream().readNBytes(MAX_RESPONSE_BYTES + 1)
            if (bytes.size > MAX_RESPONSE_BYTES) null else Json.decodeFromString<JsonObject>(bytes.decodeToString())
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    private fun retryAt(value: String, now: Long): Long? {
        val seconds = value.toLongOrNull()
        return if (seconds != null && seconds >= 0) {
            now + seconds.coerceAtMost((Long.MAX_VALUE - now) / 1_000) * 1_000
        } else {
            parseStoreHttpDate(value)?.takeIf { it > now }
        }
    }

    internal companion object {
        private val STORE_BROWSE = "https://api.steampowered.com/IStoreBrowseService/".toHttpUrl()
        const val MAX_RESPONSE_BYTES = 1_048_576
        const val BATCH_SIZE = 50
    }
}
