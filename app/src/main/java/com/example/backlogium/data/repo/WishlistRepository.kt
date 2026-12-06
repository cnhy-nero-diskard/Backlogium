package com.example.backlogium.data.repo

import com.example.backlogium.data.local.dao.PlayerProfileDao
import com.example.backlogium.data.local.dao.WishlistDao
import com.example.backlogium.data.local.entity.WishlistItem
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.WishlistBundleOffer
import com.example.backlogium.domain.WishlistSaleCountdown
import com.example.backlogium.domain.countdownAt
import com.example.backlogium.domain.exactExpiryTicks
import com.example.backlogium.domain.nextCountdownChangeAt
import com.example.backlogium.domain.normalizedPriceCurrency
import com.example.backlogium.domain.steamStoreAppUrl
import com.example.backlogium.domain.steamStoreCountry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** A wishlisted game as the section presents it. Never a [LibraryGame]: it is wanted, not owned. */
data class WishlistGame(
    val appId: Long,
    val name: String,
    val artworkUrl: String,
    /** Steam's own priority. 0 means unprioritized; entries arrive already in Steam's order. */
    val priority: Int,
    val addedAt: Long,
    val price: WishlistPrice,
    val storeUrl: String,
    val bundles: List<WishlistBundleOffer> = emptyList(),
)

/**
 * What is known about a wishlisted game's price, and how sure the app is of it.
 *
 * An observed price keeps its display text even when it lacks the evidence needed to sort it.
 */
sealed interface WishlistPrice {

    /**
     * A price Steam gave, with when it was observed. [current] is false once the observation is
     * outside [WishlistRepository.FRESHNESS_WINDOW_MILLIS], has expired, or is verified to belong
     * to another storefront, at which point it is presented as retained rather than as today's.
     */
    data class Observed(
        val formatted: String,
        /** The struck-through list price, non-null only while a discount is active. */
        val listFormatted: String?,
        val discountPercent: Int,
        val observedAt: Long,
        val current: Boolean,
        val finalMinorUnits: Long? = null,
        val currency: String? = null,
        val explicitZero: Boolean = false,
        val saleCountdown: WishlistSaleCountdown? = null,
    ) : WishlistPrice {
        internal val rankablePrice: RankableWishlistPrice?
            get() {
                val amount = finalMinorUnits ?: return null
                if (formatted.isBlank() || amount < 0 || (amount == 0L && !explicitZero)) return null
                val code = normalizedPriceCurrency(currency) ?: return null
                return RankableWishlistPrice(code, amount)
            }
    }

    /**
     * Steam answered, and this app has no price. Free-to-play, unreleased, and not-sold-in-region
     * all arrive this way and the response does not distinguish them. [current] is false when the
     * answer has aged or is verified to belong to another storefront.
     */
    data class Unavailable(val observedAt: Long, val current: Boolean = true) : WishlistPrice

    /** No observation has ever been recorded, so the app claims nothing at all. */
    data object NeverObserved : WishlistPrice
}

internal data class RankableWishlistPrice(val currency: String, val minorUnits: Long)

/**
 * A discount the app is currently sure of: observed inside the freshness window and still running
 * as far as the last successful look could tell. A retained discount is deliberately not one —
 * a sale seen yesterday says nothing about today.
 */
val WishlistPrice.isLiveDiscount: Boolean
    get() = this is WishlistPrice.Observed && current && discountPercent > 0

/**
 * Whether the wishlist itself could be read on the last attempt. Distinct from having no
 * entries: the section must say "this could not be read" rather than appear empty.
 */
enum class WishlistAvailability {
    /** Nothing has been attempted yet this session. Whatever is stored is shown as it stands. */
    UNKNOWN,

    /** Steam listed the wishlist. Its entries are current as of the last refresh. */
    AVAILABLE,

    /** Steam answered and would not list it — the wishlist is not publicly readable. */
    NOT_READABLE,

