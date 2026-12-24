package com.example.backlogium.data.remote

import com.example.backlogium.data.remote.dto.StoreItemsResponse
import com.example.backlogium.data.remote.dto.TagListResponse
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * The requests behind game tags, on `https://api.steampowered.com/`. They take no Steam Web API key
 * and no Steam ID: Steam learns app ids and nothing about the player.
 */
interface SteamTagApi {
    /** The name of every tag. [getStoreItems] identifies tags by number only. */
    @GET("IStoreService/GetTagList/v1/")
    suspend fun getTagList(@Query("language") language: String = "english"): TagListResponse

    /** Store details for up to 100 apps. [inputJson] says which apps and which details. */
    @GET("IStoreBrowseService/GetItems/v1/")
    suspend fun getStoreItems(@Query("input_json") inputJson: String): StoreItemsResponse
}
