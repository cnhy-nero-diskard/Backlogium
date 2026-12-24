package com.example.backlogium.di

import com.example.backlogium.BuildConfig
import com.example.backlogium.data.diagnostics.RedactingTimingInterceptor
import com.example.backlogium.data.hltb.HltbHttpClient
import com.example.backlogium.data.remote.CloudPresenceApi
import com.example.backlogium.data.remote.JevApi
import com.example.backlogium.data.remote.SteamApi
import com.example.backlogium.data.remote.SteamSaleApi
import com.example.backlogium.data.remote.SteamStoreApi
import com.example.backlogium.data.remote.SteamStorePageApi
import com.example.backlogium.data.remote.SteamTagApi
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import javax.inject.Named
import com.example.backlogium.data.updates.GitHubReleaseApi

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val STEAM_BASE_URL = "https://api.steampowered.com/"
    private const val STEAM_STORE_BASE_URL = "https://store.steampowered.com/"
    private const val GITHUB_BASE_URL = "https://api.github.com/"
    private const val TYPESAFE_BASE_URL = "https://api.typesafe.ai/"

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(timingInterceptor: RedactingTimingInterceptor): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(timingInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(json: Json, client: OkHttpClient): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(STEAM_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton

    fun provideSteamApi(retrofit: Retrofit): SteamApi = retrofit.create(SteamApi::class.java)

    @Provides
    @Singleton
    fun provideSteamSaleApi(retrofit: Retrofit): SteamSaleApi = retrofit.create(SteamSaleApi::class.java)

    @Provides
    @Singleton
    fun provideSteamTagApi(retrofit: Retrofit): SteamTagApi = retrofit.create(SteamTagApi::class.java)

    @Provides
    @Singleton
    fun provideSteamStoreApi(json: Json, client: OkHttpClient): SteamStoreApi =
        steamStoreRetrofit(json, client).create(SteamStoreApi::class.java)

    @Provides
    @Singleton
    fun provideSteamStorePageApi(json: Json, client: OkHttpClient): SteamStorePageApi =
        steamStoreRetrofit(json, client).create(SteamStorePageApi::class.java)

    private fun steamStoreRetrofit(json: Json, client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(STEAM_STORE_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    @Named("githubRetrofit")

    fun provideGitHubRetrofit(json: Json, client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(GITHUB_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideGitHubReleaseApi(@Named("githubRetrofit") retrofit: Retrofit): GitHubReleaseApi =
        retrofit.create(GitHubReleaseApi::class.java)

    @Provides
    @Singleton
    fun provideJevApi(json: Json, client: OkHttpClient): JevApi = Retrofit.Builder()
        .baseUrl(TYPESAFE_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(JevApi::class.java)

    @Provides
    @Singleton
    fun provideCloudPresenceApi(retrofit: Retrofit): CloudPresenceApi =
        retrofit.create(CloudPresenceApi::class.java)

    /**
     * A separate OkHttp client for HowLongToBeat: the scraper drives raw GET/POST calls with
     * browser headers to `howlongtobeat.com`, so it does not share the Steam Retrofit stack.
     * Generous timeouts absorb the multi-hop homepage → bundle → init → search handshake.
     */
    @Provides
    @Singleton
    @HltbHttpClient
    fun provideHltbOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        return OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build()
    }
}
