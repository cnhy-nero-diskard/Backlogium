package com.example.backlogium.data.repo

import androidx.room.Room
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.WishlistItem
import com.example.backlogium.data.local.entity.WishlistPriceObservation
import com.example.backlogium.data.remote.SteamStoreApi
import com.example.backlogium.data.remote.dto.StoreItemsResponse
import com.example.backlogium.data.remote.dto.WishlistResponse
import com.example.backlogium.domain.FakeSettingsRepository
import com.example.backlogium.domain.TimeProvider
import com.example.backlogium.domain.WishlistSaleCountdown
import com.example.backlogium.domain.WishlistSaleDeadline
import com.example.backlogium.ui.library.WishlistPriceGroup
import com.example.backlogium.ui.library.groupWishlistByPrice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

/** The read side: Steam's ordering, price states, and ownership reconciliation. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WishlistRepositoryTest {

    private lateinit var db: BacklogiumDatabase
    private lateinit var repository: WishlistRepository
    private val clock = FixedTime(NOW)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = repository()
    }

    private fun repository(
        steamId: String? = "76561197979911851",
        api: FakeWishlistApi = FakeWishlistApi(),
        priceApi: SteamStoreApi = FakePriceApi { _, _ -> Response.success(JsonObject(emptyMap())) },
        time: TimeProvider = clock,
        sales: SteamSaleDataSource? = null,
        settings: SettingsRepository? = null,
    ) = WishlistRepository(
        wishlistDao = db.wishlistDao(),
        playerProfileDao = db.playerProfileDao(),
        credentials = FakeCredentials(steamId),
        wishlistSource = SteamWishlistDataSource(api),
        priceSource = SteamStorePriceDataSource(priceApi, sales),
        time = time,
        settings = settings,
    )

    @After fun tearDown() = db.close()

    @Test fun entriesFollowSteamsPriorityOrder_withUnprioritizedLast() = runBlocking {
        db.wishlistDao().upsertItems(
            listOf(
                item(appId = 1, priority = 0, addedAt = 10),
                item(appId = 2, priority = 2),
                item(appId = 3, priority = 0, addedAt = 5),
                item(appId = 4, priority = 1),
            ),
        )

        // Priority 0 means "unprioritized", not "first" — ordering by the column alone would put
        // both unranked entries above the player's actual first choice.
        assertEquals(listOf(4L, 2L, 3L, 1L), repository.wishlist.first().map { it.appId })
    }

    @Test fun aLiveDiscountFloatsToTheTop_keepingSteamsOrderWithinEachGroup() = runBlocking {
        db.wishlistDao().upsertItems(
            listOf(
                item(appId = 1, priority = 1),
                item(appId = 2, priority = 2),
                item(appId = 3, priority = 3),
                item(appId = 4, priority = 4),
            ),
        )
        db.wishlistDao().insertObservations(
            listOf(
                price(appId = 1, at = NOW),
                price(appId = 2, at = NOW, discount = 50),
                price(appId = 4, at = NOW, discount = 75),
            ),
        )

        // Discounted first, but the player's own ranking still decides the order inside each
        // group — 2 before 4, then 1 before 3.
        assertEquals(listOf(2L, 4L, 1L, 3L), repository.wishlist.first().map { it.appId })
    }

    @Test fun malformedDiscountPercentagesDoNotPromoteOrAffectPriceRanking() = runBlocking {
        val appIds = (1L..5L).toList()
        db.wishlistDao().upsertItems(appIds.mapIndexed { index, appId ->
            item(appId = appId, priority = index + 1)
        })
        val repo = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(NOT_READABLE) }),
            priceApi = storePriceFixtureApi { MALFORMED_DISCOUNT_PERCENTAGES },
        )

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        val dealsFirst = repo.wishlist.first()
        assertEquals(listOf(4L, 1L, 2L, 3L, 5L), dealsFirst.map { it.appId })
        val prices = dealsFirst.associate { it.appId to it.price as WishlistPrice.Observed }
        listOf(1L, 2L, 3L).forEach { appId ->
            val invalidDiscount = prices.getValue(appId)
            assertEquals(0, invalidDiscount.discountPercent)
            assertNull(invalidDiscount.listFormatted)
            val finalMinorUnits = mapOf(1L to 900L, 2L to 700L, 3L to 600L).getValue(appId)
            assertEquals(finalMinorUnits, invalidDiscount.finalMinorUnits)
            assertEquals(
                mapOf(1L to "USD 9.00", 2L to "USD 7.00", 3L to "USD 6.00").getValue(appId),
                invalidDiscount.formatted,
            )
            assertEquals(
                RankableWishlistPrice("USD", invalidDiscount.finalMinorUnits!!),
                invalidDiscount.rankablePrice,
            )
        }
        assertEquals(100, prices.getValue(4L).discountPercent)
        assertEquals("USD 10.00", prices.getValue(4L).listFormatted)
        assertEquals("USD 0.00", prices.getValue(4L).formatted)

        assertEquals(
            listOf(4L, 3L, 2L, 1L, 5L),
            groupWishlistByPrice(dealsFirst, descending = false).values.flatten().map { it.appId },
        )
    }

    @Test fun aRetainedDiscountDoesNotFloat() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 1, priority = 1), item(appId = 2, priority = 2)))
        db.wishlistDao().insertObservations(
            listOf(
                price(
                    appId = 2,
                    at = NOW - WishlistRepository.FRESHNESS_WINDOW_MILLIS - 1,
                    discount = 75,
                ),
            ),
        )

        // A sale seen yesterday says nothing about today; promoting it would dress a price the
        // app is unsure of as the most urgent thing on the list.
        assertEquals(listOf(1L, 2L), repository.wishlist.first().map { it.appId })
    }

    @Test fun anOwnedGameIsNoLongerPresentedAsWanted() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 1), item(appId = 2)))
        db.gameDao().upsertAll(listOf(game(2)))

        assertEquals(listOf(1L), repository.wishlist.first().map { it.appId })
    }

    @Test fun aFreshObservationIsCurrent_andAnOldOneIsRetainedWithItsDate() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 1), item(appId = 2)))
        val stale = NOW - WishlistRepository.FRESHNESS_WINDOW_MILLIS - 1
        db.wishlistDao().insertObservations(
            listOf(price(appId = 1, at = NOW), price(appId = 2, at = stale)),
        )

        val byId = repository.wishlist.first().associateBy { it.appId }
        assertEquals(
            WishlistPrice.Observed("P2,099.00", null, 0, NOW, current = true, finalMinorUnits = 209900, currency = "PHP"),
            byId.getValue(1L).price,
        )
        assertEquals(
            WishlistPrice.Observed("P2,099.00", null, 0, stale, current = false, finalMinorUnits = 209900, currency = "PHP"),
            byId.getValue(2L).price,
        )
    }

    @Test fun onlyTheLatestObservationIsPresented_andEarlierOnesAreKept() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 1)))
        db.wishlistDao().insertObservations(listOf(price(appId = 1, at = NOW - 1000, formatted = "P1.00")))
        db.wishlistDao().insertObservations(listOf(price(appId = 1, at = NOW, formatted = "P2.00")))

        val price = repository.wishlist.first().single().price as WishlistPrice.Observed
        assertEquals("P2.00", price.formatted)
        // Appended, never overwritten: the history is the whole reason the table exists.
        assertEquals(2, observationCount())
    }

    @Test fun explicitStorefrontKeepsItsQuoteAheadOfANewerAutoQuoteAfterFailedRefresh() = runBlocking {
        val settings = FakeSettingsRepository().apply { setWishlistStoreCountry("PH") }
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(NOW - 1_000)
        db.wishlistDao().upsertItems(listOf(item(appId = 42)))
        db.wishlistDao().insertObservations(
            listOf(
                price(42, NOW - 5_000, formatted = "₱20.00").copy(
                    storefrontPolicy = "PH", resolvedStorefront = "PH",
                ),
            ),
        )
        var priceRequests = 0
        val repo = repository(
            api = listedStorefrontWishlist(42),
            priceApi = FakePriceApi { _, _ ->
                priceRequests++
                throw IOException("price endpoint unavailable")
            },
            settings = settings,
        )

        assertEquals("₱20.00", (repo.wishlist.first().single().price as WishlistPrice.Observed).formatted)
        repo.setStoreCountry(null)
        assertNull(repo.storeCountry.first())
        db.wishlistDao().insertObservations(
            listOf(
                price(42, NOW - 1_000, formatted = "Auto PH quote", discount = 50).copy(
                    storefrontPolicy = "AUTO",
                    resolvedStorefront = "PH",
                    saleDeadline = WishlistSaleDeadline(NOW + 60_000, NOW - 1_000, "fixture", "PH", "sub/90"),
                ),
            ),
        )
        repo.setStoreCountry("PH")
        assertEquals("Auto PH quote", db.wishlistDao().observeLatestPrices().first().single().formatted)
        assertEquals("₱20.00", db.wishlistDao().observeLatestPricesForDisplay("PH", "PH").first().single().formatted)
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh(force = true))

        val displayed = repo.wishlist.first().single().price as WishlistPrice.Observed
        assertEquals("₱20.00", displayed.formatted)
        assertEquals(NOW - 5_000, displayed.observedAt)
        assertEquals(true, displayed.current)
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
        assertEquals(1, priceRequests)
        assertEquals(2, observationCount())
    }

    @Test fun aRecordedAbsenceIsUnavailable_andNoObservationAtAllClaimsNothing() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 1), item(appId = 2)))
        db.wishlistDao().insertObservations(listOf(noPrice(appId = 1, at = NOW)))

        val byId = repository.wishlist.first().associateBy { it.appId }
        assertEquals(WishlistPrice.Unavailable(NOW), byId.getValue(1L).price)
        assertEquals(WishlistPrice.NeverObserved, byId.getValue(2L).price)
    }

    @Test fun aDiscountCarriesTheStruckThroughListPrice() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 1)))
        db.wishlistDao().insertObservations(
            listOf(price(appId = 1, at = NOW, formatted = "P849.75", listFormatted = "P3,399.00", discount = 75)),
        )

        assertEquals(
            WishlistPrice.Observed("P849.75", "P3,399.00", 75, NOW, current = true, finalMinorUnits = 209900, currency = "PHP"),
            repository.wishlist.first().single().price,
        )
    }

    @Test fun everyEntryOffersItsStorePage() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 292030)))

        assertEquals(
            "https://store.steampowered.com/app/292030",
            repository.wishlist.first().single().storeUrl,
        )
    }

    @Test fun theFreshnessWindowCountsAnUnobservedEntryAsStale() = runBlocking {
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(NOW - 1_000)
        db.wishlistDao().upsertItems(listOf(item(appId = 1), item(appId = 2)))
        db.wishlistDao().insertObservations(listOf(price(appId = 1, at = NOW)))
        val priceApi = FakePriceApi { ids, _ -> Response.success(pricedChunk(ids)) }

        assertEquals(
            WishlistRefresh.REFRESHED,
            repository(api = listedStorefrontWishlist(1, 2), priceApi = priceApi).refresh(),
        )
        // Otherwise the one entry with no price would be the one entry a refresh never covers.
        assertEquals(listOf("1,2"), priceApi.requests.map { it.first })
    }

    @Test fun aRefreshStoresSteamsEntriesWithTheirNamesAndPrices() = runBlocking {
        val repo = repository(
            api = FakeWishlistApi(
                wishlist = { wishlistJson(WISHLIST) },
                storeItems = { storeItemsJson(STORE_ITEMS) },
            ),
            priceApi = FakePriceApi { _, _ -> Response.success(pricesJson(PRICED)) },
        )

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        val entry = repo.wishlist.first().single()
        assertEquals(292030L, entry.appId)
        assertEquals("The Witcher 3: Wild Hunt", entry.name)
        assertEquals(WishlistPrice.Observed("P2,099.00", null, 0, NOW, current = true, finalMinorUnits = 209900, currency = "PHP"), entry.price)
        assertEquals(WishlistAvailability.AVAILABLE, repo.availability.value)
    }

    @Test fun aLivePackageLookupStoresItsQuoteAndDeadlineWithTheObservation() = runBlocking {
        val time = FixedTime(SALE_NOW_SECONDS * 1_000)
        val priceCountries = mutableListOf<String?>()
        db.wishlistDao().upsertItems(listOf(item(appId = 42)))
        val repo = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(NOT_READABLE) }),
            priceApi = storePriceFixtureApi {
                priceCountries += it.url.queryParameter("cc")
                """{"42":{"success":true,"data":{"price_overview":{
                    "currency":"PHP","initial":4000,"final":2000,"discount_percent":50,
                    "initial_formatted":"P40.00","final_formatted":"P20.00"
                }}}}"""
            },
            time = time,
            sales = SteamSaleDataSource(FixtureSaleApi(), time),
        )

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(listOf(null, "ph"), priceCountries)
        val stored = db.wishlistDao().observeLatestPrices().first().single()
        assertEquals("₱20.00", stored.formatted)
        assertEquals("PH", stored.resolvedStorefront)
        assertEquals("PH", stored.saleDeadline?.storefront)
        assertEquals("sub/71", stored.saleDeadline?.offerId)
        assertEquals(time.nowMillis(), stored.saleDeadline?.verifiedAt)
        val projected = repo.wishlist.first().single().price as WishlistPrice.Observed
        assertEquals((SALE_NOW_SECONDS + 3_600) * 1_000, projected.saleCountdown?.endsAt)
    }

    @Test fun aSecondOpenInsideTheFreshnessWindowMakesNoRequest() = runBlocking {
        val api = FakeWishlistApi(
            wishlist = { wishlistJson(WISHLIST) },
            storeItems = { storeItemsJson(STORE_ITEMS) },
        )
        val priceApi = FakePriceApi { ids, _ -> Response.success(pricedChunk(ids)) }
        val repo = repository(api = api, priceApi = priceApi)

        repo.refresh()
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())

        assertEquals(1, api.wishlistCalls)
        assertEquals(1, priceApi.requests.size)
    }

    @Test fun anEmptyWishlistStaysFreshAfterReopeningInsideTheWindow() = runBlocking {
        val firstApi = FakeWishlistApi(wishlist = { wishlistJson(EMPTY_WISHLIST) })
        val firstPriceApi = FakePriceApi { _, _ -> error("an empty wishlist must not be priced") }
        val first = repository(api = firstApi, priceApi = firstPriceApi)

        assertEquals(WishlistRefresh.REFRESHED, first.refresh())

        val reopenedApi = FakeWishlistApi(wishlist = { error("fresh membership must not be re-read") })
        val reopenedPriceApi = FakePriceApi { _, _ -> error("a fresh empty wishlist must not be priced") }
        val reopened = repository(api = reopenedApi, priceApi = reopenedPriceApi)

        assertEquals(WishlistRefresh.SKIPPED_FRESH, reopened.refresh())
        assertEquals(WishlistAvailability.AVAILABLE, reopened.availability.value)
        assertEquals(0, reopenedApi.wishlistCalls)
        assertEquals(0, reopenedPriceApi.requests.size)
    }

    @Test fun anEntirelyOwnedWishlistStaysFreshWithoutARedundantPriceRequest() = runBlocking {
        db.gameDao().upsertAll(listOf(game(1)))
        val first = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(OWNED_ONLY_WISHLIST) }),
            priceApi = FakePriceApi { _, _ -> error("an entirely-owned wishlist must not be priced") },
        )

        assertEquals(WishlistRefresh.REFRESHED, first.refresh())

        val reopenedApi = FakeWishlistApi(wishlist = { error("fresh membership must not be re-read") })
        val reopenedPriceApi = FakePriceApi { _, _ -> error("owned entries must never be priced") }
        val reopened = repository(api = reopenedApi, priceApi = reopenedPriceApi)

        assertEquals(WishlistRefresh.SKIPPED_FRESH, reopened.refresh())
        assertEquals(0, reopenedApi.wishlistCalls)
        assertEquals(0, reopenedPriceApi.requests.size)
    }

    @Test fun anOwnedWishlistEntryDoesNotPreventFreshnessSkippingForWantedEntries() = runBlocking {
        db.gameDao().upsertAll(listOf(game(1)))
        val api = FakeWishlistApi(
            wishlist = { wishlistJson(WISHLIST_WITH_OWNED_ENTRY) },
            storeItems = { storeItemsJson(STORE_ITEMS_WITH_OWNED_ENTRY) },
        )
        val priceApi = FakePriceApi { ids, _ -> Response.success(pricedChunk(ids)) }
        val repo = repository(api = api, priceApi = priceApi)

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())

        // The owned row is hidden and excluded from both the first price request and freshness.
        assertEquals(1, api.wishlistCalls)
        assertEquals(listOf("2"), priceApi.requests.map { it.first })
    }

    @Test fun theSamplerIgnoresTheFreshnessWindowEntirely() = runBlocking {
        val api = FakeWishlistApi(
            wishlist = { wishlistJson(WISHLIST) },
            storeItems = { storeItemsJson(STORE_ITEMS) },
        )
        val repo = repository(api = api, priceApi = FakePriceApi { _, _ -> Response.success(pricesJson(PRICED)) })

        repo.refresh()
        // The periodic sampler exists to record history on days nobody opens the section, so it
        // must not be turned away by the window the view path just refreshed.
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh(force = true))
        assertEquals(2, api.wishlistCalls)
        assertEquals(2, observationCount())
    }

    @Test fun anUnreadableWishlistLeavesRetainedEntriesAndTheirDatesAlone() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 1)))
        val observedAt = NOW - WishlistRepository.FRESHNESS_WINDOW_MILLIS - 1
        db.wishlistDao().insertObservations(listOf(price(appId = 1, at = observedAt)))
        val repo = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(NOT_READABLE) }),
            priceApi = FakePriceApi { _, _ ->
                Response.error(500, "down".toResponseBody("text/plain".toMediaType()))
            },
        )

        repo.refresh()

        assertEquals(WishlistAvailability.NOT_READABLE, repo.availability.value)
        val entry = repo.wishlist.first().single()
        assertEquals(1L, entry.appId)
        // Retained with its original date, never cleared and never re-dated to now.
        assertEquals(
            WishlistPrice.Observed("P2,099.00", null, 0, observedAt, current = false, finalMinorUnits = 209900, currency = "PHP"),
            entry.price,
        )
    }

    @Test fun legacyPositiveAndZeroKeepTheirDisplayAndDateButOnlyPositiveRanks() = runBlocking {
        val observedAt = NOW - WishlistRepository.FRESHNESS_WINDOW_MILLIS - 1
        db.wishlistDao().upsertItems(listOf(item(appId = 1), item(appId = 2)))
        db.wishlistDao().insertObservations(
            listOf(
                price(appId = 1, at = observedAt).copy(currency = " php "),
                price(appId = 2, at = observedAt, formatted = "P0.00").copy(finalMinorUnits = 0L),
            ),
        )

        val prices = repository.wishlist.first().associate { it.appId to it.price as WishlistPrice.Observed }

        assertEquals(RankableWishlistPrice("PHP", 209900L), prices.getValue(1L).rankablePrice)
        val zero = prices.getValue(2L)
        assertEquals("P0.00", zero.formatted)
        assertEquals(observedAt, zero.observedAt)
        assertEquals(false, zero.current)
        assertNull(zero.rankablePrice)
    }

    @Test fun partialJsonRefreshAppendsOnlyAnswersAndUsesTheirLatestSortEvidence() = runBlocking {
        val earlier = NOW - WishlistRepository.FRESHNESS_WINDOW_MILLIS - 1
        val appIds = (1L..5L).toList()
        db.wishlistDao().upsertItems(appIds.map { item(appId = it) })
        db.wishlistDao().insertObservations(appIds.map { price(appId = it, at = earlier) })
        val repo = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(NOT_READABLE) }),
            priceApi = storePriceFixtureApi { PARTIAL_PRICES },
        )

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        val prices = repo.wishlist.first().associate { it.appId to it.price }
        val formattedOnly = prices.getValue(1L) as WishlistPrice.Observed
        assertEquals("Display only", formattedOnly.formatted)
        assertEquals(NOW, formattedOnly.observedAt)
        assertEquals(true, formattedOnly.current)
        assertNull(formattedOnly.finalMinorUnits)
        assertNull(formattedOnly.rankablePrice)
        val valid = prices.getValue(2L) as WishlistPrice.Observed
        assertEquals(NOW, valid.observedAt)
        assertEquals(RankableWishlistPrice("USD", 900L), valid.rankablePrice)
        val unresolved = prices.getValue(3L) as WishlistPrice.Observed
        assertEquals(earlier, unresolved.observedAt)
        assertEquals(RankableWishlistPrice("PHP", 209900L), unresolved.rankablePrice)
        assertEquals(WishlistPrice.Unavailable(NOW), prices.getValue(4L))
        val zero = prices.getValue(5L) as WishlistPrice.Observed
        assertEquals(true, zero.explicitZero)
        assertEquals(RankableWishlistPrice("USD", 0L), zero.rankablePrice)
        assertEquals(9, observationCount())
    }

    @Test fun aFailedChunkLeavesOnlyItsOwnPricesAtTheirPreviousValues() = runBlocking {
        // 101 wanted games is two price requests. The one carrying 101 fails.
        val appIds = (1L..101L).toList()
        db.wishlistDao().upsertItems(appIds.map { item(appId = it) })
        db.wishlistDao().insertObservations(
            listOf(price(appId = 101, at = NOW - 5_000, formatted = "P1.00")),
        )
        val repo = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(NOT_READABLE) }),
            priceApi = FakePriceApi { ids, _ ->
                if ("101" in ids.split(",")) {
                    Response.error(500, "down".toResponseBody("text/plain".toMediaType()))
                } else {
                    Response.success(pricedChunk(ids))
                }
            },
        )

        repo.refresh()

        val byId = repo.wishlist.first().associateBy { it.appId }
        assertEquals(NOW, (byId.getValue(1L).price as WishlistPrice.Observed).observedAt)
        // The failed chunk recorded nothing, so this app keeps the price and date it already had.
        assertEquals(
            WishlistPrice.Observed("P1.00", null, 0, NOW - 5_000, current = true, finalMinorUnits = 209900, currency = "PHP"),
            byId.getValue(101L).price,
        )
    }

    @Test fun aFailedWishlistReadDoesNotBecomeFreshFromASuccessfulPriceRefresh() = runBlocking {
        val staleMembership = NOW - WishlistRepository.FRESHNESS_WINDOW_MILLIS - 1
        db.wishlistDao().upsertItems(listOf(item(appId = 1, lastSeenAt = staleMembership)))
        var wishlistAttempt = 0
        val api = FakeWishlistApi(wishlist = {
            wishlistAttempt++
            if (wishlistAttempt == 1) throw IOException("offline")
            wishlistJson(NOT_READABLE)
        })
        val priceApi = FakePriceApi { ids, _ -> Response.success(pricedChunk(ids)) }
        val repo = repository(api = api, priceApi = priceApi)

        // The membership read fails, but retained entries still get a fresh price observation.
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(1, api.wishlistCalls)

        // The membership timestamp stayed stale, so a fresh price must not suppress this retry.
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(2, api.wishlistCalls)
    }

    @Test fun afterAForcedFailedRead_reopeningRetriesMembershipDespiteFreshPrices() = runBlocking {
        var wishlistAttempt = 0
        val api = FakeWishlistApi(wishlist = {
            wishlistAttempt++
            if (wishlistAttempt == 1) wishlistJson(WISHLIST) else wishlistJson(NOT_READABLE)
        })
        val priceApi = FakePriceApi { ids, _ -> Response.success(pricedChunk(ids)) }
        val first = repository(api = api, priceApi = priceApi)

        assertEquals(WishlistRefresh.REFRESHED, first.refresh())
        // The forced sampler read fails, but its price pass succeeds and records a fresh observation.
        assertEquals(WishlistRefresh.REFRESHED, first.refresh(force = true))

        val reopened = repository(api = api, priceApi = priceApi)
        assertEquals(WishlistRefresh.REFRESHED, reopened.refresh())
        assertEquals(3, api.wishlistCalls)
    }

    @Test fun aPriceExpiresWhileTheSectionIsOpen_withoutAnyDatabaseEmission() = runTest {
        val virtualClock = VirtualTime(this)
        db.wishlistDao().upsertItems(
            listOf(item(appId = 1, priority = 2), item(appId = 2, priority = 1)),
        )
        db.wishlistDao().insertObservations(
            listOf(
                price(appId = 1, at = NOW, discount = 50),
                price(appId = 2, at = NOW),
            ),
        )

        val states = repository(time = virtualClock).wishlist
            .filter { games -> games.all { it.price is WishlistPrice.Observed } }
            .distinctUntilChanged()
            .take(2)
            .toList()

        assertEquals(listOf(1L, 2L), states[0].map { it.appId })
        assertEquals(true, (states[0].first().price as WishlistPrice.Observed).current)
        assertEquals(listOf(2L, 1L), states[1].map { it.appId })
        assertEquals(
            WishlistPrice.Observed("P2,099.00", null, 50, NOW, current = false, finalMinorUnits = 209900, currency = "PHP"),
            states[1].last().price,
        )
    }

    @Test fun anUnavailablePriceExpiresWhileTheSectionIsOpen_withoutNetworkOrDatabaseChanges() = runTest {
        val observedAt = NOW
        db.wishlistDao().upsertItems(listOf(item(appId = 1)))
        db.wishlistDao().insertObservations(listOf(noPrice(appId = 1, at = observedAt)))
        val priceApi = FakePriceApi { _, _ -> error("An expiry must not trigger a price request") }

        val states = repository(time = VirtualTime(this), priceApi = priceApi).wishlist
            .distinctUntilChanged()
            .take(2)
            .toList()

        assertEquals(WishlistPrice.Unavailable(observedAt), states[0].single().price)
        assertEquals(WishlistPrice.Unavailable(observedAt, current = false), states[1].single().price)
        assertEquals(WishlistRepository.FRESHNESS_WINDOW_MILLIS + 1, testScheduler.currentTime)
        assertEquals(emptyList<Pair<String, String?>>(), priceApi.requests)
        assertEquals(1, observationCount())
    }

    @Test fun aPriceMovesToTheRetainedSortGroupAfterTheInclusiveSixHourBoundary() = runTest {
        val window = WishlistRepository.FRESHNESS_WINDOW_MILLIS
        db.wishlistDao().upsertItems(listOf(item(appId = 1), item(appId = 2), item(appId = 3)))
        db.wishlistDao().insertObservations(
            listOf(
                price(appId = 1, at = NOW).copy(finalMinorUnits = 300),
                price(appId = 2, at = NOW + 1).copy(finalMinorUnits = 900),
                price(appId = 3, at = NOW - 1).copy(finalMinorUnits = 200),
            ),
        )

        val states = repository(time = VirtualTime(this, start = NOW + window)).wishlist
            .filter { games -> games.size == 3 && games.all { it.price is WishlistPrice.Observed } }
            .distinctUntilChanged()
            .take(2)
            .toList()

        val current = WishlistPriceGroup("PHP", current = true)
        val retained = WishlistPriceGroup("PHP", current = false)
        val atBoundary = groupWishlistByPrice(states[0], descending = false)
        assertEquals(listOf(1L, 2L), atBoundary.getValue(current).map { it.appId })
        assertEquals(listOf(3L), atBoundary.getValue(retained).map { it.appId })
        val afterBoundary = groupWishlistByPrice(states[1], descending = false)
        assertEquals(listOf(2L), afterBoundary.getValue(current).map { it.appId })
        assertEquals(listOf(3L, 1L), afterBoundary.getValue(retained).map { it.appId })
        assertEquals(NOW, (afterBoundary.getValue(retained).last().price as WishlistPrice.Observed).observedAt)
        assertEquals(1L, testScheduler.currentTime)
    }

    @Test fun aVerifiedDiscountTicksLocallyAndLeavesCurrentPriceAndDealsGroupsAtExpiry() = runTest {
        val endsAt = NOW + 60_000L
        val observed = price(appId = 2, at = NOW, discount = 50).copy(
            saleDeadline = WishlistSaleDeadline(endsAt, NOW, "fixture", "PH", "sub/221672"),
        )
        db.wishlistDao().upsertItems(listOf(item(appId = 1, priority = 1), item(appId = 2, priority = 2)))
        db.wishlistDao().insertObservations(listOf(price(appId = 1, at = NOW), observed))
        val priceApi = FakePriceApi { _, _ -> error("Countdown must use the local clock") }

        val states = repository(time = VirtualTime(this), priceApi = priceApi).wishlist
            .distinctUntilChanged().take(3).toList()
        val saleStates = states.map { games -> games.single { it.appId == 2L }.price as WishlistPrice.Observed }

        assertEquals(listOf(2L, 1L), states[0].map { it.appId })
        assertEquals(WishlistSaleCountdown(endsAt, 1, WishlistSaleCountdown.Urgency.IMMINENT), saleStates[0].saleCountdown)
        assertEquals(WishlistSaleCountdown(endsAt, 0, WishlistSaleCountdown.Urgency.IMMINENT), saleStates[1].saleCountdown)
        assertEquals(listOf(1L, 2L), states[2].map { it.appId })
        assertEquals(observed.formatted, saleStates[2].formatted)
        assertEquals(NOW, saleStates[2].observedAt)
        assertEquals(false, saleStates[2].current)
        assertNull(saleStates[2].saleCountdown)
        assertEquals(
            listOf(2L),
            groupWishlistByPrice(states[2], descending = false)
                .getValue(WishlistPriceGroup("PHP", current = false)).map { it.appId },
        )
        assertEquals(60_000L, testScheduler.currentTime)
        assertEquals(emptyList<Pair<String, String?>>(), priceApi.requests)
    }

    @Test fun staleDeadlineEvidenceAndReplacementPricesHaveNoCountdown() = runTest {
        val window = WishlistRepository.FRESHNESS_WINDOW_MILLIS
        val observed = price(appId = 1, at = NOW, discount = 50).copy(
            saleDeadline = WishlistSaleDeadline(NOW + window, NOW - window, "fixture", "PH", "sub/221672"),
        )
        db.wishlistDao().upsertItems(listOf(item(appId = 1)))
        db.wishlistDao().insertObservations(listOf(observed))
        val repo = repository(time = VirtualTime(this))

        val (first, second) = repo.wishlist.take(2).toList()
            .map { it.single().price as WishlistPrice.Observed }
        assertEquals(observed.saleDeadline?.endsAt, first.saleCountdown?.endsAt)
        assertEquals(true, second.current)
        assertNull(second.saleCountdown)
        assertEquals(1L, testScheduler.currentTime)

        db.wishlistDao().insertObservations(listOf(price(appId = 1, at = NOW, discount = 50)))
        // At the first observation's still-verified instant, only the replacement row is read.
        assertNull((repository().wishlist.first().single().price as WishlistPrice.Observed).saleCountdown)
        assertEquals(2, observationCount())
    }

    @Test fun anUnresolvedPriceShapeRetainsThePreviousObservation() = runBlocking {
        val staleMembership = NOW - WishlistRepository.FRESHNESS_WINDOW_MILLIS - 1
        db.wishlistDao().upsertItems(listOf(item(appId = 1, lastSeenAt = staleMembership)))
        val previous = price(appId = 1, at = NOW - 5_000, formatted = "P1.00")
        db.wishlistDao().insertObservations(listOf(previous))
        val repo = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(NOT_READABLE) }),
            priceApi = FakePriceApi { _, _ -> Response.success(pricesJson(EMPTY_OBJECT_DATA)) },
        )

        repo.refresh()

        assertEquals(
            WishlistPrice.Observed("P1.00", null, 0, NOW - 5_000, current = true, finalMinorUnits = 209900, currency = "PHP"),
            repo.wishlist.first().single().price,
        )
        assertEquals(1, observationCount())
    }

    @Test fun anOwnedGameIsNotEvenPriced() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(appId = 1), item(appId = 2)))
        db.gameDao().upsertAll(listOf(game(2)))
        val priceApi = FakePriceApi { ids, _ -> Response.success(pricedChunk(ids)) }
        val repo = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(NOT_READABLE) }),
            priceApi = priceApi,
        )

        repo.refresh()

        assertEquals(listOf("1"), priceApi.requests.map { it.first })
    }

    @Test fun sharedAccessRemainsWantedUntilTheOwnedLibraryReportsAPurchase() = runBlocking {
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(NOW - 1_000)
        db.wishlistDao().upsertItems(listOf(item(42)))
        db.gameDao().insertSharedGameIfMissing(42, "Borrowed game", "", NOW - 100)
        val api = listedStorefrontWishlist(42)
        val prices = FakePriceApi { ids, _ -> Response.success(fullStorefrontPrices(ids, "USD")) }
        val repo = repository(api = api, priceApi = prices)
        assertEquals(listOf(42L), db.wishlistDao().wantedAppIds())
        assertEquals(listOf(42L), repo.wishlist.first().map { it.appId })
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(listOf("42" to null), prices.requests)
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())

        db.gameDao().convertSharedToOwned(42, 5, 0, NOW)

        assertEquals(emptyList<Long>(), db.wishlistDao().wantedAppIds())
        assertEquals(emptyList<WishlistGame>(), repo.wishlist.first())
        assertEquals(listOf(42L), db.wishlistDao().items().map { it.appId })
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
        assertEquals(1, api.wishlistCalls)
    }

    @Test fun overrideSwitchesRetainMismatchedPricesAndRetryPartialReplacement() = runBlocking {
        val settings = FakeSettingsRepository()
        seedStorefrontRows(settings)
        val countries = mutableListOf<String?>()
        val attempts = mutableMapOf("US" to 0, "PH" to 0)
        val priceApi = FakePriceApi { ids, country ->
            countries += country
            val attempt = attempts.getValue(country!!).also { attempts[country] = it + 1 }
            Response.success(
                if (attempt == 0) partialStorefrontPrices(country)
                else fullStorefrontPrices(ids, country, unavailableAppIds = if (country == "US") setOf(43L) else emptySet()),
            )
        }
        val api = listedStorefrontWishlist(42, 43, 44)
        val repo = repository(api = api, priceApi = priceApi, settings = settings)

        assertEquals("PH", repo.storeCountry.first())
        assertEquals(true, (repo.wishlist.first().first().price as WishlistPrice.Observed).saleCountdown != null)
        repo.setStoreCountry("US")
        assertEquals("US", repo.storeCountry.first())

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        val afterPartial = repo.wishlist.first().associateBy { it.appId }
        assertEquals(true, (afterPartial.getValue(42L).price as WishlistPrice.Observed).current)
        assertEquals(WishlistPrice.Unavailable(NOW), afterPartial.getValue(43L).price)
        val unresolvedPh = afterPartial.getValue(44L).price as WishlistPrice.Observed
        assertEquals(false, unresolvedPh.current)
        assertNull(unresolvedPh.saleCountdown)
        val latestAfterPartial = db.wishlistDao().observeLatestPrices().first().associateBy { it.appId }
        assertEquals("US", latestAfterPartial.getValue(42L).storefrontPolicy)
        assertEquals("US", latestAfterPartial.getValue(43L).storefrontPolicy)
        assertEquals("PH", latestAfterPartial.getValue(44L).storefrontPolicy)

        // Membership succeeded, but app 44's latest quote still belongs to PH, so US is retried.
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(listOf("US", "US"), countries)
        assertEquals("US", db.wishlistDao().observeLatestPrices().first()
            .single { it.appId == 44L }.storefrontPolicy)
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())

        // A second policy change never rewrites history. The matching PH observations stay
        // displayed while newer US rows remain in history until a successful PH replacement.
        repo.setStoreCountry("PH")
        assertEquals(
            WishlistPrice.Observed(
                "P2,099.00", null, 0, NOW - 5_000, current = true,
                finalMinorUnits = 209900, currency = "PHP",
            ),
            repo.wishlist.first().single { it.appId == 43L }.price,
        )
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(true, (repo.wishlist.first().single { it.appId == 44L }.price as WishlistPrice.Observed).current)
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
        assertEquals(listOf("US", "US", "PH"), countries)
        assertEquals("US", db.wishlistDao().observeLatestPrices().first()
            .single { it.appId == 44L }.storefrontPolicy)
        assertEquals("PH", db.wishlistDao().observeLatestPricesForDisplay("PH", "PH").first()
            .single { it.appId == 44L }.storefrontPolicy)
        assertEquals(true, observationCount() > 3)
    }

    @Test fun switchingAnOverrideToAutoTagsNewAndMissingPricesAndRetriesUnresolvedApps() = runBlocking {
        val settings = FakeSettingsRepository()
        seedStorefrontRows(settings)
        val countries = mutableListOf<String?>()
        var attempt = 0
        val priceApi = FakePriceApi { ids, country ->
            countries += country
            Response.success(
                if (attempt++ == 0) partialStorefrontPrices("USD") else fullStorefrontPrices(ids, "USD"),
            )
        }
        val repo = repository(api = listedStorefrontWishlist(42, 43, 44), priceApi = priceApi, settings = settings)

        repo.setStoreCountry(null)
        assertNull(repo.storeCountry.first())
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        val latest = db.wishlistDao().observeLatestPrices().first().associateBy { it.appId }
        assertEquals("AUTO", latest.getValue(42L).storefrontPolicy)
        assertEquals("AUTO", latest.getValue(43L).storefrontPolicy)
        assertEquals("PH", latest.getValue(44L).storefrontPolicy)
        assertEquals(false, (repo.wishlist.first().single { it.appId == 44L }.price as WishlistPrice.Observed).current)

        // Auto is a distinct policy even though its price request omits countryCode.
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(listOf(null, null), countries)
        assertEquals("AUTO", db.wishlistDao().observeLatestPrices().first()
            .single { it.appId == 44L }.storefrontPolicy)
        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
    }

    @Test fun anExpiredLatestDiscountRefreshesBeforeItsSixHourObservationWindow() = runBlocking {
        val now = NOW
        val time = object : TimeProvider {
            override fun nowMillis() = now
            override fun zone() = ZoneId.of("UTC")
            override fun today() = LocalDate.parse("2026-08-30")
        }
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(NOW - 1_000)
        db.wishlistDao().upsertItems(listOf(item(appId = 42)))
        db.wishlistDao().insertObservations(
            listOf(price(appId = 42, at = NOW - 60 * 60 * 1000, discount = 50).copy(
                storefrontPolicy = "AUTO",
                saleDeadline = WishlistSaleDeadline(NOW - 1, NOW - 60 * 60 * 1000, "fixture", "PH", "sub/71"),
            )),
        )
        val api = listedStorefrontWishlist(42)
        val priceApi = FakePriceApi { ids, _ -> Response.success(fullStorefrontPrices(ids, "USD")) }
        val repo = repository(api = api, priceApi = priceApi, time = time)

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        val replacement = repo.wishlist.first().single().price as WishlistPrice.Observed
        assertEquals(NOW, replacement.observedAt)
        assertEquals(true, replacement.current)
        assertEquals(0, replacement.discountPercent)
        assertNull(replacement.saleCountdown)
        assertEquals(1, api.wishlistCalls)
        assertEquals(2, observationCount())
    }

    @Test fun anExpiredHistoricalDiscountDoesNotInvalidateANewerCurrentQuote() = runBlocking {
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(NOW - 1_000)
        db.wishlistDao().upsertItems(listOf(item(appId = 42)))
        db.wishlistDao().insertObservations(
            listOf(
                price(appId = 42, at = NOW - 60 * 60 * 1000, discount = 50).copy(
                    storefrontPolicy = "AUTO",
                    saleDeadline = WishlistSaleDeadline(NOW - 1, NOW - 60 * 60 * 1000, "fixture", "PH", "sub/71"),
                ),
                price(appId = 42, at = NOW - 5_000).copy(storefrontPolicy = "AUTO"),
            ),
        )
        val api = FakeWishlistApi(wishlist = { error("fresh latest quote should skip membership") })
        val priceApi = FakePriceApi { _, _ -> error("fresh latest quote should skip pricing") }

        assertEquals(WishlistRefresh.SKIPPED_FRESH, repository(api = api, priceApi = priceApi).refresh())
        assertEquals(0, api.wishlistCalls)
    }

    @Test fun aCachedDiscountStaysRetainedUntilTheSameAmountHasNewOfferEvidence() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(43, priority = 1), item(42, priority = 2)))
        val expired = expiredDiscount("PH", "PHP")
        db.wishlistDao().insertObservations(listOf(expired))
        val browse = FixtureSaleApi(end = NOW / 1_000 - 3_600)
        val repo = repository(
            api = listedStorefrontWishlist(43, 42),
            priceApi = FakePriceApi { _, _ ->
                Response.success(discountedPrice("PHP"), Headers.headersOf("Age", "900", "Cache-Control", "max-age=3600"))
            },
            sales = SteamSaleDataSource(browse, clock),
        )

        repo.refresh()

        val games = repo.wishlist.first()
        assertEquals(listOf(43L, 42L), games.map { it.appId })
        val retained = games.last().price as WishlistPrice.Observed
        assertEquals(expired.observedAt, retained.observedAt)
        assertEquals(false, retained.current)
        assertNull(retained.saleCountdown)
        assertEquals(WishlistPriceGroup("PHP", current = false), groupWishlistByPrice(games, descending = false).keys.first())
        assertEquals(1, observationCount())
        assertEquals(listOf(listOf(71L)), browse.packageRequests)

        browse.end = NOW / 1_000 + 3_600
        browse.packageEnd = NOW / 1_000 + 3_600
        repo.refresh()

        val withNewOffer = repo.wishlist.first()
        assertEquals(listOf(42L, 43L), withNewOffer.map { it.appId })
        val current = withNewOffer.first().price as WishlistPrice.Observed
        assertEquals(NOW, current.observedAt)
        assertEquals(true, current.current)
        assertEquals(NOW + 3_600_000, current.saleCountdown?.endsAt)
        assertEquals(WishlistPriceGroup("PHP", current = true), groupWishlistByPrice(withNewOffer, descending = false).keys.first())
        assertEquals(2, observationCount())
    }

    @Test fun autoCorroboratesAnExpiredDiscountAfterStoreBrowseRollsOverToRegularPrice() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(43, priority = 1), item(42, priority = 2)))
        val expired = expiredDiscount("PH", "PHP").copy(
            formatted = "₱20.00",
            listFormatted = "₱40.00",
            storefrontPolicy = "AUTO",
            resolvedStorefront = "PH",
        )
        val regular = price(43, NOW - 5_000, formatted = "₱40.00").copy(
            currency = "PHP",
            finalMinorUnits = 4_000,
            initialMinorUnits = 4_000,
            resolvedStorefront = "PH",
        )
        db.wishlistDao().insertObservations(listOf(expired, regular))
        val prices = FakePriceApi { _, _ -> Response.success(discountedPrice("PHP")) }
        val browse = FixtureSaleApi().apply { regularPrice = true }
        val repo = repository(
            api = listedStorefrontWishlist(43, 42),
            priceApi = prices,
            sales = SteamSaleDataSource(browse, clock),
        )

        repo.refresh()

        val games = repo.wishlist.first()
        val retained = games.single { it.appId == 42L }.price as WishlistPrice.Observed
        assertEquals(expired.observedAt, retained.observedAt)
        assertEquals(false, retained.current)
        assertEquals(false, retained.isLiveDiscount)
        assertEquals(listOf(null, "ph"), prices.requests.map { it.second })
        assertEquals("42", prices.requests.last().first)
        assertEquals(listOf(listOf(42L)), browse.appRequests)
        assertEquals(emptyList<List<Long>>(), browse.packageRequests)
        assertEquals(2, observationCount())

        val groups = groupWishlistByPrice(games, descending = false)
        assertEquals(
            listOf(WishlistPriceGroup("PHP", current = true), WishlistPriceGroup("PHP", current = false)),
            groups.keys.toList(),
        )
        assertEquals(listOf(43L, 42L), groups.values.flatten().map { it.appId })
    }

    @Test fun autoDoesNotSuppressTheSameAmountInAnotherResolvedStorefront() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(42)))
        db.wishlistDao().insertObservations(listOf(expiredDiscount("EC", "USD")))
        val browse = FixtureSaleApi(country = "US").apply { regularPrice = true }
        val repo = repository(
            api = listedStorefrontWishlist(42),
            priceApi = FakePriceApi { _, _ -> Response.success(discountedPrice("USD")) },
            sales = SteamSaleDataSource(browse, clock),
        )

        repo.refresh()

        val replacement = repo.wishlist.first().single().price as WishlistPrice.Observed
        assertEquals(NOW, replacement.observedAt)
        assertEquals(true, replacement.current)
        assertNull(replacement.saleCountdown)
        assertEquals(2, observationCount())
    }

    @Test fun autoKeepsAnAnonymousQuoteWhenTheDetectedCountryPriceContradictsAnExpiredQuote() = runBlocking {
        db.wishlistDao().upsertItems(listOf(item(42)))
        db.wishlistDao().insertObservations(
            listOf(
                expiredDiscount("US", "USD").copy(
                    formatted = "USD 20.00",
                    listFormatted = "USD 40.00",
                    resolvedStorefront = "US",
                ),
            ),
        )
        val prices = FakePriceApi { ids, country ->
            when (country) {
                null -> Response.success(discountedPrice("USD"))
                "us" -> Response.success(fullStorefrontPrices(ids, "USD"))
                else -> error("Unexpected storefront: $country")
            }
        }
        val detected = FixtureSaleApi(country = "US")
        val repo = repository(
            api = listedStorefrontWishlist(42),
            priceApi = prices,
            sales = SteamSaleDataSource(detected, clock),
        )

        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        val latest = db.wishlistDao().observeLatestPrices().first().single()
        assertEquals(NOW, latest.observedAt)
        assertEquals("USD", latest.currency)
        assertEquals(2_000L, latest.finalMinorUnits)
        assertEquals("AUTO", latest.storefrontPolicy)
        assertNull(latest.resolvedStorefront)
        val displayed = repo.wishlist.first().single().price as WishlistPrice.Observed
        assertEquals(NOW, displayed.observedAt)
        assertEquals(true, displayed.current)
        assertEquals(50, displayed.discountPercent)
        assertEquals(listOf(null, "us"), prices.requests.map { it.second })
        assertEquals(emptyList<List<Long>>(), detected.packageRequests)
        assertEquals(2, observationCount())
    }

    @Test fun replayedExpiredDiscountAfterStorefrontSwitchDisplaysItsOriginalObservation() = runBlocking {
        val settings = FakeSettingsRepository().apply { setWishlistStoreCountry("PH") }
        val expiredAt = NOW - 60 * 60 * 1_000
        val retainedPh = price(42, expiredAt, formatted = "₱20.00", listFormatted = "₱40.00", discount = 50).copy(
            currency = "PHP",
            finalMinorUnits = 2_000,
            initialMinorUnits = 4_000,
            storefrontPolicy = "PH",
            resolvedStorefront = "PH",
            saleDeadline = WishlistSaleDeadline(NOW - 5_000, expiredAt, "fixture", "PH", "sub/71"),
        )
        val regularPh = price(43, NOW - 5_000, formatted = "₱40.00").copy(
            currency = "PHP",
            finalMinorUnits = 4_000,
            initialMinorUnits = 4_000,
            storefrontPolicy = "PH",
            resolvedStorefront = "PH",
        )
        db.wishlistDao().upsertItems(listOf(item(42, priority = 2), item(43, priority = 1)))
        db.wishlistDao().insertObservations(listOf(retainedPh, regularPh))
        val repo = repository(
            api = FakeWishlistApi(wishlist = { wishlistJson(NOT_READABLE) }),
            priceApi = FakePriceApi { ids, country ->
                if (country == "US") Response.success(fullStorefrontPrices(ids, "USD"))
                else Response.success(discountedPrice("PHP"))
            },
            settings = settings,
        )

        repo.setStoreCountry("US")
        repo.refresh()
        assertEquals("USD 40.00", (repo.wishlist.first().first { it.appId == 42L }.price as WishlistPrice.Observed).formatted)

        repo.setStoreCountry("PH")
        repo.refresh() // Steam replays the expired PH discount; the append is suppressed.

        val games = repo.wishlist.first()
        val retained = games.single { it.appId == 42L }.price as WishlistPrice.Observed
        assertEquals("₱20.00", retained.formatted)
        assertEquals(expiredAt, retained.observedAt)
        assertEquals(false, retained.current)
        assertEquals(false, retained.isLiveDiscount)
        assertEquals(listOf(43L, 42L), games.map { it.appId })
        assertEquals(4, observationCount())
        assertEquals("US", db.wishlistDao().observeLatestPrices().first()
            .single { it.appId == 42L }.storefrontPolicy)
    }

    private fun expiredDiscount(storefront: String, currency: String): WishlistPriceObservation {
        val observedAt = NOW - 60 * 60 * 1_000
        return price(appId = 42, at = observedAt, discount = 50).copy(
            currency = currency,
            finalMinorUnits = 2000,
            initialMinorUnits = 4000,
            saleDeadline = WishlistSaleDeadline(NOW - 5_000, observedAt, "fixture", storefront, "sub/71"),
        )
    }

    private fun discountedPrice(currency: String) = pricesJson(
        """{"42":{"success":true,"data":{"price_overview":{"currency":"$currency","initial":4000,"final":2000,"discount_percent":50,"initial_formatted":"40.00","final_formatted":"20.00"}}}}""",
    )

    @Test fun aLegacyPriceIsRetainedAndReplacedBeforeItCanBeCurrent() = runBlocking {
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(NOW - 1_000)
        db.wishlistDao().upsertItems(listOf(item(appId = 42)))
        db.wishlistDao().insertObservations(listOf(price(appId = 42, at = NOW - 5_000).copy(storefrontPolicy = null)))
        val repo = repository(
            api = listedStorefrontWishlist(42),
            priceApi = FakePriceApi { ids, _ -> Response.success(fullStorefrontPrices(ids, "PHP")) },
        )

        assertEquals(false, (repo.wishlist.first().single().price as WishlistPrice.Observed).current)
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals("AUTO", db.wishlistDao().observeLatestPrices().first().single().storefrontPolicy)
        assertEquals(true, (repo.wishlist.first().single().price as WishlistPrice.Observed).current)
        assertEquals(2, observationCount())
    }

    private suspend fun seedStorefrontRows(settings: FakeSettingsRepository) {
        settings.setWishlistStoreCountry("PH")
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateSteamIdentity("1", 0, "Nero", null, storeRegion = "US")
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(NOW - 1_000)
        db.wishlistDao().upsertItems(listOf(item(42), item(43), item(44)))
        db.wishlistDao().insertObservations(
            listOf(
                price(42, NOW - 5_000, formatted = "P20.00", listFormatted = "P40.00", discount = 50)
                    .copy(
                        storefrontPolicy = "PH",
                        saleDeadline = WishlistSaleDeadline(
                            NOW + 60 * 60 * 1_000, NOW - 5_000, "fixture", "PH", "sub/71",
                        ),
                    ),
                price(43, NOW - 5_000).copy(storefrontPolicy = "PH"),
                price(44, NOW - 5_000).copy(storefrontPolicy = "PH"),
            ),
        )
    }

    private fun listedStorefrontWishlist(vararg appIds: Long) = FakeWishlistApi(wishlist = {
        val entries = appIds.mapIndexed { index, appId ->
            """{"appid":$appId,"priority":${index + 1},"date_added":1549370695}"""
        }.joinToString(",")
        wishlistJson("""{"response":{"items":[$entries]}}""")
    })

    private fun partialStorefrontPrices(currency: String) = pricesJson(
        """{"42":{"success":true,"data":{"price_overview":{"currency":"$currency","initial":4000,"final":4000,"discount_percent":0,"initial_formatted":"","final_formatted":"$currency 40.00"}}},"43":{"success":true,"data":[]}}""",
    )

    private fun fullStorefrontPrices(
        ids: String,
        currency: String,
        unavailableAppIds: Set<Long> = emptySet(),
    ) = pricesJson(
        ids.split(',').joinToString(",", "{", "}") { appId ->
            if (appId.toLong() in unavailableAppIds) {
                """"$appId":{"success":true,"data":[]}"""
            } else {
                """"$appId":{"success":true,"data":{"price_overview":{"currency":"$currency","initial":4000,"final":4000,"discount_percent":0,"initial_formatted":"","final_formatted":"$currency 40.00"}}}"""
            }
        },
    )

    @Test fun withNoCredentials_nothingIsRequestedAtAll() = runBlocking {
        val api = FakeWishlistApi(wishlist = { error("must not be called") })

        assertEquals(WishlistRefresh.NOT_CONFIGURED, repository(steamId = null, api = api).refresh())
        assertEquals(0, api.wishlistCalls)
    }

    @Test fun anUnsetStorefrontPreferenceRetainsTheLegacyExplicitStoreRegion() = runBlocking {
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateSteamIdentity("1", 0, "Nero", null, storeRegion = "PH")
        db.wishlistDao().upsertItems(listOf(item(appId = 292030).copy(name = "")))
        val api = FakeWishlistApi(
            wishlist = { wishlistJson(WISHLIST) },
            storeItems = { storeItemsJson(STORE_ITEMS) },
        )
        val priceApi = FakePriceApi { _, _ -> Response.success(pricesJson(PRICED)) }
        val settings = FakeSettingsRepository()
        val repo = repository(api = api, priceApi = priceApi, settings = settings)

        assertEquals("PH", repo.storeCountry.first())
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        assertEquals(listOf("PH"), priceApi.requests.map { it.second })
        assertEquals(true, "\"country_code\":\"PH\"" in api.lastStoreItemsInput.orEmpty())
    }

    @Test fun selectingAutoPersistsOverLegacyStoreRegionAndInvalidatesRefresh() = runBlocking {
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateSteamIdentity("1", 0, "Nero", null, storeRegion = "PH")
        db.playerProfileDao().updateLastSuccessfulWishlistReadAt(NOW - 1_000)
        db.wishlistDao().upsertItems(listOf(item(appId = 292030).copy(name = "")))
        db.wishlistDao().insertObservations(
            listOf(price(appId = 292030, at = NOW - 5_000).copy(storefrontPolicy = "PH")),
        )
        val api = FakeWishlistApi(
            wishlist = { wishlistJson(WISHLIST) },
            storeItems = { storeItemsJson(STORE_ITEMS) },
        )
        val priceApi = FakePriceApi { _, _ -> Response.success(pricesJson(PRICED)) }
        val settings = FakeSettingsRepository()
        val repo = repository(api = api, priceApi = priceApi, settings = settings)

        assertEquals(WishlistRefresh.SKIPPED_FRESH, repo.refresh())
        repo.setStoreCountry(null)

        assertEquals("", settings.wishlistStoreCountry.first())
        assertNull(db.playerProfileDao().lastSuccessfulWishlistReadAt())
        assertNull(repo.storeCountry.first())
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())
        assertEquals(1, api.wishlistCalls)
        assertEquals(listOf(null), priceApi.requests.map { it.second })
        assertEquals(false, "\"country_code\":\"PH\"" in api.lastStoreItemsInput.orEmpty())
    }

    @Test fun aNewStorefrontOverrideTakesPrecedenceOverTheLegacyStoreRegion() = runBlocking {
        db.playerProfileDao().insertIfMissing()
        db.playerProfileDao().updateSteamIdentity("1", 0, "Nero", null, storeRegion = "PH")
        db.wishlistDao().upsertItems(listOf(item(appId = 292030).copy(name = "")))
        val api = FakeWishlistApi(
            wishlist = { wishlistJson(WISHLIST) },
            storeItems = { storeItemsJson(STORE_ITEMS) },
        )
        val priceApi = FakePriceApi { _, _ -> Response.success(pricesJson(PRICED)) }
        val settings = FakeSettingsRepository().apply { setWishlistStoreCountry("US") }
        val repo = repository(api = api, priceApi = priceApi, settings = settings)

        assertEquals("US", repo.storeCountry.first())
        assertEquals(WishlistRefresh.REFRESHED, repo.refresh())

        assertEquals(listOf("US"), priceApi.requests.map { it.second })
        assertEquals(true, "\"country_code\":\"US\"" in api.lastStoreItemsInput.orEmpty())
    }

    private fun wishlistJson(body: String) = JSON.decodeFromString<WishlistResponse>(body)

    private fun storeItemsJson(body: String) = JSON.decodeFromString<StoreItemsResponse>(body)

    private fun pricesJson(body: String) = JSON.decodeFromString<JsonObject>(body)

    /** A priced entry for each id in a chunk, so a whole request can be answered generically. */
    private fun pricedChunk(idCsv: String) =
        pricesJson(idCsv.split(",").joinToString(",", "{", "}") { PRICED_ENTRY(it) })

    private fun observationCount(): Int =
        db.query("SELECT COUNT(*) FROM wishlist_price_observations", emptyArray()).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private fun item(
        appId: Long,
        priority: Int = 0,
        addedAt: Long = 0L,
        lastSeenAt: Long = NOW,
    ) = WishlistItem(
        appId = appId,
        name = "Wanted $appId",
        artworkUrl = "https://cdn/$appId.jpg",
        priority = priority,
        addedAt = addedAt,
        lastSeenAt = lastSeenAt,
    )

    private fun price(
        appId: Long,
        at: Long,
        formatted: String = "P2,099.00",
        listFormatted: String? = null,
        discount: Int = 0,
    ) = WishlistPriceObservation(
        appId = appId,
        observedAt = at,
        currency = "PHP",
        finalMinorUnits = 209900,
        initialMinorUnits = 209900,
        discountPercent = discount,
        formatted = formatted,
        listFormatted = listFormatted,
        storefrontPolicy = "AUTO",
    )

    private fun noPrice(appId: Long, at: Long) =
        WishlistPriceObservation(appId = appId, observedAt = at, storefrontPolicy = "AUTO")

    private fun game(appId: Long) = Game(
        appId = appId, name = "Owned $appId", iconUrl = "", playtimeForever = 0,
        playtime2Weeks = 0, lastPlaytime = 0,
    )

    private class FixedTime(private val now: Long) : TimeProvider {
        override fun nowMillis(): Long = now
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun today(): LocalDate = LocalDate.parse("2026-08-30")
    }

    private class VirtualTime(
        private val scope: kotlinx.coroutines.test.TestScope,
        private val start: Long = NOW,
    ) : TimeProvider {
        override fun nowMillis(): Long = start + scope.testScheduler.currentTime
        override fun zone(): ZoneId = ZoneId.of("UTC")
        override fun today(): LocalDate = LocalDate.parse("2026-08-30")
    }

    private companion object {
        const val NOW = 1_800_000_000_000L

        val JSON = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        const val WISHLIST = """{"response":{"items":[{"appid":292030,"priority":1,"date_added":1549370695}]}}"""

        const val WISHLIST_WITH_OWNED_ENTRY = """{"response":{"items":[{"appid":1,"priority":1,"date_added":1549370695},{"appid":2,"priority":2,"date_added":1549370695}]}}"""

        const val EMPTY_WISHLIST = """{"response":{"items":[]}}"""

        const val OWNED_ONLY_WISHLIST = """{"response":{"items":[{"appid":1,"priority":1,"date_added":1549370695}]}}"""

        const val NOT_READABLE = """{"response":{}}"""

        const val STORE_ITEMS = """{"response":{"store_items":[{"id":292030,"appid":292030,"success":1,"visible":true,"name":"The Witcher 3: Wild Hunt"}]}}"""

        const val STORE_ITEMS_WITH_OWNED_ENTRY = """{"response":{"store_items":[{"id":1,"appid":1,"success":1,"visible":true,"name":"Owned game"},{"id":2,"appid":2,"success":1,"visible":true,"name":"Wanted game"}]}}"""

        const val PRICED = """{"292030":{"success":true,"data":{"price_overview":{"currency":"PHP","initial":209900,"final":209900,"discount_percent":0,"initial_formatted":"","final_formatted":"P2,099.00"}}}}"""

        val PARTIAL_PRICES = """
            {
              "1":{"success":true,"data":{"price_overview":{"currency":"USD","final":{},"final_formatted":"Display only"}}},
              "2":{"success":true,"data":{"price_overview":{"currency":" usd ","final":900,"final_formatted":"The new price"}}},
              "3":{"success":true,"data":{"price_overview":{"currency":"USD","final":0}}},
              "4":{"success":true,"data":[]},
              "5":{"success":true,"data":{"price_overview":{"currency":"USD","final":0,"final_formatted":"Zero"}}}
            }
        """.trimIndent()

        val MALFORMED_DISCOUNT_PERCENTAGES = """
            {
              "1":{"success":true,"data":{"price_overview":{"currency":"USD","initial":1200,"final":900,"discount_percent":-1,"initial_formatted":"USD 12.00","final_formatted":"USD 9.00"}}},
              "2":{"success":true,"data":{"price_overview":{"currency":"USD","initial":1000,"final":700,"discount_percent":101,"initial_formatted":"USD 10.00","final_formatted":"USD 7.00"}}},
              "3":{"success":true,"data":{"price_overview":{"currency":"USD","initial":900,"final":600,"discount_percent":"50","initial_formatted":"USD 9.00","final_formatted":"USD 6.00"}}},
              "4":{"success":true,"data":{"price_overview":{"currency":"USD","initial":1000,"final":0,"discount_percent":100,"initial_formatted":"USD 10.00","final_formatted":"USD 0.00"}}},
              "5":{"success":true,"data":{"price_overview":{"currency":"USD","initial":1000,"final":1000,"discount_percent":0,"initial_formatted":"","final_formatted":"USD 10.00"}}}
            }
        """.trimIndent()

        const val EMPTY_OBJECT_DATA = """{"1":{"success":true,"data":{}}}"""

        fun PRICED_ENTRY(appId: String) =
            """"@ID@":{"success":true,"data":{"price_overview":{"currency":"PHP","initial":209900,"final":209900,"discount_percent":0,"initial_formatted":"","final_formatted":"P2,099.00"}}}"""
                .replace("@ID@", appId)
    }
}
