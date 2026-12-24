package com.example.backlogium.data.repo

import android.text.Html
import com.example.backlogium.data.remote.SteamStorePageApi
import com.example.backlogium.data.remote.SteamTagApi
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject

/** What a game's own Store page says about it. */
sealed interface StorePageDescription {
    data class Found(val text: String) : StorePageDescription

    /** The page has no description, or Steam would not show it. */
    data object None : StorePageDescription

    /** The request failed, which says nothing about the game. */
    data object Failed : StorePageDescription
}

/** Short Store descriptions for Jev, in English. They are read when needed and never saved. */
class GameDescriptionSource @Inject constructor(
    private val store: SteamTagApi,
    private val pages: SteamStorePageApi,
) {
    /**
     * One request for up to [MAX_STORE_ITEMS_PER_REQUEST] games. A game without a description here
     * can still have one on [onStorePage]. Null when the request failed, which includes an empty answer.
     */
    suspend fun forMany(appIds: List<Long>): Map<Long, String>? {
        val input = storeItemsInput(appIds, mapOf("include_basic_info" to JsonPrimitive(true)))
        val items = answerOrNull { store.getStoreItems(input).response.storeItems }
            ?.takeIf { it.isNotEmpty() } ?: return null
        return items.filter { it.success == STORE_ITEM_ANSWERED }.mapNotNull { item ->
            item.basicInfo?.shortDescription?.trim()?.takeIf { it.isNotEmpty() }?.let { item.id to it }
        }.toMap()
    }

    suspend fun onStorePage(appId: Long): StorePageDescription {
        val page = answerOrNull { pages.page(appId) }?.get(appId.toString()) ?: return StorePageDescription.Failed
        // Unlike the answer for many games, this text can contain codes such as &quot;.
        val text = page.data?.shortDescription.orEmpty()
            .let { Html.fromHtml(it, Html.FROM_HTML_MODE_LEGACY).toString().trim() }
        return if (page.success && text.isNotEmpty()) StorePageDescription.Found(text) else StorePageDescription.None
    }
}
