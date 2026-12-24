package com.example.backlogium.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import com.example.backlogium.ui.components.OfflineStatus
import com.example.backlogium.data.network.ConnectivityStatus
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navigation
import com.example.backlogium.ui.analytics.AnalyticsScreen
import com.example.backlogium.domain.SmartCollectionId
import com.example.backlogium.ui.collections.CollectionScreen
import com.example.backlogium.ui.collections.CollectionsScreen
import com.example.backlogium.ui.collections.DeadlineArchiveScreen
import com.example.backlogium.ui.collections.SmartCollectionDetailScreen
import com.example.backlogium.ui.components.ProfileHeader
import com.example.backlogium.ui.diagnostics.DiagnosticsScreen
import com.example.backlogium.ui.gamedetail.GameDetailScreen
import com.example.backlogium.ui.gapplan.GapPlanScreen
import com.example.backlogium.ui.history.HistoryScreen
import com.example.backlogium.ui.history.CloudActivityScreen
import com.example.backlogium.ui.history.HistoryViewModel
import com.example.backlogium.ui.home.HomeRoute
import com.example.backlogium.ui.library.LibraryScreen
import com.example.backlogium.ui.library.LibraryVisitEffects
import com.example.backlogium.ui.library.LibraryVisitViewModel
import com.example.backlogium.ui.navigation.Destination
import com.example.backlogium.ui.navigation.NavigationViewport
import com.example.backlogium.ui.navigation.AppBottomNavigation
import com.example.backlogium.ui.navigation.navigateToSettingsTab
import com.example.backlogium.ui.navigation.navigateToSettingsSection
import com.example.backlogium.ui.navigation.isAtSettingsSection
import com.example.backlogium.ui.navigation.navigateToTopLevelDestination
import com.example.backlogium.ui.navigation.rememberNavigationBackdrop
import com.example.backlogium.ui.onboarding.OnboardingScreen
import com.example.backlogium.ui.profile.PlayerProfileScreen
import com.example.backlogium.ui.setup.SetupScreen
import com.example.backlogium.ui.review.HltbReviewScreen
import com.example.backlogium.ui.settings.DesktopAgentSettings
import com.example.backlogium.ui.settings.DesktopAgentSettingsViewModel
import com.example.backlogium.ui.settings.GameTagsSettings
import com.example.backlogium.ui.settings.SettingsDetailScreen
import com.example.backlogium.ui.settings.SettingsGraphScreen
import com.example.backlogium.ui.settings.SettingsGroup
import com.example.backlogium.ui.settings.SettingsLoadingContent
import com.example.backlogium.ui.settings.SettingsOverviewScreen
import com.example.backlogium.ui.settings.SettingsControl
import com.example.backlogium.ui.settings.SettingsSearchScreen
import com.example.backlogium.ui.settings.SettingsUiState
import com.example.backlogium.ui.settings.SettingsSection
import com.example.backlogium.ui.settings.SettingsRoutes
import com.example.backlogium.ui.settings.SettingsViewModel
import com.example.backlogium.ui.settings.hidden.HiddenGamesScreen
import com.example.backlogium.BuildConfig
import com.example.backlogium.GameNotificationTarget
import com.example.backlogium.ui.navigation.GameNotificationViewModel
import com.example.backlogium.ui.updates.AppUpdateSheet
import com.example.backlogium.ui.updates.AppUpdateViewModel
import com.example.backlogium.ui.updates.UpdatePreviewRequest
import com.example.backlogium.ui.updates.WhatsNewSheet
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Route for the HLTB match-review surface — a sub-destination reached from the Library.
 * `appId` is an optional query argument: present when a single-game lookup already knows which
 * game needs attention and wants the match center to land on it directly; absent for the plain
 * match-center entry point, which falls back to its default first-in-queue selection.
 */
internal const val ROUTE_HLTB_REVIEW = "hltb_review?appId={appId}"
internal fun hltbReviewRoute(appId: Long?) = if (appId == null) "hltb_review" else "hltb_review?appId=$appId"

/** Route for the credentials onboarding flow — reached from the Settings account section. */
private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_DIAGNOSTICS = "diagnostics"

/** Route for the hidden-games section — the way back to anything hidden (add-hidden-games). */
private const val ROUTE_HIDDEN_GAMES = "hidden_games"

/** Route for re-running first-run setup — reached from the Settings setup section. */
private const val ROUTE_SETUP = "setup"

