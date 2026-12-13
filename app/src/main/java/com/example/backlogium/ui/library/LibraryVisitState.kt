package com.example.backlogium.ui.library

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import com.example.backlogium.domain.GameListDensity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.scopes.ActivityRetainedScoped
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject

/** One activity's discovery context. Never serialized into saved state or preferences. */
@ActivityRetainedScoped
class LibraryVisitState @Inject constructor() {
    internal val filters = MutableStateFlow(LibraryFilters())
    val generation = MutableStateFlow(0L)

    /** The visible Library tab. A fresh visit opens on owned games so Focus leads. */
    val selectedTab = MutableStateFlow(LibraryTab.YOUR_GAMES)
    private val scrollAnchors = mutableMapOf<LibraryTab, LibraryScrollAnchor>()

    /** The owned-games anchor; each tab keeps its own, read through [scrollAnchor]. */
    val scrollAnchor: LibraryScrollAnchor?
        get() = scrollAnchors[LibraryTab.YOUR_GAMES]
    var absenceStartedAt: Long? = null
        private set
    private var inLibraryFlow = false
    private var foreground = true

    fun routeChanged(inLibraryFlow: Boolean, now: Long = SystemClock.elapsedRealtime()) {
        if (this.inLibraryFlow && !inLibraryFlow) depart(now)
        this.inLibraryFlow = inLibraryFlow
        if (inLibraryFlow && foreground) resume(now)
    }

    fun background(now: Long = SystemClock.elapsedRealtime()) {
        foreground = false
        if (inLibraryFlow) depart(now)
    }

    fun foreground(now: Long = SystemClock.elapsedRealtime()) {
        foreground = true
        if (inLibraryFlow) resume(now)
    }

    fun scrollAnchor(tab: LibraryTab): LibraryScrollAnchor? = scrollAnchors[tab]

    fun captureScroll(
        anchor: LibraryScrollAnchor,
        forGeneration: Long,
        tab: LibraryTab = LibraryTab.YOUR_GAMES,
    ) {
        if (forGeneration == generation.value) scrollAnchors[tab] = anchor
    }

    fun selectTab(tab: LibraryTab) {
        selectedTab.value = tab
    }

    private fun depart(now: Long) {
        if (absenceStartedAt == null) absenceStartedAt = now
    }

    private fun resume(now: Long) {
        val start = absenceStartedAt ?: return
        if (now - start >= ABSENCE_TIMEOUT_MS) {
            filters.value = LibraryFilters()
            selectedTab.value = LibraryTab.YOUR_GAMES
            scrollAnchors.clear()
            generation.value += 1
        }
        absenceStartedAt = null
    }

    companion object {
        const val ABSENCE_TIMEOUT_MS = 300_000L
    }
}

/** Library's two peer views. The wishlist is a place of its own, never a section of owned games. */
enum class LibraryTab { YOUR_GAMES, WISHLIST }

data class LibraryScrollAnchor(
    val gameId: Long? = null,
    val itemKey: String? = null,
    val index: Int = 0,
    val offset: Int = 0,
    val density: GameListDensity = GameListDensity.LIST,
)

/** The shell's activity-scoped ViewModel shares the retained holder with destination ViewModels. */
@HiltViewModel
class LibraryVisitViewModel @Inject constructor(val visit: LibraryVisitState) : ViewModel()
