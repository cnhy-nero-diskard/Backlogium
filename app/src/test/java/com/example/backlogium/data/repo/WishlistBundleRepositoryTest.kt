package com.example.backlogium.data.repo

import androidx.room.Room
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.WishlistItem
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import com.example.backlogium.data.remote.dto.WishlistResponse
import com.example.backlogium.domain.FakeSettingsRepository
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.WishlistBundleComparison
import com.example.backlogium.domain.WishlistSaleDeadline
import com.example.backlogium.ui.library.WishlistPriceGroup
import com.example.backlogium.ui.library.groupWishlistByPrice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.BufferedSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import retrofit2.Response
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class WishlistBundleRepositoryTest {
    private lateinit var db: BacklogiumDatabase
    private val time = TestTime()
    private val settings = FakeSettingsRepository()
    private val client = StoreFixture()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java).build()
    }

    @After fun tearDown() = db.close()

    @Test fun freshGamePricesStillDiscoverBatchesAndKeepIndependentPartialResults() = runBlocking {
        val ids = (1L..51L).toList()
        seedFresh("US", ids)
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(request.ids.map { app(it, if (it == 51L) listOf(71, 72) else listOf(71)) }))
                "bundleid" -> if (request.ids == listOf(72L)) Reply("", code = 503)
                else Reply(items(listOf(bundle(71, ids))))
                else -> currency()
            }
        }
        val repo = repository()

        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())

        assertEquals(listOf(50, 1), client.requests.filter { it.kind == "appid" }.map { it.ids.size })
        assertEquals(listOf(listOf(71L), listOf(72L)), client.requests.filter { it.kind == "bundleid" }.map { it.ids })
        val games = repo.wishlist.first()
        assertEquals(51, games.count { it.bundles.single().current })
        assertEquals(ids.toSet(), games.first().bundles.single().wishlistedAppIds)
        val last = db.wishlistBundleDao().discoveries("US", "USD").single { it.appId == 51L }
        assertNotNull(last.retryAt)
        assertEquals(listOf(71L), last.bundleIds)
        val afterFirstPass = client.requests.toList()
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
        assertEquals(afterFirstPass, client.requests.toList())

        time.now = checkNotNull(last.retryAt)
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(listOf(app(51, listOf(71, 72)))))
                "bundleid" -> Reply(items(listOf(bundle(72, listOf(51)))))
                else -> error("The known storefront needs no further currency lookup")
            }
        }
        repo.refresh()
        assertEquals(listOf(51L), client.requests.filter { it.kind == "appid" }.last().ids)
        assertEquals(listOf(71L, 72L), repo.wishlist.first().last().bundles.map { it.bundleId })
    }

    @Test fun autoVerifiesEvenFullPricesAndAnUnresolvedAutoKeepsOriginalCountryAndDate() = runBlocking {
        seedFresh(null, listOf(42))
        client.oneBundle("PHP")
        val detected = FixtureSaleApi(country = "PH")
        repository(detected).refresh()
        assertEquals(1, detected.countryRequests)
        val calls = client.requests.toList()
        assertTrue(calls.all { it.country == "PH" })

        val unknownCountry = FixtureSaleApi(country = "ZZ")
        val reopened = repository(unknownCountry)
        assertEquals(WishlistRefresh.SKIPPED_FRESH, reopened.refresh())

        val retained = reopened.wishlist.first().single().bundles.single()
        assertEquals("PH", retained.country)
        assertEquals("PHP", retained.currency)
        assertEquals(START, retained.observedAt)
        assertFalse(retained.current)
        assertEquals(calls, client.requests.toList())
        reopened.refresh()
        assertEquals(1, unknownCountry.countryRequests)
    }

    @Test fun autoKeepsAnonymousPricesCurrentWithoutRegionalArithmeticOrExpiredOfferReplay() = runBlocking {
        val ids = listOf(42L, 43L, 44L, 45L)
        settings.setWishlistStoreCountry("")
        db.wishlistDao().upsertItems(ids.map { WishlistItem(it, "Wanted $it", "", it.toInt(), 0, time.now) })
        val expiredAt = time.now - 60 * 60_000
        db.wishlistDao().insertObservations(listOf(
            WishlistPriceObservation(
                appId = 45, observedAt = expiredAt, currency = "PHP", finalMinorUnits = 2000,
                initialMinorUnits = 4000, discountPercent = 50, formatted = "PHP 20.00",
                listFormatted = "PHP 40.00", storefrontPolicy = "AUTO", resolvedStorefront = "PH",
                saleDeadline = WishlistSaleDeadline(time.now - 1, expiredAt, "fixture", "PH", "sub/74"),
            ),
        ))
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(request.ids.map { id ->
                    app(id, if (id == 42L || id == 44L || id == 45L) listOf(71) else emptyList())
                }))
                "bundleid" -> Reply(items(listOf(bundle(71, listOf(42, 44, 45)))))
                else -> currency("USD")
            }
        }

        fun amount(currency: String, final: Int, initial: Int, discount: Int): String {
            fun formatted(value: Int) = "$currency ${value / 100}.${(value % 100).toString().padStart(2, '0')}"
            return """{"success":true,"data":{"price_overview":{"currency":"$currency","initial":$initial,
                "final":$final,"discount_percent":$discount,"initial_formatted":"${formatted(initial)}",
                "final_formatted":"${formatted(final)}"}}}"""
        }
        fun response(ids: String, entries: Map<Long, String>) = Json.decodeFromString<JsonObject>(
            ids.split(',').joinToString(",", "{", "}") { id -> """"$id":${entries.getValue(id.toLong())}""" },
        )

        val detected = FixtureSaleApi(country = "PH")
        val prices = FakePriceApi { requested, country ->
            Response.success(
                when (country) {
                    null -> response(requested, mapOf(
                        42L to amount("USD", 4000, 4000, 0),
                        43L to """{"success":true,"data":[]}""",
                        44L to amount("USD", 2000, 4000, 50),
                        45L to amount("PHP", 2000, 4000, 50),
                    ))
                    "ph" -> response(requested, mapOf(
                        42L to amount("USD", 3000, 3000, 0), // Does not corroborate the anonymous full-price quote.
                        44L to amount("USD", 3000, 3000, 0), // Does not corroborate the anonymous discount.
                        45L to amount("PHP", 2000, 4000, 50), // Replayed expired same-storefront offer.
                    ))
                    else -> error("Unexpected storefront: $country")
                },
            )
        }
        val repo = repository(
            storefront = detected,
            membership = listed(*ids.toLongArray()),
            prices = prices,
            priceSales = SteamSaleDataSource(detected, time),
        )

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        val games = repo.wishlist.first().associateBy { it.appId }
        val fullPrice = games.getValue(42).price as WishlistPrice.Observed
        assertTrue(fullPrice.current)
        assertEquals("USD", fullPrice.currency)
        val unavailable = games.getValue(43).price as WishlistPrice.Unavailable
        assertTrue(unavailable.current)
        val unmatchedDiscount = games.getValue(44).price as WishlistPrice.Observed
        assertTrue(unmatchedDiscount.current)
        assertTrue(unmatchedDiscount.isLiveDiscount)
        assertNull(unmatchedDiscount.saleCountdown)
        assertEquals(expiredAt, (games.getValue(45).price as WishlistPrice.Observed).observedAt)
        assertFalse((games.getValue(45).price as WishlistPrice.Observed).current)

        val latest = db.wishlistDao().observeLatestPrices().first().associateBy { it.appId }
        listOf(42L, 43L, 44L).forEach { assertNull(latest.getValue(it).resolvedStorefront) }
        val fullPriceBundle = games.getValue(42).bundles.single()
        assertEquals("PH", fullPriceBundle.country)
        assertTrue(fullPriceBundle.current)
        assertNull(fullPriceBundle.comparison)
        assertNull(games.getValue(44).bundles.single().comparison)
    }

    @Test fun autoFullPriceComparisonRequiresRegionalAgreementAndVerifiedPackageMembership() = runBlocking {
        val ids = listOf(42L, 43L, 44L)
        settings.setWishlistStoreCountry("")
        val option = { packageId: Long ->
            """{"packageid":$packageId,"package_group":"default","formatted_final_price":"₱20.00","final_price_in_cents":"2000"}"""
        }
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(request.ids.map { app(it, listOf(71), option(it + 900)) }))
                "bundleid" -> Reply(items(listOf(bundle(71, listOf(42, 43, 44, 99), amount = 3000))))
                "packageid" -> Reply(items(request.ids.map { packageItem(it, listOf(it - 900), option(it)) }))
                else -> currency("PHP")
            }
        }
        val prices = FakePriceApi { requested, country ->
            val entries = requested.split(',').mapNotNull { id ->
                val appId = id.toLong()
                val response = when (country) {
                    null -> gamePrice(appId, "PHP")
                    "ph" -> when (appId) {
                        42L -> gamePrice(appId, "PHP")
                        43L -> gamePrice(appId, "PHP", payable = 3000)
                        else -> null // No regional observation for app 44.
                    }
                    else -> error("Unexpected storefront: $country")
                }
                response?.get(id)?.let { id to it }
            }.toMap()
            Response.success(JsonObject(entries))
        }
        val detected = FixtureSaleApi(country = "PH")
        val repo = repository(
            storefront = detected,
            membership = listed(*ids.toLongArray()),
            prices = prices,
            priceSales = SteamSaleDataSource(detected, time),
        )

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        val observations = db.wishlistDao().observeLatestPrices().first().associateBy { it.appId }
        assertEquals("PH", observations.getValue(42).resolvedStorefront)
        assertNull(observations.getValue(43).resolvedStorefront)
        assertNull(observations.getValue(44).resolvedStorefront)
        assertEquals(listOf(942L), client.requests.single { it.kind == "packageid" }.ids)
        assertNotNull(db.wishlistBundleDao().discoveries("PH", "PHP").single { it.appId == 42L }.gameOffer)
        val games = repo.wishlist.first().associateBy { it.appId }
        val confirmed = games.getValue(42).bundles.single()
        assertTrue(confirmed.current)
        assertEquals("PHP", confirmed.currency)
        assertEquals(3000L, confirmed.details.price?.minorUnits)
        assertEquals(listOf(42L, 43L, 44L, 99L), confirmed.details.contents.map { it.appId })
        assertEquals(WishlistBundleComparison(1000, 3), confirmed.comparison)
        assertNull(games.getValue(43).bundles.single().comparison)
        assertNull(games.getValue(44).bundles.single().comparison)
    }

    @Test fun requestsFromThePreviousStorefrontRemainScopedWhenSelectionChanges() = runBlocking {
        seedFresh("US", listOf(42))
        val requested = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(listOf(app(42, listOf(71)))))
                "bundleid" -> {
                    if (request.country == "US") {
                        requested.complete(Unit)
                        check(release.await(8, TimeUnit.SECONDS))
                    }
                    Reply(items(listOf(bundle(71, listOf(42), request.country))))
                }
                else -> currency(if (request.country == "US") "USD" else "PHP")
            }
        }
        val membership = listed(42)
        val priceApi = FakePriceApi { _, country -> Response.success(gamePrice(42, if (country == "US") "USD" else "PHP")) }
        val repo = repository(membership = membership, prices = priceApi)
        val old = async { repo.refresh() }
        try {
            withTimeout(5_000) { requested.await() }
            repo.setStoreCountry("PH")
            assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
            val offer = repo.wishlist.first().single().bundles.single()
            assertEquals("PH", offer.country)
            assertEquals("PHP", offer.currency)
            assertTrue(offer.current)
        } finally {
            release.countDown()
        }
        assertEquals(WishlistRefresh.SKIPPED_FRESH, old.await())
        assertEquals("PH", repo.wishlist.first().single().bundles.single().country)
        assertEquals("US", db.wishlistBundleDao().quotes("US", "USD").single().quote.country)
    }

    @Test fun providerBackoffPreservesQuotesAndConfirmedEmptyRetiresAssociations() = runBlocking {
        seedFresh("US", listOf(42, 43))
        client.oneBundle()
        val repo = repository()
        repo.refresh()
        time.now += WishlistRepository.FRESHNESS_WINDOW_MILLIS + 1
        seedFresh("US", listOf(42, 43))
        client.handler = { request ->
            if (request.kind == "appid") Reply("", code = 429, retryAfter = "300") else currency()
        }
        repo.refresh()

        val games = repo.wishlist.first().associateBy { it.appId }
        val retained = games.getValue(42).bundles.single()
        assertEquals(START, retained.observedAt)
        assertFalse(retained.current)
        assertTrue(games.getValue(43).bundles.isEmpty())
        val reads = client.requests.size
        time.now += 180_000
        repo.refresh()
        assertEquals(reads, client.requests.size)

        time.now += 120_000
        client.handler = { request -> Reply(items(request.ids.map { app(it, emptyList()) })) }
        repo.refresh()
        assertTrue(repo.wishlist.first().all { it.bundles.isEmpty() })
        assertTrue(db.wishlistBundleDao().discoveries("US", "USD").all { it.checkedAt == time.now && it.retryAt == null })
    }

    @Test fun staleMembershipLeavesFreshBundlesAloneAndSamplingOnlyInvalidatesChangedContents() = runBlocking {
        seedFresh("US", listOf(42, 43))
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(request.ids.map { app(it, listOf(it + 100)) }))
                "bundleid" -> Reply(items(request.ids.map { bundle(it, listOf(it - 100)) }))
                else -> currency()
            }
        }
        var firstPrice = 2000
        val membership = listed(42, 43)
        val prices = FakePriceApi { _, _ ->
            Response.success(JsonObject(gamePrice(42, "USD", firstPrice) + gamePrice(43, "USD")))
        }
        val repo = repository(membership = membership, prices = prices)
        repo.refresh()
        val initialCalls = client.requests.toList()
        db.playerProfileDao().clearLastSuccessfulWishlistReadAt()

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(initialCalls, client.requests.toList())
        assertEquals(1, membership.wishlistCalls)

        firstPrice = 3000
        time.now += 100
        repo.refresh(force = true)
        assertEquals(initialCalls, client.requests.toList())
        val retained = repo.wishlist.first().associateBy { it.appId }
        assertFalse(retained.getValue(42).bundles.single().current)
        assertTrue(retained.getValue(43).bundles.single().current)

        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
        assertEquals(listOf(42L), client.requests.filter { it.kind == "appid" }.last().ids)
        assertEquals(listOf(142L), client.requests.filter { it.kind == "bundleid" }.last().ids)
        assertTrue(repo.wishlist.first().all { it.bundles.single().current })
    }

    @Test fun oversizedAndTimedOutResponsesLeaveAlreadyVerifiedExactBatchesUsable() = runBlocking {
        seedFresh("US", listOf(42))
        val allBundles = (101L..201L).toList()
        val stuck = CountDownLatch(1)
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(listOf(app(42, allBundles))))
                "bundleid" -> when (request.ids.first()) {
                    101L -> Reply(items(request.ids.map { bundle(it, listOf(42)) }))
                    151L -> Reply(" ".repeat(SteamBundleDataSource.MAX_RESPONSE_BYTES + 1), streamed = true)
                    else -> {
                        stuck.await(12, TimeUnit.SECONDS)
                        Reply(items(listOf(bundle(201, listOf(42)))))
                    }
                }
                else -> currency()
            }
        }
        val repo = repository()
        val start = System.nanoTime()
        try {
            repo.refresh()
        } finally {
            stuck.countDown()
        }
        val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)
        assertTrue("bundle pass took ${elapsed}ms", elapsed < 11_500)
        assertEquals(listOf(50, 50, 1), client.requests.filter { it.kind == "bundleid" }.map { it.ids.size })
        assertEquals((101L..150L).toList(), repo.wishlist.first().single().bundles.map { it.bundleId })
        assertNotNull(db.wishlistBundleDao().discoveries("US", "USD").single().retryAt)
    }

    @Test fun aRegionalBundleThatLosesItsParentOrIsRestrictedRetiresOnlyThoseAssociations() = runBlocking {
        seedFresh("US", listOf(42, 43))
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(request.ids.map { app(it, listOf(71, 72)) }))
                "bundleid" -> Reply(items(request.ids.map { bundle(it, listOf(42, 43)) }))
                else -> currency()
            }
        }
        val repo = repository()
        repo.refresh()
        assertTrue(repo.wishlist.first().all { it.bundles.size == 2 })

        time.now += WishlistRepository.FRESHNESS_WINDOW_MILLIS + 1
        seedFresh("US", listOf(42, 43))
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(request.ids.map { app(it, listOf(71, 72)) }))
                "bundleid" -> Reply(items(listOf(bundle(71, listOf(43)), """{"id":72,"item_type":2,"success":15,"visible":false}""")))
                else -> currency()
            }
        }
        repo.refresh()
        val games = repo.wishlist.first().associateBy { it.appId }
        assertTrue(games.getValue(42).bundles.isEmpty())
        assertEquals(listOf(71L), games.getValue(43).bundles.map { it.bundleId })
        assertEquals(null, db.wishlistBundleDao().quotes("US", "USD").single { it.quote.bundleId == 72L }.quote.details)
    }

    @Test fun sortsBundlePricesAndShowsExactOwnershipEvenForContentOutsideTheWishlist() = runBlocking {
        seedFresh("US", listOf(42, 43))
        db.gameDao().insertSharedGameIfMissing(43, "Borrowed", "", START)
        db.gameDao().upsert(Game(44, "Owned DLC", "", 0, 0, 0))
        val gameOption = """{"packageid":90,"package_group":"default","formatted_final_price":"$20.00","final_price_in_cents":"2000"}"""
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(listOf(app(42, listOf(71, 73, 72), gameOption), app(43, listOf(71)))))
                "bundleid" -> Reply(items(listOf(
                    bundle(71, listOf(42, 43, 44), dlc = setOf(44)),
                    bundle(73, listOf(42), amount = null),
                    bundle(72, listOf(42, 43), amount = 500),
                )))
                "packageid" -> Reply(items(listOf(packageItem(90, listOf(42, 44), gameOption))))
                else -> currency()
            }
        }
        val repo = repository()
        repo.refresh()

        val entries = repo.wishlist.first()
        assertEquals(listOf(42L, 43L), entries.map { it.appId })
        val offers = entries.first().bundles
        assertEquals(listOf(72L, 71L, 73L), offers.map { it.bundleId })
        assertEquals(WishlistBundleComparison(1000, 1), offers.single { it.bundleId == 71L }.comparison)
        assertEquals(null, offers.first().comparison)
        assertEquals(setOf(42L, 43L), offers[1].wishlistedAppIds)
        assertEquals(setOf(44L), offers[1].ownedAppIds)
        assertEquals(listOf(90L), client.requests.single { it.kind == "packageid" }.ids)
        val calls = client.requests.toList()

        db.gameDao().convertSharedToOwned(43, 5, 0, START)
        val afterPurchase = repo.wishlist.first().single().bundles.single { it.bundleId == 71L }
        assertEquals(setOf(42L), afterPurchase.wishlistedAppIds)
        assertEquals(setOf(43L, 44L), afterPurchase.ownedAppIds)
        assertEquals(WishlistBundleComparison(1000, 1), afterPurchase.comparison)
        assertEquals(calls, client.requests.toList())
    }

    @Test fun reusesSalePackageProofAndKeepsTheGamesOwnCountdownAndExpiry() = runBlocking {
        seedFresh("US", listOf(42, 43))
        val end = START + 3_600_000
        db.wishlistDao().insertObservations(listOf(
            WishlistPriceObservation(
                appId = 43, observedAt = START, currency = "USD", finalMinorUnits = 1000, initialMinorUnits = 2000,
                discountPercent = 50, formatted = "$10.00", storefrontPolicy = "US", resolvedStorefront = "US",
                saleDeadline = WishlistSaleDeadline(end, START, "fixture", "US", "sub/90"),
                verifiedPackageAppIds = listOf(43),
            ),
        ))
        val gameOption = """{"packageid":90,"package_group":"default","formatted_final_price":"$10.00",
            "final_price_in_cents":"1000","original_price_in_cents":"2000","discount_pct":50,
            "active_discounts":[{"discount_end_date":${end / 1_000}}]}"""
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(listOf(app(42, emptyList()), app(43, listOf(71), gameOption))))
                "bundleid" -> Reply(items(listOf(bundle(71, listOf(42, 43)))))
                "packageid" -> error("the matching sale already verified purchase package 90")
                else -> currency()
            }
        }
        val repo = repository()
        repo.refresh()
        val live = repo.wishlist.first()
        val current = live.first()
        assertEquals(43L, current.appId)
        assertEquals(end, (current.price as WishlistPrice.Observed).saleCountdown?.endsAt)
        assertEquals(WishlistBundleComparison(2000, 1), current.bundles.single().comparison)
        assertEquals(listOf(43L, 42L), groupWishlistByPrice(live, false).getValue(WishlistPriceGroup("USD", true)).map { it.appId })

        time.now = end
        val expired = repo.wishlist.first()
        assertEquals(listOf(42L, 43L), expired.map { it.appId })
        assertEquals(null, (expired.last().price as WishlistPrice.Observed).saleCountdown)
        assertTrue(expired.last().bundles.single().current)
        assertEquals(null, expired.last().bundles.single().comparison)
        assertEquals(listOf(43L), groupWishlistByPrice(expired, false).getValue(WishlistPriceGroup("USD", false)).map { it.appId })
        assertTrue(client.requests.none { it.kind == "packageid" })
    }

    @Test fun autoPriceNeedsPerQuoteCountryEvidence_notDetectedOrCachedSameCurrencyCountry() = runBlocking {
        val observedAt = time.now - 60 * 60_000
        db.wishlistDao().upsertItems(listOf(WishlistItem(42, "Wanted 42", "", 42, 0, time.now)))
        db.wishlistDao().insertObservations(listOf(
            WishlistPriceObservation(
                appId = 42, observedAt = observedAt, currency = "USD", finalMinorUnits = 2000,
                initialMinorUnits = 4000, discountPercent = 50, formatted = "USD 20.00",
                listFormatted = "USD 40.00", storefrontPolicy = "AUTO", resolvedStorefront = "US",
                saleDeadline = WishlistSaleDeadline(time.now - 1, observedAt, "fixture", "US", "sub/71"),
            ),
        ))

        client.oneBundle("USD")
        val bundles = bundleRepository(FixtureSaleApi(country = "US"))
        bundles.refresh(null)
        assertEquals("US", bundles.resolvedCountry(null))

        var anonymousLookups = 0
        val prices = FakePriceApi { ids, country ->
            when (country) {
                null -> if (anonymousLookups++ < 2) {
                    Response.success(appPrices(ids, final = 2000, initial = 4000, discount = 50))
                } else {
                    Response.success(appPrices(ids, final = 3000))
                }
                "ca" -> Response.success(appPrices(ids, final = 3000)) // Same USD currency, different quote.
                else -> error("Unexpected country request: $country")
            }
        }
        val detected = FixtureSaleApi(country = "CA")
        val repo = repository(
            membership = listed(42),
            prices = prices,
            bundles = bundles,
            priceSales = SteamSaleDataSource(detected, time),
        )

        repo.refresh(force = true) // CA is detected, but its same-currency quote does not corroborate.
        val firstAutoQuote = db.wishlistDao().observeLatestPrices().first().single()
        assertNull(firstAutoQuote.resolvedStorefront)
        assertEquals("USD", firstAutoQuote.currency)
        assertEquals(emptyList<List<Long>>(), detected.packageRequests)

        time.now += 100
        detected.country = "ZZ" // No valid detected country; the old US bundle check is still cached.
        repo.refresh(force = true) // The identical anonymous sale must not replay the old US discount.
        val secondAutoQuote = db.wishlistDao().observeLatestPrices().first().single()
        assertEquals(time.now, secondAutoQuote.observedAt)
        assertNull(secondAutoQuote.resolvedStorefront)

        time.now += 100
        repo.refresh(force = true) // A changed regular price must not invalidate the cached US bundle.
        val changedAutoQuote = db.wishlistDao().observeLatestPrices().first().single()
        assertEquals(time.now, changedAutoQuote.observedAt)
        assertNull(changedAutoQuote.resolvedStorefront)
        assertNull(db.wishlistBundleDao().quotes("US", "USD").single().quote.invalidatedAt)
        assertEquals(true, (repo.wishlist.first().single().price as WishlistPrice.Observed).current)
        assertNull(repo.wishlist.first().single().bundles.single().comparison)
    }

    @Test fun autoStorefrontChangeRefreshesAFreshQuoteFromThePreviousCountry() = runBlocking {
        settings.setWishlistStoreCountry("")
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(time.now)
        db.wishlistDao().upsertItems(listOf(WishlistItem(42, "Wanted 42", "", 42, 0, time.now)))
        db.wishlistDao().insertObservations(
            listOf(
                WishlistPriceObservation(
                    appId = 42, observedAt = time.now, currency = "PHP", finalMinorUnits = 2_000,
                    initialMinorUnits = 2_000, discountPercent = 0, formatted = "PHP 20.00",
                    storefrontPolicy = "AUTO", resolvedStorefront = "PH",
                ),
            ),
        )
        val detected = FixtureSaleApi(country = "US")
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(listOf(app(42, emptyList()))))
                else -> currency("USD")
            }
        }
        val bundles = bundleRepository(detected)
        bundles.refresh(null)
        var priceRequests = 0
        val repo = repository(
            storefront = detected,
            membership = listed(42),
            prices = FakePriceApi { _, country ->
                priceRequests++
                assertNull(country)
                Response.success(gamePrice(42, "USD"))
            },
            bundles = bundles,
        )

        assertEquals("US", bundles.resolvedCountry(null))
        val before = repo.wishlist.first().single().price as WishlistPrice.Observed
        assertEquals("PHP 20.00", before.formatted)
        assertFalse(before.current)
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        val refreshed = repo.wishlist.first().single().price as WishlistPrice.Observed
        assertEquals("20.00", refreshed.formatted)
        assertEquals(time.now, refreshed.observedAt)
        assertTrue(refreshed.current)
        assertEquals(1, priceRequests)
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
        assertEquals(1, priceRequests)
    }

    @Test fun packageProofUsesTheSameAutoStorefrontObservationAsDisplay() = runBlocking {
        settings.setWishlistStoreCountry("")
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(time.now)
        db.wishlistDao().upsertItems(listOf(WishlistItem(42, "Wanted 42", "", 42, 0, time.now)))
        val end = time.now + 60 * 60_000
        db.wishlistDao().insertObservations(
            listOf(
                WishlistPriceObservation(
                    appId = 42, observedAt = time.now - 1_000, currency = "USD", finalMinorUnits = 1_000,
                    initialMinorUnits = 2_000, discountPercent = 50, formatted = "USD 10.00",
                    storefrontPolicy = "AUTO", resolvedStorefront = "US",
                    saleDeadline = WishlistSaleDeadline(end, time.now - 1_000, "fixture", "US", "sub/90"),
                ),
                WishlistPriceObservation(
                    appId = 42, observedAt = time.now - 500, currency = "PHP", finalMinorUnits = 500,
                    initialMinorUnits = 1_000, discountPercent = 50, formatted = "PHP 5.00",
                    storefrontPolicy = "AUTO", resolvedStorefront = "PH",
                    saleDeadline = WishlistSaleDeadline(end, time.now - 500, "fixture", "PH", "sub/91"),
                ),
            ),
        )
        val gameOption = """{"packageid":90,"package_group":"default","formatted_final_price":"$10.00",
            "final_price_in_cents":"1000","original_price_in_cents":"2000","discount_pct":50,
            "active_discounts":[{"discount_end_date":${end / 1_000}}]}"""
        client.handler = { request ->
            when (request.kind) {
                "appid" -> Reply(items(listOf(app(42, listOf(71), gameOption))))
                "bundleid" -> Reply(items(listOf(bundle(71, listOf(42, 43)))))
                "packageid" -> Reply(items(listOf(packageItem(90, listOf(42), gameOption))))
                else -> currency("USD")
            }
        }
        val detected = FixtureSaleApi(country = "US")
        val bundles = bundleRepository(detected)

        bundles.refresh(null)

        assertEquals(listOf(90L), client.requests.single { it.kind == "packageid" }.ids)
        val repo = repository(
            storefront = detected,
            prices = FakePriceApi { _, _ -> error("the selected US observation is already fresh") },
            bundles = bundles,
        )
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
        val game = repo.wishlist.first().single()
        val displayed = game.price as WishlistPrice.Observed
        assertEquals("USD 10.00", displayed.formatted)
        assertEquals(time.now - 1_000, displayed.observedAt)
        assertTrue(displayed.current)
        assertEquals(WishlistBundleComparison(2_000, 1), game.bundles.single().comparison)
    }

    private fun repository(
        storefront: FixtureSaleApi = FixtureSaleApi(),
        membership: FakeWishlistApi = FakeWishlistApi(wishlist = { error("membership is fresh") }),
        prices: FakePriceApi = FakePriceApi { _, _ -> error("game pricing is fresh") },
        bundles: WishlistBundleRepository? = null,
        priceSales: SteamSaleDataSource? = null,
    ): WishlistRepository {
        val bundleRepository = bundles ?: bundleRepository(storefront)
        return WishlistRepository(
            db.wishlistDao(), db.playerProfileDao(), FakeCredentials("test-steam-id"),
            SteamWishlistDataSource(membership), SteamStorePriceDataSource(prices, priceSales),
            time, settings, bundleRepository,
        )
    }

    private fun bundleRepository(storefront: FixtureSaleApi) = WishlistBundleRepository(
        db.wishlistBundleDao(), db.wishlistDao(),
        SteamBundleDataSource(client.http, SteamSaleDataSource(storefront, time), time),
        time,
    )

    private suspend fun seedFresh(country: String?, ids: List<Long>) {
        settings.setWishlistStoreCountry(country.orEmpty())
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(time.now)
        db.wishlistDao().upsertItems(ids.map { WishlistItem(it, "Wanted $it", "", it.toInt(), 0, time.now) })
        db.wishlistDao().insertObservations(ids.map {
            WishlistPriceObservation(
                appId = it, observedAt = time.now, currency = if (country == "US") "USD" else "PHP",
                finalMinorUnits = 2000, initialMinorUnits = 2000, discountPercent = 0, formatted = "20.00",
                storefrontPolicy = country ?: "AUTO", resolvedStorefront = country,
            )
        })
    }

    private fun listed(vararg ids: Long) = FakeWishlistApi(wishlist = {
        val items = ids.joinToString(",") { """{"appid":$it,"priority":$it,"date_added":1}""" }
        Json.decodeFromString<WishlistResponse>("""{"response":{"items":[$items]}}""")
    })

    private fun gamePrice(app: Long, currency: String, payable: Int = 2000): JsonObject = Json.decodeFromString(
        """{"$app":{"success":true,"data":{"price_overview":{"currency":"$currency","initial":$payable,
          "final":$payable,"discount_percent":0,"final_formatted":"20.00"}}}}""",
    )

    private fun appPrices(ids: String, final: Int, initial: Int = final, discount: Int = 0) = Json.decodeFromString<JsonObject>(
        ids.split(',').joinToString(",", "{", "}") { id ->
            """"$id":{"success":true,"data":{"price_overview":{"currency":"USD","initial":$initial,"final":$final,
                "discount_percent":$discount,"initial_formatted":"USD $initial","final_formatted":"USD $final"}}}"""
        },
    )

    private data class Request(val country: String, val kind: String, val ids: List<Long>)
    private data class Reply(val body: String, val code: Int = 200, val retryAfter: String? = null, val streamed: Boolean = false)

    private class StoreFixture {
        val requests = Collections.synchronizedList(mutableListOf<Request>())
        var handler: (Request) -> Reply = { error("Unexpected StoreBrowse request $it") }

        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val json = Json.decodeFromString<JsonObject>(checkNotNull(request.url.queryParameter("input_json")))
            val country = checkNotNull(json.str("country_code") ?: json.obj("context").str("country_code"))
            val ids = json["ids"] as? JsonArray
            val kind = (ids?.first() as? JsonObject)?.keys?.single() ?: "currency"
            val numbers = ids.orEmpty().map { checkNotNull((it as JsonObject).num(kind)) }
            val call = Request(country, kind, numbers)
            requests += call
            val result = handler(call)
            val response = result.body.toResponseBody("application/json".toMediaType())
            okhttp3.Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("Fixture").code(result.code)
                .apply { result.retryAfter?.let { header("Retry-After", it) } }
                .body(if (result.streamed) object : ResponseBody() {
                    override fun contentType() = response.contentType()
                    override fun contentLength() = -1L
                    override fun source(): BufferedSource = response.source()
                } else response)
                .build()
        }.build()

        fun oneBundle(currency: String = "USD") {
            handler = { request ->
                when (request.kind) {
                    "appid" -> Reply(items(request.ids.map { app(it, if (it == 42L) listOf(71) else emptyList()) }))
                    "bundleid" -> Reply(items(listOf(bundle(71, listOf(42)))))
                    else -> currency(currency)
                }
            }
        }
    }

    private class TestTime : TimeProvider {
        @Volatile var now = START
        override fun nowMillis() = now
        override fun today() = LocalDate.of(2026, 12, 5)
        override fun zone() = ZoneId.of("UTC")
    }

    private companion object {
        const val START = 1_796_472_000_000L

        fun items(values: List<String>) = """{"response":{"store_items":[${values.joinToString(",")}]}}"""
        fun app(id: Long, bundles: List<Long>, gameOption: String? = null): String {
            val options = (listOfNotNull(gameOption) + bundles.map { """{"bundleid":$it}""" }).joinToString(",")
            return """{"id":$id,"appid":$id,"item_type":0,"success":1,"visible":true,"purchase_options":[$options]}"""
        }

        fun bundle(
            id: Long,
            apps: List<Long>,
            name: String = "Bundle $id",
            dlc: Set<Long> = emptySet(),
            amount: Int? = 3000,
        ): String {
            val price = amount?.let {
                val formatted = BigDecimal.valueOf(it.toLong(), 2).toPlainString()
                """, "formatted_final_price":"$formatted", "final_price_in_cents":"$it""""
            }.orEmpty()
            return """{"id":$id,"item_type":2,"success":1,"visible":true,"name":"$name",
                "included_appids":$apps,"included_items":{"included_apps":[${members(apps, dlc)}]},
                "purchase_options":[{"bundleid":$id,"must_purchase_as_set":false$price}]}"""
        }

        private fun members(apps: List<Long>, dlc: Set<Long>) = apps.joinToString(",") {
            val type = if (it in dlc) 4 else 0
            """{"id":$it,"appid":$it,"item_type":0,"success":1,"type":$type}"""
        }

        fun packageItem(id: Long, apps: List<Long>, option: String) =
            """{"id":$id,"item_type":1,"success":1,"visible":true,"included_appids":$apps,
               "included_items":{"included_apps":[${members(apps, emptySet())}]},"purchase_options":[$option]}"""

        fun currency(code: String = "USD") = Reply("""{"response":{"currency_code":"$code"}}""")
    }
}