/** Route for the per-game detail screen — a sub-destination reached from the Library. */
private const val ROUTE_GAME_DETAIL = "game_detail/{appId}"
private fun gameDetailRoute(appId: Long) = "game_detail/$appId"

/**
 * Route for the collection destination — a pushed sub-destination reached from a Home
 * collection card (or the Home create entry point). `collectionId` is 0 when creating; any
 * other value opens that collection on its overview, with editing behind collection actions.
 * Deliberately a sub-destination like
 * GameDetail, not a fifth tab: the four-tab nav contract is unchanged (design.md decision).
 */
private const val ROUTE_COLLECTION = "collection/{collectionId}"
private fun collectionRoute(collectionId: Long) = "collection/$collectionId"

/**
 * Route for the player profile, opened from the shell identity header. A pushed destination, not a
 * tab: the shell header and bottom navigation are both absent while it is shown.
 */
internal const val ROUTE_PLAYER_PROFILE = "profile"

/**
 * Open the player profile, keeping at most one on the back stack. A profile already below (opened,
 * then a game from its highlights, then the header again) is returned to instead of stacked twice;
 * otherwise the profile pushes above whatever is current, so Back returns there intact.
 */
internal fun NavController.openPlayerProfile() {
    if (!popBackStack(ROUTE_PLAYER_PROFILE, inclusive = false)) {
        navigate(ROUTE_PLAYER_PROFILE) { launchSingleTop = true }
    }
}

/** Route for the custom-and-derived Collections index. */
private const val ROUTE_COLLECTIONS = "collections"

/**
 * Route for the gap-plan builder. A pushed sub-destination reachable from **both** Home and
 * Collections, deliberately not a sixth tab: the bottom-navigation contract is unchanged, and one
 * route means a plan built from either entry point is the same plan.
 */
private const val ROUTE_GAP_PLAN = "gap_plan"
private const val ROUTE_CLOUD_ACTIVITY = "cloud_activity"

/** Route for a read-only derived collection detail surface. */
private const val ROUTE_SMART_COLLECTION = "smart_collection/{collectionId}"
private fun smartCollectionRoute(collectionId: SmartCollectionId) =
    "smart_collection/${collectionId.name}"