    /** No answer at all: no network, an HTTP error, or a response shape gone unrecognisable. */
    UNREACHABLE,
}

/** What a refresh did, for callers that need to distinguish "skipped" from "nothing changed". */
enum class WishlistRefresh { REFRESHED, SKIPPED_FRESH, NOT_CONFIGURED, FAILED }

/**
 * The wishlist as the app holds it: Steam's entries, their latest observed prices, and the
 * reconciliation that keeps an already-owned game from being presented as still wanted.
 *
 * Room entities stay inside this layer; everything crossing out of it is a [WishlistGame].
 */
@Singleton
class WishlistRepository @Inject constructor(
    private val wishlistDao: WishlistDao,
    private val playerProfileDao: PlayerProfileDao,
    private val credentials: CredentialsProvider,
    private val wishlistSource: SteamWishlistDataSource,
    private val priceSource: SteamStorePriceDataSource,
    private val time: TimeProvider,
    private val settings: SettingsRepository? = null,
    private val bundles: WishlistBundleRepository? = null,
) {
    private val refreshMutex = Mutex()
    private val availabilityState = MutableStateFlow(WishlistAvailability.UNKNOWN)

    val storeCountry: Flow<String?> = combine(
        settings?.wishlistStoreCountry ?: flowOf(null),
        playerProfileDao.observe(),
    ) { preference, profile ->
        steamStoreCountry(preference ?: profile?.storeRegion)
    }
        .distinctUntilChanged()

    private val displayedPriceObservations = combine(
        storeCountry,
        bundles?.cache ?: flowOf(WishlistBundleCache()),
    ) { country, _ -> country }
        .map { country -> country to selectedStorefront(country) }
        .distinctUntilChanged()
        .flatMapLatest { (country, storefront) ->
            wishlistDao.observeLatestPricesForDisplay(country.storefrontPolicy(), storefront)
        }

    suspend fun setStoreCountry(country: String?) {
        val preference = if (country.isNullOrBlank()) "" else steamStoreCountry(country) ?: return
        refreshMutex.withLock {
            val currentPreference = settings?.wishlistStoreCountry?.first()
            if (currentPreference == preference) return
            if (settings == null && storeCountry.first().orEmpty() == preference) return
            playerProfileDao.clearLastSuccessfulWishlistReadAt()
            settings?.setWishlistStoreCountry(preference)
            bundles?.resetStorefrontCheck(preference.ifEmpty { null })
        }
    }

    /** Whether the wishlist could be read, so the section can explain itself when it could not. */
    val availability: StateFlow<WishlistAvailability> = availabilityState.asStateFlow()

    /**
     * Wishlisted games, each carrying the latest thing observed about its price: games on a live
     * discount first, then everything else, and Steam's own priority order within each group.
     *
     * Sorting on top of Steam's order at all is a deliberate departure — the player's ranking is
     * the whole reason the wishlist has one — but checking a wishlist is overwhelmingly checking
     * whether anything is on sale, and a sale buried at position forty is a sale the player finds
     * out about from somewhere else. The sort is stable, so within both groups the ranking they
     * set in Steam is exactly what they see.
     *
     * Only a *live* discount floats. A retained one is an observation about a day that has passed
     * and is not evidence of a sale running now; promoting it would dress a price the app is
     * unsure of as the most urgent thing on the list, which is the one thing every other decision
     * here has been careful not to do.
     *
     * Ownership is reconciled here, at read time, rather than by deleting rows on purchase.
     * Room observes personal ownership, so a purchase updates the wishlist and bundle contents
     * without waiting for the next wishlist refresh. Family-shared access keeps an entry wanted.
     */
    val wishlist: Flow<List<WishlistGame>> = combine(
        wishlistDao.observeItems(),
        displayedPriceObservations,
        storeCountry,
        bundles?.cache ?: flowOf(WishlistBundleCache()),
        wishlistDao.observePersonallyOwnedAppIds().map { it.toSet() }.distinctUntilChanged(),
    ) { items, observations, country, bundleCache, owned ->
        val latest = observations.associateBy { it.appId }
        val wanted = items.filterNot { it.appId in owned }
        WishlistJoin(wanted.map { it to latest[it.appId] }, country, selectedStorefront(country), bundleCache, owned)
    }.flatMapLatest { join ->
        exactExpiryTicks(
            nowMillis = time::nowMillis,
            nextExpiryAt = { now ->
                listOfNotNull(
                    nextPriceExpiryAt(join, now),
                    join.bundleCache.nextChangeAt(join.wanted, join.country, now),
                ).minOrNull()
            },
        ).map { now ->
            join.items.map { (item, observation) ->
                item.toDomain(
                    observation,
                    now,
                    join.country.storefrontPolicy(),
                    join.storefront,
                    join.bundleCache.offersFor(item.appId, join.country, now, join.wanted, join.owned, observation),
                )
            }
                .sortedByDescending { it.price.isLiveDiscount }
        }
    }

    /**
     * Refresh the wishlist and its prices, as the section is opened.
     *
     * Skipped when the last successful membership read and every priceable entry's latest
     * observation are inside [FRESHNESS_WINDOW_MILLIS], so navigating back and forth does not
     * re-request. An empty wishlist and a wishlist with no non-owned entries are fresh after their
     * successful read even though neither has rows to age. [force] is for the periodic sampler,
     * which exists precisely to record history on days the player never opens the section.
     *
     * Nothing here can fail loudly. A wishlist that cannot be read leaves the stored entries and
     * their dated prices exactly as they were and only moves [availability]; a price chunk that
     * fails records nothing for its app ids, so their previous observations stand. The one thing
     * that must never happen is an absence being written over a price that was simply not
     * re-observed.
     */
    suspend fun refresh(force: Boolean = false): WishlistRefresh {
        val result = refreshMutex.withLock { refreshGames(force) }
        if (!force && result != WishlistRefresh.NOT_CONFIGURED) bundles?.refresh(storeCountry.first())
        return result
    }

    private suspend fun refreshGames(force: Boolean): WishlistRefresh {
        val steamId = (credentials.currentCredentials())?.steamId
        if (steamId.isNullOrBlank()) return WishlistRefresh.NOT_CONFIGURED

        if (!force && isFresh()) return WishlistRefresh.SKIPPED_FRESH

        // Auto keeps the app-level price request anonymous. The sale source resolves the
        // storefront only when a usable quote can be corroborated regionally.
        val region = storeCountry.first()
        val listed = when (val fetch = wishlistSource.wishlistFor(steamId)) {
            is WishlistFetch.Entries -> {
                val readAt = time.nowMillis()
                availabilityState.value = WishlistAvailability.AVAILABLE
                storeEntries(fetch.entries, region, readAt)
                playerProfileDao.insertIfMissing()
                playerProfileDao.updateLastSuccessfulWishlistReadAt(readAt)
                true
            }

            WishlistFetch.NotReadable -> {
                playerProfileDao.insertIfMissing()
                playerProfileDao.clearLastSuccessfulWishlistReadAt()
                availabilityState.value = WishlistAvailability.NOT_READABLE
                false
            }

            is WishlistFetch.Unreachable -> {
                playerProfileDao.insertIfMissing()
                playerProfileDao.clearLastSuccessfulWishlistReadAt()
                availabilityState.value = WishlistAvailability.UNREACHABLE
                false
            }
        }

        // Prices are still worth refreshing when the list could not be re-read: the entries
        // already stored are the same games, and a stale price is the thing most worth replacing.
        val priced = refreshPrices(region, region.storefrontPolicy())
        return when {
            listed || priced -> WishlistRefresh.REFRESHED
            else -> WishlistRefresh.FAILED
        }
    }

    /**
     * Whether membership and every non-owned entry have a fresh latest observation for the selected
     * storefront. An expired discount or differently scoped quote must be replaced even if recently
     * observed. Price freshness alone is insufficient: a successful price pass after a failed
     * wishlist read must not suppress the next membership retry.
     */
    private suspend fun isFresh(): Boolean {
        // A failed membership read must always be retried while this repository still reports the
        // wishlist as unavailable, even if an earlier successful read was recent.
        if (availabilityState.value == WishlistAvailability.NOT_READABLE ||
            availabilityState.value == WishlistAvailability.UNREACHABLE
        ) return false
        val now = time.nowMillis()
        val lastMembershipRead = playerProfileDao.lastSuccessfulWishlistReadAt() ?: return false
        if (now - lastMembershipRead > FRESHNESS_WINDOW_MILLIS) return false
        if (availabilityState.value == WishlistAvailability.UNKNOWN) {
            availabilityState.value = WishlistAvailability.AVAILABLE
        }
        val country = storeCountry.first()
        val policy = country.storefrontPolicy()
        val storefront = selectedStorefront(country)
        val selected = wishlistDao.observeLatestPricesForDisplay(policy, storefront)
            .first()
            .associateBy { it.appId }
        return wishlistDao.wantedAppIds().all { appId ->
            selected[appId]?.isCurrentFor(now, policy, storefront) == true
        }
    }

    /**
     * Replace the stored entries with what Steam listed, keeping names and artwork already held
     * for entries the store does not answer for this time.
     */
    private suspend fun storeEntries(entries: List<WishlistEntry>, region: String?, readAt: Long) {
        if (entries.isEmpty()) {
            wishlistDao.deleteAllItems()
            return
        }

        val existing = wishlistDao.items().associateBy { it.appId }
        // Only entries with no name stored yet cost a details request: a name does not change,
        // and re-asking for the whole wishlist on every refresh would double the request count
        // for nothing. A blank one is retried, so a details lookup that failed once recovers.
        val needingDetails = entries
            .map { it.appId }
            .filter { existing[it]?.name.isNullOrBlank() }
        val details = wishlistSource.detailsFor(needingDetails, region)

        wishlistDao.upsertItems(
            entries.map { entry ->
                val known = existing[entry.appId]
                val fetched = details[entry.appId]
                WishlistItem(
                    appId = entry.appId,
                    name = fetched?.name ?: known?.name.orEmpty(),
                    artworkUrl = fetched?.artworkUrl
                        ?: known?.artworkUrl?.takeIf { it.isNotBlank() }
                        ?: SteamIconMapper.headerUrl(entry.appId),
                    priority = entry.priority,
                    addedAt = entry.addedAtMillis,
                    lastSeenAt = readAt,
                )
            },
        )
        wishlistDao.deleteItemsNotSeenSince(readAt)
    }

    /**
     * Observe prices for everything still wanted. Owned entries are left out of the request as
     * well as out of the section — there is no point pricing a game the player already has.
     *
     * Returns whether the price pass succeeded or had no non-owned entries to process, which is
     * what separates "the refresh did something (or had nothing to do)" from "every chunk failed".
     */
    private suspend fun refreshPrices(region: String?, storefrontPolicy: String): Boolean {
        val appIds = wishlistDao.wantedAppIds()
        if (appIds.isEmpty()) return true

        val batch = priceSource.pricesFor(appIds, region)
        if (batch.prices.isEmpty()) return false
        val now = time.nowMillis()
        val storefronts = batch.prices.mapNotNull { (appId, price) ->
            batch.storefrontsByAppId[appId] ?: (price as? StorePrice.Amount)?.saleDeadline?.storefront
        }.toSet()
        val previous = if (bundles != null || batch.prices.values.any { it is StorePrice.Amount && it.discountPercent > 0 }) {
            (storefronts + listOfNotNull(batch.detectedStorefront))
                .flatMap { wishlistDao.latestPricesForReplay(it) }
                .associateBy { it.appId }
        } else emptyMap()

        val observations = batch.prices.mapNotNull { (appId, price) ->
            val resolvedStorefront = batch.storefrontsByAppId[appId]
                ?: (price as? StorePrice.Amount)?.saleDeadline?.storefront
            if (price is StorePrice.Amount &&
                previous[appId]?.replaysExpiredDiscount(
                    price, resolvedStorefront ?: batch.detectedStorefront, now,
                ) == true
            ) {
                null
            } else {
                when (price) {
                    is StorePrice.Amount -> WishlistPriceObservation(
                        appId = appId,
                        observedAt = now,
                        currency = price.currency,
                        finalMinorUnits = price.finalMinorUnits,
                        initialMinorUnits = price.initialMinorUnits,
                        discountPercent = price.discountPercent,
                        formatted = price.formatted,
                        listFormatted = price.listFormatted,
                        explicitZero = price.explicitZero,
                        storefrontPolicy = storefrontPolicy,
                        saleDeadline = price.saleDeadline?.takeIf { price.discountPercent > 0 },
                        resolvedStorefront = resolvedStorefront,
                        verifiedPackageAppIds = price.verifiedPackageAppIds,
                    )
                    // An observed absence, recorded with its date. Nothing is written for the ids
                    // in `batch.unresolved`: a failed chunk is not an observation.
                    StorePrice.None -> WishlistPriceObservation(
                        appId = appId,
                        observedAt = now,
                        storefrontPolicy = storefrontPolicy,
                        resolvedStorefront = resolvedStorefront,
                    )
                }
            }
        }
        if (observations.isNotEmpty()) {
            wishlistDao.insertObservations(observations)
            bundles?.invalidateChangedComponents(previous, observations)
        }
        return observations.isNotEmpty()
    }

    private fun WishlistPriceObservation.replaysExpiredDiscount(
        price: StorePrice.Amount,
        storefront: String?,
        now: Long,
    ): Boolean {
        if (storefront == null || country() != storefront) return false
        val expired = discountDeadline() ?: return false
        // Appdetails can still serve the previous discount after the exact package has rolled over.
        return expired.endsAt <= now && price.saleDeadline?.endsAt?.let { it > now } != true &&
            price.currency == currency && price.finalMinorUnits == finalMinorUnits &&
            price.initialMinorUnits == initialMinorUnits && price.discountPercent == discountPercent
    }

    private fun nextPriceExpiryAt(join: WishlistJoin, now: Long): Long? {
        return join.items.asSequence().mapNotNull { it.second }
            .filter { it.storefrontPolicy == join.country.storefrontPolicy() }
            .mapNotNull {
                if (it.formatted.isNullOrBlank()) {
                    (it.observedAt + FRESHNESS_WINDOW_MILLIS + 1).takeIf { expiryAt -> expiryAt > now }
                } else {
                    it.nextPriceChangeAt(now)
                }
            }
            .minOrNull()
    }

    private fun WishlistPriceObservation.nextPriceChangeAt(now: Long): Long? {
        val currentEndsAt = currentPriceEndsAt()
        if (currentEndsAt <= now) return null
        val deadline = discountDeadline() ?: return currentEndsAt
        val evidenceEndsAt = deadline.verifiedAt + FRESHNESS_WINDOW_MILLIS + 1
        if (now < deadline.verifiedAt) return minOf(currentEndsAt, deadline.verifiedAt)
        if (now >= evidenceEndsAt) return currentEndsAt
        return minOf(currentEndsAt, evidenceEndsAt, deadline.nextCountdownChangeAt(now))
    }

    private fun WishlistPriceObservation.discountDeadline() =
        saleDeadline?.takeIf { (discountPercent ?: 0) > 0 }

    private fun WishlistPriceObservation.currentPriceEndsAt(): Long {
        // Freshness includes the final millisecond of its window. Sale validity ends at expiry.
        val freshnessEndsAt = observedAt + FRESHNESS_WINDOW_MILLIS + 1
        return minOf(freshnessEndsAt, discountDeadline()?.endsAt ?: freshnessEndsAt)
    }

    private fun WishlistItem.toDomain(
        observation: WishlistPriceObservation?,
        now: Long,
        storefrontPolicy: String,
        storefront: String?,
        bundles: List<WishlistBundleOffer>,
    ) = WishlistGame(
        appId = appId,
        // The wishlist endpoint carries no name, and the store lookup that supplies one can fail
        // independently. Naming the app by its id says exactly what is known rather than leaving
        // a blank label under artwork that already shows the title.
        name = name.ifBlank { "Steam app $appId" },
        artworkUrl = artworkUrl,
        priority = priority,
        addedAt = addedAt,
        price = observation.toPrice(now, storefrontPolicy, storefront),
        storeUrl = storeUrlFor(appId),
        bundles = bundles,
    )

    private fun WishlistPriceObservation?.toPrice(
        now: Long,
        storefrontPolicy: String,
        storefront: String?,
    ): WishlistPrice = when {
        this == null -> WishlistPrice.NeverObserved
        formatted.isNullOrBlank() -> WishlistPrice.Unavailable(
            observedAt = observedAt,
            current = isCurrentFor(now, storefrontPolicy, storefront),
        )
        else -> {
            val current = isCurrentFor(now, storefrontPolicy, storefront)
            WishlistPrice.Observed(
                formatted = formatted,
                listFormatted = listFormatted?.takeIf { it.isNotBlank() },
                discountPercent = discountPercent ?: 0,
                observedAt = observedAt,
                current = current,
                finalMinorUnits = finalMinorUnits,
                currency = currency,
                explicitZero = explicitZero,
                saleCountdown = discountDeadline()?.takeIf {
                    current && now - it.verifiedAt in 0L..FRESHNESS_WINDOW_MILLIS
                }?.countdownAt(now),
            )
        }
    }

    private data class WishlistJoin(
        val items: List<Pair<WishlistItem, WishlistPriceObservation?>>,
        val country: String?,
        val storefront: String?,
        val bundleCache: WishlistBundleCache,
        val owned: Set<Long>,
    ) {
        val wanted = items.mapTo(mutableSetOf()) { it.first.appId }
    }

    private fun selectedStorefront(country: String?) = bundles?.resolvedCountry(country) ?: country

    private fun WishlistPriceObservation.isCurrentFor(
        now: Long,
        storefrontPolicy: String,
        storefront: String?,
    ): Boolean = this.storefrontPolicy == storefrontPolicy && matchesStorefront(storefront) &&
        now < if (formatted.isNullOrBlank()) {
            observedAt + FRESHNESS_WINDOW_MILLIS + 1
        } else {
            currentPriceEndsAt()
        }

    // With no selected storefront Auto remains unasserted; once known, regional claims must match.
    private fun WishlistPriceObservation.matchesStorefront(storefront: String?) =
        storefront == null || country() == storefront ||
            (storefrontPolicy == AUTO_STOREFRONT_POLICY && country() == null)

    companion object {
        private const val AUTO_STOREFRONT_POLICY = "AUTO"

        /**
         * How long an observed price stands as "current" before it is presented as retained, and
         * the window that suppresses a re-request when the section is reopened.
         *
         * Six hours, deliberately the inverse of `GameGenreRepository`'s thirty *days*. Same host,
         * opposite volatility: a genre is effectively immutable, while a price changes on Steam's
         * sale calendar and a day-old one can be wrong by 80%. The genre path's tuning would have
         * been the wrong answer here even before batching made its throttling unnecessary.
         */
        const val FRESHNESS_WINDOW_MILLIS = 6L * 60 * 60 * 1000

        /**
         * The web store URL, not a `steam://` one. Android resolves it to the Steam app when that
         * app is installed and claims the link, and to a browser when it is not — where a custom
         * scheme would simply fail to resolve for anyone without Steam installed.
         */
        fun storeUrlFor(appId: Long) = steamStoreAppUrl(appId)
    }

    private fun String?.storefrontPolicy() = this ?: AUTO_STOREFRONT_POLICY
}
