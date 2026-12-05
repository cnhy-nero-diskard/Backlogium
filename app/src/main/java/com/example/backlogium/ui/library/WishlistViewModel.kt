package com.example.backlogium.ui.library

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backlogium.R
import com.example.backlogium.data.repo.CredentialsRepository
import com.example.backlogium.data.repo.CredentialsState
import com.example.backlogium.data.repo.WishlistAvailability
import com.example.backlogium.data.repo.WishlistGame
import com.example.backlogium.data.repo.WishlistPrice
import com.example.backlogium.data.repo.WishlistRepository
import com.example.backlogium.domain.WishlistBundleOffer
import com.example.backlogium.domain.WishlistSaleCountdown
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * How a wishlist entry's price should read. The four cases are separate types rather than a
 * nullable string because none of them may be rendered as a zero, a dash, or a blank — each of
 * which the eye reads as a price.
 */
sealed interface WishlistPriceUi {

    /** A current price with optional verified sale timing. */
    data class Current(
        val formatted: String,
        val listFormatted: String?,
        val discountPercent: Int,
        val saleCountdown: WishlistSaleCountdown? = null,
    ) : WishlistPriceUi

    /** Observed longer ago than that, so it is shown *with the date it was observed*. */
    data class Retained(
        val formatted: String,
        val listFormatted: String?,
        val discountPercent: Int,
        val observedAt: Long,
    ) : WishlistPriceUi

    /** Steam answered and this app has no price. The app does not guess at why. */
    data object Unavailable : WishlistPriceUi

    /** The dated no-price answer belongs to an earlier time or storefront policy. */
    data class RetainedUnavailable(val observedAt: Long) : WishlistPriceUi

    /** Never successfully looked up. Distinct from "no price": nothing is claimed either way. */
    data object NeverObserved : WishlistPriceUi
}

/** One wishlist entry, already resolved to what the row draws. */
data class WishlistEntryUi(
    val appId: Long,
    val name: String,
    val artworkUrl: String,
    val price: WishlistPriceUi,
    val storeUrl: String,
    val priceGroup: WishlistPriceGroup? = null,
    val bundles: List<WishlistBundleOffer> = emptyList(),
)

enum class WishlistSortMode(@get:StringRes internal val labelRes: Int) {
    DEALS_FIRST(R.string.wishlist_sort_deals_first),
    PRICE_LOW_TO_HIGH(R.string.wishlist_sort_price_low_to_high),
    PRICE_HIGH_TO_LOW(R.string.wishlist_sort_price_high_to_low),
}

data class WishlistUiState(
    /** False hides the section outright: with no Steam account there is no wishlist to speak of. */
    val configured: Boolean = false,
    val expanded: Boolean = false,
    val refreshing: Boolean = false,
    val entries: List<WishlistEntryUi> = emptyList(),
    val availability: WishlistAvailability = WishlistAvailability.UNKNOWN,
    val sortMode: WishlistSortMode = WishlistSortMode.DEALS_FIRST,
    val expandedBundleAppId: Long? = null,
) {
    /** True only once a read has established there is genuinely nothing wishlisted. */
    val isEmpty: Boolean
        get() = entries.isEmpty() && availability == WishlistAvailability.AVAILABLE

    /**
     * True when entries are on screen but the last read failed. The section keeps showing them —
     * with their dated prices — and says separately that it could not refresh, rather than
     * choosing between a stale list and an empty one.
     */
    val staleNotice: Boolean
        get() = entries.isNotEmpty() && availability != WishlistAvailability.AVAILABLE &&
            availability != WishlistAvailability.UNKNOWN
}

/**
 * The wishlist section's own state, kept apart from [LibraryViewModel] so nothing about wanting a
 * game can reach the owned library's sorting, grouping, filtering, or selection.
 *
 * The section is collapsed until the player opens it, and opening it is what triggers a refresh —
 * the freshness window then keeps repeated opening from re-requesting.
 */
@HiltViewModel
class WishlistViewModel internal constructor(
    private val repository: WishlistRepository,
    credentials: Flow<CredentialsState>,
) : ViewModel() {
    @Inject constructor(repository: WishlistRepository, credentials: CredentialsRepository) :
        this(repository, credentials.credentialsStateFlow)

    private data class Expansion(val section: Boolean = false, val appId: Long? = null)

    private val expanded = MutableStateFlow(Expansion())
    private val refreshing = MutableStateFlow(false)
    private val refreshingStorefronts = mutableSetOf<String?>()
    private val sortMode = MutableStateFlow(WishlistSortMode.DEALS_FIRST)

    private val sortedEntries = combine(repository.wishlist, sortMode) { games, mode ->
        val entries = when (mode) {
            WishlistSortMode.DEALS_FIRST -> games.map { it.toUi() }
            WishlistSortMode.PRICE_LOW_TO_HIGH, WishlistSortMode.PRICE_HIGH_TO_LOW ->
                groupWishlistByPrice(games, descending = mode == WishlistSortMode.PRICE_HIGH_TO_LOW)
                    .flatMap { (group, entries) -> entries.map { it.toUi(group) } }
        }
        mode to entries
    }

    val uiState: StateFlow<WishlistUiState> = combine(
        credentials,
        sortedEntries,
        repository.availability,
        expanded,
        refreshing,
    ) { credentialsState, (mode, entries), availability, expansion, isRefreshing ->
        WishlistUiState(
            configured = credentialsState is CredentialsState.Configured,
            expanded = expansion.section,
            refreshing = isRefreshing,
            entries = entries,
            availability = availability,
            sortMode = mode,
            expandedBundleAppId = expansion.appId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WishlistUiState())

    fun setSortMode(mode: WishlistSortMode) {
        sortMode.value = mode
    }

    /** Opening the section is the refresh trigger; closing it is not, and cancels nothing. */
    fun setExpanded(value: Boolean) {
        expanded.update { it.copy(section = value) }
        if (value) refresh()
    }

    fun toggleBundles(appId: Long) {
        expanded.update { it.copy(appId = appId.takeUnless { id -> id == it.appId }) }
    }

    private fun refresh() {
        viewModelScope.launch {
            val country = repository.storeCountry.first()
            if (!refreshingStorefronts.add(country)) return@launch
            refreshing.value = true
            try {
                repository.refresh()
            } finally {
                refreshingStorefronts.remove(country)
                refreshing.value = refreshingStorefronts.isNotEmpty()
            }
        }
    }
}

/**
 * The row model for one wanted game. Internal rather than private so its distinct price states can
 * be pinned by a test — none of them may read as an amount or a current regional claim without
 * evidence.
 */
internal fun WishlistGame.toUi(priceGroup: WishlistPriceGroup? = null) = WishlistEntryUi(
    appId = appId,
    name = name,
    artworkUrl = artworkUrl,
    price = price.toUi(),
    storeUrl = storeUrl,
    priceGroup = priceGroup,
    bundles = bundles,
)

internal fun WishlistPrice.toUi(): WishlistPriceUi = when (this) {
    is WishlistPrice.Observed -> if (current) {
        WishlistPriceUi.Current(formatted, listFormatted, discountPercent, saleCountdown)
    } else {
        WishlistPriceUi.Retained(formatted, listFormatted, discountPercent, observedAt)
    }

    is WishlistPrice.Unavailable -> if (current) {
        WishlistPriceUi.Unavailable
    } else {
        WishlistPriceUi.RetainedUnavailable(observedAt)
    }
    WishlistPrice.NeverObserved -> WishlistPriceUi.NeverObserved
}
