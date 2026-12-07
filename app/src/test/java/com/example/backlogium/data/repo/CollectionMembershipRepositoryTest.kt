package com.example.backlogium.data.repo

import androidx.room.Room
import com.example.backlogium.data.backup.RoomDatabaseTransactionScope
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.entity.Achievement
import com.example.backlogium.data.local.entity.Collection
import com.example.backlogium.data.local.entity.Game
import com.example.backlogium.data.local.entity.HiddenGame
import com.example.backlogium.data.local.entity.HltbData
import com.example.backlogium.data.local.entity.HltbMatchStatus
import com.example.backlogium.data.local.entity.PlayerProfile
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionSort
import com.example.backlogium.domain.MoveNextResult
import com.example.backlogium.domain.TimeProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class CollectionMembershipRepositoryTest {
    private lateinit var db: BacklogiumDatabase
    private lateinit var shortcuts: CollectionMembershipRepository
    private lateinit var editor: CollectionRepository
    private val identity = object : AccountDataWriteGuard {
        override suspend fun capture() = "fixture"
        override suspend fun check(steamId: String) { check(steamId == "fixture") }
    }
    private val time = object : TimeProvider {
        override fun nowMillis() = 1L
        override fun zone() = ZoneId.of("UTC")
        override fun today() = LocalDate.of(2026, 10, 3)
    }
    private var id = 0L

    @Before fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BacklogiumDatabase::class.java)
            .allowMainThreadQueries().build()
        db.playerProfileDao().upsert(PlayerProfile(steamId = "fixture"))
        (1L..3L).forEach { db.gameDao().upsert(Game(it, "Game $it", "", 0, 0, 0)) }
        id = db.collectionDao().insert(Collection(name = "Queue", mode = CollectionMode.ORDERED_QUEUE,
            sort = CollectionSort.MANUAL_SEQUENCE, createdAt = 1))
        shortcuts = CollectionMembershipRepository(db, identity, RoomDatabaseTransactionScope(db, time))
        editor = CollectionRepository(db.collectionDao(), fakeHiddenGamesRepository(hidden = setOf(2)),
            time, RoomDatabaseTransactionScope(db))
    }
    @After fun close() { db.close() }

    @Test fun duplicateAddPreservesQueueDoneAndPickerMembership() = runBlocking {
        assertTrue(shortcuts.add(id, 1, "fixture"))
        shortcuts.add(id, 2, "fixture")
        db.collectionDao().setMemberDone(id, 1, true)
        val before = db.collectionDao().getMembers(id)
        assertFalse(shortcuts.add(id, 1, "fixture"))
        assertEquals(before, db.collectionDao().getMembers(id))
        assertTrue(shortcuts.picker(1).first().targets.single().alreadyMember)
    }

    @Test fun removalCompactsOnlyChosenCollectionAndRetainsHiddenDoneRows() = runBlocking {
        val other = db.collectionDao().insert(Collection(name = "Other", mode = CollectionMode.BASIC,
            sort = CollectionSort.NAME, createdAt = 1))
        (1L..3L).forEach { shortcuts.add(id, it, "fixture") }
        shortcuts.add(other, 1, "fixture")
        db.collectionDao().setMemberDone(id, 2, true)
        assertTrue(shortcuts.remove(id, 1, "fixture"))
        val survivors = db.collectionDao().getMembers(id)
        assertEquals(listOf(2L, 3L), survivors.map { it.appId })
        assertEquals(listOf(0, 1), survivors.map { it.orderIndex })
        assertTrue(survivors.first().done)
        assertEquals(listOf(1L), db.collectionDao().getMembers(other).map { it.appId })
    }

    @Test fun missingTargetsAndStaleAccountFailWithoutOrphans() = runBlocking {
        db.collectionDao().delete(id)
        assertTrue(runCatching { shortcuts.add(id, 1, "fixture") }.isFailure)
        assertTrue(runCatching { shortcuts.add(999, 999, "fixture") }.isFailure)
        assertTrue(runCatching { shortcuts.add(999, 1, "other") }.isFailure)
        assertTrue(db.collectionDao().getAllMembers().isEmpty())
    }

    @Test fun staleEditorRejectsShortcutChangeBeforeAnyFieldsAreSaved() = runBlocking {
        shortcuts.add(id, 1, "fixture")
        val draft = editor.editorSnapshot(id)!!.copy(name = "Changed name", description = "Changed details")
        shortcuts.add(id, 3, "fixture")
        assertTrue(runCatching { editor.save(draft) }.exceptionOrNull() is com.example.backlogium.domain.CollectionEditConflict)
        assertEquals("Queue", db.collectionDao().getById(id)!!.name)
        assertNull(db.collectionDao().getById(id)!!.description)
        assertEquals(listOf(1L, 3L), db.collectionDao().getMembers(id).map { it.appId })
        editor.save(editor.editorSnapshot(id)!!.copy(name = "Refreshed"))
        assertEquals("Refreshed", db.collectionDao().getById(id)!!.name)
    }

    @Test fun rouletteOnlyUsesVisibleAvailableMembersAndManualQueueMarks() = runBlocking {
        val dao = db.collectionDao()
        assertFalse(checkNotNull(shortcuts.roulettePool(id)).canSpin)
        (1L..5L).forEach { dao.addMember(id, it) }
        db.gameDao().upsert(Game(4, "Private title", "", 0, 0, 0))
        db.hiddenGameDao().upsertAll(listOf(HiddenGame(4, 1)))
        dao.setMemberDone(id, 2, true)
        val game = checkNotNull(db.gameDao().getById(3))
        db.gameDao().upsert(game.copy(playtimeForever = 3000, playtime2Weeks = 240, lastPlayedAt = 1))
        db.achievementDao().upsertAll(listOf(Achievement(3, "COMPLETE", unlocked = true, fetchedAt = 1)))
        db.hltbDataDao().upsert(HltbData(3, completionistMinutes = 120, fetchedAt = 1,
            matchStatus = HltbMatchStatus.RESOLVED))

        val pool = checkNotNull(shortcuts.observeRoulettePool(id).first())
        assertEquals(listOf(1L, 3L), pool.eligible.map { it.appId })
        assertEquals(2, pool.unavailableCount)
        assertEquals(1, pool.doneCount)
        assertEquals(3L, pool.spin(null) { 1 }?.game?.appId)
        dao.delete(id)
        assertNull(shortcuts.roulettePool(id))
    }

    @Test fun moveNextUsesCurrentOrderAndKeepsDoneSlots() = runBlocking {
        val dao = db.collectionDao()
        (1L..5L).forEach {
            db.gameDao().upsert(Game(it, "Game $it", "", 0, 0, 0))
            shortcuts.add(id, it, "fixture")
        }
        val pick = checkNotNull(shortcuts.roulettePool(id)?.spin(null) { 4 })
        dao.setMemberDone(id, 2, true)
        dao.setMemberDone(id, 4, true)
        dao.reorderMembers(id, listOf(3L, 2L, 1L, 4L, 5L))
        db.gameDao().upsert(Game(6, "New member", "", 0, 0, 0))
        shortcuts.add(id, 6, "fixture")

        assertEquals(MoveNextResult.MOVED, shortcuts.moveNext(id, pick.game.appId, "fixture"))
        val members = dao.getMembers(id)
        assertEquals(listOf(5L, 2L, 3L, 4L, 1L, 6L), members.map { it.appId })
        assertEquals(listOf(1, 3), members.filter { it.done }.map { it.orderIndex })
        assertEquals(MoveNextResult.ALREADY_NEXT, shortcuts.moveNext(id, pick.game.appId, "fixture"))
        assertEquals(members, dao.getMembers(id))
    }

    @Test fun moveNextKeepsHiddenAndUnavailableSlotsInPlace() = runBlocking {
        val dao = db.collectionDao()
        listOf(4L, 6L, 7L).forEach { db.gameDao().upsert(Game(it, "Game $it", "", 0, 0, 0)) }
        (1L..7L).forEach { dao.addMember(id, it) }
        db.hiddenGameDao().upsertAll(listOf(HiddenGame(1, 1), HiddenGame(3, 1)))
        dao.setMemberDone(id, 6, true)
        val before = dao.getMembers(id)

        assertEquals(MoveNextResult.ALREADY_NEXT, shortcuts.moveNext(id, 2, "fixture"))
        assertEquals(before, dao.getMembers(id))

        assertEquals(MoveNextResult.MOVED, shortcuts.moveNext(id, 7, "fixture"))
        assertEquals(listOf(1L, 7L, 3L, 2L, 5L, 6L, 4L), dao.getMembers(id).map { it.appId })
    }

    @Test fun changedOrFailedMoveLeavesTheQueueUntouched() = runBlocking {
        val dao = db.collectionDao()
        (1L..3L).forEach { shortcuts.add(id, it, "fixture") }
        dao.setMemberDone(id, 2, true)
        val before = dao.getMembers(id)

        assertEquals(MoveNextResult.INELIGIBLE, shortcuts.moveNext(id, 2, "fixture"))
        assertTrue(runCatching { shortcuts.moveNext(id, 3, "other account") }.isFailure)
        db.openHelper.writableDatabase.execSQL("""
            CREATE TRIGGER fail_roulette_reorder BEFORE UPDATE OF orderIndex ON collection_members
            WHEN OLD.appId = 1 BEGIN SELECT RAISE(ABORT, 'test reorder failure'); END
        """.trimIndent())
        assertTrue(runCatching { shortcuts.moveNext(id, 3, "fixture") }.isFailure)
        assertEquals(before, dao.getMembers(id))
    }
}
