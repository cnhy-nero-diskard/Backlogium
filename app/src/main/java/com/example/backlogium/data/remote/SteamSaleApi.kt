package com.example.backlogium.data.remote

import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Streaming

/** Public storefront requests without a Steam API key, account ID, or login. */
interface SteamSaleApi {
    @Streaming
    @GET("https://store.steampowered.com/")
    suspend fun storefront(): Response<ResponseBody>

    @GET("IStoreBrowseService/GetItems/v1/")
    suspend fun offers(@Query("input_json") input: String): Response<JsonObject>

    @GET("https://store.steampowered.com/api/packagedetails")
    suspend fun packagePrice(
        @Query("packageids") packageId: Long,
        @Query("cc") country: String,
    ): Response<JsonObject>
}