/** App shell: bottom navigation between Home, Library, History, Analytics, and Settings. */
@Composable
internal fun BacklogiumAppRoot(
    gameNotifications: GameNotificationViewModel,
    updateViewModel: AppUpdateViewModel,
) {
    val connectivity: ConnectivityViewModel = hiltViewModel()
    val networkStatus by connectivity.status.collectAsStateWithLifecycle(initialValue = ConnectivityStatus.UNKNOWN)
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val pendingPreview by updateViewModel.pendingPreview.collectAsStateWithLifecycle()
    val pendingDataset by updateViewModel.pendingDatasetSettings.collectAsStateWithLifecycle()
    val previewTag by updateViewModel.previewTag.collectAsStateWithLifecycle()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val onboarded by updateViewModel.onboardingComplete.collectAsStateWithLifecycle()
    val whatsNew by updateViewModel.whatsNew.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    AchievementUnlockFeedback(onOpenGame = { account, appId ->
        gameNotifications.request(GameNotificationTarget(account, appId))
    })
    val libraryVisitViewModel: LibraryVisitViewModel = hiltViewModel()
    LibraryVisitEffects(navController, libraryVisitViewModel.visit)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val fullDestinationGameDetailPresented = currentDestination?.route == ROUTE_GAME_DETAIL
    // Query the restored controller back stack so Settings remains hosted when a sibling screen is
    // current, and naturally detaches as soon as the Settings graph is popped.
    val settingsGraphEntry = remember(navController, backStackEntry) {
        navController.settingsGraphBackStackEntryOrNull()
    }
    val settingsViewModel = settingsGraphEntry?.let { hiltViewModel<SettingsViewModel>(it) }
    val settingsState = settingsViewModel?.uiState?.collectAsStateWithLifecycle()?.value
    val foregroundReady = lifecycleState == Lifecycle.State.RESUMED &&
        currentDestination != null && currentDestination.route !in setOf(ROUTE_ONBOARDING, ROUTE_SETUP) &&
        settingsState?.let { !it.dirty && !it.hasInvalidField } != false
    val canPresentUpdate = onboarded && foregroundReady
    LaunchedEffect(
        foregroundReady, onboarded, pendingPreview, pendingDataset,
        previewTag, backStackEntry, updateState.loaded, whatsNew.tag, whatsNew.checked,
    ) {
        if (!foregroundReady || !whatsNew.checked || whatsNew.tag != null || previewTag != null) return@LaunchedEffect
        pendingDataset?.let { version ->
            if (backStackEntry.isAtSettingsSection(SettingsSection.COMPLETION_TIMES)) {
                updateViewModel.finishDatasetNavigation(version)
            } else {
                navController.navigateToSettingsSection(SettingsSection.COMPLETION_TIMES)
            }
            return@LaunchedEffect
        }
        val request = pendingPreview ?: return@LaunchedEffect
        if (BuildConfig.DEBUG || !canPresentUpdate) return@LaunchedEffect
        if (request.openAbout && !backStackEntry.isAtSettingsSection(SettingsSection.UPDATES)) {
            navController.navigateToSettingsSection(SettingsSection.UPDATES)
        } else {
            updateViewModel.presentPendingPreview(request)
        }
    }
    LaunchedEffect(previewTag, updateState.loaded, updateState.previewUpdate) {
        val tag = previewTag ?: return@LaunchedEffect
        if (updateState.loaded && updateState.previewUpdate?.tag != tag) updateViewModel.clearObsoletePreview(tag)
    }

    LaunchedEffect(gameNotifications, navController, settingsViewModel) {
        val canLeaveDraft = settingsViewModel?.uiState?.map { !it.dirty && !it.hasInvalidField } ?: flowOf(true)
        val routeReady = combine(navController.currentBackStackEntryFlow, canLeaveDraft) { entry, ready ->
            ready && entry.destination.route != ROUTE_ONBOARDING && entry.destination.route != ROUTE_SETUP
        }
        gameNotifications.collectOpenRequests(routeReady) { target ->
            val current = navController.currentBackStackEntry
            if (current?.destination?.route != ROUTE_GAME_DETAIL ||
                current.arguments?.getLong("appId") != target.appId
            ) {
                navController.navigate(gameDetailRoute(target.appId))
            }
        }
    }

    // Hoisted above the Scaffold so a screen-reported wash can paint behind the top bar too, not
    // just its own content area — the game detail screen's header-art wash, and Home's now-playing
    // tint, which is what lets the profile header and the now-playing panel read as one block.
    // Cleared when the screen is neither of those, so a color never lingers into another tab or
    // flashes stale on the next game opened. (Home clears its own on leaving composition too, but
    // game detail reports once on load and never retracts it.)
    var accentColor by remember { mutableStateOf<Color?>(null) }
    val onHome = currentDestination?.route == Destination.HOME.route
    val onProfile = currentDestination?.route == ROUTE_PLAYER_PROFILE
    LaunchedEffect(fullDestinationGameDetailPresented, onHome, accentColor) {
        if (!fullDestinationGameDetailPresented && !onHome) accentColor = null
    }

    // Shell-level and once per install: the ongoing now-playing notification is otherwise silently
    // dead on a fresh install, and no screen is a natural owner of an app-wide permission.
    NotificationPermissionRequest()

    val navigationBackdrop = rememberNavigationBackdrop()
    Box(modifier = Modifier.fillMaxSize()) {
        ScreenBackdrop(accentColor = accentColor)
        Scaffold(
            containerColor = Color.Transparent,
            // Spelled out for the same reason as ProfileHeader's Surface: Scaffold only infers
            // contentColor for known scheme colors, and a transparent container isn't one — left
            // implicit, every screen's text/icons that rely on the inherited color (not just game
            // detail's) would silently fall back to plain black.
            contentColor = MaterialTheme.colorScheme.onBackground,
            // Shell-level, so the identity strip survives navigation without each screen
            // re-declaring it. `innerPadding` below already offsets the NavHost for it.
            // Transparent on Home *unconditionally*, and on any screen painting a backdrop wash.
            //
            // The unconditional part matters: with its own `surface` fill the header ended at a
            // hard color step against Home's now-playing panel (whose top edge is transparent),
            // and that step read as a crease. Dropping the fill puts header and panel on the same
            // pixels — the shell backdrop — so the boundary cannot draw a line whether or not the
            // in-game wash happens to be active.
            topBar = {
                Column {
                    // The profile's own hero carries the identity, and a strip above it could only
                    // reopen the current screen. The status-bar inset the header would have
                    // consumed is held here instead, so the profile's top bar sits below it.
                    if (onProfile) {
                        Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                    } else {
                        ProfileHeader(
                            transparent = onHome || accentColor != null,
                            onHome = onHome,
                            onOpenProfile = { navController.openPlayerProfile() },
                        )
                    }
                    OfflineStatus(networkStatus)
                }
            },
            bottomBar = {
                AppBottomNavigation(
                    currentRoute = currentDestination?.route,
                    onDestinationSelected = { destination ->
                        if (destination == Destination.SETTINGS) {
                            navController.navigateToSettingsTab()
                        } else {
                            navController.navigateToTopLevelDestination(destination.route)
                        }
                    },
                    backdrop = navigationBackdrop,
                )
            },
        ) { innerPadding ->
            SettingsGraphScreen(viewModel = settingsViewModel) { settings ->
                NavigationViewport(currentDestination?.route, innerPadding, navigationBackdrop) {
                    NavHost(
                        navController = navController,
                        startDestination = Destination.HOME.route,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                composable(Destination.HOME.route) {
                    HomeRoute(
                        onOpenOnboarding = {
                            navController.navigate(ROUTE_ONBOARDING) { launchSingleTop = true }
                        },
                        onAccentColorChanged = { accentColor = it },
                        onOpenCollection = { id -> navController.navigate(collectionRoute(id)) },
                        onCreateCollection = { navController.navigate(collectionRoute(0L)) },
                        onOpenCollections = { navController.navigate(ROUTE_COLLECTIONS) },
                        onPlanGap = { navController.navigate(ROUTE_GAP_PLAN) },
                        onOpenSmartCollection = { id ->
                            navController.navigate(smartCollectionRoute(id))
                        },
                        onOpenGame = { appId -> navController.navigate(gameDetailRoute(appId)) },
                        // Same navigation the bottom bar performs, so arriving from the banner
                        // leaves the back stack exactly as tapping Library would.
                        onOpenLibrary = {
                            navController.navigate(Destination.LIBRARY.route) {
                                popUpTo(Destination.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
                composable(Destination.LIBRARY.route) {
                    LibraryScreen(
                        onOpenReview = { appId -> navController.navigate(hltbReviewRoute(appId)) },
                        onOpenGameDetail = { appId -> navController.navigate(gameDetailRoute(appId)) },
                        onCreateCollection = { navController.navigate(collectionRoute(0L)) },
                        onOpenGameTags = { navController.navigateToSettingsSection(SettingsSection.GAME_TAGS) },
                    )
                }
                composable(Destination.HISTORY.route) {
                    HistoryScreen(onOpenCloudActivity = { navController.navigate(ROUTE_CLOUD_ACTIVITY) },
                    onOpenGame = { appId -> navController.navigate(gameDetailRoute(appId)) })
                }
                composable(ROUTE_CLOUD_ACTIVITY) {
                    val historyEntry = remember(it) { navController.getBackStackEntry(Destination.HISTORY.route) }
                    CloudActivityScreen(
                        viewModel = hiltViewModel<HistoryViewModel>(historyEntry),
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(Destination.ANALYTICS.route) {
                    AnalyticsScreen(onOpenGame = { navController.navigate(gameDetailRoute(it)) })
                }
                navigation(
                    startDestination = SettingsRoutes.OVERVIEW,
                    route = SettingsRoutes.GRAPH,
                ) {
                    composable(SettingsRoutes.OVERVIEW) {
                        SettingsOverviewScreen(
                            state = settings?.state ?: SettingsUiState(),
                            onOpenGroup = { group -> navController.navigate(group.route) },
                            onSearch = { navController.navigate(SettingsRoutes.SEARCH) },
                            onOpenUpdate = { tag ->
                                updateViewModel.requestPreview(UpdatePreviewRequest(tag, openAbout = true))
                            },
                        )
                    }
                    composable(SettingsRoutes.SEARCH) {
                        val desktop by hiltViewModel<DesktopAgentSettingsViewModel>().desktop.collectAsStateWithLifecycle()
                        SettingsSearchScreen(
                            settings?.state ?: SettingsUiState(),
                            onBack = { navController.popBackStack() },
                            desktopPaired = desktop.desktop != null,
                        ) { route -> navController.navigate(route) }
                    }
                    for (group in SettingsGroup.entries) {
                        val routes = when (group) {
                            SettingsGroup.STEAM_ACCOUNT -> listOf(group.route, SettingsRoutes.ACCOUNT_SYNC)
                            SettingsGroup.PRIVACY -> listOf(group.route, SettingsRoutes.DATA_PRIVACY)
                            else -> listOf(group.route)
                        }
                        for (route in routes) {
                            composable("$route?setting={setting}", arguments = listOf(
                                navArgument("setting") { type = NavType.StringType; nullable = true; defaultValue = null },
                            )) { entry ->
                                if (settings == null) {
                                    SettingsLoadingContent(group) { navController.popBackStack() }
                                } else {
                                    val desktopPaired = if (group == SettingsGroup.DESKTOP) {
                                        hiltViewModel<DesktopAgentSettingsViewModel>()
                                            .desktop.collectAsStateWithLifecycle().value.desktop != null
                                    } else {
                                        false
                                    }
                                    val target = entry.arguments?.getString("setting")
                                    val control = SettingsControl.entries.find { it.name == target && it.section.group == group }
                                    val section = control?.section ?: SettingsSection.entries.find { it.name == target && it.group == group }
                                    SettingsDetailScreen(
                                        group = group,
                                        state = settings.state,
                                        actions = settings.actions,
                                        selected = section,
                                        selectedControl = control,
                                        desktopPaired = desktopPaired,
                                        onOpen = { page, item -> navController.navigate(page.target(item)) },
                                        desktopContent = { DesktopAgentSettings() },
                                        gameTagsContent = { GameTagsSettings() },
                                        onBack = { navController.popBackStack() },
                                        onEditCredentials = { navController.navigate(ROUTE_ONBOARDING) },
                                        onOpenSetup = { navController.navigate(ROUTE_SETUP) },
                                        onOpenUpdate = {
                                            settings.state.appUpdateState.available?.tag?.let { tag ->
                                                updateViewModel.requestPreview(UpdatePreviewRequest(tag))
                                            }
                                        },
                                        onOpenHiddenGames = { navController.navigate(ROUTE_HIDDEN_GAMES) },
                                        onOpenReview = { navController.navigate(hltbReviewRoute(null)) },
                                        onOpenDiagnostics = { navController.navigate(ROUTE_DIAGNOSTICS) },
                                    )
                                }
                            }
                        }
                    }
                }
                composable(ROUTE_PLAYER_PROFILE) {
                    PlayerProfileScreen(
                        onBack = { navController.popBackStack() },
                        onOpenGame = { appId -> navController.navigate(gameDetailRoute(appId)) },
                    )
                }
                composable(ROUTE_DIAGNOSTICS) { DiagnosticsScreen() }
                composable(ROUTE_HIDDEN_GAMES) { HiddenGamesScreen() }
                composable(ROUTE_SETUP) { SetupScreen() }
                composable(ROUTE_ONBOARDING) {
                    OnboardingScreen(onCompleted = { navController.popBackStack() })
                }
                composable(
                    route = ROUTE_HLTB_REVIEW,
                    arguments = listOf(navArgument("appId") { type = NavType.LongType; defaultValue = -1L }),
                ) { entry ->
                    val appId = entry.arguments?.getLong("appId")?.takeIf { it >= 0 }
                    HltbReviewScreen(
                        initialAppId = appId,
                        onDone = { navController.popBackStack() },
                    )
                }
                composable(
                    route = ROUTE_GAME_DETAIL,
                    arguments = listOf(navArgument("appId") { type = NavType.LongType }),
                ) {
                    GameDetailScreen(
                        onCreateCollection = { navController.navigate(collectionRoute(0L)) },
                        onOpenMatchCenter = { appId -> navController.navigate(hltbReviewRoute(appId)) },
                        onOpenGameTags = { navController.navigateToSettingsSection(SettingsSection.GAME_TAGS) },
                        onAccentColorChanged = { accentColor = it },
                        onRemoved = { navController.popBackStack() },
                        onDismiss = { navController.popBackStack() },
                    )
                }
                composable(ROUTE_COLLECTIONS) {
                    CollectionsScreen(
                        onDone = { navController.popBackStack() },
                        onCreateCustomCollection = {
                            navController.navigate(collectionRoute(0L))
                        },
                        onOpenCustomCollection = { id ->
                            navController.navigate(collectionRoute(id))
                        },
                        onOpenSmartCollection = { id ->
                            navController.navigate(smartCollectionRoute(id))
                        },
                        onPlanGap = { navController.navigate(ROUTE_GAP_PLAN) },
                        onOpenArchives = { navController.navigate("collection-archives") },
                    )
                }
                composable("collection-archives") {
                    DeadlineArchiveScreen(
                        onBack = { navController.popBackStack() },
                        onOpen = { navController.navigate("collection-archives/${it.originId}/${it.createdAt}") },
                    )
                }
                composable(
                    "collection-archives/{archiveOriginId}/{archiveCreatedAt}",
                    arguments = listOf(
                        navArgument("archiveOriginId") { type = NavType.LongType },
                        navArgument("archiveCreatedAt") { type = NavType.LongType },
                    ),
                ) {
                    DeadlineArchiveScreen(onBack = { navController.popBackStack() }, onOpen = {})
                }
                composable(ROUTE_GAP_PLAN) {
                    GapPlanScreen(
                        onDone = { navController.popBackStack() },
                        onCreateCollection = { navController.navigate(collectionRoute(0L)) },
                        onOpenMatchCenter = { appId -> navController.navigate(hltbReviewRoute(appId)) },
                        onOpenGameTags = { navController.navigateToSettingsSection(SettingsSection.GAME_TAGS) },
                        // Replaces the builder in the back stack: once the collection exists, the
                        // plan that produced it is spent, and returning to a stale preview of an
                        // already-created collection would invite a second identical save.
                        onOpenCollection = { id ->
                            navController.navigate(collectionRoute(id)) {
                                popUpTo(ROUTE_GAP_PLAN) { inclusive = true }
                            }
                        },
                    )
                }
                composable(
                    route = ROUTE_SMART_COLLECTION,
                    arguments = listOf(navArgument("collectionId") { type = NavType.StringType }),
                ) { entry ->
                    val collectionId = entry.arguments
                        ?.getString("collectionId")
                        ?.let { runCatching { SmartCollectionId.valueOf(it) }.getOrNull() }
                    if (collectionId == null) {
                        Text("Collection unavailable")
                    } else {
                        SmartCollectionDetailScreen(
                            collectionId = collectionId,
                            onDone = { navController.popBackStack() },
                            onOpenGameDetail = { appId ->
                                navController.navigate(gameDetailRoute(appId))
                            },
                        )
                    }
                }
                composable(
                    route = ROUTE_COLLECTION,
                    arguments = listOf(navArgument("collectionId") { type = NavType.LongType }),
                ) {
                    CollectionScreen(
                        onDone = { navController.popBackStack() },
                        onCreateCollection = { navController.navigate(collectionRoute(0L)) },
                        onOpenMatchCenter = { appId -> navController.navigate(hltbReviewRoute(appId)) },
                        onOpenGameTags = { navController.navigateToSettingsSection(SettingsSection.GAME_TAGS) },
                        onArchived = { identity ->
                            navController.navigate("collection-archives/${identity.originId}/${identity.createdAt}") {
                                popUpTo(ROUTE_COLLECTION) { inclusive = true }
                            }
                        },
                    )
                }
                    }
                }
            }
        }
        val shownTag = previewTag
        if (!BuildConfig.DEBUG && whatsNew.tag != null) {
            if (canPresentUpdate) WhatsNewSheet(whatsNew, onAcknowledge = updateViewModel::acknowledgeWhatsNew)
        } else if (!BuildConfig.DEBUG && onboarded && whatsNew.checked &&
            shownTag != null && updateState.previewUpdate?.tag == shownTag
        ) {
            LaunchedEffect(shownTag) { updateViewModel.previewPresented(shownTag) }
            AppUpdateSheet(
                state = updateState,
                onUpdate = updateViewModel::startUpdate,
                onLater = updateViewModel::dismissPreview,
                onCancel = updateViewModel::cancelDownload,
                onCancelInstall = updateViewModel::cancelPendingInstall,
                onDismiss = updateViewModel::dismissPreview,
                onRetryHistory = updateViewModel::retryHistory,
            )
        }
    }
}

/**
 * The shell's own background, painted once behind the Scaffold (which is transparent) so a
 * screen-reported [accentColor] — the game detail screen's header-art wash — can span edge to
 * edge, behind the top bar included, instead of being boxed into that screen's own content area.
 * Every other screen simply gets the flat theme background, unchanged from before this existed.
 */
@Composable
private fun ScreenBackdrop(accentColor: Color?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (accentColor != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to accentColor.copy(alpha = 0.75f),
                                0.45f to accentColor.copy(alpha = 0.32f),
                                1f to Color.Transparent,
                            ),
                        ),
                    ),
            )
        }
    }
}

internal fun NavController.settingsGraphBackStackEntryOrNull(): NavBackStackEntry? = try {
    getBackStackEntry(SettingsRoutes.GRAPH)
} catch (_: IllegalArgumentException) {
    null
}
