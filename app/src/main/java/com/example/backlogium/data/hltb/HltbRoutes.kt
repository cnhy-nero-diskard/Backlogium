package com.example.backlogium.data.hltb

import com.example.backlogium.data.credentials.SteamIdInput

/**
 * Centralized route builders for external HLTB and Steam links.
 * UI surfaces derive URLs only from validated positive ids.
 */
object HltbRoutes {
    private const val CANONICAL_BASE = "https://howlongtobeat.com/game/"

    fun canonicalGameUrl(hltbId: Long): String {
        require(hltbId > 0) { "HLTB id must be positive, got $hltbId" }
        return "$CANONICAL_BASE$hltbId"
    }
}

object SteamRoutes {
    private const val STORE_BASE = "https://store.steampowered.com/app/"
    private const val PROFILE_BASE = "https://steamcommunity.com/profiles/"

    fun storeUrl(appId: Long): String {
        require(appId > 0) { "Steam appId must be positive, got $appId" }
        return "$STORE_BASE$appId"
    }

    fun profileUrl(steamId: String): String? = steamId.trim()
        .takeIf(SteamIdInput::isValidSteamId64)
        ?.let { "$PROFILE_BASE$it" }
}
