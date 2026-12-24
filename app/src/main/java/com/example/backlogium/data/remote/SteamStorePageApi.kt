package com.example.backlogium.data.remote

import com.example.backlogium.data.remote.dto.StoreAppDetails
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * One game's Store page, on `https://store.steampowered.com/`, for its short description.
 * [SteamTagApi.getStoreItems] leaves the description out for about one game in twenty. Separate from
 * [SteamStoreApi], whose genre requests ask for other fields and no country.
 */
interface SteamStorePageApi {
    @GET("api/appdetails")
    suspend fun page(
        @Query("appids") appId: Long,
        @Query("filters") filters: String = "basic",
        @Query("l") language: String = "english",
        @Query("cc") countryCode: String = "US",
    ): Map<String, StoreAppDetails>
}
