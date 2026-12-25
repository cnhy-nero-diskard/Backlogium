package com.example.backlogium.data.remote

import com.example.backlogium.data.remote.dto.JevRequest
import com.example.backlogium.data.remote.dto.JevResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * TypeSafe's API, on `https://api.typesafe.ai/`, where the player's own key pays for each question
 * to Jev. The key travels only in the `Authorization` header: the shared client logs a request's
 * address and never its headers.
 */
interface JevApi {
    /** The models a key may use. Free, uses nothing from the library, and refuses an unknown key. */
    @GET("v1/models")
    suspend fun checkKey(@Header("Authorization") authorization: String): Response<Unit>

    /** Answers every question in [request] and charges for it once. */
    @POST("v1/systemone")
    suspend fun ask(@Header("Authorization") authorization: String, @Body request: JevRequest): Response<JevResponse>
}
