package com.example.backlogium.data.remote

import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Response
import retrofit2.SkipCallbackExecutor
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Streaming

/** Public storefront requests without a Steam API key, account ID, or login. */
interface SteamSaleApi {
    @SkipCallbackExecutor // The callback reads the streamed body; keep it off Android's main thread.
    @Streaming
    @GET("https://store.steampowered.com/")
    fun storefront(): Call<ResponseBody>

    @GET("IStoreBrowseService/GetItems/v1/")
    suspend fun offers(@Query("input_json") input: String): Response<JsonObject>
}
