package com.example.backlogium.data.local

import androidx.room.TypeConverter
import com.example.backlogium.data.local.entity.WishlistBundleGameOffer
import com.example.backlogium.domain.WishlistBundleDetails
import kotlinx.serialization.json.Json

class WishlistBundleConverters {
    @TypeConverter
    fun fromDetails(value: WishlistBundleDetails?): String? = value?.let { json.encodeToString(it) }

    @TypeConverter
    fun toDetails(value: String?): WishlistBundleDetails? = value?.let { json.decodeFromString(it) }

    @TypeConverter
    fun fromIds(value: List<Long>?): String? = value?.let { json.encodeToString(it) }

    @TypeConverter
    fun toIds(value: String?): List<Long>? = value?.let { json.decodeFromString(it) }

    @TypeConverter
    fun fromGameOffer(value: WishlistBundleGameOffer?): String? = value?.let { json.encodeToString(it) }

    @TypeConverter
    fun toGameOffer(value: String?): WishlistBundleGameOffer? = value?.let { json.decodeFromString(it) }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
