package com.example.backlogium.data.repo

import com.example.backlogium.data.local.dao.WishlistBundleDao
import com.example.backlogium.data.local.dao.WishlistDao
import com.example.backlogium.data.local.entity.CachedWishlistBundle
import com.example.backlogium.data.local.entity.WishlistBundleDiscovery
import com.example.backlogium.data.local.entity.WishlistBundleGameOffer
import com.example.backlogium.data.local.entity.WishlistBundleIdentity
import com.example.backlogium.data.local.entity.WishlistBundleQuote
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.WishlistBundleOffer
import com.example.backlogium.domain.normalizedPriceCurrency
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val BATCH_SIZE = SteamBundleDataSource.BATCH_SIZE
private const val FRESHNESS = WishlistRepository.FRESHNESS_WINDOW_MILLIS
private const val PASS_TIMEOUT = 10_000L
private const val RETRY_DELAY = 120_000L

internal data class BundleStorefront(val country: String, val currency: String)

internal data class BundleStorefrontCheck(
    val storefront: BundleStorefront?,
    val recheckAt: Long,
)

@Singleton
class WishlistBundleRepository @Inject constructor(
    private val dao: WishlistBundleDao,
    private val wishlistDao: WishlistDao,
    private val source: SteamBundleDataSource,
    private val time: TimeProvider,
) {
    private val storefrontChecks = MutableStateFlow<Map<String?, BundleStorefrontCheck>>(emptyMap())
    private val inFlightPolicies = ConcurrentHashMap.newKeySet<String>()
    private val inFlightStorefronts = ConcurrentHashMap.newKeySet<BundleStorefront>()
    private val countryBackoff = ConcurrentHashMap<String, Long>()

    internal val cache = combine(dao.observeDiscoveries(), dao.observeQuotes(), storefrontChecks) { discoveries, quotes, checks ->
        WishlistBundleCache(discoveries, quotes, checks)
    }

    internal fun resolvedCountry(policy: String?): String? = policy
        ?: storefrontChecks.value[null]?.takeIf { time.nowMillis() < it.recheckAt }?.storefront?.country

    internal fun resetStorefrontCheck(policy: String?) {
        storefrontChecks.update { it - policy }
    }

    internal suspend fun refresh(policy: String?) {
        val key = policy.orEmpty()
        if (!inFlightPolicies.add(key)) return
        try {
            withTimeoutOrNull(PASS_TIMEOUT) {
                val wanted = wishlistDao.wantedAppIds()
                if (wanted.isEmpty()) return@withTimeoutOrNull
                val scope = resolveStorefront(policy) ?: return@withTimeoutOrNull
                if ((countryBackoff[scope.country] ?: 0) > time.nowMillis() || !inFlightStorefronts.add(scope)) {
                    return@withTimeoutOrNull
                }
                try {
                    refreshScope(wanted, scope, policy)
                } finally {
                    inFlightStorefronts.remove(scope)
                }
            }
        } finally {
            inFlightPolicies.remove(key)
        }
    }

    private suspend fun resolveStorefront(policy: String?): BundleStorefront? {
        val now = time.nowMillis()
        storefrontChecks.value[policy]?.takeIf { now < it.recheckAt }?.let { return it.storefront }
        val country = policy ?: source.detectCountry()
        val currency = country?.takeIf { (countryBackoff[it] ?: 0) <= now }
            ?.let { source.currency(it).also { fetch -> rememberBackoff(it, fetch.retryAt) } }
        val code = decodeStoreCurrency(currency?.body)
        val scope = country?.let { BundleStorefront(it, code.orEmpty()) }
        val recheckAt = maxOf(
            time.nowMillis() + if (code == null) RETRY_DELAY else FRESHNESS + 1,
            country?.let { countryBackoff[it] } ?: 0,
        )
        storefrontChecks.update { it + (policy to BundleStorefrontCheck(scope, recheckAt)) }
        return scope
    }

    private fun rememberBackoff(country: String, retryAt: Long?) {
        if (retryAt != null) countryBackoff.merge(country, retryAt, ::maxOf)
    }

    private suspend fun refreshScope(wanted: List<Long>, scope: BundleStorefront, policy: String?) {
        val previous = dao.discoveries(scope.country, scope.currency).associateBy { it.appId }
        val quotes = dao.quotes(scope.country, scope.currency).associateBy { it.quote.bundleId }.toMutableMap()
        val now = time.nowMillis()
        val eligible = wanted.filter { appId ->
            val read = previous[appId]
            if (read == null) true
            else (read.retryAt ?: 0) <= now &&
                (read.retryAt != null || !read.isFresh(now) ||
                    read.bundleIds.any { quotes[it]?.quote?.isFresh(now) != true })
        }.sortedWith(compareBy({ previous[it]?.checkedAt ?: Long.MIN_VALUE }, { it }))
        val requestedBundles = mutableMapOf<Long, Boolean>()
        for (appIds in eligible.chunked(BATCH_SIZE)) {
            refreshBatch(scope, policy, appIds, previous, quotes, requestedBundles)
            if ((countryBackoff[scope.country] ?: 0) > time.nowMillis()) break
        }
    }

    private suspend fun refreshBatch(
        scope: BundleStorefront,
        policy: String?,
        appIds: List<Long>,
        previous: Map<Long, WishlistBundleDiscovery>,
        quotes: MutableMap<Long, CachedWishlistBundle>,
        requestedBundles: MutableMap<Long, Boolean>,
    ) {
        var candidates = emptyMap<Long, Set<Long>>()
        var gameOffers = emptyMap<Long, WishlistBundleGameOffer>()
        val newQuotes = mutableMapOf<Long, CachedWishlistBundle>()
        try {
            val apps = source.items(appIds, scope.country, StoreBrowseItemType.APP)
            rememberBackoff(scope.country, apps.retryAt)
            candidates = decodeBundleCandidates(apps.body, appIds.toSet())
            val needed = candidates.values.asSequence().flatten().distinct()
                .filter { it !in requestedBundles && quotes[it]?.quote?.isFresh(time.nowMillis()) != true }
                .toList()
            for (ids in needed.chunked(BATCH_SIZE)) {
                if ((countryBackoff[scope.country] ?: 0) > time.nowMillis()) break
                ids.forEach { requestedBundles[it] = false }
                val fetch = source.items(ids, scope.country, StoreBrowseItemType.BUNDLE)
                rememberBackoff(scope.country, fetch.retryAt)
                val found = decodeRegionalBundles(fetch.body, ids.toSet(), scope.currency)
                newQuotes.putAll(found.mapValues { (id, result) ->
                    val listing = result as? SteamBundleResult.Available
                    CachedWishlistBundle(
                        WishlistBundleQuote(scope.country, scope.currency, id, fetch.observedAt, listing?.details),
                        listing?.name.orEmpty(),
                    )
                })
                found.keys.forEach { requestedBundles[it] = true }
                quotes.putAll(newQuotes)
            }
            val comparable = candidates.filter { (appId, ids) ->
                ids.any { id ->
                    val details = quotes[id]?.quote?.takeIf { it.isFresh(time.nowMillis()) }?.details
                    details?.price?.minorUnits != null && details.contents.any { it.appId == appId }
                }
            }.keys
            if (comparable.isNotEmpty() && (countryBackoff[scope.country] ?: 0) <= time.nowMillis()) {
                gameOffers = verifyGamePackages(scope, policy, apps.body, comparable)
            }
        } finally {
            // A later timed-out batch still leaves independently verified observations to publish.
            withContext(NonCancellable) {
                val now = time.nowMillis()
                val discoveries = appIds.map { appId ->
                    val before = previous[appId]
                    val found = candidates[appId]
                    val unresolved = found?.filter { id ->
                        requestedBundles[id] != true && quotes[id]?.quote?.isFresh(now) != true
                    }
                    val available = found.orEmpty().filter { id ->
                        id !in unresolved.orEmpty() && quotes[id]?.quote?.details?.contents.orEmpty()
                            .any { it.appId == appId }
                    }
                    val retained = before?.bundleIds.orEmpty().filter { found == null || it in unresolved.orEmpty() }
                    val retry = found == null || !unresolved.isNullOrEmpty() ||
                        available.any { quotes[it]?.quote?.isFresh(now) != true }
                    WishlistBundleDiscovery(
                        appId, scope.country, scope.currency,
                        checkedAt = if (found != null && (available.isNotEmpty() || unresolved.isNullOrEmpty())) now
                        else before?.checkedAt,
                        retryAt = if (retry) maxOf(now + RETRY_DELAY, countryBackoff[scope.country] ?: 0) else null,
                        bundleIds = available + retained,
                        retainedBundleIds = retained,
                        gameOffer = gameOffers[appId],
                    )
                }
                dao.saveBatch(
                    newQuotes.map { (id, cached) -> WishlistBundleIdentity(id, cached.name) },
                    newQuotes.values.map { it.quote },
                    discoveries,
                )
            }
        }
    }

    private suspend fun verifyGamePackages(
        scope: BundleStorefront,
        policy: String?,
        response: JsonObject?,
        appIds: Set<Long>,
    ): Map<Long, WishlistBundleGameOffer> {
        val now = time.nowMillis()
        val apps = response.exactItems(appIds, StoreBrowseItemType.APP.itemType)
        val verified = mutableMapOf<Long, WishlistBundleGameOffer>()
        val matches = wishlistDao.observeLatestPrices().first().mapNotNull { observation ->
            if (observation.storefrontPolicy != (policy ?: "AUTO")) return@mapNotNull null
            val item = apps[observation.appId] ?: return@mapNotNull null
            val price = observation.currentAmount(scope, now) ?: return@mapNotNull null
            val offer = item.matchingCurrentOffer(price, now) ?: return@mapNotNull null
            val sale = observation.salePackage(scope, now)?.takeIf { it.packageId == offer.packageId }
            if (sale != null) {
                verified[observation.appId] = sale
                null
            } else {
                Triple(observation, price, offer)
            }
        }
        if (matches.isEmpty()) return verified
        val ids = matches.map { it.third.packageId }.distinct()
        val fetch = source.items(ids, scope.country, StoreBrowseItemType.PACKAGE)
        rememberBackoff(scope.country, fetch.retryAt)
        val packages = fetch.body.exactItems(ids.toSet(), StoreBrowseItemType.PACKAGE.itemType)
        for ((observation, price, appOffer) in matches) {
            val appId = observation.appId
            val item = packages[appOffer.packageId]?.takeIf { it.isAvailable() } ?: continue
            val offer = item.matchingCurrentOffer(price, fetch.observedAt)
                ?.takeIf { it.packageId == appOffer.packageId && it.endSeconds == appOffer.endSeconds } ?: continue
            val appsInPackage = item.verifiedContents()?.map { it.appId }?.takeIf { appId in it } ?: continue
            price.gameOffer(
                observation, offer.packageId, appsInPackage, offer.endSeconds?.times(1_000),
            )?.let { verified[appId] = it }
        }
        return verified
    }

    internal suspend fun invalidateChangedComponents(
        previous: Map<Long, WishlistPriceObservation>,
        observations: List<WishlistPriceObservation>,
    ) {
        val changedByScope = observations.mapNotNull { observation ->
            val old = previous[observation.appId] ?: return@mapNotNull null
            val country = observation.country() ?: return@mapNotNull null
            val currency = normalizedPriceCurrency(observation.currency) ?: return@mapNotNull null
            if (old.country()?.let { it != country } == true || old.currency != currency ||
                old.finalMinorUnits == null || observation.finalMinorUnits == null ||
                old.finalMinorUnits == observation.finalMinorUnits ||
                (observation.finalMinorUnits == 0L && !observation.explicitZero)
            ) return@mapNotNull null
            BundleStorefront(country, currency) to old
        }.groupBy({ it.first }, { it.second })
        for ((scope, olderPrices) in changedByScope) {
            val proofs = if (olderPrices.any { it.country() == null }) dao.discoveries(scope.country, scope.currency)
                .associateBy { it.appId } else emptyMap()
            val changed = olderPrices.filter { old ->
                old.country() != null || proofs[old.appId]?.let { discovery ->
                    val checkedAt = discovery.checkedAt ?: return@let false
                    val priorAmount = old.currentAmount(scope, checkedAt)
                    priorAmount != null && discovery.gameOffer?.matches(old, priorAmount, checkedAt) == true
                } == true
            }.mapTo(mutableSetOf()) { it.appId }
            if (changed.isEmpty()) continue
            val affected = dao.quotes(scope.country, scope.currency)
                .filter { row -> row.quote.details?.contents.orEmpty().any { it.appId in changed } }
                .map { it.quote.bundleId }
            affected.chunked(BATCH_SIZE).forEach {
                dao.invalidateQuotes(scope.country, scope.currency, it, time.nowMillis())
            }
        }
    }
}

