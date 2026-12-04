package com.example.backlogium.data.agent

import com.example.backlogium.data.local.dao.GameDao
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.data.repo.HiddenGamesRepository
import com.example.backlogium.data.repo.SteamWishlistDataSource
import com.example.backlogium.data.repo.WishlistItemDetails
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest

internal data class DesktopInstallation(
    val appId: Long,
    val sizeBytes: Long,
    val name: String? = null,
    val iconUrl: String = "",
)

internal data class DesktopInstallationList(
    val report: InstalledReport? = null,
    val installations: List<DesktopInstallation> = emptyList(),
    val findingDetails: Boolean = false,
)

internal class DesktopInstallationCatalog @Inject constructor(
    private val games: GameDao,
    private val hidden: HiddenGamesRepository,
    private val store: SteamWishlistDataSource,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(reports: Flow<InstalledReport?>): Flow<DesktopInstallationList> = flow {
        val publicDetails = mutableMapOf<Long, WishlistItemDetails>()
        emitAll(combine(reports, games.observeLibrary(), hidden.hiddenAppIds) { report, library, hiddenIds ->
            val libraryById = library.associateBy { it.appId }
            val installations = report?.games.orEmpty().mapNotNull { (appId, sizeBytes) ->
                if (appId in hiddenIds) return@mapNotNull null
                val local = libraryById[appId]
                DesktopInstallation(
                    appId = appId,
                    sizeBytes = sizeBytes,
                    name = local?.name?.takeIf { it.isNotBlank() },
                    iconUrl = local?.iconUrl.orEmpty(),
                )
            }
            DesktopInstallationList(report, installations)
        }.distinctUntilChanged().transformLatest { local ->
            val missing = local.installations.filter {
                it.appId !in publicDetails && (it.name == null || it.iconUrl.isBlank())
            }.mapTo(mutableSetOf()) { it.appId }

            fun resolved(findingDetails: Boolean) = local.copy(
                installations = local.installations.map { installation ->
                    val public = publicDetails[installation.appId]
                    val name = installation.name ?: public?.name
                    installation.copy(
                        name = name,
                        iconUrl = installation.iconUrl.ifBlank {
                            public?.iconUrl?.takeIf { it.isNotBlank() }
                                ?: public?.artworkUrl
                                ?: if (name != null) SteamIconMapper.headerUrl(installation.appId) else ""
                        },
                    )
                },
                findingDetails = findingDetails,
            )

            emit(resolved(missing.isNotEmpty()))
            if (missing.isNotEmpty()) {
                publicDetails.putAll(store.detailsFor(missing, countryCode = null).filterKeys { it in missing })
                emit(resolved(findingDetails = false))
            }
        })
    }
}
