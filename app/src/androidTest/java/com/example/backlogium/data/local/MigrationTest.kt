package com.example.backlogium.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.backlogium.data.local.entity.WishlistBundleDiscovery
import com.example.backlogium.data.local.entity.WishlistBundleIdentity
import com.example.backlogium.data.local.entity.WishlistBundleQuote
import com.example.backlogium.domain.WishlistBundleContent
import com.example.backlogium.domain.WishlistBundleDetails
import com.example.backlogium.domain.WishlistBundlePrice
import com.example.backlogium.domain.WishlistBundleType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migration coverage is intentionally discoverable here: whenever the database version
 * increases, add the corresponding preceding-version fixture and data-survival assertions
 * before merging the migration. Schema validation by itself cannot catch a migration that
 * creates the right columns while dropping the user's rows.
 *
 * The original raw-v1 chain and the populated pre-#182 v13 chain reach the current schema.
 * The v13 path checks enriched representative rows, while v42 fixtures exercise the recovery
 * migration. Per-hop tests remain the precise regression checks; neither chain
 * replaces them.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val migrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        BacklogiumDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * The schema version the app currently ships. `@Database` has class-file retention and cannot
     * be read at runtime, so the version is derived the same way [MigrationTestHelper] finds
     * schemas: the newest exported schema file in the androidTest assets. Room exports one per
     * declared database version, so incrementing `BacklogiumDatabase.version` moves this target
     * automatically — never hard-code it.
     */
    private val currentDatabaseVersion: Int = run {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val folder = BacklogiumDatabase::class.java.canonicalName!!
        // Same lookup order as MigrationTestHelper's schema loading: the test APK's assets first
        // (where the Gradle build wires the exported schemas), then the target APK's.
        var names = instrumentation.context.assets.list(folder).orEmpty()
        if (names.isEmpty()) {
            names = instrumentation.targetContext.assets.list(folder).orEmpty()
        }
        names.mapNotNull { name -> name.removeSuffix(".json").toIntOrNull() }
            .maxOrNull()
            ?: error("No exported schema files found for $folder in the androidTest assets")
    }

    /**
     * Every registered migration from the v13 fixture forward, in order — the same list as
     * `DatabaseModule.addMigrations`, minus the hops that predate the fixture. A migration added
     * there must be added here; the chain assertion below makes the omission fail loudly rather
     * than silently validating a stale target.
     */
    private val allMigrationsFromV13 = arrayOf<Migration>(
        BacklogiumDatabase.MIGRATION_13_14,
        BacklogiumDatabase.MIGRATION_14_15,
        BacklogiumDatabase.MIGRATION_15_16,
        BacklogiumDatabase.MIGRATION_16_17,
        BacklogiumDatabase.MIGRATION_17_18,
        BacklogiumDatabase.MIGRATION_18_19,
        BacklogiumDatabase.MIGRATION_19_20,
        BacklogiumDatabase.MIGRATION_20_21,
        BacklogiumDatabase.MIGRATION_21_22,
        BacklogiumDatabase.MIGRATION_22_23,
        BacklogiumDatabase.MIGRATION_23_24,
        BacklogiumDatabase.MIGRATION_24_25,
        BacklogiumDatabase.MIGRATION_25_26,
        BacklogiumDatabase.MIGRATION_26_27,
        BacklogiumDatabase.MIGRATION_27_28,
        BacklogiumDatabase.MIGRATION_28_29,
        BacklogiumDatabase.MIGRATION_29_30,
        BacklogiumDatabase.MIGRATION_30_31,
        BacklogiumDatabase.MIGRATION_31_32,
        BacklogiumDatabase.MIGRATION_32_33,
        BacklogiumDatabase.MIGRATION_33_34,
        BacklogiumDatabase.MIGRATION_34_35,
        BacklogiumDatabase.MIGRATION_35_36,
        BacklogiumDatabase.MIGRATION_36_37,
        BacklogiumDatabase.MIGRATION_37_38,
        BacklogiumDatabase.MIGRATION_38_39,
        BacklogiumDatabase.MIGRATION_39_40,
        BacklogiumDatabase.MIGRATION_40_41,
        BacklogiumDatabase.MIGRATION_41_42,
        BacklogiumDatabase.MIGRATION_42_43,
        BacklogiumDatabase.MIGRATION_43_44,
        BacklogiumDatabase.MIGRATION_44_45,
        BacklogiumDatabase.MIGRATION_45_46,
        BacklogiumDatabase.MIGRATION_46_47,
        BacklogiumDatabase.MIGRATION_47_48,
        BacklogiumDatabase.MIGRATION_48_49,
        BacklogiumDatabase.MIGRATION_49_50,
        BacklogiumDatabase.MIGRATION_50_51,
        BacklogiumDatabase.MIGRATION_51_52,
        BacklogiumDatabase.MIGRATION_52_53,
        BacklogiumDatabase.MIGRATION_53_54,
        BacklogiumDatabase.MIGRATION_54_55,
        BacklogiumDatabase.MIGRATION_55_56,
        BacklogiumDatabase.MIGRATION_56_57,
        BacklogiumDatabase.MIGRATION_57_58,
        BacklogiumDatabase.MIGRATION_58_59,
        BacklogiumDatabase.MIGRATION_59_60,
        BacklogiumDatabase.MIGRATION_60_61,
        BacklogiumDatabase.MIGRATION_61_62,
        BacklogiumDatabase.MIGRATION_62_63,
        BacklogiumDatabase.MIGRATION_63_64,
    )

    @Test
    fun v62ToV63AddsAnEmptyTagTableThatFollowsTheLibrary() {
        val name = "game-tags-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 62).use { db ->
                db.execSQL(
                    "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                        "lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) " +
                        "VALUES (10, 'Existing', '', 90, 0, 90, 1, 1, 0, 'STEAM_OWNED', 0)",
                )
                db.execSQL(
                    "INSERT INTO game_genre_cache (appId, genresJson, checkedAt) " +
                        "VALUES (10, '[{\"id\":\"23\",\"label\":\"Indie\"}]', 100)",
                )
            }

            migrationTestHelper.runMigrationsAndValidate(
                name, 63, true, BacklogiumDatabase.MIGRATION_62_63,
            ).use { db ->
                db.query("SELECT name, playtimeForever, isGoal FROM games").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("Existing", it.getString(0))
                    assertEquals(90, it.getInt(1))
                    assertEquals(1, it.getInt(2))
                    assertFalse(it.moveToNext())
                }
                db.query("SELECT genresJson FROM game_genre_cache WHERE appId = 10").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("[{\"id\":\"23\",\"label\":\"Indie\"}]", it.getString(0))
                }
                // Nothing is fetched or guessed before the player chooses a source.
                db.query("SELECT * FROM game_tag_cache").use { assertFalse(it.moveToFirst()) }

                assertForeignKeyReferencesGames(db, "game_tag_cache")
                assertPrimaryKeyColumns(db, "game_tag_cache", listOf("source", "appId"))
                db.execSQL("PRAGMA foreign_keys = ON")
                db.execSQL("INSERT INTO game_tag_cache (source, appId) VALUES ('steam', 10), ('jev', 10)")
                db.execSQL("DELETE FROM games WHERE appId = 10")
                db.query("SELECT * FROM game_tag_cache").use { assertFalse(it.moveToFirst()) }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v63ToV64KeepsEverySavedAnswerAndHoldsNoGame() {
        val name = "game-tags-hold-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 63).use { db ->
                db.execSQL(
                    "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                        "lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) " +
                        "VALUES (10, 'Existing', '', 90, 0, 90, 1, 1, 0, 'STEAM_OWNED', 0)",
                )
                db.execSQL(
                    "INSERT INTO game_tag_cache (source, appId, answerJson, answeredAt, declinedAt, askAgainAt) " +
                        "VALUES ('jev', 10, '{}', 100, 200, 300)",
                )
            }

            migrationTestHelper.runMigrationsAndValidate(
                name, 64, true, BacklogiumDatabase.MIGRATION_63_64,
            ).use { db ->
                db.query("SELECT answerJson, answeredAt, declinedAt, askAgainAt, isOnHold FROM game_tag_cache").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(listOf("{}", "100", "200", "300", "0"), (0..4).map(it::getString))
                    assertFalse(it.moveToNext())
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v61ToV62KeepsPriceHistoryAndStoresIndependentBundleObservations() = runBlocking {
        val name = "wishlist-bundles-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 61).use { db ->
                db.execSQL(
                    "INSERT INTO wishlist_items (appId, name, artworkUrl, priority, addedAt, lastSeenAt) " +
                        "VALUES (42, 'Wanted', '', 1, 0, 100), (43, 'Also wanted', '', 2, 0, 100)",
                )
                db.execSQL(
                    "INSERT INTO wishlist_price_observations " +
                        "(appId, observedAt, currency, finalMinorUnits, discountPercent, formatted, storefrontPolicy) " +
                        "VALUES (42, 100, 'PHP', 900, 50, 'P9.00', 'PH'), (42, 200, 'PHP', 1800, 0, 'P18.00', 'PH')",
                )
            }
            migrationTestHelper.runMigrationsAndValidate(name, 62, true, BacklogiumDatabase.MIGRATION_61_62).use { db ->
                db.query("SELECT observedAt, resolvedStorefront FROM wishlist_price_observations ORDER BY id").use {
                    assertTrue(it.moveToNext())
                    assertEquals(100L, it.getLong(0))
                    assertTrue(it.isNull(1))
                    assertTrue(it.moveToNext())
                    assertEquals(200L, it.getLong(0))
                    assertFalse(it.moveToNext())
                }
                db.query("SELECT * FROM wishlist_bundle_quotes").use { assertFalse(it.moveToFirst()) }
            }

            val details = WishlistBundleDetails(
                WishlistBundleType.MUST_PURCHASE_TOGETHER,
                listOf(
                    WishlistBundleContent(42, "Wanted", WishlistBundleContent.Type.GAME),
                    WishlistBundleContent(43, "Also wanted", WishlistBundleContent.Type.GAME),
                ),
                WishlistBundlePrice("₱40.00", 4000, null, null),
                componentPriceChangeAt = null,
            )
            val ph = WishlistBundleQuote("PH", "PHP", 71, 300, details, invalidatedAt = 400)
            val us = ph.copy(country = "US", currency = "USD", observedAt = 350, invalidatedAt = null)
            val unknown = ph.copy(currency = "", observedAt = 450, details = null, invalidatedAt = null)
            fun open() = Room.databaseBuilder(context, BacklogiumDatabase::class.java, name)
                .addMigrations(*allMigrationsFromV13).build()

            val writer = open()
            try {
                writer.wishlistBundleDao().saveBatch(
                    listOf(WishlistBundleIdentity(71, "Shared bundle")),
                    listOf(ph, us, unknown),
                    listOf(
                        WishlistBundleDiscovery(42, "PH", "PHP", 300, 500, listOf(71), listOf(71)),
                        WishlistBundleDiscovery(43, "PH", "PHP", 300, null, listOf(71)),
                    ),
                )
            } finally {
                writer.close()
            }
            val reader = open()
            try {
                val dao = reader.wishlistBundleDao()
                assertEquals(listOf("Shared bundle"), dao.observeQuotes().first().map { it.name }.distinct())
                assertEquals(ph, dao.quotes("PH", "PHP").single().quote)
                assertEquals(us, dao.quotes("US", "USD").single().quote)
                assertEquals(unknown, dao.quotes("PH", "").single().quote)
                assertTrue(dao.quotes("US", "PHP").isEmpty())
                val discovery = dao.discoveries("PH", "PHP")
                assertEquals(listOf(42L, 43L), discovery.map { it.appId }.sorted())
                assertTrue(discovery.all { it.bundleIds == listOf(71L) })
                assertEquals(listOf(71L), discovery.single { it.appId == 42L }.retainedBundleIds)
                assertEquals("PH", reader.wishlistDao().observeLatestPrices().first().single().storefrontPolicy)
            } finally {
                reader.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v60ToV61PreservesWishlistHistoryAndStartsWithoutADesktopReport() {
        val name = "desktop-installation-state-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 60).use { db ->
                db.execSQL(
                    "INSERT INTO wishlist_price_observations " +
                        "(appId, observedAt, currency, finalMinorUnits, discountPercent, formatted) " +
                        "VALUES (42, 100, 'PHP', 900, 50, 'P9.00')",
                )
            }

            migrationTestHelper.runMigrationsAndValidate(
                name, 61, true, BacklogiumDatabase.MIGRATION_60_61,
            ).use { db ->
                db.query("SELECT appId FROM wishlist_price_observations").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(42L, cursor.getLong(0))
                }
                db.query("SELECT * FROM desktop_report").use { assertFalse(it.moveToFirst()) }
                db.query("SELECT * FROM desktop_installed_games").use { assertFalse(it.moveToFirst()) }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v59ToV60PreservesWishlistHistoryAndLeavesLegacyPoliciesUnknown() {
        val name = "wishlist-storefront-policy-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 59).use { db ->
                db.execSQL(
                    "INSERT INTO wishlist_price_observations " +
                        "(appId, observedAt, currency, finalMinorUnits, discountPercent, formatted, sale_endsAt) " +
                        "VALUES (42, 100, 'PHP', 900, 50, 'P9.00', 200)",
                )
            }

            migrationTestHelper.runMigrationsAndValidate(
                name, 60, true, BacklogiumDatabase.MIGRATION_59_60,
            ).use { db ->
                db.query(
                    "SELECT appId, observedAt, formatted, sale_endsAt, storefrontPolicy " +
                        "FROM wishlist_price_observations",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(42L, cursor.getLong(0))
                    assertEquals(100L, cursor.getLong(1))
                    assertEquals("P9.00", cursor.getString(2))
                    assertEquals(200L, cursor.getLong(3))
                    assertTrue(cursor.isNull(4))
                    assertFalse(cursor.moveToNext())
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v58ToV59KeepsDatedWishlistPricesWithoutInventingSaleDeadlines() {
        val name = "wishlist-sale-deadline-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 58).use { db ->
                db.execSQL(
                    "INSERT INTO wishlist_price_observations " +
                        "(appId, observedAt, currency, finalMinorUnits, discountPercent, formatted) " +
                        "VALUES (42, 100, 'USD', 900, 50, 'USD 9.00'), (42, 200, 'USD', 0, 100, 'USD 0.00')",
                )
                db.execSQL("UPDATE wishlist_price_observations SET explicitZero = 1 WHERE observedAt = 200")
            }
            migrationTestHelper.runMigrationsAndValidate(
                name, 59, true, BacklogiumDatabase.MIGRATION_58_59,
            ).use { db ->
                db.query(
                    "SELECT appId, observedAt, formatted, explicitZero, sale_endsAt, sale_verifiedAt, " +
                        "sale_source, sale_storefront, sale_offerId FROM wishlist_price_observations ORDER BY id",
                ).use { cursor ->
                    for ((date, display, explicitZero) in listOf(
                        Triple(100L, "USD 9.00", 0),
                        Triple(200L, "USD 0.00", 1),
                    )) {
                        assertTrue(cursor.moveToNext())
                        assertEquals(42L, cursor.getLong(0))
                        assertEquals(date, cursor.getLong(1))
                        assertEquals(display, cursor.getString(2))
                        assertEquals(explicitZero, cursor.getInt(3))
                        assertTrue((4..8).all { cursor.isNull(it) })
                    }
                    assertFalse(cursor.moveToNext())
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v57ToV58PreservesWishlistHistoryWithoutAssumingZeroWasExplicit() {
        val name = "wishlist-price-provenance-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 57).use { db ->
                db.execSQL(
                    "INSERT INTO wishlist_price_observations " +
                        "(id, appId, observedAt, currency, finalMinorUnits, formatted) VALUES " +
                        "(1, 42, 100, 'USD', 900, 'Old price'), " +
                        "(2, 42, 200, 'USD', 800, 'New price'), " +
                        "(3, 43, 300, 'USD', 0, 'Zero price'), " +
                        "(4, 44, 400, NULL, NULL, NULL)",
                )
            }

            migrationTestHelper.runMigrationsAndValidate(
                name, 58, true, BacklogiumDatabase.MIGRATION_57_58,
            ).use { db ->
                db.query(
                    "SELECT id, appId, observedAt, currency, finalMinorUnits, formatted, explicitZero " +
                        "FROM wishlist_price_observations ORDER BY id",
                ).use { cursor ->
                    for ((id, amount, display) in listOf(
                        Triple(1L, 900L, "Old price"),
                        Triple(2L, 800L, "New price"),
                        Triple(3L, 0L, "Zero price"),
                    )) {
                        assertTrue(cursor.moveToNext())
                        assertEquals(id, cursor.getLong(0))
                        assertEquals(if (id == 3L) 43L else 42L, cursor.getLong(1))
                        assertEquals(id * 100L, cursor.getLong(2))
                        assertEquals("USD", cursor.getString(3))
                        assertEquals(amount, cursor.getLong(4))
                        assertEquals(display, cursor.getString(5))
                        assertEquals(0, cursor.getInt(6))
                    }
                    assertTrue(cursor.moveToNext())
                    assertEquals(4L, cursor.getLong(0))
                    assertEquals(400L, cursor.getLong(2))
                    assertTrue(cursor.isNull(4))
                    assertTrue(cursor.isNull(5))
                    assertEquals(0, cursor.getInt(6))
                    assertFalse(cursor.moveToNext())
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v55ToV56AddsDeadlineProvenanceAndSnapshotsOnlyActiveDeadlines() {
        val name = "deadline-provenance-migration-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 55).use { db ->
                db.execSQL(
                    "INSERT INTO games (appId,name,iconUrl,playtimeForever,playtime2Weeks,lastPlaytime," +
                        "isGoal,targetMinutes,lastSyncedAt,backfillMinutes,source,manualSharedMinutes) " +
                        "VALUES (42,'Shared','',0,0,0,0,NULL,1,0,'FAMILY_SHARED',0)",
                )
                db.execSQL(
                    "INSERT INTO collections (id,name,mode,sort,timeBasis,createdAt,displayOrder,deadlineZone) " +
                        "VALUES (7,'Deadline','DEADLINE_GOAL','COMPLETION_FRACTION','MAIN_STORY',1,0,'UTC'), " +
                        "(8,'Basic','BASIC','NAME','COMPLETIONIST',1,1,NULL)",
                )
                db.execSQL("INSERT INTO collection_members VALUES (7,42,0,0),(8,42,0,0)")
            }

            migrationTestHelper.runMigrationsAndValidate(
                name, 56, true, BacklogiumDatabase.MIGRATION_55_56,
            ).use { db ->
                db.query(
                    "SELECT collectionId,gameSource,batchId,batchStartedAt,batchCompletedAt " +
                        "FROM deadline_revisions WHERE appId = 42",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(7L, cursor.getLong(0))
                    assertEquals("FAMILY_SHARED", cursor.getString(1))
                    assertTrue(cursor.isNull(2))
                    assertTrue(cursor.isNull(3))
                    assertTrue(cursor.isNull(4))
                    assertFalse(cursor.moveToNext())
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v56ToV57RecordsCurrentModeAndCompleteActiveMembershipBaseline() {
        val name = "deadline-mode-migration-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 56).use { db ->
                db.execSQL(
                    "INSERT INTO collections " +
                        "(id,name,mode,sort,targetDate,timeBasis,createdAt,displayOrder,deadlineZone,originId) " +
                        "VALUES (7,'Deadline','DEADLINE_GOAL','COMPLETION_FRACTION','2027-01-03'," +
                        "'MAIN_STORY',1,0,'UTC',NULL),(8,'Basic','BASIC','NAME',NULL,'COMPLETIONIST',1,1,NULL,NULL)",
                )
                db.execSQL("INSERT INTO collection_members VALUES (7,42,0,0)")
                db.execSQL(
                    "INSERT INTO deadline_revisions " +
                        "(collectionId,effectiveAt,appId,name,targetDate,zone,basis,present) VALUES " +
                        "(7,1,NULL,'Deadline','2027-01-03','UTC','MAIN_STORY',NULL)," +
                        "(7,1,42,'Current',NULL,NULL,NULL,1),(7,1,99,'Removed',NULL,NULL,NULL,1)," +
                        "(8,1,NULL,'Basic',NULL,NULL,'COMPLETIONIST',NULL)",
                )
            }

            migrationTestHelper.runMigrationsAndValidate(
                name, 57, true, BacklogiumDatabase.MIGRATION_56_57,
            ).use { db ->
                db.query(
                    "SELECT deadlineActive FROM deadline_revisions " +
                        "WHERE collectionId = 7 AND appId IS NULL ORDER BY id DESC LIMIT 1",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1, cursor.getInt(0))
                }
                db.query(
                    "SELECT deadlineActive FROM deadline_revisions " +
                        "WHERE collectionId = 7 AND appId IS NULL AND effectiveAt = 1",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertTrue(cursor.isNull(0))
                }
                db.query(
                    "SELECT deadlineActive FROM deadline_revisions " +
                        "WHERE collectionId = 8 AND appId IS NULL ORDER BY id DESC LIMIT 1",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
                for ((appId, present) in listOf(42L to 1, 99L to 0)) {
                    db.query(
                        "SELECT present FROM deadline_revisions WHERE collectionId = 7 AND appId = $appId " +
                            "ORDER BY id DESC LIMIT 1",
                    ).use { cursor ->
                        assertTrue(cursor.moveToFirst())
                        assertEquals(present, cursor.getInt(0))
                    }
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun v54ToV55StartsDeadlineEvidenceWithoutBackdatingLegacyMembers() {
        val name = "deadline-evidence-migration"
        val startedAt = System.currentTimeMillis()
        try {
            migrationTestHelper.createDatabase(name, 54).use { db ->
                db.execSQL("""
                    INSERT INTO collections (id,name,mode,sort,targetDate,timeBasis,createdAt,displayOrder)
                    VALUES (7,'Deadline','DEADLINE_GOAL','NAME','2027-01-03','MAIN_STORY',100,0),
                           (8,'Empty','DEADLINE_GOAL','NAME','2027-01-03','MAIN_STORY',100,1)
                """.trimIndent())
                db.execSQL("INSERT INTO collection_members VALUES (7,42,0,0)")
                db.execSQL("INSERT INTO hidden_games VALUES (42,200,0)")
            }
            migrationTestHelper.runMigrationsAndValidate(
                name, 55, true, BacklogiumDatabase.MIGRATION_54_55,
            ).use { db ->
                db.query("SELECT deadlineZone, createdAt FROM collections WHERE id = 7").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(java.time.ZoneId.systemDefault().id, it.getString(0))
                    assertEquals(100L, it.getLong(1))
                }
                db.query("SELECT effectiveAt, hidden, present FROM deadline_revisions WHERE appId = 42").use {
                    assertTrue(it.moveToFirst())
                    assertTrue(it.getLong(0) >= startedAt)
                    assertEquals(1, it.getInt(1))
                    assertEquals(1, it.getInt(2))
                }
                db.query("SELECT appId FROM deadline_revisions WHERE collectionId = 8").use {
                    assertTrue(it.moveToFirst())
                    assertTrue(it.isNull(0))
                    assertFalse(it.moveToNext())
                }
                db.execSQL("DELETE FROM hidden_games WHERE appId = 42")
                db.execSQL("DELETE FROM collection_members WHERE appId = 42")
                db.query("SELECT hidden, present FROM deadline_revisions WHERE appId = 42 ORDER BY id").use {
                    assertTrue(it.moveToPosition(1))
                    assertEquals(0, it.getInt(0))
                    assertEquals(1, it.getInt(1))
                    assertTrue(it.moveToNext())
                    assertEquals(0, it.getInt(1))
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    /** The complete registered chain from the original raw v1 tables through the current schema. */
    private val allMigrationsFromV1 = arrayOf<Migration>(
        BacklogiumDatabase.MIGRATION_1_2,
        BacklogiumDatabase.MIGRATION_2_3,
        BacklogiumDatabase.MIGRATION_3_4,
        BacklogiumDatabase.MIGRATION_4_5,
        BacklogiumDatabase.MIGRATION_5_6,
        BacklogiumDatabase.MIGRATION_6_7,
        BacklogiumDatabase.MIGRATION_7_8,
        BacklogiumDatabase.MIGRATION_8_9,
        BacklogiumDatabase.MIGRATION_9_10,
        BacklogiumDatabase.MIGRATION_10_11,
        BacklogiumDatabase.MIGRATION_11_12,
        BacklogiumDatabase.MIGRATION_12_13,
        *allMigrationsFromV13,
    )

    @Test fun v52ToV53DoesNotInventCompletionDates() {
        val name = "migration-insights-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 52).use { db ->
                db.execSQL("INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) VALUES (10, 'Existing', '', 0, 0, 0, 0, 1, 0, 'STEAM_OWNED', 0)")
                db.execSQL("INSERT INTO game_achievement_sync (appId, playerStateFetchedAt, hasAchievements, checkedAt) VALUES (10, 100, 1, 100)")
            }
            migrationTestHelper.runMigrationsAndValidate(name, 53, true, BacklogiumDatabase.MIGRATION_52_53).use { db ->
                db.query("SELECT playerStateFetchedAt, completedAt FROM game_achievement_sync").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(100L, it.getLong(0))
                    assertTrue(it.isNull(1))
                }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun v53ToV54_preservesLegacyCommitAndLeavesNewExecutionEvidenceNull() {
        val name = "migration-v53-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 53).use { db ->
                db.execSQL(
                    "INSERT INTO library_poll_commits " +
                        "(operationId, workId, steamId, committedAt, gameCount, finalized) " +
                        "VALUES ('legacy-poll', 'legacy-work', 'fixture-account', 100, 2, 0)",
                )
            }

            migrationTestHelper.runMigrationsAndValidate(
                name, 54, true, BacklogiumDatabase.MIGRATION_53_54,
            ).use { db ->
                db.query(
                    "SELECT operationId, workId, steamId, committedAt, gameCount, finalized, " +
                        "accountGeneration, executionId, executionStartedAt, achievementProcessed, " +
                        "achievementTotal, achievementSkipped, achievementFailed, achievementUpdated " +
                        "FROM library_poll_commits WHERE operationId = 'legacy-poll'",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("legacy-poll", cursor.getString(0))
                    assertEquals("legacy-work", cursor.getString(1))
                    assertEquals("fixture-account", cursor.getString(2))
                    assertEquals(100L, cursor.getLong(3))
                    assertEquals(2, cursor.getInt(4))
                    assertEquals(0, cursor.getInt(5))
                    for (column in 6..13) assertTrue(cursor.isNull(column))
                    assertFalse(cursor.moveToNext())
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun v51ToV52KeepsAdmissionIdentityAndStartsWithoutHistoricalNotifications() {
        val name = "migration-progress-alerts-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(name, 51).use { db ->
                db.execSQL("INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) VALUES (10, 'Existing', '', 0, 0, 0, 0, 1, 0, 'STEAM_OWNED', 0)")
                db.execSQL("INSERT INTO achievement_admission_work (steamId, accountGeneration, appId, admittedAt, attempts, nextEligibleAt) VALUES ('fixture', 7, 10, 100, 0, 0)")
            }
            migrationTestHelper.runMigrationsAndValidate(name, 52, true, BacklogiumDatabase.MIGRATION_51_52).use { db ->
                db.query("SELECT steamId, accountGeneration, appId FROM achievement_admission_work").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("fixture", it.getString(0))
                    assertEquals(7L, it.getLong(1))
                    assertEquals(10L, it.getLong(2))
                }
                db.query("SELECT * FROM progress_alerts").use { assertFalse(it.moveToFirst()) }
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun catalogueUpgrade_startsWithoutBackfillAndPreservesWatchWork() {
        val name = "migration-catalogue-${System.nanoTime()}"
        migrationTestHelper.createDatabase(name, 44).apply {
            execSQL("INSERT INTO achievement_watch_work VALUES ('event', 'fixture', 1, 'epoch', 1, 1, NULL, 'pending', 0)")
            close()
        }
        migrationTestHelper.runMigrationsAndValidate(name, 45, true, BacklogiumDatabase.MIGRATION_44_45).use { db ->
            for (table in listOf("achievement_catalogue", "achievement_catalogue_cache")) {
                db.query("SELECT COUNT(*) FROM $table").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            }
            db.query("SELECT recomputeSource FROM achievement_watch_work").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("SYNC", cursor.getString(0))
            }
        }
        context.deleteDatabase(name)
    }

    @Test
    fun admissionComponentMigrationPreservesQueuedWorkAsOutstanding() {
        val name = "migration-admission-${System.nanoTime()}"
        migrationTestHelper.createDatabase(name, 49).apply {
            execSQL("INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) VALUES (1, 'Fixture', '', 0, 0, 0, 0, 0, 0, 'STEAM_OWNED', 0)")
            execSQL("INSERT INTO achievement_admission_work (steamId, accountGeneration, appId, admittedAt, attempts, nextEligibleAt) VALUES ('fixture', 1, 1, 10, 2, 20)")
            close()
        }
        migrationTestHelper.runMigrationsAndValidate(name, 50, true, BacklogiumDatabase.MIGRATION_49_50).use { db ->
            db.query("SELECT cataloguePending, personalStatePending, globalPercentagesPending FROM achievement_admission_work").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals(1, cursor.getInt(2))
            }
        }
        context.deleteDatabase(name)
    }

    @Test
    fun globalPercentageFreshnessMigrationPreservesExistingAchievementSyncState() {
        val name = "migration-global-freshness-${System.nanoTime()}"
        migrationTestHelper.createDatabase(name, 50).apply {
            execSQL(
                "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                    "lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) " +
                    "VALUES (1, 'Fixture', '', 0, 0, 0, 0, 0, 0, 'STEAM_OWNED', 0)",
            )
            execSQL(
                "INSERT INTO game_achievement_sync " +
                    "(appId, playerStateFetchedAt, schemaFetchedAt, hasAchievements, checkedAt) " +
                    "VALUES (1, 10, 20, 1, 30)",
            )
            close()
        }
        migrationTestHelper.runMigrationsAndValidate(
            name, 51, true, BacklogiumDatabase.MIGRATION_50_51,
        ).use { db ->
            db.query(
                "SELECT playerStateFetchedAt, schemaFetchedAt, hasAchievements, checkedAt, " +
                    "globalPercentagesFetchedAt FROM game_achievement_sync WHERE appId = 1",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(10L, cursor.getLong(0))
                assertEquals(20L, cursor.getLong(1))
                assertEquals(1, cursor.getInt(2))
                assertEquals(30L, cursor.getLong(3))
                assertTrue(cursor.isNull(4))
            }
        }
        context.deleteDatabase(name)
    }

    @Test
    fun watchUpgrade_startsEmptyAndPreservesPlayerSnapshot() {
        val name = "migration-watch-${System.nanoTime()}"
        migrationTestHelper.createDatabase(name, 43).apply {
            execSQL("INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) VALUES (1, 'Fixture', '', 0, 0, 0, 0, 0, 0, 'STEAM_OWNED', 0)")
            execSQL("INSERT INTO achievements (appId, apiName, unlocked, snapshotPercent, hidden, retired, fetchedAt) VALUES (1, 'fixture', 1, 0.5, 0, 0, 1)")
            close()
        }
        migrationTestHelper.runMigrationsAndValidate(name, 44, true, BacklogiumDatabase.MIGRATION_43_44).use { db ->
            db.query("SELECT snapshotPercent FROM achievements WHERE appId = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0.5, cursor.getDouble(0), 0.0)
            }
            db.query("SELECT COUNT(*) FROM achievement_watch_work").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
        context.deleteDatabase(name)
    }

    @Test
    fun deepHistory_v1ToCurrent_preservesLegacyDataThroughTheCompleteRegisteredChain() {
        assertEquals(
            "The original-install chain must end at the current database version.",
            currentDatabaseVersion,
            allMigrationsFromV1.last().endVersion,
        )

        val databaseName = "migration-v1-${System.nanoTime()}"
        val rawHelper = openRawV1Database(databaseName)
        try {
            rawHelper.writableDatabase.seedRawV1Data()
        } finally {
            rawHelper.close()
        }

        try {
            val migrationsToV42 = allMigrationsFromV1.filter { it.endVersion <= 42 }.toTypedArray()
            val migrationsAfterV42 = allMigrationsFromV1.filter { it.startVersion >= 42 }.toTypedArray()
            assertEquals(42, migrationsToV42.last().endVersion)
            val migratedV42 = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                42,
                true,
                *migrationsToV42,
            )
            try {
                migratedV42.seedV42ToV43Survivors()
            } finally {
                migratedV42.close()
            }

            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                currentDatabaseVersion,
                true,
                *migrationsAfterV42,
            )
            try {
                migrated.assertRecoverySchema()
                migrated.assertV42ToV43Survivors()
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun deepHistory_v13ToCurrent_preservesRepresentativeDataAndTranslatesSentinel() {
        assertEquals(
            "The deep-history chain must end at the current database version; add the new " +
                "migration to allMigrationsFromV13.",
            currentDatabaseVersion,
            allMigrationsFromV13.last().endVersion,
        )

        val databaseName = "migration-v13-${System.nanoTime()}"
        val rawHelper = openRawV13Database(databaseName)

        try {
            rawHelper.writableDatabase.seedRepresentativeData()
        } finally {
            rawHelper.close()
        }

        try {
            val migrationsToV42 = allMigrationsFromV13.filter { it.endVersion <= 42 }.toTypedArray()
            val migrationsAfterV42 = allMigrationsFromV13.filter { it.startVersion >= 42 }.toTypedArray()
            assertEquals(42, migrationsToV42.last().endVersion)
            val migratedV42 = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                42,
                true,
                *migrationsToV42,
            )
            try {
                // Add pre-recovery v42 fields and records after the populated v13 -> v42 chain;
                // the following real Room upgrade then proves that exact legacy state survives.
                migratedV42.seedV42ToV43Survivors()
            } finally {
                migratedV42.close()
            }

            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                currentDatabaseVersion,
                true,
                *migrationsAfterV42,
            )
            try {
                migrated.assertRepresentativeData()
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v37ToV38_createsPendingEvidenceWithoutChangingSessionFacts() {
        val databaseName = "migration-v37-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 37)
        try {
            database.execSQL(
                "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                    "lastPlaytime, isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(440, 'Game', '', 90, 0, 90, 0, NULL, 1700000000000, 0, 'STEAM_OWNED', " +
                    "1700000000000, NULL, NULL, 0)",
            )
            database.execSQL(
                "INSERT INTO sessions (id, appId, startAt, endAt, minutes, open, " +
                    "recoveredSharedPlay, timingInformedSteamPlay) VALUES " +
                    "(7, 440, 1700000000000, 1700005400000, 90, 0, 'PARTIAL', 'FULL')",
            )
        } finally {
            database.close()
        }
        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName, 38, true, BacklogiumDatabase.MIGRATION_37_38,
            )
            try {
                migrated.query("SELECT COUNT(*) FROM pending_cloud_intervals").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
                migrated.query("SELECT COUNT(*) FROM pending_cloud_boundaries").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
                migrated.query(
                    "SELECT minutes, recoveredSharedPlay, timingInformedSteamPlay FROM sessions WHERE id = 7",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(90, cursor.getInt(0))
                    assertEquals("PARTIAL", cursor.getString(1))
                    assertEquals("FULL", cursor.getString(2))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v38ToV39_closesDuplicateOpenRowsAndKeepsClosedNaturalKeyDuplicates() {
        val databaseName = "migration-v38-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 38)
        try {
            database.execSQL(
                "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                    "lastPlaytime, isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(730, 'Game', '', 0, 0, 0, 0, NULL, 1700000000000, 0, 'FAMILY_SHARED', " +
                    "NULL, NULL, NULL, 0)",
            )
            database.execSQL(
                "INSERT INTO sessions (id, appId, startAt, endAt, minutes, open, " +
                    "recoveredSharedPlay, timingInformedSteamPlay) VALUES " +
                    "(1, 730, 1000, 1100, 10, 1, 'FULL', 'FULL'), " +
                    "(2, 730, 1000, 1100, 10, 1, 'PARTIAL', 'PARTIAL'), " +
                    "(3, 730, 1000, 1100, 10, 0, 'NONE', 'NONE'), " +
                    "(4, 730, 1000, 1100, 10, 0, 'NONE', 'NONE')",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName, 39, true, BacklogiumDatabase.MIGRATION_38_39,
            )
            try {
                migrated.query("SELECT id, openAppId FROM sessions WHERE open = 1").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(2, cursor.getInt(0))
                    assertEquals(730, cursor.getInt(1))
                    assertFalse(cursor.moveToNext())
                }
                migrated.query(
                    "SELECT COUNT(*) FROM sessions WHERE open = 0 " +
                        "AND appId = 730 AND startAt = 1000 AND endAt = 1100",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(3, cursor.getInt(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v39ToV40_addsIdentityBoundHistoricalTablesWithoutChangingExistingRows() {
        val databaseName = "migration-v39-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 39)
        try {
            database.execSQL(
                "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                    "lastPlaytime, isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(440, 'Game', '', 90, 0, 90, 0, NULL, 1700000000000, 7, 'STEAM_OWNED', " +
                    "1700000000000, NULL, NULL, 0)",
            )
            database.execSQL(
                "INSERT INTO sessions (id, appId, startAt, endAt, minutes, open, openAppId, " +
                    "recoveredSharedPlay, timingInformedSteamPlay) VALUES " +
                    "(9, 440, 1700000000000, 1700005400000, 90, 0, NULL, NULL, NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName, 40, true, BacklogiumDatabase.MIGRATION_39_40,
            )
            try {
                migrated.query(
                    "SELECT name, playtimeForever, backfillMinutes FROM games WHERE appId = 440",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Game", cursor.getString(0))
                    assertEquals(90, cursor.getInt(1))
                    assertEquals(7, cursor.getInt(2))
                    assertFalse(cursor.moveToNext())
                }
                migrated.query(
                    "SELECT minutes, open, startAt FROM sessions WHERE id = 9",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(90, cursor.getInt(0))
                    assertEquals(0, cursor.getInt(1))
                    assertEquals(1700000000000L, cursor.getLong(2))
                    assertFalse(cursor.moveToNext())
                }
                listOf(
                    "cloud_historical_operations",
                    "cloud_historical_intervals",
                    "cloud_historical_boundaries",
                    "cloud_historical_journals",
                ).forEach { table ->
                    migrated.query("SELECT COUNT(*) FROM `$table`").use { cursor ->
                        assertTrue(cursor.moveToFirst())
                        assertEquals("$table starts empty on upgrade", 0, cursor.getInt(0))
                    }
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v36ToV37_preservesSessionTimesMinutesAndDefaultsProvenanceToUnknown() {
        val databaseName = "migration-v36-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 36)
        try {
            database.execSQL(
                "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                    "lastPlaytime, isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(440, 'Game', '', 90, 0, 90, 0, NULL, 1700000000000, 0, 'STEAM_OWNED', " +
                    "1700000000000, NULL, NULL, 0)",
            )
            database.execSQL(
                "INSERT INTO sessions (id, appId, startAt, endAt, minutes, open) VALUES " +
                    "(7, 440, 1700000000000, 1700005400000, 90, 0)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName, 37, true, BacklogiumDatabase.MIGRATION_36_37,
            )
            try {
                migrated.query(
                    "SELECT startAt, endAt, minutes, open, recoveredSharedPlay, " +
                        "timingInformedSteamPlay FROM sessions WHERE id = 7",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1700000000000L, cursor.getLong(0))
                    assertEquals(1700005400000L, cursor.getLong(1))
                    assertEquals(90, cursor.getInt(2))
                    assertEquals(0, cursor.getInt(3))
                    assertTrue(cursor.isNull(4))
                    assertTrue(cursor.isNull(5))
                    assertFalse(cursor.moveToNext())
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v35ToV36_createsBoundedCloudReadAuditTable() {
        val databaseName = "migration-v35-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 35)
        database.close()

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                36,
                true,
                BacklogiumDatabase.MIGRATION_35_36,
            )
            try {
                migrated.query("PRAGMA table_info(`cloud_read_records`)").use { cursor ->
                    val columns = buildList {
                        val nameIndex = cursor.getColumnIndex("name")
                        while (cursor.moveToNext()) add(cursor.getString(nameIndex))
                    }
                    assertEquals(
                        listOf(
                            "id",
                            "at",
                            "trigger",
                            "outcome",
                            "windowStart",
                            "windowEnd",
                            "observationCount",
                            "nextPosition",
                        ),
                        columns,
                    )
                }
                migrated.query("SELECT COUNT(*) FROM cloud_read_records").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v14ToV15_preservesAchievementSnapshotAndSeedsNewColumns() {
        val databaseName = "migration-v14-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 14)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes) VALUES " +
                    "(440, 'Game', '', 100, 0, 100, 1, 200, 1700000000000, 12)",
            )
            database.execSQL(
                "INSERT INTO achievements " +
                    "(appId, apiName, displayName, iconUrl, unlocked, unlockedAt, globalPercent, " +
                    "snapshotPercent, description, hidden, fetchedAt) VALUES " +
                    "(440, 'ACH_WIN', 'Win', '', 1, 1700000000000, 12.5, 13.75, " +
                    "'Win', 0, 1700000001000)",
            )
            database.execSQL(
                "INSERT INTO player_profile " +
                    "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                    "lastSyncAt, lastSyncError, playtimeBackfilled, personaName, avatarUrl) VALUES " +
                    "(0, '76561198000000000', 42, 100, 2, 1, 3, 1700000000000, " +
                    "NULL, 0, 'Player', 'avatar')",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                15,
                true,
                BacklogiumDatabase.MIGRATION_14_15,
            )
            try {
                migrated.query(
                    "SELECT snapshotPercent, retired FROM achievements " +
                        "WHERE appId = 440 AND apiName = 'ACH_WIN'",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(13.75, cursor.getDouble(0), 0.0)
                    assertEquals(0, cursor.getInt(1))
                }
                migrated.query(
                    "SELECT gamificationConfigVersion FROM player_profile WHERE id = 0",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0L, cursor.getLong(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v15ToV16_preservesProfileAndDefaultsPendingImportRecomputeToFalse() {
        val databaseName = "migration-v15-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 15)
        try {
            database.execSQL(
                "INSERT INTO player_profile " +
                    "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                    "gamificationConfigVersion, lastSyncAt, lastSyncError, playtimeBackfilled, " +
                    "personaName, avatarUrl) VALUES " +
                    "(0, '76561198000000000', 42, 100, 2, 1, 3, 5, 1700000000000, " +
                    "NULL, 0, 'Player', 'avatar')",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                16,
                true,
                BacklogiumDatabase.MIGRATION_15_16,
            )
            try {
                migrated.query(
                    "SELECT totalXp, pendingImportRecompute FROM player_profile WHERE id = 0",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(100, cursor.getInt(0))
                    assertEquals(0, cursor.getInt(1))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v16ToV17_detachesHltbAndKeepsRowsWhenGameIsDeleted() {
        val databaseName = "migration-v16-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 16)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes) VALUES " +
                    "(440, 'Game', '', 100, 0, 100, 0, NULL, 1700000000000, 0)",
            )
            database.execSQL(
                "INSERT INTO hltb_data " +
                    "(appId, hltbId, mainStoryMinutes, mainExtraMinutes, completionistMinutes, " +
                    "allStylesMinutes, fetchedAt, matchStatus, candidatesJson) VALUES " +
                    "(440, 99, 60, 90, 120, 150, 1700000000000, 'RESOLVED', NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                17,
                true,
                BacklogiumDatabase.MIGRATION_16_17,
            )
            try {
                migrated.query("PRAGMA foreign_key_list(`hltb_data`)").use { cursor ->
                    assertFalse(cursor.moveToFirst())
                }
                migrated.execSQL("DELETE FROM games WHERE appId = 440")
                migrated.query("SELECT COUNT(*) FROM hltb_data WHERE appId = 440").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1, cursor.getInt(0))
                }
                assertForeignKeyReferencesGames(migrated, "sessions")
                assertForeignKeyReferencesGames(migrated, "achievements")
                assertForeignKeyReferencesGames(migrated, "game_genre_cache")
                assertForeignKeyReferencesGames(migrated, "game_achievement_sync")
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v17ToV18_repairsSecondScaleUnlockedAtButLeavesMillisAndNullsAlone() {
        val databaseName = "migration-v17-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 17)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes) VALUES " +
                    "(440, 'Game', '', 100, 0, 100, 0, NULL, 1700000000000, 0)",
            )
            // Written by a pre-fix app version: Steam's unlocktime (seconds) stored verbatim.
            database.execSQL(
                "INSERT INTO achievements " +
                    "(appId, apiName, displayName, iconUrl, unlocked, unlockedAt, globalPercent, " +
                    "snapshotPercent, description, hidden, retired, fetchedAt) VALUES " +
                    "(440, 'ACH_SECONDS', 'Win', '', 1, 1700000000, 12.5, 13.75, " +
                    "'Win', 0, 0, 1700000001000)",
            )
            // Already correct (post-fix write, or simply never wrong): must be left untouched.
            database.execSQL(
                "INSERT INTO achievements " +
                    "(appId, apiName, displayName, iconUrl, unlocked, unlockedAt, globalPercent, " +
                    "snapshotPercent, description, hidden, retired, fetchedAt) VALUES " +
                    "(440, 'ACH_MILLIS', 'Explore', '', 1, 1700000000000, 5.0, 5.0, " +
                    "'Explore', 0, 0, 1700000001000)",
            )
            // Locked achievement: unlockedAt is null and must stay null, not become 0.
            database.execSQL(
                "INSERT INTO achievements " +
                    "(appId, apiName, displayName, iconUrl, unlocked, unlockedAt, globalPercent, " +
                    "snapshotPercent, description, hidden, retired, fetchedAt) VALUES " +
                    "(440, 'ACH_LOCKED', 'Locked', '', 0, NULL, NULL, NULL, NULL, 0, 0, " +
                    "1700000001000)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                18,
                true,
                BacklogiumDatabase.MIGRATION_17_18,
            )
            try {
                migrated.query(
                    "SELECT unlockedAt FROM achievements WHERE apiName = 'ACH_SECONDS'",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1700000000000L, cursor.getLong(0))
                }
                migrated.query(
                    "SELECT unlockedAt FROM achievements WHERE apiName = 'ACH_MILLIS'",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1700000000000L, cursor.getLong(0))
                }
                migrated.query(
                    "SELECT unlockedAt FROM achievements WHERE apiName = 'ACH_LOCKED'",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertTrue(cursor.isNull(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v18ToV19_backfillsRequestTotalsAndDropsMalformedIdentifiers() {
        val databaseName = "migration-v18-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 18)
        val startedAt = 1_700_000_001_000L
        val hourStart = startedAt - Math.floorMod(startedAt, 3_600_000L)
        try {
            database.execSQL(
                "INSERT INTO sync_runs " +
                    "(id, startedAt, durationMs, trigger, requestCount, requestMillis, " +
                    "gamesExamined, gamesUpdated, outcome, errorMessage, hotCount, warmCount, " +
                    "coldCount, neverCount) VALUES " +
                    "(41, $startedAt, 1000, 'TEST', 10, 100, 1, 1, 'success', NULL, 0, 0, 0, 0)",
            )
            database.execSQL(
                "INSERT INTO request_breakdowns " +
                    "(id, runId, endpoint, status, requestCount, durationMs) VALUES " +
                    "(51, 41, 'https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/?key=secret&steamid=76561198000000001&appid=440', 200, 2, 10), " +
                    "(52, 41, 'https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/?key=secret&steamid=76561198000000002&appid=441', 200, 3, 10), " +
                    "(53, 41, 'https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/?key=secret&steamid=76561198000000001&appid=440', NULL, 1, 10), " +
                    "(54, 41, 'https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/?key=secret&steamid=76561198000000001&appid=440', 403, 4, 10), " +
                    "(55, 41, 'not-a-request-url', 200, 99, 10)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                19,
                true,
                BacklogiumDatabase.MIGRATION_18_19,
            )
            try {
                val rows = mutableListOf<List<Any?>>()
                migrated.query(
                    "SELECT hourStart, route, status, ok, count " +
                        "FROM request_totals ORDER BY status",
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        rows += listOf(
                            cursor.getLong(0),
                            cursor.getString(1),
                            cursor.getString(2),
                            cursor.getInt(3),
                            cursor.getInt(4),
                        )
                    }
                }
                assertEquals(
                    listOf(
                        listOf(hourStart, "/IPlayerService/GetOwnedGames/v1/", "200", 1, 5),
                        listOf(hourStart, "/IPlayerService/GetOwnedGames/v1/", "403", 0, 4),
                        listOf(hourStart, "/IPlayerService/GetOwnedGames/v1/", "network", 0, 1),
                    ),
                    rows,
                )
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v19ToV20_addsSteamAssetTablesAndLeavesExistingDataUntouched() {
        val databaseName = "migration-v19-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 19)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes) VALUES " +
                    "(440, 'Game', 'icon-hash', 100, 0, 100, 0, NULL, 1700000000000, 0)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                20,
                true,
                BacklogiumDatabase.MIGRATION_19_20,
            )
            try {
                assertTableInfo(
                    migrated,
                    "steam_asset_manifest",
                    listOf(
                        ColumnInfo("normalizedUrl", "TEXT", notNull = true, pk = 1),
                        ColumnInfo("kind", "TEXT", notNull = true, pk = 0),
                        ColumnInfo("relativePath", "TEXT", notNull = false, pk = 0),
                        ColumnInfo("byteCount", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("checksum", "TEXT", notNull = false, pk = 0),
                        ColumnInfo("state", "TEXT", notNull = true, pk = 0),
                        ColumnInfo("lastSuccessAt", "INTEGER", notNull = false, pk = 0),
                        ColumnInfo("lastCheckedAt", "INTEGER", notNull = true, pk = 0),
                    ),
                )
                assertTableInfo(
                    migrated,
                    "steam_asset_download_state",
                    listOf(
                        ColumnInfo("id", "INTEGER", notNull = true, pk = 1),
                        ColumnInfo("mode", "TEXT", notNull = true, pk = 0),
                        ColumnInfo("completedAt", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("storedCount", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("alreadyPresentCount", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("unavailableCount", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("failedCount", "INTEGER", notNull = true, pk = 0),
                    ),
                )

                // The migration only adds tables; a pre-existing row must survive untouched.
                migrated.query("SELECT appId, name, iconUrl FROM games").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(440L, cursor.getLong(0))
                    assertEquals("Game", cursor.getString(1))
                    assertEquals("icon-hash", cursor.getString(2))
                    assertFalse(cursor.moveToNext())
                }

                // Both new tables start empty.
                migrated.query("SELECT COUNT(*) FROM steam_asset_manifest").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
                migrated.query("SELECT COUNT(*) FROM steam_asset_download_state").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v20ToV21_addsNullableRecencyColumns() {
        val databaseName = "migration-v20-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 20)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes) VALUES " +
                    "(440, 'Game', 'icon-hash', 100, 0, 100, 1, 240, 1700000000000, 55)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                21,
                true,
                BacklogiumDatabase.MIGRATION_20_21,
            )
            try {
                migrated.query(
                    "SELECT appId, name, playtimeForever, firstSeenAt, lastPlayedAt, " +
                        "returnedToPlayAt FROM games",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(440L, cursor.getLong(0))
                    assertEquals("Game", cursor.getString(1))
                    assertEquals(100, cursor.getInt(2))
                    assertTrue(cursor.isNull(3))
                    assertTrue(cursor.isNull(4))
                    assertTrue(cursor.isNull(5))
                    assertFalse(cursor.moveToNext())
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v21ToV22_addsFamilySourceAndExclusionTable() {
        val databaseName = "migration-v21-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 21)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes, firstSeenAt, " +
                    "lastPlayedAt, returnedToPlayAt) VALUES " +
                    "(440, 'Game', 'icon-hash', 100, 0, 100, 1, 240, 1700000000000, 55, " +
                    "NULL, NULL, NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                22,
                true,
                BacklogiumDatabase.MIGRATION_21_22,
            )
            try {
                assertTableInfo(
                    migrated,
                    "excluded_shared_games",
                    listOf(
                        ColumnInfo("appId", "INTEGER", notNull = true, pk = 1),
                        ColumnInfo("name", "TEXT", notNull = true, pk = 0),
                        ColumnInfo("excludedAt", "INTEGER", notNull = true, pk = 0),
                    ),
                )

                // Every pre-migration row is an owned game: the owned-games sync was the only
                // path that could create one.
                migrated.query("SELECT appId, name, playtimeForever, source FROM games").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(440L, cursor.getLong(0))
                    assertEquals("Game", cursor.getString(1))
                    assertEquals(100, cursor.getInt(2))
                    assertEquals("STEAM_OWNED", cursor.getString(3))
                    assertFalse(cursor.moveToNext())
                }

                migrated.query("SELECT COUNT(*) FROM excluded_shared_games").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /**
     * Regression: a build of this branch prior to the v21/v22 split (e.g. commit `bc281f7`) was
     * also stamped version 21, but its `games` table already carried `source` and
     * `excluded_shared_games` already existed — that build's `MIGRATION_20_21` put both there
     * directly, before they were split out into [MIGRATION_21_22]. [MIGRATION_21_22] must
     * tolerate this shape too, not just master's recency-only v21.
     *
     * Starts from [MigrationTestHelper.createDatabase]'s real, complete v21 fixture (every table,
     * not just `games`) and grafts on the two pieces that build's v21 already had, rather than
     * hand-building a partial schema that `runMigrationsAndValidate`'s full-schema comparison
     * would then reject as incomplete.
     */
    @Test
    fun v21ToV22_toleratesAPriorBranchBuildsV21ThatAlreadyHasSource() {
        val databaseName = "migration-v21-legacy-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 21)
        try {
            database.execSQL(
                "ALTER TABLE `games` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'STEAM_OWNED'",
            )
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `excluded_shared_games` (" +
                    "`appId` INTEGER NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`excludedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`appId`))",
            )
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt) VALUES " +
                    "(441, 'Borrowed Game', 'icon-hash', 30, 0, 30, 0, NULL, 1700000000000, 0, " +
                    "'FAMILY_SHARED', NULL, NULL, NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                22,
                true,
                BacklogiumDatabase.MIGRATION_21_22,
            )
            try {
                // The pre-existing source value must survive untouched, not be reset to the
                // ADD COLUMN default that a naive unconditional migration would have applied.
                migrated.query("SELECT appId, source FROM games WHERE appId = 441").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(441L, cursor.getLong(0))
                    assertEquals("FAMILY_SHARED", cursor.getString(1))
                    assertFalse(cursor.moveToNext())
                }

                assertTableInfo(
                    migrated,
                    "excluded_shared_games",
                    listOf(
                        ColumnInfo("appId", "INTEGER", notNull = true, pk = 1),
                        ColumnInfo("name", "TEXT", notNull = true, pk = 0),
                        ColumnInfo("excludedAt", "INTEGER", notNull = true, pk = 0),
                    ),
                )
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /**
     * v22 -> v23: `player_profile` gains `storeRegion` (add-wishlist-section). Additive and
     * unbackfilled — the column arrives NULL and holds only an explicitly configured region,
     * never the profile's public location — so what matters is that every aggregate already on
     * the row survives.
     */
    @Test
    fun v22ToV23_addsStoreRegionAndPreservesProfileAggregates() {
        val databaseName = "migration-v22-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 22)
        try {
            database.execSQL(
                "INSERT INTO player_profile " +
                    "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                    "gamificationConfigVersion, lastSyncAt, lastSyncError, playtimeBackfilled, " +
                    "personaName, avatarUrl, pendingImportRecompute) VALUES " +
                    "(0, '76561197960287930', 42, 1200, 7, 3, 19, 5, 1700000000000, NULL, 1, " +
                    "'Nero', 'https://cdn/full.jpg', 0)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                23,
                true,
                BacklogiumDatabase.MIGRATION_22_23,
            )
            try {
                migrated.query(
                    "SELECT steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                        "personaName, avatarUrl, storeRegion FROM player_profile WHERE id = 0",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("76561197960287930", cursor.getString(0))
                    assertEquals(42, cursor.getInt(1))
                    assertEquals(1200, cursor.getInt(2))
                    assertEquals(7, cursor.getInt(3))
                    assertEquals(3, cursor.getInt(4))
                    assertEquals(19, cursor.getInt(5))
                    assertEquals("Nero", cursor.getString(6))
                    assertEquals("https://cdn/full.jpg", cursor.getString(7))
                    assertTrue(cursor.isNull(8))
                    assertFalse(cursor.moveToNext())
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /**
     * v23 -> v24: the wishlist's own two tables (add-wishlist-section). Purely additive — nothing
     * existing is touched — so the assertions are about the shape that lets wants stay out of the
     * owned library: no foreign key to `games` on either table, and an append-only observation
     * log keyed by its own rowid rather than by app id.
     */
    @Test
    fun v23ToV24_addsWishlistTablesWithNoLinkToGames() {
        val databaseName = "migration-v23-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 23)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt) VALUES " +
                    "(440, 'Owned Game', 'icon-hash', 100, 0, 100, 0, NULL, 1700000000000, 0, " +
                    "'STEAM_OWNED', NULL, NULL, NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                24,
                true,
                BacklogiumDatabase.MIGRATION_23_24,
            )
            try {
                assertTableInfo(
                    migrated,
                    "wishlist_items",
                    listOf(
                        ColumnInfo("appId", "INTEGER", notNull = true, pk = 1),
                        ColumnInfo("name", "TEXT", notNull = true, pk = 0),
                        ColumnInfo("artworkUrl", "TEXT", notNull = true, pk = 0),
                        ColumnInfo("priority", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("addedAt", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("lastSeenAt", "INTEGER", notNull = true, pk = 0),
                    ),
                )

                // An app id the player does not own has no `games` row to reference, so a foreign
                // key here would make the whole feature unstorable.
                migrated.query("PRAGMA foreign_key_list(`wishlist_items`)").use { cursor ->
                    assertFalse(cursor.moveToFirst())
                }
                migrated.query("PRAGMA foreign_key_list(`wishlist_price_observations`)").use { cursor ->
                    assertFalse(cursor.moveToFirst())
                }

                // Two observations for one app must coexist: the log is appended, never updated.
                migrated.execSQL(
                    "INSERT INTO wishlist_price_observations " +
                        "(appId, observedAt, currency, finalMinorUnits, initialMinorUnits, " +
                        "discountPercent, formatted, listFormatted) VALUES " +
                        "(292030, 1700000000000, 'PHP', 209900, 209900, 0, 'P2,099.00', NULL), " +
                        "(292030, 1700000600000, 'PHP', 104950, 209900, 50, 'P1,049.50', 'P2,099.00')",
                )
                migrated.query("SELECT COUNT(*) FROM wishlist_price_observations").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(2, cursor.getInt(0))
                }

                // The owned library is untouched by any of it.
                migrated.query("SELECT COUNT(*) FROM games").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1, cursor.getInt(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /** v24 -> v25: successful wishlist reads gain durable freshness metadata. */
    @Test
    fun v24ToV25_addsWishlistReadTimestampAndPreservesProfile() {
        val databaseName = "migration-v24-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 24)
        try {
            database.execSQL(
                "INSERT INTO player_profile " +
                    "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                    "gamificationConfigVersion, lastSyncAt, lastSyncError, playtimeBackfilled, " +
                    "personaName, avatarUrl, storeRegion, pendingImportRecompute) VALUES " +
                    "(0, '76561197960287930', 42, 1200, 7, 3, 19, 5, 1700000000000, NULL, 1, " +
                    "'Nero', 'https://cdn/full.jpg', 'PH', 0)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                25,
                true,
                BacklogiumDatabase.MIGRATION_24_25,
            )
            try {
                migrated.query(
                    "SELECT steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                        "personaName, avatarUrl, storeRegion, lastSuccessfulWishlistReadAt " +
                        "FROM player_profile WHERE id = 0",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("76561197960287930", cursor.getString(0))
                    assertEquals(42, cursor.getInt(1))
                    assertEquals(1200, cursor.getInt(2))
                    assertEquals(7, cursor.getInt(3))
                    assertEquals(3, cursor.getInt(4))
                    assertEquals(19, cursor.getInt(5))
                    assertEquals("Nero", cursor.getString(6))
                    assertEquals("https://cdn/full.jpg", cursor.getString(7))
                    assertEquals("PH", cursor.getString(8))
                    assertTrue(cursor.isNull(9))
                    assertFalse(cursor.moveToNext())
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /** v25 -> v26: existing HLTB rows survive and default to automatic device provenance. */
    @Test
    fun v25ToV26_addsHltbOriginAndPreservesRows() {
        val databaseName = "migration-v25-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 25)
        try {
            database.execSQL(
                "INSERT INTO hltb_data " +
                    "(appId, hltbId, mainStoryMinutes, mainExtraMinutes, completionistMinutes, " +
                    "allStylesMinutes, fetchedAt, matchStatus, candidatesJson) VALUES " +
                    "(620, 42, 300, 450, 600, 480, 1700000000000, 'RESOLVED', NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                26,
                true,
                BacklogiumDatabase.MIGRATION_25_26,
            )
            try {
                migrated.query(
                    "SELECT appId, hltbId, completionistMinutes, fetchedAt, matchStatus, origin " +
                        "FROM hltb_data WHERE appId = 620",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(620L, cursor.getLong(0))
                    assertEquals(42L, cursor.getLong(1))
                    assertEquals(600, cursor.getInt(2))
                    assertEquals(1_700_000_000_000L, cursor.getLong(3))
                    assertEquals("RESOLVED", cursor.getString(4))
                    assertEquals("AUTOMATIC", cursor.getString(5))
                    assertFalse(cursor.moveToNext())
                }
                migrated.query("SELECT COUNT(*) FROM hltb_dataset_state").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
                migrated.query("SELECT COUNT(*) FROM hltb_dataset_mappings").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
                migrated.query("SELECT COUNT(*) FROM hltb_dataset_lengths").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /**
     * v26 -> v27: a family-shared game's manual playtime estimate
     * (add-shared-game-playtime-and-filter). Additive and independent of `backfillMinutes` — the
     * migration must not touch that column, and every existing row (owned or shared) must default
     * the new column to 0.
     */
    @Test
    fun v26ToV27_addsManualSharedMinutesAndPreservesExistingBackfill() {
        val databaseName = "migration-v26-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 26)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt) VALUES " +
                    "(440, 'Owned Game', 'icon-hash', 12345, 67, 12340, 1, NULL, " +
                    "1700000000000, 42, 'STEAM_OWNED', NULL, NULL, NULL), " +
                    "(441, 'Borrowed Game', 'icon-441', 0, 0, 0, 0, NULL, " +
                    "1700000000001, 0, 'FAMILY_SHARED', 1700000000001, 1700000000001, NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                27,
                true,
                BacklogiumDatabase.MIGRATION_26_27,
            )
            try {
                migrated.query(
                    "SELECT appId, backfillMinutes, manualSharedMinutes FROM games ORDER BY appId",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(440L, cursor.getLong(0))
                    assertEquals(42, cursor.getInt(1))
                    assertEquals(0, cursor.getInt(2))
                    assertTrue(cursor.moveToNext())
                    assertEquals(441L, cursor.getLong(0))
                    assertEquals(0, cursor.getInt(1))
                    assertEquals(0, cursor.getInt(2))
                    assertFalse(cursor.moveToNext())
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /**
     * v27 -> v28: a per-run count of session boundaries clamped for a backward clock movement
     * (auditfix-session-ledger-integrity, #115). Additive, defaulting to 0 for every existing run.
     */
    @Test
    fun v27ToV28_addsClockRollbackCountAndPreservesExistingRun() {
        val databaseName = "migration-v27-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 27)
        try {
            database.execSQL(
                "INSERT INTO sync_runs " +
                    "(id, startedAt, durationMs, trigger, requestCount, requestMillis, " +
                    "gamesExamined, gamesUpdated, outcome, errorMessage, hotCount, warmCount, " +
                    "coldCount, neverCount) VALUES " +
                    "(41, 1700000000000, 1000, 'SCHEDULED', 10, 100, 5, 2, 'success', NULL, " +
                    "1, 2, 3, 4)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                28,
                true,
                BacklogiumDatabase.MIGRATION_27_28,
            )
            try {
                migrated.query(
                    "SELECT hotCount, warmCount, coldCount, neverCount, clockRollbackCount " +
                        "FROM sync_runs WHERE id = 41",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1, cursor.getInt(0))
                    assertEquals(2, cursor.getInt(1))
                    assertEquals(3, cursor.getInt(2))
                    assertEquals(4, cursor.getInt(3))
                    assertEquals(0, cursor.getInt(4))
                    assertFalse(cursor.moveToNext())
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /**
     * v28 -> v29: `player_profile.totalXp` widens from Int to Long in Kotlin
     * (auditfix-session-ledger-integrity, #114). No column type change — SQLite's INTEGER
     * affinity already covers 64 bits — so a populated, non-zero total simply survives.
     */
    @Test
    fun v28ToV29_widensTotalXpAndPreservesAPopulatedProfile() {
        val databaseName = "migration-v28-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 28)
        try {
            database.execSQL(
                "INSERT INTO player_profile " +
                    "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                    "gamificationConfigVersion, lastSyncAt, lastSyncError, playtimeBackfilled, " +
                    "personaName, avatarUrl, storeRegion, pendingImportRecompute, " +
                    "lastSuccessfulWishlistReadAt) VALUES " +
                    "(0, '76561197960287930', 42, 123456, 7, 3, 19, 5, 1700000000000, NULL, 1, " +
                    "'Nero', 'https://cdn/full.jpg', 'PH', 0, NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                29,
                true,
                BacklogiumDatabase.MIGRATION_28_29,
            )
            try {
                migrated.query(
                    "SELECT totalXp, level, pendingXpIntegrityCorrection FROM player_profile WHERE id = 0",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(123456L, cursor.getLong(0))
                    assertEquals(7, cursor.getInt(1))
                    // Not flagged: this profile's total was never 0, so it cannot be an overflow
                    // victim — no cost imposed on an unaffected device.
                    assertEquals(0, cursor.getInt(2))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /**
     * v28 -> v29: a profile whose `totalXp` is exactly `0` at migration time is flagged for the
     * next recompute to treat as a correction (design.md Decision 3) — indistinguishable at the
     * SQL level from an overflow victim, so every such row is treated as one.
     */
    @Test
    fun v28ToV29_flagsAZeroTotalXpProfileForCorrection() {
        val databaseName = "migration-v28-zero-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 28)
        try {
            database.execSQL(
                "INSERT INTO player_profile " +
                    "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                    "gamificationConfigVersion, lastSyncAt, lastSyncError, playtimeBackfilled, " +
                    "personaName, avatarUrl, storeRegion, pendingImportRecompute, " +
                    "lastSuccessfulWishlistReadAt) VALUES " +
                    "(0, '76561197960287930', 42, 0, 1, 0, 0, 5, 1700000000000, NULL, 0, " +
                    "NULL, NULL, NULL, 0, NULL)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                29,
                true,
                BacklogiumDatabase.MIGRATION_28_29,
            )
            try {
                migrated.query(
                    "SELECT totalXp, pendingXpIntegrityCorrection FROM player_profile WHERE id = 0",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0L, cursor.getLong(0))
                    assertEquals(1, cursor.getInt(1))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    /**
     * v32 -> v33: an already-enriched library keeps every genre row and its original check time,
     * gains an explicitly *unknown* category payload, and gains an empty review cache
     * (add-gap-plan-suggestions).
     *
     * The freshness assertion is the point of the hop: nothing resets `checkedAt`, because the
     * genre data those rows carry is still valid. What makes the multiplayer path live on day one
     * is the widened eligibility predicate asserted below, not a discarded timestamp.
     */
    @Test
    fun v32ToV33_preservesEnrichedGenreRowsAsUnknownCategoriesAndAddsAnEmptyReviewCache() {
        val databaseName = "migration-v32-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 32)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, firstSeenAt, " +
                    "lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(570, 'Dota 2', '', 100, 0, 100, 0, NULL, 1700000000000, 0, 'STEAM_OWNED', " +
                    "1700000000000, NULL, NULL, 0)",
            )
            database.execSQL(
                "INSERT INTO game_genre_cache (appId, genresJson, checkedAt, appType) VALUES " +
                    "(570, '[{\"id\":\"1\",\"label\":\"Action\"}]', 1700000000000, 'game')",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                33,
                true,
                BacklogiumDatabase.MIGRATION_32_33,
            )
            try {
                migrated.query(
                    "SELECT genresJson, checkedAt, appType, categoriesJson " +
                        "FROM game_genre_cache WHERE appId = 570",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("[{\"id\":\"1\",\"label\":\"Action\"}]", cursor.getString(0))
                    // Untouched: genre freshness is still valid and is deliberately not discarded.
                    assertEquals(1700000000000L, cursor.getLong(1))
                    assertEquals("game", cursor.getString(2))
                    // Unknown, never "advertises none" — only the latter may read as single-player.
                    assertTrue(cursor.isNull(3))
                }

                // A fresh row with no categories is eligible *immediately*, not in 30 days. The
                // predicate is the shipped DAO query's, so an upgraded install picks these up on
                // the very next enrichment batch.
                migrated.query(
                    "SELECT games.appId FROM games " +
                        "LEFT JOIN game_genre_cache ON games.appId = game_genre_cache.appId " +
                        "WHERE games.appId NOT IN (SELECT appId FROM hidden_games) " +
                        "AND (game_genre_cache.appId IS NULL " +
                        "OR game_genre_cache.checkedAt < 1600000000000 " +
                        "OR game_genre_cache.categoriesJson IS NULL)",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(570L, cursor.getLong(0))
                    assertFalse(cursor.moveToNext())
                }

                // The review cache exists, starts empty — no row means "never checked" — and is
                // writable with a cascading link to games.
                migrated.query("SELECT COUNT(*) FROM steam_review_cache").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
                assertForeignKeyReferencesGames(migrated, "steam_review_cache")
                migrated.execSQL(
                    "INSERT INTO steam_review_cache " +
                        "(appId, description, positive, negative, total, available, checkedAt) " +
                        "VALUES (570, 'Very Positive', 2234895, 541071, 2775966, 1, 1700000000001)",
                )
                migrated.execSQL(
                    "UPDATE game_genre_cache SET categoriesJson = '[]' WHERE appId = 570",
                )
                migrated.query(
                    "SELECT total, available FROM steam_review_cache WHERE appId = 570",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(2775966, cursor.getInt(0))
                    assertEquals(1, cursor.getInt(1))
                }
                // Once answered, the same row is no longer eligible on the category clause alone.
                migrated.query(
                    "SELECT COUNT(*) FROM games " +
                        "LEFT JOIN game_genre_cache ON games.appId = game_genre_cache.appId " +
                        "WHERE games.appId NOT IN (SELECT appId FROM hidden_games) " +
                        "AND (game_genre_cache.appId IS NULL " +
                        "OR game_genre_cache.checkedAt < 1600000000000 " +
                        "OR game_genre_cache.categoriesJson IS NULL)",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v33ToV34_addsDeclinedAttemptTimestampAndPreservesExistingReviewRows() {
        val databaseName = "migration-v33-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 33)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, firstSeenAt, " +
                    "lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(570, 'Dota 2', '', 100, 0, 100, 0, NULL, 1700000000000, 0, 'STEAM_OWNED', " +
                    "1700000000000, NULL, NULL, 0)",
            )
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, firstSeenAt, " +
                    "lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(571, 'Legacy marker', '', 0, 0, 0, 0, NULL, 1700000000000, 0, 'STEAM_OWNED', " +
                    "1700000000000, NULL, NULL, 0)",
            )
            database.execSQL(
                "INSERT INTO steam_review_cache " +
                    "(appId, description, positive, negative, total, available, checkedAt) " +
                    "VALUES (570, 'Very Positive', 90, 10, 100, 1, 1700000000000)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                34,
                true,
                BacklogiumDatabase.MIGRATION_33_34,
            )
            try {
                assertTableInfo(
                    migrated,
                    "steam_review_cache",
                    listOf(
                        ColumnInfo("appId", "INTEGER", notNull = true, pk = 1),
                        ColumnInfo("description", "TEXT", notNull = false, pk = 0),
                        ColumnInfo("positive", "INTEGER", notNull = false, pk = 0),
                        ColumnInfo("negative", "INTEGER", notNull = false, pk = 0),
                        ColumnInfo("total", "INTEGER", notNull = false, pk = 0),
                        ColumnInfo("available", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("checkedAt", "INTEGER", notNull = true, pk = 0),
                        ColumnInfo("declinedAt", "INTEGER", notNull = false, pk = 0),
                    ),
                )
                migrated.query(
                    "SELECT description, total, declinedAt FROM steam_review_cache WHERE appId = 570",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Very Positive", cursor.getString(0))
                    assertEquals(100, cursor.getInt(1))
                    assertTrue(cursor.isNull(2))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v34ToV35_addsRefusalCooldownAndPreservesReviewFacts() {
        val databaseName = "migration-v34-${System.nanoTime()}"
        val database = migrationTestHelper.createDatabase(databaseName, 34)
        try {
            database.execSQL(
                "INSERT INTO games " +
                    "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                    "isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, firstSeenAt, " +
                    "lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(570, 'Dota 2', '', 100, 0, 100, 0, NULL, 1700000000000, 0, 'STEAM_OWNED', " +
                    "1700000000000, NULL, NULL, 0)",
            )
            database.execSQL(
                "INSERT INTO game_genre_cache " +
                    "(appId, genresJson, checkedAt, appType, categoriesJson) VALUES " +
                    "(570, '[]', 1700000000000, 'game', NULL)",
            )
            database.execSQL(
                "INSERT INTO steam_review_cache " +
                    "(appId, description, positive, negative, total, available, checkedAt, declinedAt) " +
                    "VALUES (570, 'Very Positive', 90, 10, 100, 1, 1700000000000, NULL)",
            )
            database.execSQL(
                "INSERT INTO steam_review_cache " +
                    "(appId, description, positive, negative, total, available, checkedAt, declinedAt) " +
                    "VALUES (571, NULL, NULL, NULL, NULL, 0, 1700000000000, 1700000001000)",
            )
        } finally {
            database.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                35,
                true,
                BacklogiumDatabase.MIGRATION_34_35,
            )
            try {
                migrated.query(
                    "SELECT categoriesJson, categoriesDeclinedAt " +
                        "FROM game_genre_cache WHERE appId = 570",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertTrue(cursor.isNull(0))
                    assertTrue(cursor.isNull(1))
                }
                migrated.query(
                    "SELECT description, total, hasFact FROM steam_review_cache WHERE appId = 570",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("Very Positive", cursor.getString(0))
                    assertEquals(100, cursor.getInt(1))
                    assertEquals(1, cursor.getInt(2))
                }
                migrated.query(
                    "SELECT available, declinedAt, hasFact FROM steam_review_cache WHERE appId = 571",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                    assertEquals(1700000001000, cursor.getLong(1))
                    assertEquals(0, cursor.getInt(2))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    private data class ColumnInfo(val name: String, val type: String, val notNull: Boolean, val pk: Int)

    @Test
    fun v40ToV41AddsHistoricalStartChoiceAndTimezoneWithSafeDefaults() {
        val databaseName = "migration-v40-${System.nanoTime()}"
        val previous = migrationTestHelper.createDatabase(databaseName, 40)
        try {
            previous.execSQL(
                "INSERT INTO cloud_historical_operations " +
                    "(operationId, account, readerGeneration, endpointIdentity, selectedStartAt, " +
                    "fromAt, throughAt, pagesFetched, transitionsFetched, acquisitionComplete, " +
                    "state, createdAt, updatedAt) VALUES " +
                    "('history-v40', '76561198000000001', 2, " +
                    "'https://presence.example.test/readPresence', 10, 10, 20, 1, 3, 1, " +
                    "'COMPLETE', 1, 2)",
            )
        } finally {
            previous.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                41,
                true,
                BacklogiumDatabase.MIGRATION_40_41,
            )
            try {
                migrated.query(
                    "SELECT operationId, startChoice, zoneId FROM cloud_historical_operations",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("history-v40", cursor.getString(0))
                    assertEquals("RECENT_31_DAYS", cursor.getString(1))
                    assertEquals("UTC", cursor.getString(2))
                    assertFalse(cursor.moveToNext())
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v41ToV42AddsHistoricalIngestCheckpointWithSafeDefault() {
        val databaseName = "migration-v41-${System.nanoTime()}"
        val previous = migrationTestHelper.createDatabase(databaseName, 41)
        try {
            previous.execSQL(
                "INSERT INTO cloud_historical_operations " +
                    "(operationId, account, readerGeneration, endpointIdentity, selectedStartAt, " +
                    "fromAt, throughAt, pagesFetched, transitionsFetched, acquisitionComplete, " +
                    "state, createdAt, updatedAt) VALUES " +
                    "('history-v41', '76561198000000001', 2, " +
                    "'https://presence.example.test/readPresence', 10, 10, 20, 1, 3, 0, " +
                    "'ACQUIRING', 1, 2)",
            )
        } finally {
            previous.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName,
                42,
                true,
                BacklogiumDatabase.MIGRATION_41_42,
            )
            try {
                migrated.query(
                    "SELECT operationId, pagesFetched, lastIngestedPageNumber " +
                        "FROM cloud_historical_operations",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("history-v41", cursor.getString(0))
                    assertEquals(1, cursor.getInt(1))
                    assertEquals(0, cursor.getInt(2))
                    assertFalse(cursor.moveToNext())
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v45ToV46RetainsGamesAndMembersAndDefaultsToUnfavorited() {
        val databaseName = "migration-v45-${System.nanoTime()}"
        migrationTestHelper.createDatabase(databaseName, 45).apply {
            execSQL("INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) VALUES (10, 'Ten', '', 120, 0, 120, 1, 0, 0, 'STEAM_OWNED', 0)")
            execSQL("INSERT INTO collections (id, name, mode, sort, createdAt, timeBasis, displayOrder) VALUES (1, 'Queue', 'ORDERED_QUEUE', 'MANUAL_SEQUENCE', 1, 'COMPLETIONIST', 0)")
            execSQL("INSERT INTO collection_members (collectionId, appId, orderIndex, done) VALUES (1, 10, 0, 1)")
            close()
        }
        try {
            migrationTestHelper.runMigrationsAndValidate(databaseName, 46, true,
                BacklogiumDatabase.MIGRATION_45_46).use { migrated ->
                migrated.query("SELECT playtimeForever, isGoal FROM games WHERE appId = 10").use {
                    assertTrue(it.moveToFirst()); assertEquals(120, it.getInt(0)); assertEquals(1, it.getInt(1))
                }
                migrated.query("SELECT orderIndex, done FROM collection_members").use {
                    assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)); assertEquals(1, it.getInt(1))
                }
                migrated.query("SELECT * FROM game_preferences").use { assertFalse(it.moveToFirst()) }
            }
        } finally { context.deleteDatabase(databaseName) }
    }

    @Test
    fun v46ToV47PreservesLocalDataWithoutInferringLibraryConfirmation() {
        val databaseName = "migration-v46-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(databaseName, 46).use { db ->
                db.execSQL(
                    "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                        "lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) " +
                        "VALUES (10, 'Ten', '', 120, 0, 120, 1, 10, 40, 'STEAM_OWNED', 0)",
                )
                db.execSQL(
                    "INSERT INTO playtime_contributions (contributionId, account, appId, baselineEpoch, " +
                        "fromMinutes, toMinutes, windowEndAt, authorizedMinutes, revision, provenance, createdAt) " +
                        "VALUES ('credit', 'fixture', 10, 1, 100, 120, 10, 20, 1, 'SYNC', 10)",
                )
                db.execSQL(
                    "INSERT INTO achievements (appId, apiName, unlocked, fetchedAt, hidden, retired) " +
                        "VALUES (10, 'won', 1, 10, 0, 0)",
                )
                db.execSQL(
                    "INSERT INTO cloud_historical_operations (operationId, account, readerGeneration, " +
                        "endpointIdentity, selectedStartAt, fromAt, throughAt, pagesFetched, " +
                        "transitionsFetched, acquisitionComplete, state, createdAt, updatedAt) " +
                        "VALUES ('history', 'fixture', 1, 'reader', 0, 0, 10, 1, 1, 1, 'COMPLETE', 0, 10)",
                )
                db.execSQL(
                    "INSERT INTO cloud_historical_journals (operationId, account, readerGeneration, " +
                        "endpointIdentity, state, payloadVersion, payloadJson, updatedAt) " +
                        "VALUES ('history', 'fixture', 1, 'reader', 'PREPARED', 1, '{}', 10)",
                )
            }
            migrationTestHelper.runMigrationsAndValidate(
                databaseName, 47, true, BacklogiumDatabase.MIGRATION_46_47,
            ).use { db ->
                db.query("SELECT backfillMinutes FROM games WHERE appId = 10").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(40, it.getInt(0))
                }
                db.query("SELECT authorizedMinutes FROM playtime_contributions WHERE contributionId = 'credit'").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(20, it.getInt(0))
                }
                db.query("SELECT unlocked FROM achievements WHERE apiName = 'won'").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(1, it.getInt(0))
                }
                db.query("SELECT payloadJson FROM cloud_historical_journals WHERE operationId = 'history'").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("{}", it.getString(0))
                }
                db.query("SELECT * FROM library_poll_commits").use { assertFalse(it.moveToFirst()) }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v48ToCurrentStartsWithNoAdmissionBacklogAndKeepsTheLibrary() {
        val databaseName = "migration-v48-${System.nanoTime()}"
        try {
            migrationTestHelper.createDatabase(databaseName, 48).use { db ->
                db.execSQL(
                    "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                        "lastPlaytime, isGoal, lastSyncedAt, backfillMinutes, source, manualSharedMinutes) " +
                        "VALUES (10, 'Existing', '', 0, 0, 0, 0, 1, 0, 'STEAM_OWNED', 0)",
                )
            }
            migrationTestHelper.runMigrationsAndValidate(
                databaseName, currentDatabaseVersion, true,
                BacklogiumDatabase.MIGRATION_48_49,
                BacklogiumDatabase.MIGRATION_49_50,
                BacklogiumDatabase.MIGRATION_50_51,
                BacklogiumDatabase.MIGRATION_51_52,
                BacklogiumDatabase.MIGRATION_52_53,
                BacklogiumDatabase.MIGRATION_53_54,
                BacklogiumDatabase.MIGRATION_54_55,
                BacklogiumDatabase.MIGRATION_55_56,
                BacklogiumDatabase.MIGRATION_56_57,
                BacklogiumDatabase.MIGRATION_57_58,
                BacklogiumDatabase.MIGRATION_58_59,
                BacklogiumDatabase.MIGRATION_59_60,
                BacklogiumDatabase.MIGRATION_60_61,
                BacklogiumDatabase.MIGRATION_61_62,
                BacklogiumDatabase.MIGRATION_62_63,
                BacklogiumDatabase.MIGRATION_63_64,
            ).use { db ->
                db.query("SELECT name FROM games WHERE appId = 10").use {
                    assertTrue(it.moveToFirst())
                    assertEquals("Existing", it.getString(0))
                }
                db.query("SELECT * FROM achievement_admission_work").use { assertFalse(it.moveToFirst()) }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v42ToV43_createsRecoveryTablesAndSeedsMatchingOwnedHighWaterHonestly() {
        val databaseName = "migration-v42-${System.nanoTime()}"
        val previous = migrationTestHelper.createDatabase(databaseName, 42)
        try {
            previous.execSQL(
                "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                    "lastPlaytime, isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(440, 'Owned Game', '', 570, 0, 500, 0, NULL, 1700000000000, 42, 'STEAM_OWNED', " +
                    "1700000000000, NULL, NULL, 0)",
            )
            previous.execSQL(
                "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                    "lastPlaytime, isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(441, 'Borrowed Game', '', 0, 0, 0, 0, NULL, 1700000000001, 0, 'FAMILY_SHARED', " +
                    "NULL, NULL, NULL, 30)",
            )
            previous.execSQL(
                "INSERT INTO player_profile " +
                    "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                    "gamificationConfigVersion, lastSyncAt, lastSyncError, playtimeBackfilled, " +
                    "personaName, avatarUrl, storeRegion, pendingImportRecompute, " +
                    "lastSuccessfulWishlistReadAt, pendingXpIntegrityCorrection) VALUES " +
                    "(0, '76561198000000000', 42, 1200, 7, 3, 19, 5, 1700000000000, NULL, 1, " +
                    "'Nero', 'https://cdn/full.jpg', 'UTC', 0, NULL, 0)",
            )
            previous.execSQL(
                "INSERT INTO sessions (id, appId, startAt, endAt, minutes, open, openAppId, " +
                    "recoveredSharedPlay, timingInformedSteamPlay) VALUES " +
                    "(7, 440, 1700000010000, 1700005410000, 90, 0, NULL, NULL, NULL)",
            )
            previous.execSQL(
                "INSERT INTO daily_progress (date, minutesPlayed, goalMinutesPlayed, questMet) " +
                    "VALUES ('2026-08-13', 90, 60, 1)",
            )
            previous.seedV42ToV43Survivors()
        } finally {
            previous.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName, 43, true, BacklogiumDatabase.MIGRATION_42_43,
            )
            try {
                // Legacy data survives the hop untouched.
                migrated.query(
                    "SELECT startAt, endAt, minutes, open FROM sessions WHERE id = 7",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1700000010000L, cursor.getLong(0))
                    assertEquals(1700005410000L, cursor.getLong(1))
                    assertEquals(90, cursor.getInt(2))
                    assertEquals(0, cursor.getInt(3))
                }
                migrated.query(
                    "SELECT minutesPlayed, goalMinutesPlayed, questMet " +
                        "FROM daily_progress WHERE date = '2026-08-13'",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(90, cursor.getInt(0))
                    assertEquals(60, cursor.getInt(1))
                    assertEquals(1, cursor.getInt(2))
                }
                migrated.query(
                    "SELECT backfillMinutes, manualSharedMinutes FROM games WHERE appId = 440",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(42, cursor.getInt(0))
                    assertEquals(0, cursor.getInt(1))
                }

                // MigrationTestHelper validates the complete schema against the exported v43
                // schema; explicit PRAGMA checks make every recovery table/key/index/FK visible.
                migrated.assertRecoverySchema()
                migrated.assertV42ToV43Survivors()
                migrated.query("SELECT totalXp, level, longestStreak FROM player_profile WHERE id = 0").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(1200, cursor.getInt(0))
                    assertEquals(7, cursor.getInt(1))
                    assertEquals(19, cursor.getInt(2))
                }

                // Only matching-account owned games with representable high-waters are seeded;
                // the shared game and negative legacy detector value never become baselines.
                migrated.query(
                    "SELECT account, appId, baselineEpoch, highWaterMinutes, lastObservationAt, " +
                        "lastObservationDate, lastObservationZone, clockState " +
                        "FROM game_recovery_state ORDER BY appId",
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("76561198000000000", cursor.getString(0))
                    assertEquals(440L, cursor.getLong(1))
                    assertEquals(1L, cursor.getLong(2))
                    // The diff baseline, not the raw current total: no lifetime minutes imported.
                    assertEquals(500L, cursor.getLong(3))
                    // lastSyncedAt is trustworthy when present...
                    assertEquals(1700000000000L, cursor.getLong(4))
                    // ...but the historical zone/date are unknown, never invented.
                    assertTrue(cursor.isNull(5))
                    assertTrue(cursor.isNull(6))
                    assertEquals("UNKNOWN", cursor.getString(7))
                    assertTrue(cursor.moveToNext())
                    assertEquals(443L, cursor.getLong(1))
                    assertEquals(11L, cursor.getLong(3))
                    assertTrue(cursor.isNull(4)) // lastSyncedAt=0 is not a trustworthy instant
                    assertFalse(cursor.moveToNext())
                }

                // Everything the attribution committer writes starts empty on an upgraded install.
                listOf(
                    "playtime_daily_snapshots",
                    "playtime_contributions",
                    "recovery_timed_placements",
                    "recovery_unknown_allocations",
                    "recovery_allocation_recipes",
                    "recovery_journal",
                    "recovery_local_evidence",
                ).forEach { table ->
                    migrated.query("SELECT COUNT(*) FROM `$table`").use { cursor ->
                        assertTrue(cursor.moveToFirst())
                        assertEquals("$table starts empty on upgrade", 0, cursor.getInt(0))
                    }
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun v42ToV43_blankIdentityAndSharedGamesSeedNoSnapshotBaseline() {
        val databaseName = "migration-v42-blank-${System.nanoTime()}"
        val previous = migrationTestHelper.createDatabase(databaseName, 42)
        try {
            // A pre-recovery install that never finished account setup has a blank identity.
            previous.execSQL(
                "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                    "lastPlaytime, isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                    "firstSeenAt, lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                    "(440, 'Owned Game', '', 570, 0, 500, 0, NULL, 1700000000000, 0, 'STEAM_OWNED', " +
                    "NULL, NULL, NULL, 0)",
            )
            previous.execSQL(
                "INSERT INTO player_profile " +
                    "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                    "gamificationConfigVersion, lastSyncAt, lastSyncError, playtimeBackfilled, " +
                    "personaName, avatarUrl, storeRegion, pendingImportRecompute, " +
                    "lastSuccessfulWishlistReadAt, pendingXpIntegrityCorrection) VALUES " +
                    "(0, '', 0, 0, 1, 0, 0, 0, 0, NULL, 0, " +
                    "NULL, NULL, NULL, 0, NULL, 0)",
            )
        } finally {
            previous.close()
        }

        try {
            val migrated = migrationTestHelper.runMigrationsAndValidate(
                databaseName, 43, true, BacklogiumDatabase.MIGRATION_42_43,
            )
            try {
                migrated.query("SELECT COUNT(*) FROM game_recovery_state").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    // A blank identity seeds nothing: the next successful owned read is a genuine
                    // first baseline, and a lifetime total is never imported as play.
                    assertEquals(0, cursor.getInt(0))
                }
            } finally {
                migrated.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    private fun assertTableInfo(database: SupportSQLiteDatabase, table: String, expected: List<ColumnInfo>) {
        val actual = mutableListOf<ColumnInfo>()
        database.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            val typeIndex = cursor.getColumnIndexOrThrow("type")
            val notNullIndex = cursor.getColumnIndexOrThrow("notnull")
            val pkIndex = cursor.getColumnIndexOrThrow("pk")
            while (cursor.moveToNext()) {
                actual += ColumnInfo(
                    cursor.getString(nameIndex),
                    cursor.getString(typeIndex),
                    cursor.getInt(notNullIndex) != 0,
                    cursor.getInt(pkIndex),
                )
            }
        }
        assertEquals(expected, actual)
    }

    private fun SupportSQLiteDatabase.assertV42ToV43Survivors() {
        query(
            "SELECT source, isGoal, targetMinutes, backfillMinutes, manualSharedMinutes, " +
                "firstSeenAt, lastPlayedAt, returnedToPlayAt FROM games WHERE appId = 440",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("STEAM_OWNED", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
            assertEquals(24000, cursor.getInt(2))
            assertEquals(42, cursor.getInt(3))
            assertEquals(0, cursor.getInt(4))
            assertEquals(1700000000000L, cursor.getLong(5))
            assertEquals(1700000050000L, cursor.getLong(6))
            assertEquals(1700000060000L, cursor.getLong(7))
            assertFalse(cursor.moveToNext())
        }
        query(
            "SELECT source, isGoal, targetMinutes, backfillMinutes, manualSharedMinutes, " +
                "firstSeenAt, lastPlayedAt, returnedToPlayAt FROM games WHERE appId = 441",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("FAMILY_SHARED", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
            assertEquals(180, cursor.getInt(2))
            assertEquals(0, cursor.getInt(3))
            assertEquals(30, cursor.getInt(4))
            assertEquals(1700000000001L, cursor.getLong(5))
            assertTrue(cursor.isNull(6))
            assertTrue(cursor.isNull(7))
            assertFalse(cursor.moveToNext())
        }
        query(
            "SELECT id, appId, startAt, endAt, minutes, open, openAppId, " +
                "recoveredSharedPlay, timingInformedSteamPlay FROM sessions ORDER BY id",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7L, cursor.getLong(0))
            assertEquals(440L, cursor.getLong(1))
            assertEquals(1700000010000L, cursor.getLong(2))
            assertEquals(1700005410000L, cursor.getLong(3))
            assertEquals(90, cursor.getInt(4))
            assertEquals(0, cursor.getInt(5))
            assertTrue(cursor.isNull(6))
            assertEquals("PARTIAL", cursor.getString(7))
            assertEquals("FULL", cursor.getString(8))
            assertTrue(cursor.moveToNext())
            assertEquals(8L, cursor.getLong(0))
            assertEquals(441L, cursor.getLong(1))
            assertEquals(1700000100000L, cursor.getLong(2))
            assertTrue(cursor.isNull(3))
            assertEquals(12, cursor.getInt(4))
            assertEquals(1, cursor.getInt(5))
            assertEquals(441L, cursor.getLong(6))
            assertEquals("NONE", cursor.getString(7))
            assertEquals("PARTIAL", cursor.getString(8))
            assertFalse(cursor.moveToNext())
        }
        query(
            "SELECT date, minutesPlayed, goalMinutesPlayed, questMet " +
                "FROM daily_progress ORDER BY date",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("2026-08-13", cursor.getString(0))
            assertEquals(90, cursor.getInt(1))
            assertEquals(60, cursor.getInt(2))
            assertEquals(1, cursor.getInt(3))
            assertTrue(cursor.moveToNext())
            assertEquals("2026-08-14", cursor.getString(0))
            assertEquals(0, cursor.getInt(1))
            assertEquals(0, cursor.getInt(2))
            assertEquals(0, cursor.getInt(3))
            assertFalse(cursor.moveToNext())
        }
        query(
            "SELECT steamId, currentStreak, gamificationConfigVersion, playtimeBackfilled, storeRegion, " +
                "pendingImportRecompute, lastSuccessfulWishlistReadAt, " +
                "pendingXpIntegrityCorrection FROM player_profile WHERE id = 0",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("76561198000000000", cursor.getString(0))
            assertEquals(3, cursor.getInt(1))
            assertEquals(9, cursor.getInt(2))
            assertEquals(1, cursor.getInt(3))
            assertEquals("US", cursor.getString(4))
            assertEquals(1, cursor.getInt(5))
            assertEquals(1700000090000L, cursor.getLong(6))
            assertEquals(1, cursor.getInt(7))
            assertFalse(cursor.moveToNext())
        }
        query(
            "SELECT apiName, unlocked, globalPercent, snapshotPercent, hidden, retired " +
                "FROM achievements WHERE appId = 440 AND apiName = 'ACH_HIDDEN_RETIRED'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ACH_HIDDEN_RETIRED", cursor.getString(0))
            assertEquals(0, cursor.getInt(1))
            assertEquals(7.5, cursor.getDouble(2), 0.0)
            assertEquals(8.5, cursor.getDouble(3), 0.0)
            assertEquals(1, cursor.getInt(4))
            assertEquals(1, cursor.getInt(5))
            assertFalse(cursor.moveToNext())
        }
        query("SELECT appId, hiddenAt, fromBulkAction FROM hidden_games").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(441L, cursor.getLong(0))
            assertEquals(1700000070000L, cursor.getLong(1))
            assertEquals(1, cursor.getInt(2))
            assertFalse(cursor.moveToNext())
        }
    }

    private fun SupportSQLiteDatabase.assertRecoverySchema() {
        val expectedColumns = mapOf(
            "game_recovery_state" to setOf(
                "account", "appId", "baselineEpoch", "highWaterMinutes", "lastObservationAt",
                "lastObservationDate", "lastObservationZone", "clockState", "updatedAt",
            ),
            "playtime_daily_snapshots" to setOf(
                "account", "appId", "date", "zone", "absoluteMinutes", "observedAt", "classification",
            ),
            "playtime_contributions" to setOf(
                "contributionId", "account", "appId", "baselineEpoch", "fromMinutes", "toMinutes",
                "windowStartAt", "windowEndAt", "authorizedMinutes", "revision", "provenance", "zone",
                "observedZone", "createdAt",
            ),
            "recovery_timed_placements" to setOf(
                "placementId", "contributionId", "account", "appId", "revision", "sessionId", "minutes",
                "creditedDate", "zone", "evidenceIdentity", "evidenceQuality", "hiddenAtCredit",
                "goalAtCredit", "superseded", "protected", "createdAt",
            ),
            "recovery_unknown_allocations" to setOf(
                "placementId", "contributionId", "account", "appId", "revision", "date", "minutes",
                "method", "zone", "windowStartAt", "windowEndAt", "pendingDate", "hiddenAtCredit",
                "goalAtCredit", "superseded", "protected", "createdAt",
            ),
            "recovery_allocation_recipes" to setOf(
                "contributionId", "account", "appId", "revision", "method", "quotient", "remainderCount",
                "dateStart", "dateEnd", "eligibleCount", "zone", "windowStartAt", "windowEndAt",
                "excludedDatesCsv", "pending", "materializedMinutes", "materializedThroughDate",
                "hiddenAtCredit", "goalAtCredit", "updatedAt",
            ),
            "recovery_journal" to setOf(
                "operationId", "contributionId", "account", "appId", "priorRevision", "currentRevision",
                "affectedDatesCsv", "replacedPlacementIdsCsv", "replacedRecipeJson", "derivedStatus",
                "payloadJson", "createdAt", "updatedAt",
            ),
            "recovery_local_evidence" to setOf(
                "account", "appId", "generation", "firstSampleAt", "lastSuccessAt", "observedUntil",
                "continuityLossFrom", "continuityLossRecoveredAt", "windowStart", "updatedAt",
            ),
        )
        expectedColumns.forEach { (table, columns) -> assertColumnNames(this, table, columns) }
        assertPrimaryKeyColumns(this, "game_recovery_state", listOf("account", "appId"))
        assertPrimaryKeyColumns(this, "playtime_daily_snapshots", listOf("account", "appId", "date"))
        assertPrimaryKeyColumns(this, "playtime_contributions", listOf("contributionId"))
        assertPrimaryKeyColumns(this, "recovery_timed_placements", listOf("placementId"))
        assertPrimaryKeyColumns(this, "recovery_unknown_allocations", listOf("placementId"))
        assertPrimaryKeyColumns(this, "recovery_allocation_recipes", listOf("contributionId"))
        assertPrimaryKeyColumns(this, "recovery_journal", listOf("operationId"))
        assertPrimaryKeyColumns(this, "recovery_local_evidence", listOf("account", "appId", "generation"))
        assertIndexNames(this, "playtime_contributions", setOf("index_playtime_contributions_account_appId"))
        assertIndexNames(
            this,
            "recovery_timed_placements",
            setOf(
                "index_recovery_timed_placements_contributionId",
                "index_recovery_timed_placements_account_appId",
                "index_recovery_timed_placements_sessionId",
            ),
        )
        assertIndexNames(
            this,
            "recovery_unknown_allocations",
            setOf(
                "index_recovery_unknown_allocations_contributionId",
                "index_recovery_unknown_allocations_account_appId",
                "index_recovery_unknown_allocations_account_date",
            ),
        )
        assertIndexNames(
            this,
            "recovery_journal",
            setOf("index_recovery_journal_contributionId", "index_recovery_journal_account_derivedStatus"),
        )
        listOf(
            "recovery_timed_placements",
            "recovery_unknown_allocations",
            "recovery_allocation_recipes",
            "recovery_journal",
        ).forEach { table -> assertRecoveryContributionForeignKey(this, table) }
    }

    private fun assertColumnNames(database: SupportSQLiteDatabase, table: String, expected: Set<String>) {
        val actual = mutableSetOf<String>()
        database.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) actual += cursor.getString(nameIndex)
        }
        assertEquals("$table columns", expected, actual)
    }

    private fun assertPrimaryKeyColumns(
        database: SupportSQLiteDatabase,
        table: String,
        expected: List<String>,
    ) {
        val actual = mutableListOf<Pair<Int, String>>()
        database.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            val primaryKeyIndex = cursor.getColumnIndexOrThrow("pk")
            while (cursor.moveToNext()) {
                val order = cursor.getInt(primaryKeyIndex)
                if (order > 0) actual += order to cursor.getString(nameIndex)
            }
        }
        assertEquals("$table primary key columns", expected, actual.sortedBy { it.first }.map { it.second })
    }

    private fun assertIndexNames(database: SupportSQLiteDatabase, table: String, expected: Set<String>) {
        val actual = mutableSetOf<String>()
        database.query("PRAGMA index_list(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) actual += cursor.getString(nameIndex)
        }
        assertTrue("$table is missing indices ${expected - actual}", actual.containsAll(expected))
    }

    private fun assertRecoveryContributionForeignKey(database: SupportSQLiteDatabase, table: String) {
        database.query("PRAGMA foreign_key_list(`$table`)").use { cursor ->
            val parentTableIndex = cursor.getColumnIndexOrThrow("table")
            val fromIndex = cursor.getColumnIndexOrThrow("from")
            val toIndex = cursor.getColumnIndexOrThrow("to")
            val onDeleteIndex = cursor.getColumnIndexOrThrow("on_delete")
            assertTrue("$table contribution foreign key", cursor.moveToFirst())
            assertEquals("playtime_contributions", cursor.getString(parentTableIndex))
            assertEquals("contributionId", cursor.getString(fromIndex))
            assertEquals("contributionId", cursor.getString(toIndex))
            assertEquals("CASCADE", cursor.getString(onDeleteIndex))
            assertFalse(cursor.moveToNext())
        }
    }

    private fun assertForeignKeyReferencesGames(database: SupportSQLiteDatabase, table: String) {
        database.query("PRAGMA foreign_key_list(`$table`)").use { cursor ->
            val tableIndex = cursor.getColumnIndexOrThrow("table")
            assertTrue(cursor.moveToFirst())
            assertEquals("games", cursor.getString(tableIndex))
        }
    }

    /** The original v1 schema has no exported JSON, so build its four baseline tables directly. */
    private fun openRawV1Database(databaseName: String): SupportSQLiteOpenHelper {
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `games` (" +
                        "`appId` INTEGER NOT NULL, `name` TEXT NOT NULL, `iconUrl` TEXT NOT NULL, " +
                        "`playtimeForever` INTEGER NOT NULL, `playtime2Weeks` INTEGER NOT NULL, " +
                        "`lastPlaytime` INTEGER NOT NULL, `isGoal` INTEGER NOT NULL, " +
                        "`targetMinutes` INTEGER, `lastSyncedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`))",
                )
                db.execSQL(
                    "CREATE TABLE `sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, `startAt` INTEGER NOT NULL, `endAt` INTEGER, " +
                        "`minutes` INTEGER NOT NULL, `open` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX `index_sessions_appId` ON `sessions` (`appId`)")
                db.execSQL(
                    "CREATE TABLE `daily_progress` (" +
                        "`date` TEXT NOT NULL, `minutesPlayed` INTEGER NOT NULL, " +
                        "`goalMinutesPlayed` INTEGER NOT NULL, `questMet` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`date`))",
                )
                db.execSQL(
                    "CREATE TABLE `player_profile` (" +
                        "`id` INTEGER NOT NULL, `steamId` TEXT NOT NULL, `steamLevel` INTEGER NOT NULL, " +
                        "`totalXp` INTEGER NOT NULL, `level` INTEGER NOT NULL, " +
                        "`currentStreak` INTEGER NOT NULL, `longestStreak` INTEGER NOT NULL, " +
                        "`lastSyncAt` INTEGER NOT NULL, `lastSyncError` TEXT, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
                db.execSQL(
                    "INSERT INTO room_master_table (id, identity_hash) VALUES(42, 'raw-v1-fixture')",
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration(context, databaseName, callback),
        )
    }

    private fun SupportSQLiteDatabase.seedRawV1Data() {
        execSQL(
            "INSERT INTO games " +
                "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                "isGoal, targetMinutes, lastSyncedAt) VALUES " +
                "(440, 'Team Fortress 2', 'icon-440', 570, 67, 500, 1, 24000, 1700000000000), " +
                "(441, 'Borrowed Game', 'icon-441', 0, 0, 0, 0, NULL, 1700000000001)",
        )
        execSQL(
            "INSERT INTO sessions (id, appId, startAt, endAt, minutes, open) VALUES " +
                "(7, 440, 1700000010000, 1700005410000, 90, 0)",
        )
        execSQL(
            "INSERT INTO daily_progress (date, minutesPlayed, goalMinutesPlayed, questMet) " +
                "VALUES ('2026-08-13', 90, 60, 1)",
        )
        execSQL(
            "INSERT INTO player_profile " +
                "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                "lastSyncAt, lastSyncError) VALUES " +
                "(0, '76561198000000000', 42, 1200, 7, 3, 19, 1700000000000, NULL)",
        )
    }

    private fun openRawV13Database(databaseName: String): SupportSQLiteOpenHelper {
        val callback = object : SupportSQLiteOpenHelper.Callback(13) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `games` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`iconUrl` TEXT NOT NULL, " +
                        "`playtimeForever` INTEGER NOT NULL, " +
                        "`playtime2Weeks` INTEGER NOT NULL, " +
                        "`lastPlaytime` INTEGER NOT NULL, " +
                        "`isGoal` INTEGER NOT NULL, " +
                        "`targetMinutes` INTEGER, " +
                        "`lastSyncedAt` INTEGER NOT NULL, " +
                        "`backfillMinutes` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`))",
                )
                db.execSQL(
                    "CREATE TABLE `sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`startAt` INTEGER NOT NULL, " +
                        "`endAt` INTEGER, " +
                        "`minutes` INTEGER NOT NULL, " +
                        "`open` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE TABLE `daily_progress` (" +
                        "`date` TEXT NOT NULL, " +
                        "`minutesPlayed` INTEGER NOT NULL, " +
                        "`goalMinutesPlayed` INTEGER NOT NULL, " +
                        "`questMet` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`date`))",
                )
                db.execSQL(
                    "CREATE TABLE `player_profile` (" +
                        "`id` INTEGER NOT NULL, " +
                        "`steamId` TEXT NOT NULL, " +
                        "`steamLevel` INTEGER NOT NULL, " +
                        "`totalXp` INTEGER NOT NULL, " +
                        "`level` INTEGER NOT NULL, " +
                        "`currentStreak` INTEGER NOT NULL, " +
                        "`longestStreak` INTEGER NOT NULL, " +
                        "`lastSyncAt` INTEGER NOT NULL, " +
                        "`lastSyncError` TEXT, " +
                        "`playtimeBackfilled` INTEGER NOT NULL, " +
                        "`personaName` TEXT, " +
                        "`avatarUrl` TEXT, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE `hltb_data` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`hltbId` INTEGER, " +
                        "`mainStoryMinutes` INTEGER, " +
                        "`mainExtraMinutes` INTEGER, " +
                        "`completionistMinutes` INTEGER, " +
                        "`allStylesMinutes` INTEGER, " +
                        "`fetchedAt` INTEGER NOT NULL, " +
                        "`matchStatus` TEXT NOT NULL, " +
                        "`candidatesJson` TEXT, " +
                        "PRIMARY KEY(`appId`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE TABLE `achievements` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`apiName` TEXT NOT NULL, " +
                        "`displayName` TEXT, " +
                        "`iconUrl` TEXT, " +
                        "`unlocked` INTEGER NOT NULL, " +
                        "`unlockedAt` INTEGER, " +
                        "`globalPercent` REAL, " +
                        "`snapshotPercent` REAL, " +
                        "`description` TEXT, " +
                        "`hidden` INTEGER NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`, `apiName`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE TABLE `sync_runs` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`durationMs` INTEGER NOT NULL, " +
                        "`trigger` TEXT NOT NULL, " +
                        "`requestCount` INTEGER NOT NULL, " +
                        "`requestMillis` INTEGER NOT NULL, " +
                        "`gamesExamined` INTEGER NOT NULL, " +
                        "`gamesUpdated` INTEGER NOT NULL, " +
                        "`outcome` TEXT NOT NULL, " +
                        "`errorMessage` TEXT)",
                )
                db.execSQL("CREATE INDEX `index_sync_runs_startedAt` ON `sync_runs` (`startedAt`)")
                db.execSQL(
                    "CREATE TABLE `request_breakdowns` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`runId` INTEGER NOT NULL, " +
                        "`endpoint` TEXT NOT NULL, " +
                        "`status` INTEGER, " +
                        "`requestCount` INTEGER NOT NULL, " +
                        "`durationMs` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`runId`) REFERENCES `sync_runs`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX `index_request_breakdowns_runId` ON `request_breakdowns` (`runId`)")
                db.execSQL(
                    "CREATE TABLE `presence_decisions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`at` INTEGER NOT NULL, " +
                        "`trigger` TEXT NOT NULL, " +
                        "`outcome` TEXT NOT NULL, " +
                        "`appId` INTEGER, " +
                        "`retainedPriorState` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX `index_presence_decisions_at` ON `presence_decisions` (`at`)")
                db.execSQL(
                    "CREATE TABLE `collections` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`mode` TEXT NOT NULL, " +
                        "`sort` TEXT NOT NULL, " +
                        "`targetDate` TEXT, " +
                        "`accent` TEXT, " +
                        "`timeBasis` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`description` TEXT, " +
                        "`displayOrder` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE `collection_members` (" +
                        "`collectionId` INTEGER NOT NULL, " +
                        "`appId` INTEGER NOT NULL, " +
                        "`orderIndex` INTEGER NOT NULL, " +
                        "`done` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`collectionId`, `appId`), " +
                        "FOREIGN KEY(`collectionId`) REFERENCES `collections`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL(
                    "CREATE INDEX `index_collection_members_collectionId` " +
                        "ON `collection_members` (`collectionId`)",
                )
                db.execSQL(
                    "CREATE TABLE `game_genre_cache` (" +
                        "`appId` INTEGER NOT NULL, " +
                        "`genresJson` TEXT NOT NULL, " +
                        "`checkedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`appId`), " +
                        "FOREIGN KEY(`appId`) REFERENCES `games`(`appId`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX `index_sessions_appId` ON `sessions` (`appId`)")
                db.execSQL(
                    "CREATE INDEX `index_sessions_appId_startAt_endAt` " +
                        "ON `sessions` (`appId`, `startAt`, `endAt`)",
                )
                db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
                db.execSQL(
                    "INSERT INTO room_master_table (id, identity_hash) VALUES(42, 'raw-v13-fixture')",
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration(context, databaseName, callback),
        )
    }

    /** Add v42-era user state which the final additive recovery migration must leave alone. */
    private fun SupportSQLiteDatabase.seedV42ToV43Survivors() {
        execSQL(
            "UPDATE games SET isGoal = 1, targetMinutes = 24000, backfillMinutes = 42, " +
                "source = 'STEAM_OWNED', " +
                "firstSeenAt = 1700000000000, lastPlayedAt = 1700000050000, " +
                "returnedToPlayAt = 1700000060000, manualSharedMinutes = 0 WHERE appId = 440",
        )
        execSQL(
            "UPDATE games SET isGoal = 1, targetMinutes = 180, source = 'FAMILY_SHARED', " +
                "firstSeenAt = 1700000000001, lastPlayedAt = NULL, returnedToPlayAt = NULL, " +
                "manualSharedMinutes = 30 WHERE appId = 441",
        )
        execSQL(
            "INSERT INTO games (appId, name, iconUrl, playtimeForever, playtime2Weeks, " +
                "lastPlaytime, isGoal, targetMinutes, lastSyncedAt, backfillMinutes, source, " +
                "firstSeenAt, lastPlayedAt, returnedToPlayAt, manualSharedMinutes) VALUES " +
                "(442, 'Negative Baseline', '', 0, 0, -1, 0, NULL, 1700000000002, 0, " +
                "'STEAM_OWNED', NULL, NULL, NULL, 0), " +
                "(443, 'Zero Sync Instant', '', 11, 0, 11, 0, NULL, 0, 0, 'STEAM_OWNED', " +
                "NULL, NULL, NULL, 0)",
        )
        execSQL(
            "UPDATE sessions SET recoveredSharedPlay = 'PARTIAL', " +
                "timingInformedSteamPlay = 'FULL' WHERE id = 7",
        )
        execSQL(
            "INSERT INTO sessions (id, appId, startAt, endAt, minutes, open, openAppId, " +
                "recoveredSharedPlay, timingInformedSteamPlay) VALUES " +
                "(8, 441, 1700000100000, NULL, 12, 1, 441, 'NONE', 'PARTIAL')",
        )
        execSQL(
            "INSERT INTO daily_progress (date, minutesPlayed, goalMinutesPlayed, questMet) " +
                "VALUES ('2026-08-14', 0, 0, 0)",
        )
        execSQL(
            "INSERT INTO hidden_games (appId, hiddenAt, fromBulkAction) " +
                "VALUES (441, 1700000070000, 1)",
        )
        execSQL(
            "INSERT INTO achievements " +
                "(appId, apiName, displayName, iconUrl, unlocked, unlockedAt, globalPercent, " +
                "snapshotPercent, description, hidden, retired, fetchedAt) VALUES " +
                "(440, 'ACH_HIDDEN_RETIRED', 'Old hidden achievement', 'achievement-hidden', " +
                "0, NULL, 7.5, 8.5, 'Legacy hidden text', 1, 1, 1700000080000)",
        )
        execSQL(
            "UPDATE player_profile SET playtimeBackfilled = 1, gamificationConfigVersion = 9, " +
                "storeRegion = 'US', " +
                "pendingImportRecompute = 1, lastSuccessfulWishlistReadAt = 1700000090000, " +
                "pendingXpIntegrityCorrection = 1 WHERE id = 0",
        )
    }

    private fun SupportSQLiteDatabase.seedRepresentativeData() {
        execSQL(
            "INSERT INTO games " +
                "(appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                "isGoal, targetMinutes, lastSyncedAt, backfillMinutes) VALUES " +
                "(440, 'Team Fortress 2', 'icon-440', 12345, 67, 12340, 1, 24000, " +
                "1700000000000, 42), " +
                "(441, 'Sentinel Game', 'icon-441', 10, 0, 10, 0, NULL, 1700000000001, 0)",
        )
        execSQL(
            "INSERT INTO sessions (id, appId, startAt, endAt, minutes, open) VALUES " +
                "(7, 440, 1700000010000, 1700005410000, 90, 0)",
        )
        execSQL(
            "INSERT INTO daily_progress " +
                "(date, minutesPlayed, goalMinutesPlayed, questMet) VALUES " +
                "('2026-08-13', 90, 60, 1)",
        )
        execSQL(
            "INSERT INTO sync_runs " +
                "(id, startedAt, durationMs, trigger, requestCount, requestMillis, " +
                "gamesExamined, gamesUpdated, outcome, errorMessage) VALUES " +
                "(23, 1700000060000, 4567, 'SCHEDULED', 9, 3210, 440, 2, " +
                "'SUCCESS', 'legacy warning')",
        )
        execSQL(
            "INSERT INTO request_breakdowns " +
                "(id, runId, endpoint, status, requestCount, durationMs) VALUES " +
                "(31, 23, 'player-summaries', 200, 4, 1234)",
        )
        execSQL(
            "INSERT INTO achievements " +
                "(appId, apiName, displayName, iconUrl, unlocked, unlockedAt, globalPercent, " +
                "snapshotPercent, description, hidden, fetchedAt) VALUES " +
                "(440, 'ACH_WIN', 'Win one match', 'achievement-440', 1, 1700000020000, " +
                "12.5, 13.75, 'Win a match', 0, 1700000030000)",
        )
        execSQL(
            "INSERT INTO achievements " +
                "(appId, apiName, displayName, iconUrl, unlocked, unlockedAt, globalPercent, " +
                "snapshotPercent, description, hidden, fetchedAt) VALUES " +
                "(441, '__no_achievements__', NULL, NULL, 0, NULL, NULL, NULL, NULL, 0, " +
                "1700000040000)",
        )
        execSQL(
            "INSERT INTO player_profile " +
                "(id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                "lastSyncAt, lastSyncError, playtimeBackfilled, personaName, avatarUrl) VALUES " +
                "(0, '76561198000000000', 42, 9876, 8, 3, 12, 1700000050000, " +
                "'transient', 1, 'Player One', 'avatar-url')",
        )
    }

    private fun SupportSQLiteDatabase.assertRepresentativeData() {
        assertRecoverySchema()
        assertV42ToV43Survivors()

        query(
            "SELECT appId, name, iconUrl, playtimeForever, playtime2Weeks, lastPlaytime, " +
                "isGoal, targetMinutes, lastSyncedAt, backfillMinutes FROM games WHERE appId = 440",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(440L, cursor.getLong(0))
            assertEquals("Team Fortress 2", cursor.getString(1))
            assertEquals("icon-440", cursor.getString(2))
            assertEquals(12345, cursor.getInt(3))
            assertEquals(67, cursor.getInt(4))
            assertEquals(12340, cursor.getInt(5))
            assertEquals(1, cursor.getInt(6))
            assertEquals(24000, cursor.getInt(7))
            assertEquals(1700000000000L, cursor.getLong(8))
            assertEquals(42, cursor.getInt(9))
            assertFalse(cursor.moveToNext())
        }

        query(
            "SELECT id, appId, startAt, endAt, minutes, open FROM sessions WHERE id = 7",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7L, cursor.getLong(0))
            assertEquals(440L, cursor.getLong(1))
            assertEquals(1700000010000L, cursor.getLong(2))
            assertEquals(1700005410000L, cursor.getLong(3))
            assertEquals(90, cursor.getInt(4))
            assertEquals(0, cursor.getInt(5))
        }

        query(
            "SELECT date, minutesPlayed, goalMinutesPlayed, questMet " +
                "FROM daily_progress WHERE date = '2026-08-13'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("2026-08-13", cursor.getString(0))
            assertEquals(90, cursor.getInt(1))
            assertEquals(60, cursor.getInt(2))
            assertEquals(1, cursor.getInt(3))
        }

        query(
            "SELECT id, startedAt, durationMs, trigger, requestCount, requestMillis, " +
                "gamesExamined, gamesUpdated, outcome, errorMessage, hotCount, warmCount, " +
                "coldCount, neverCount FROM sync_runs WHERE id = 23",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(23L, cursor.getLong(0))
            assertEquals(1700000060000L, cursor.getLong(1))
            assertEquals(4567L, cursor.getLong(2))
            assertEquals("SCHEDULED", cursor.getString(3))
            assertEquals(9, cursor.getInt(4))
            assertEquals(3210L, cursor.getLong(5))
            assertEquals(440, cursor.getInt(6))
            assertEquals(2, cursor.getInt(7))
            assertEquals("SUCCESS", cursor.getString(8))
            assertEquals("legacy warning", cursor.getString(9))
            assertEquals(0, cursor.getInt(10))
            assertEquals(0, cursor.getInt(11))
            assertEquals(0, cursor.getInt(12))
            assertEquals(0, cursor.getInt(13))
            assertFalse(cursor.moveToNext())
        }

        query("PRAGMA table_info(`sync_runs`)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            val defaultIndex = cursor.getColumnIndexOrThrow("dflt_value")
            val tierDefaults = mutableMapOf<String, String?>()
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIndex)
                if (name in setOf("hotCount", "warmCount", "coldCount", "neverCount")) {
                    tierDefaults[name] = cursor.getString(defaultIndex)
                }
            }
            assertEquals(
                mapOf(
                    "hotCount" to "0",
                    "warmCount" to "0",
                    "coldCount" to "0",
                    "neverCount" to "0",
                ),
                tierDefaults,
            )
        }

        query(
            "SELECT id, runId, endpoint, status, requestCount, durationMs " +
                "FROM request_breakdowns WHERE id = 31",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(31L, cursor.getLong(0))
            assertEquals(23L, cursor.getLong(1))
            assertEquals("player-summaries", cursor.getString(2))
            assertEquals(200, cursor.getInt(3))
            assertEquals(4, cursor.getInt(4))
            assertEquals(1234L, cursor.getLong(5))
            assertFalse(cursor.moveToNext())
        }

        query(
            "SELECT COUNT(*) FROM request_breakdowns b " +
                "INNER JOIN sync_runs r ON r.id = b.runId " +
                "WHERE b.id = 31 AND r.id = 23",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }

        query("PRAGMA foreign_key_list(`request_breakdowns`)").use { cursor ->
            val tableIndex = cursor.getColumnIndexOrThrow("table")
            val fromIndex = cursor.getColumnIndexOrThrow("from")
            val toIndex = cursor.getColumnIndexOrThrow("to")
            assertTrue(cursor.moveToFirst())
            assertEquals("sync_runs", cursor.getString(tableIndex))
            assertEquals("runId", cursor.getString(fromIndex))
            assertEquals("id", cursor.getString(toIndex))
        }

        query(
            "SELECT appId, apiName, displayName, iconUrl, unlocked, unlockedAt, globalPercent, " +
                "snapshotPercent, description, hidden, fetchedAt FROM achievements " +
                "WHERE appId = 440 AND apiName = 'ACH_WIN'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(440L, cursor.getLong(0))
            assertEquals("ACH_WIN", cursor.getString(1))
            assertEquals("Win one match", cursor.getString(2))
            assertEquals("achievement-440", cursor.getString(3))
            assertEquals(1, cursor.getInt(4))
            assertEquals(1700000020000L, cursor.getLong(5))
            assertEquals(12.5, cursor.getDouble(6), 0.0)
            assertEquals(13.75, cursor.getDouble(7), 0.0)
            assertEquals("Win a match", cursor.getString(8))
            assertEquals(0, cursor.getInt(9))
            assertEquals(1700000030000L, cursor.getLong(10))
        }

        query(
            "SELECT id, steamId, steamLevel, totalXp, level, currentStreak, longestStreak, " +
                "lastSyncAt, lastSyncError, playtimeBackfilled, personaName, avatarUrl " +
                "FROM player_profile WHERE id = 0",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
            assertEquals("76561198000000000", cursor.getString(1))
            assertEquals(42, cursor.getInt(2))
            assertEquals(9876, cursor.getInt(3))
            assertEquals(8, cursor.getInt(4))
            assertEquals(3, cursor.getInt(5))
            assertEquals(12, cursor.getInt(6))
            assertEquals(1700000050000L, cursor.getLong(7))
            assertEquals("transient", cursor.getString(8))
            assertEquals(1, cursor.getInt(9))
            assertEquals("Player One", cursor.getString(10))
            assertEquals("avatar-url", cursor.getString(11))
        }

        query(
            "SELECT appId, playerStateFetchedAt, schemaFetchedAt, hasAchievements, checkedAt " +
                "FROM game_achievement_sync WHERE appId = 441",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(441L, cursor.getLong(0))
            assertEquals(1700000040000L, cursor.getLong(1))
            assertTrue(cursor.isNull(2))
            assertEquals(0, cursor.getInt(3))
            assertEquals(1700000040000L, cursor.getLong(4))
        }

        query(
            "SELECT COUNT(*) FROM achievements WHERE apiName = '__no_achievements__'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }

        // v42→v43 seeded recovery state from the matching-account owned diff baseline, honestly:
        // zone/date stay unknown and the high-water is `lastPlaytime`, so no lifetime total is
        // imported and the next reading only ever recovers post-baseline minutes.
        query(
            "SELECT account, appId, highWaterMinutes, lastObservationAt, " +
                "lastObservationDate, lastObservationZone, clockState " +
                "FROM game_recovery_state ORDER BY appId",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("76561198000000000", cursor.getString(0))
            assertEquals(440L, cursor.getLong(1))
            assertEquals(12340, cursor.getInt(2))
            assertFalse(
                "A pre-recovery install never captured a local date for its baseline",
                cursor.isNull(3),
            )
            assertTrue(cursor.isNull(4))
            assertTrue(cursor.isNull(5))
            assertEquals("UNKNOWN", cursor.getString(6))
            assertTrue(cursor.moveToNext())
            assertEquals(443L, cursor.getLong(1))
            assertEquals(11, cursor.getInt(2))
            assertTrue(cursor.isNull(3))
            assertFalse(cursor.moveToNext())
        }

        listOf(
            "playtime_daily_snapshots",
            "playtime_contributions",
            "recovery_timed_placements",
            "recovery_unknown_allocations",
            "recovery_allocation_recipes",
            "recovery_journal",
            "recovery_local_evidence",
        ).forEach { table ->
            query("SELECT COUNT(*) FROM `$table`").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("$table starts empty on upgrade", 0, cursor.getInt(0))
            }
        }
    }
}