internal class WishlistBundleCache(
    discoveries: List<WishlistBundleDiscovery> = emptyList(),
    quotes: List<CachedWishlistBundle> = emptyList(),
    private val storefrontChecks: Map<String?, BundleStorefrontCheck> = emptyMap(),
) {
    private val byApp = discoveries.groupBy { it.appId }
    private val byStorefront = quotes.groupBy { it.quote.storefront() }
        .mapValues { (_, rows) -> rows.associateBy { it.quote.bundleId } }

    internal fun offersFor(
        appId: Long,
        policy: String?,
        now: Long,
        wanted: Set<Long>,
        owned: Set<Long>,
        game: WishlistPriceObservation?,
    ): List<WishlistBundleOffer> {
        val discovery = selectedDiscovery(appId, policy) ?: return emptyList()
        val scope = discovery.storefront()
        val currentScope = storefrontChecks[policy]?.let { now < it.recheckAt && it.storefront == scope } == true
        val gameAmount = game?.takeIf { it.storefrontPolicy == (policy ?: "AUTO") }?.currentAmount(scope, now)
        val proof = if (game != null && gameAmount != null) {
            (game.salePackage(scope, now) ?: discovery.gameOffer)
                ?.takeIf { it.matches(game, gameAmount, now) }
        } else null
        return discovery.bundleIds.mapNotNull { id ->
            val cached = byStorefront[scope]?.get(id) ?: return@mapNotNull null
            val quote = cached.quote
            val details = quote.details?.takeIf { it.contents.any { content -> content.appId == appId } }
                ?: return@mapNotNull null
            val current = currentScope && discovery.isFresh(now) && id !in discovery.retainedBundleIds && quote.isFresh(now)
            val comparison = if (current && gameAmount != null && proof != null) {
                compareBundleToPackage(appId, details, scope, gameAmount, proof)
            } else null
            val included = details.contents.map { it.appId }
            WishlistBundleOffer(
                id, cached.name, scope.country, scope.currency.ifBlank { null }, quote.observedAt,
                current, details,
                wishlistedAppIds = included.intersect(wanted),
                ownedAppIds = included.intersect(owned),
                comparison = comparison,
            )
        }.sortedWith(
            compareBy<WishlistBundleOffer> { it.details.price?.minorUnits == null }
                .thenBy { it.details.price?.minorUnits }
                .thenBy { it.bundleId },
        )
    }

    internal fun nextChangeAt(wanted: Set<Long>, policy: String?, now: Long): Long? = sequence {
        yield(storefrontChecks[policy]?.recheckAt)
        for (appId in wanted) {
            val discovery = selectedDiscovery(appId, policy) ?: continue
            yield(discovery.checkedAt?.plus(FRESHNESS + 1))
            val quotes = byStorefront[discovery.storefront()].orEmpty()
            for (bundleId in discovery.bundleIds) yield(quotes[bundleId]?.quote?.expiresAt())
        }
    }.filterNotNull().filter { it > now }.minOrNull()

    private fun selectedDiscovery(appId: Long, policy: String?): WishlistBundleDiscovery? {
        val known = byApp[appId].orEmpty().filter { it.checkedAt != null || it.bundleIds.isNotEmpty() }
        val active = storefrontChecks[policy]?.storefront
        val preferred = active?.country ?: policy
        return known.firstOrNull { it.storefront() == active }
            ?: known.maxWithOrNull(compareBy({ it.country == preferred }, { it.checkedAt ?: 0 }))
    }
}

private fun WishlistBundleDiscovery.storefront() = BundleStorefront(country, currency)
private fun WishlistBundleQuote.storefront() = BundleStorefront(country, currency)
private fun WishlistBundleDiscovery.isFresh(now: Long) = checkedAt?.let { now - it in 0L..FRESHNESS } == true
private fun WishlistBundleQuote.expiresAt() = minOf(
    observedAt + FRESHNESS + 1,
    details?.componentPriceChangeAt ?: Long.MAX_VALUE,
    invalidatedAt ?: Long.MAX_VALUE,
)

private fun WishlistBundleQuote.isFresh(now: Long) = now >= observedAt && now < expiresAt()
