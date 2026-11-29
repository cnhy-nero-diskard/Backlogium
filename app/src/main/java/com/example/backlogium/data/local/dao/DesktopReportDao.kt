package com.example.backlogium.data.local.dao

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "desktop_report")
data class InstalledReportRow(
    @PrimaryKey val id: Int = 1,
    val pairingId: String,
    val confirmedAt: Long,
)

@Entity(tableName = "desktop_installed_games")
data class InstalledGameRow(@PrimaryKey val appId: Long, val sizeBytes: Long)

@Dao
interface DesktopReportDao {
    @Query("SELECT * FROM desktop_report WHERE id = 1")
    suspend fun report(): InstalledReportRow?

    @Query("SELECT * FROM desktop_installed_games")
    suspend fun games(): List<InstalledGameRow>

    @Insert
    suspend fun storeReport(report: InstalledReportRow)

    @Insert
    suspend fun storeGames(games: List<InstalledGameRow>)

    @Query("DELETE FROM desktop_report")
    suspend fun clearReport()

    @Query("DELETE FROM desktop_installed_games")
    suspend fun clearGames()
}
