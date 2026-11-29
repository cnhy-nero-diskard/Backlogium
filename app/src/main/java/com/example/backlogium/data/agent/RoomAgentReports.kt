package com.example.backlogium.data.agent

import androidx.room.withTransaction
import com.example.backlogium.data.local.BacklogiumDatabase
import com.example.backlogium.data.local.dao.DesktopReportDao
import com.example.backlogium.data.local.dao.InstalledGameRow
import com.example.backlogium.data.local.dao.InstalledReportRow
import javax.inject.Inject

internal class RoomAgentReports @Inject constructor(private val db: BacklogiumDatabase) : AgentReports {
    private val dao: DesktopReportDao get() = db.desktopReportDao()

    override suspend fun read(): InstalledReport? = db.withTransaction {
        val metadata = dao.report() ?: return@withTransaction null
        InstalledReport(metadata.pairingId, metadata.confirmedAt, dao.games().associate { it.appId to it.sizeBytes })
    }

    override suspend fun replace(report: InstalledReport?) = db.withTransaction {
        dao.clearGames()
        dao.clearReport()
        if (report != null) {
            dao.storeReport(InstalledReportRow(pairingId = report.pairingId, confirmedAt = report.confirmedAt))
            dao.storeGames(report.games.map { (appId, size) -> InstalledGameRow(appId, size) })
        }
    }
}
