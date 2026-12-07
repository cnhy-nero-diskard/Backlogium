package com.example.backlogium.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneOffset
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import com.example.backlogium.ui.components.DailyActivityDetails
import compose.icons.tablericons.Help
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.ui.res.stringResource
import com.example.backlogium.ui.navigation.LocalNavigationClearance
import com.example.backlogium.R
import com.example.backlogium.ui.components.ProvenanceDisclosure
import com.example.backlogium.ui.components.ProvenanceDisclosureLayout
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.components.EmptyState
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.RecoveryExplanationControl
import com.example.backlogium.ui.components.XpAttributionControl
import com.example.backlogium.ui.util.UiFormat
import com.example.backlogium.data.repo.ContributionState
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.CircleMinus
import compose.icons.tablericons.Cloud

internal const val TAG_HISTORY_MEASUREMENT_HELP = "history-measurement-help"
internal const val TAG_HISTORY_LOADING = "history-loading"
internal const val TAG_HISTORY_CLOUD_MARK = "history-cloud-mark"
internal const val TAG_HISTORY_REVEAL_UNAVAILABLE = "history-reveal-unavailable"
internal const val TAG_HISTORY_RECOVERY_STATUS = "history-recovery-status"
internal const val TAG_HISTORY_ESTIMATE_HELP = "history-estimate-help"
internal const val TAG_HISTORY_DAY_ESTIMATE_HELP = "history-day-estimate-help"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = hiltViewModel(),
    onOpenCloudActivity: () -> Unit = {},
    onOpenGame: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reveal by viewModel.reveal.collectAsStateWithLifecycle()
    HistoryContent(state = state, onLoadOlder = viewModel::loadOlder,
        onOpenCloudActivity = onOpenCloudActivity, reveal = reveal,
        onRevealHandled = viewModel::clearReveal,
        onOpenGame = { appId -> viewModel.openGame(appId, onOpenGame) },
        observeDate = viewModel::observeDate,
        onOpenDateGame = { date, appId -> viewModel.openGame(appId, onOpenGame, date, state.accountId) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryContent(
    state: HistoryUiState,
    onLoadOlder: () -> Unit = {},
    onOpenCloudActivity: () -> Unit = {},
    onOpenGame: (Long) -> Unit = {},
    reveal: HistoryReveal? = null,
    onRevealHandled: () -> Unit = {},
    observeDate: (String, LocalDate) -> Flow<HistoryDayGroup?> = { _, _ -> flowOf(null) },
    onOpenDateGame: (LocalDate, Long) -> Unit = { _, appId -> onOpenGame(appId) },
) {

    if (!state.configured) {
        EmptyState(
            title = stringResource(R.string.history_steam_not_configured),
            message = stringResource(R.string.history_steam_not_configured_message),
        )
        return
    }

    if (state.loading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(TAG_HISTORY_LOADING),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    var expandedDays by rememberSaveable(state.accountId, stateSaver = listSaver(
        save = { it.toList() }, restore = { it.toSet() },
    )) { mutableStateOf<Set<String>>(emptySet()) }
    var expandedGames by rememberSaveable(state.accountId, stateSaver = listSaver(
        save = { set -> set.map { "${it.first}/${it.second}" } },
        restore = { list -> list.map { it.substringBefore('/') to it.substringAfter('/').toLong() }.toSet() },
    )) { mutableStateOf<Set<Pair<String, Long>>>(emptySet()) }
    var autoExpandedDate by rememberSaveable(state.accountId) { mutableStateOf<String?>(null) }
    var showMeasurementHelp by remember { mutableStateOf(false) }
    var revealUnavailable by remember(state.accountId) { mutableStateOf(false) }
    var positionedReveal by remember(state.accountId) { mutableStateOf<HistoryReveal?>(null) }
    val listState = key(state.accountId) { rememberLazyListState() }

    var pickingDate by rememberSaveable(state.accountId) { mutableStateOf(false) }
    var focusedDate by rememberSaveable(state.accountId) { mutableStateOf<String?>(null) }
    var jumpToDate by remember(state.accountId) { mutableStateOf<String?>(null) }
    if (pickingDate) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = state.today.takeIf { it.isNotBlank() }
            ?.let { LocalDate.parse(it).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() })
        DatePickerDialog(onDismissRequest = { pickingDate = false }, confirmButton = {
            TextButton(enabled = picker.selectedDateMillis != null, onClick = {
                val date = Instant.ofEpochMilli(requireNotNull(picker.selectedDateMillis)).atZone(ZoneOffset.UTC).toLocalDate().toString()
                pickingDate = false
                if (state.days.any { it.date == date }) {
                    expandedDays = expandedDays + date
                    jumpToDate = date
                } else focusedDate = date
            }) { Text(stringResource(R.string.history_find_day)) }
        }, dismissButton = {
            TextButton(onClick = { pickingDate = false }) { Text(stringResource(android.R.string.cancel)) }
        }) { DatePicker(picker) }
    }

    LaunchedEffect(jumpToDate) {
        val date = jumpToDate ?: return@LaunchedEffect
        val index = historyVisibleItemKeys(state, expandedDays).indexOf(historyDayItemKey(date))
        if (index >= 0) listState.scrollToItem(index) else focusedDate = date
        jumpToDate = null
    }
    focusedDate?.let { selected ->
        key(state.accountId, selected) {
            FocusedHistoryDate(state, LocalDate.parse(selected), observeDate,
                { focusedDate = null }, { onOpenDateGame(LocalDate.parse(selected), it) })
        }
    }

    LaunchedEffect(state.today) {
        // Request identity is checked at publish time: only the current input, job, or date may publish.
        // Keep this in sync across OnboardingViewModel, LibraryViewModel.changeMatch(), and HistoryScreen.
        if (shouldAutoExpandHistoryDate(state.today, autoExpandedDate)) {
            expandedDays = expandedDays + state.today
            autoExpandedDate = state.today
        }
    }

    val toggleDay: (String) -> Unit = { date ->
        expandedDays = if (date in expandedDays) expandedDays - date else expandedDays + date
    }
    val toggleGame: (String, Long) -> Unit = { date, appId ->
        val key = date to appId
        expandedGames = if (key in expandedGames) expandedGames - key else expandedGames + key
    }

    val sections = historySections(state.days, state.today)
    LaunchedEffect(reveal, state.days) {
        positionedReveal = null
        val target = reveal ?: return@LaunchedEffect
        val targetExists = state.days.any { day ->
            day.date == target.date && day.games.any { game ->
                game.appId == target.appId && game.sessions.any { it.id == target.sessionId }
            }
        }
        if (!targetExists) {
            revealUnavailable = true
            onRevealHandled()
            return@LaunchedEffect
        }

        revealUnavailable = false
        val expandedDaysForTarget = expandedDays + target.date
        expandedDays = expandedDaysForTarget
        expandedGames = expandedGames + (target.date to target.appId)
        withFrameNanos { }
        val dayIndex = historyVisibleItemKeys(state, expandedDaysForTarget)
            .indexOf(historyDayItemKey(target.date))
        if (dayIndex < 0) {
            revealUnavailable = true
            onRevealHandled()
            return@LaunchedEffect
        }
        listState.scrollToItem(dayIndex)
        // The row's bring-into-view must follow the day scroll, or the day can hide the selected row again.
        positionedReveal = target
    }
    val sessionReveal = reveal?.takeIf { it == positionedReveal }

    Column(modifier = Modifier.fillMaxSize()) {
        if (revealUnavailable) {
            Text(
                stringResource(R.string.history_cloud_session_unavailable),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
                    .testTag(TAG_HISTORY_REVEAL_UNAVAILABLE),
            )
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = LocalNavigationClearance.current),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            item(key = "history-heading") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.history_title), Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { showMeasurementHelp = true },
                            modifier = Modifier.testTag(TAG_HISTORY_MEASUREMENT_HELP)) {
                            Icon(TablerIcons.Help, stringResource(R.string.history_measurement_help_action))
                        }
                    }
                    if (state.updating) Text(stringResource(R.string.activity_updating))
                    if (state.detailUnavailable) Text(stringResource(R.string.activity_detail_unavailable))
                    state.xpAccounting?.let { xp ->
                        key(state.accountId) {
                            XpAttributionControl(stringResource(R.string.xp_attribution_action), xp)
                        }
                    }
                    if (state.cloudReaderConfigured) {
                        TextButton(
                            onClick = onOpenCloudActivity,
                            modifier = Modifier.align(Alignment.Start),
                            contentPadding = PaddingValues(horizontal = 0.dp),
                        ) {
                            Icon(TablerIcons.Cloud, contentDescription = null)
                            Text(
                                stringResource(R.string.history_cloud_activity),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }

            if (hasRecoveryDisclosure(state)) {
                item(key = "history-recovery-status") {
                    recoveryStatusMessage(state)?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag(TAG_HISTORY_RECOVERY_STATUS),
                        )
                    }
                }
            }

            if (state.days.isEmpty()) {
                item(key = "history-empty") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(if (state.hasOlderHistory) R.string.history_empty_window else R.string.history_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        if (!state.hasOlderHistory) {
                            Text(
                                stringResource(R.string.history_empty_message),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                            )
                        }
                        TextButton(onClick = { pickingDate = true }) { Text(stringResource(R.string.history_find_day)) }
                    }
                }
            } else {
                sections.today?.let { day ->
                    item(key = "today-heading") {
                        SectionHeader(stringResource(R.string.history_today_section))
                    }
                    dayItems(day, expandedDays, expandedGames, toggleDay, toggleGame,
                        state.cloudReaderConfigured, sessionReveal, onRevealHandled, onOpenGame)
                }

                item(key = "earlier-history-heading") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader(stringResource(R.string.history_earlier_section))
                        TextButton(onClick = { pickingDate = true }) { Text(stringResource(R.string.history_find_day)) }
                    }
                }
                sections.earlier.forEach { day ->
                    dayItems(day, expandedDays, expandedGames, toggleDay, toggleGame,
                        state.cloudReaderConfigured, sessionReveal, onRevealHandled, onOpenGame)
                }
            }

            item(key = "load-older") {
                if (state.hasOlderHistory) {
                    TextButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.history_load_older))
                    }
                } else if (state.days.isNotEmpty()) {
                    Text(
                        stringResource(R.string.history_all_loaded),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
        }
    }

    if (showMeasurementHelp) {
        ModalBottomSheet(
            onDismissRequest = { showMeasurementHelp = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.history_measurement_help_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.history_measurement_help_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(
                    onClick = { showMeasurementHelp = false },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.history_measurement_help_close))
                }
            }
        }
    }
}

@Composable
private fun FocusedHistoryDate(
    state: HistoryUiState,
    date: LocalDate,
    observeDate: (String, LocalDate) -> Flow<HistoryDayGroup?>,
    onBack: () -> Unit,
    onOpenGame: (Long) -> Unit,
) {
    val isoDate = date.toString()
    val inWindow = isoDate in state.windowStartDate..state.today
    var loading by remember(inWindow) { mutableStateOf(!inWindow) }
    var outsideDay by remember { mutableStateOf<HistoryDayGroup?>(null) }
    LaunchedEffect(state.accountId, date, inWindow) {
        if (!inWindow) observeDate(state.accountId, date).collect {
            outsideDay = it
            loading = false
        }
    }
    val result = if (inWindow) state.days.find { it.date == isoDate } else outsideDay
    var expanded by rememberSaveable { mutableStateOf(true) }
    var expandedGames by rememberSaveable { mutableStateOf(longArrayOf()) }
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.history_cloud_back)) }
                if (state.detailUnavailable) Text(stringResource(R.string.activity_detail_unavailable))
                when {
                    loading -> CircularProgressIndicator()
                    result == null -> {
                        SectionHeader(formatHistoryDate(isoDate))
                        Text(stringResource(R.string.history_empty_date))
                    }
                    else -> LazyColumn {
                        dayItems(result, if (expanded) setOf(isoDate) else emptySet(),
                            expandedGames.mapTo(mutableSetOf()) { isoDate to it }, { expanded = !expanded },
                            { _, appId -> expandedGames = if (appId in expandedGames)
                                expandedGames.filter { it != appId }.toLongArray() else expandedGames + appId },
                            state.cloudReaderConfigured, null, {}, onOpenGame)
                    }
                }
            }
        }
    }
}

/** Expand only when a different non-blank date becomes current; data emissions for that date do not reopen it. */
internal fun shouldAutoExpandHistoryDate(today: String, autoExpandedDate: String?): Boolean =
    today.isNotEmpty() && today != autoExpandedDate

/** The ordered keys mirror the top-level LazyColumn slots used below, including expanded day blocks. */
internal fun historyVisibleItemKeys(
    state: HistoryUiState,
    expandedDays: Set<String>,
): List<String> = buildList {
    add("history-heading")
    if (hasRecoveryDisclosure(state)) add("history-recovery-status")
    if (state.days.isEmpty()) {
        add("history-empty")
    } else {
        val sections = historySections(state.days, state.today)
        sections.today?.let { day ->
            add("today-heading")
            add(historyDayItemKey(day.date))
            if (day.date in expandedDays && day.expandable) add(historyGamesItemKey(day.date))
        }
        add("earlier-history-heading")
        if (sections.earlier.isNotEmpty()) {
            sections.earlier.forEach { day ->
                add(historyDayItemKey(day.date))
                if (day.date in expandedDays && day.expandable) add(historyGamesItemKey(day.date))
            }
        }
    }
    add("load-older")
}

private fun historyDayItemKey(date: String) = "day-$date"
private fun historyGamesItemKey(date: String) = "games-$date"
internal fun historyDayTestTag(date: String) = "history-day-$date"
internal fun historySessionTestTag(sessionId: Long) = "history-session-$sessionId"
internal fun historyAllocationTestTag(placementId: String) = "history-allocation-$placementId"

/** Whether a recovery disclosure row is owed above the timeline. */
internal fun hasRecoveryDisclosure(state: HistoryUiState): Boolean =
    state.pendingDateUnknownMinutes > 0 || state.recoveryStatus != RecoveryStatusUi.KNOWN_GOOD

/**
 * The honest recovery disclosure shown above the timeline. Last-good figures stay on screen in
 * every non-quiet state; the copy never claims real-time detection of invisible play, and a
 * successful unchanged read is not presented as a known recovery debt.
 */
@Composable
private fun recoveryStatusMessage(state: HistoryUiState): String? = when {
    state.pendingDateUnknownMinutes > 0 -> stringResource(
        R.string.history_recovery_status_pending,
        UiFormat.localizedMinutes(state.pendingDateUnknownMinutes),
    )

    state.recoveryStatus == RecoveryStatusUi.REMOTE_UNAVAILABLE ->
        stringResource(R.string.history_recovery_status_unavailable)

    state.recoveryStatus == RecoveryStatusUi.OBSERVED_AWAITING_STEAM ->
        stringResource(R.string.history_recovery_status_awaiting)

    state.recoveryStatus == RecoveryStatusUi.UNCHANGED_NO_KNOWN_PLAY ->
        stringResource(R.string.history_recovery_status_unchanged)

    else -> null
}

/** One day's rows: its header, then (if expanded) a single connected block of its games. */
private fun LazyListScope.dayItems(
    day: HistoryDayGroup,
    expandedDays: Set<String>,
    expandedGames: Set<Pair<String, Long>>,
    onToggleDay: (String) -> Unit,
    onToggleGame: (String, Long) -> Unit,
    cloudReaderConfigured: Boolean,
    reveal: HistoryReveal?,
    onRevealHandled: () -> Unit,
    onOpenGame: (Long) -> Unit,
) {
    val dayExpanded = day.date in expandedDays

    item(key = historyDayItemKey(day.date)) {
        DayHeaderRow(
            day = day,
            expanded = dayExpanded,
            expandable = day.expandable,
            onClick = { onToggleDay(day.date) },
        )
    }

    if (!dayExpanded || !day.expandable) return

    item(key = historyGamesItemKey(day.date)) {
        if (day.games.isEmpty()) {
            DayUnlocksBlock(day.achievements.unlocks)
        } else {
            DayGamesBlock(
                date = day.date,
                games = day.games,
                expandedGames = expandedGames,
                onToggleGame = onToggleGame,
                cloudReaderConfigured = cloudReaderConfigured,
                reveal = reveal,
                onRevealHandled = onRevealHandled,
                onOpenGame = onOpenGame,
            )
        }
    }
}

@Composable
private fun DayUnlocksBlock(unlocks: List<HistoryUnlockUi>) {
    Card(
        shape = dayCardShape(bottomOnly = true),
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.history_unlocks), style = MaterialTheme.typography.labelLarge)
            unlocks.forEach { unlock ->
                Column {
                    Text(unlock.name ?: stringResource(R.string.history_unlock_name_unavailable),
                        style = MaterialTheme.typography.bodyMedium)
                    Text(unlock.gameName ?: stringResource(R.string.activity_app_fallback, UiFormat.count(unlock.appId)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun DayHeaderRow(
    day: HistoryDayGroup,
    expanded: Boolean,
    expandable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val connected = expanded && expandable
    val actionLabel = stringResource(
        if (expanded) R.string.history_collapse_day else R.string.history_expand_day,
    )
    var showDetails by rememberSaveable(day.date) { mutableStateOf(false) }
    val activity = day.activity
    val questMet = if (activity != null) activity.questMet else day.questMet
    val questLabel = stringResource(when (questMet) {
        true -> R.string.history_quest_met
        false -> R.string.history_quest_not_met
        null -> R.string.activity_credit_unavailable
    })
    val focusLabel = when {
        day.evidenceOnly -> stringResource(R.string.history_focus_unknown)
        activity?.storedFocusMinutes != null -> stringResource(
            R.string.history_focus_duration, UiFormat.localizedMinutes(activity.storedFocusMinutes),
        )
        else -> null
    }
    val dateLabel = formatHistoryDate(day.date)
    val daySummary = daySummary(day)
    val xpLabel = day.attributedXp?.let { stringResource(R.string.history_attributed_xp, UiFormat.count(it)) }
    if (showDetails && activity != null) DailyActivityDetails(activity, day.provenance) { showDetails = false }
    val dayStateDescription = if (expandable) {
        if (expanded) {
            stringResource(R.string.history_expanded)
        } else {
            stringResource(R.string.history_collapsed)
        }
    } else {
        stringResource(R.string.history_no_games_to_expand)
    }
    val dayDescription = stringResource(
        R.string.history_day_accessibility, dateLabel, daySummary, questLabel, dayStateDescription,
    )
    val accessibleDescription = listOfNotNull(dayDescription, focusLabel, xpLabel).joinToString(". ")
    Card(
        shape = dayCardShape(topOnly = connected),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = if (connected) 0.dp else 4.dp),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag(historyDayTestTag(day.date))
                    .semantics(mergeDescendants = true) {
                        contentDescription = accessibleDescription
                        stateDescription = dayStateDescription
                    }
                    .let {
                        if (expandable) it.clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick)
                        else it
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(dateLabel, style = MaterialTheme.typography.bodyLarge)
                if (expandable) {
                    Icon(
                        imageVector = if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val questColor = if (questMet == true) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(modifier = Modifier.weight(1f)) {
                    if (day.evidenceOnly) {
                        Text(daySummary, style = MaterialTheme.typography.bodySmall)
                    } else {
                        ProvenanceDisclosure(
                            ProvenanceFigure.PLAYTIME,
                            stringResource(R.string.provenance_day_playtime),
                            value = daySummary,
                            evidence = day.provenance,
                        ) {
                            Text(daySummary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    focusLabel?.let { focus ->
                        if (day.evidenceOnly) {
                            Text(focus, style = MaterialTheme.typography.bodySmall)
                        } else {
                            ProvenanceDisclosure(ProvenanceFigure.STORED_FOCUS, focus) {
                                Text(focus, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    xpLabel?.let {
                        ProvenanceDisclosure(ProvenanceFigure.XP, it) {
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    ProvenanceDisclosureLayout(
                        figure = ProvenanceFigure.QUEST.takeIf { questMet != null },
                        title = questLabel,
                        description = questLabel,
                    ) { action, marker ->
                        Column(Modifier.padding(top = 4.dp).then(action), verticalArrangement = Arrangement.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = when (questMet) {
                                        true -> TablerIcons.CircleCheck
                                        false -> TablerIcons.CircleMinus
                                        null -> TablerIcons.Help
                                    },
                                    contentDescription = null,
                                    tint = questColor,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = questLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                            }
                            marker?.invoke()
                        }
                    }
                }
                val estimates = recoveryShares(day.games.flatMap { it.allocations })
                if (estimates.isNotEmpty()) {
                    RecoveryExplanationControl(
                        shares = estimates,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .testTag(TAG_HISTORY_DAY_ESTIMATE_HELP),
                    )
                }
            }
            if (activity != null) TextButton(onClick = { showDetails = true }) {
                Text(stringResource(if ((activity.differenceMinutes ?: 0L) != 0L)
                    R.string.activity_difference_details else R.string.history_day_details))
            }
            if (day.gameThumbnails.games.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    day.gameThumbnails.games.forEach { game ->
                        GameIcon(
                            iconUrl = game.iconUrl,
                            iconSize = 20.dp,
                            shape = CircleShape,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                    if (day.gameThumbnails.overflowCount > 0) {
                        Text(
                            text = stringResource(
                                R.string.history_overflow_count,
                                UiFormat.count(day.gameThumbnails.overflowCount),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            if (day.achievements.iconUrls.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(
                        top = if (day.gameThumbnails.games.isNotEmpty()) 4.dp else 8.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    day.achievements.iconUrls.forEach { icon ->
                        AchievementThumbnail(icon, cacheOnly = day.evidenceOnly, modifier = Modifier.padding(end = 4.dp))
                    }
                    if (day.achievements.overflowCount > 0) {
                        Text(
                            text = stringResource(
                                R.string.history_overflow_count,
                                UiFormat.count(day.achievements.overflowCount),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                ProvenanceDisclosure(
                    ProvenanceFigure.UNLOCK_DATE, stringResource(R.string.provenance_unlock_date),
                    value = formatHistoryDate(day.date),
                )
            }
        }
    }
}

@Composable
private fun AchievementThumbnail(iconUrl: String?, cacheOnly: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    val context = LocalContext.current
    val model = remember(iconUrl, cacheOnly, context) {
        if (cacheOnly) ImageRequest.Builder(context).data(iconUrl)
            .networkCachePolicy(CachePolicy.DISABLED).build()
        else iconUrl
    }
    SubcomposeAsyncImage(
        model = model,
        contentDescription = null,
        modifier = modifier
            .size(20.dp)
            .clip(shape),
        loading = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
        },
        error = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
        },
    )
}

/** Shared corner radius for [DayHeaderRow] and [DayGamesBlock]. */
private val dayCardCornerRadius = 12.dp

/**
 * Rounded on every corner by default. Pass `topOnly = true` for the header when its games block is
 * showing beneath it (flat bottom), and `bottomOnly = true` for the games block itself (flat top),
 * so the header and the block read as one continuous card rather than two stacked ones.
 */
private fun dayCardShape(topOnly: Boolean = false, bottomOnly: Boolean = false): RoundedCornerShape =
    RoundedCornerShape(
        topStart = if (bottomOnly) 0.dp else dayCardCornerRadius,
        topEnd = if (bottomOnly) 0.dp else dayCardCornerRadius,
        bottomStart = if (topOnly) 0.dp else dayCardCornerRadius,
        bottomEnd = if (topOnly) 0.dp else dayCardCornerRadius,
    )

/** Width of the left-hand gutter that holds the timeline line and each game's dot. */
private val historyTimelineGutterWidth = 32.dp

/**
 * All of a day's games as one continuous card, directly beneath [DayHeaderRow] (flat top meeting
 * the header's flat bottom). A single vertical line runs down the left gutter behind every game
 * row — and past a game's sessions when it's expanded — so the whole block visibly reads as "all
 * of this belongs to this one day," rather than a stack of separate, only-slightly-indented cards.
 */
@Composable
private fun DayGamesBlock(
    date: String,
    games: List<HistoryGameGroup>,
    expandedGames: Set<Pair<String, Long>>,
    onToggleGame: (String, Long) -> Unit,
    cloudReaderConfigured: Boolean,
    reveal: HistoryReveal?,
    onRevealHandled: () -> Unit,
    onOpenGame: (Long) -> Unit,
) {
    val total = games.sumOf { it.recordedMinutes }
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    // Tracked so the line can stop exactly at the last game's dot instead of running past it to the
    // bottom of the card — recomputed on layout since an earlier game expanding shifts the last
    // dot's position down.
    var columnCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var lastDotCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Card(
        shape = dayCardShape(bottomOnly = true),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    ) {
        Text(stringResource(R.string.history_grouping_caption), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { columnCoordinates = it }
                .drawBehind {
                    val column = columnCoordinates
                    val dot = lastDotCoordinates
                    val lineEndY = if (column != null && dot != null) {
                        column.localPositionOf(dot, Offset(dot.size.width / 2f, dot.size.height / 2f)).y
                    } else {
                        size.height
                    }
                    val lineX = historyTimelineGutterWidth.toPx() / 2f
                    drawLine(
                        color = lineColor,
                        start = Offset(lineX, 0f),
                        end = Offset(lineX, lineEndY),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
                .padding(vertical = 6.dp),
        ) {
            games.forEachIndexed { index, game ->
                val gameKey = date to game.appId
                val gameExpanded = gameKey in expandedGames

                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = historyTimelineGutterWidth),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                }

                if (total > 0 && game.recordedMinutes > 0) {
                    val shareLabel = stringResource(R.string.history_day_share,
                        UiFormat.localizedMinutes(game.recordedMinutes), UiFormat.localizedMinutes(total))
                    val fraction = game.recordedMinutes.toFloat() / total
                    ProvenanceDisclosure(
                        ProvenanceFigure.DAY_SHARE, shareLabel,
                        modifier = Modifier.padding(start = historyTimelineGutterWidth, end = 12.dp)
                            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
                    ) {
                        LinearProgressIndicator(progress = { fraction },
                            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
                            drawStopIndicator = {})
                    }
                }
                GameRow(
                    game = game, expanded = gameExpanded, dotColor = lineColor,
                    onClick = { onToggleGame(date, game.appId) },
                    onDotPositioned = if (index == games.lastIndex) {
                        { lastDotCoordinates = it }
                    } else null,
                )

                if (gameExpanded) {
                    Column(
                        modifier = Modifier
                            .padding(
                                start = historyTimelineGutterWidth + 8.dp,
                                end = 12.dp,
                                bottom = 10.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (game.detailAvailable) {
                            val openLabel = stringResource(
                                R.string.activity_open_game,
                                historyGameName(game),
                            )
                            TextButton(
                                onClick = { onOpenGame(game.appId) },
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .semantics { contentDescription = openLabel },
                            ) {
                                Text(stringResource(R.string.history_game_details))
                            }
                        } else Text(stringResource(R.string.activity_detail_unavailable))
                        val funding = game.timedShares.groupBy { it.sessionId }
                        val hostIds = game.sessions.mapTo(mutableSetOf()) { it.id }
                        game.sessions.forEach { session ->
                            HistorySessionRow(session, cloudReaderConfigured,
                                reveal?.takeIf { it.date == date && it.appId == game.appId && it.sessionId == session.id },
                                onRevealHandled, funding[session.id].orEmpty().sumOf { it.minutes.toLong() })
                        }
                        game.timedShares.filter { it.sessionId !in hostIds }.forEach { share ->
                            HistoryTimedShareRow(share)
                        }
                        game.allocations.forEach { allocation ->
                            HistoryAllocationRow(allocation)
                        }
                    }
                }
            }
        }
    }
}

/** A frozen-date funded part of a real session, separated from the host row's unlinked remainder. */
@Composable
private fun HistoryTimedShareRow(share: HistoryTimedShareUi) {
    val amount = stringResource(R.string.history_timed_share, UiFormat.localizedMinutes(share.minutes))
    ProvenanceDisclosure(ProvenanceFigure.PLAYTIME, amount, evidence = share.provenance) {
        Text(amount, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun HistorySessionRow(
    session: HistorySessionUi,
    cloudReaderConfigured: Boolean,
    reveal: HistoryReveal? = null,
    onRevealHandled: () -> Unit = {},
    fundedMinutes: Long = 0,
) {
    var showExplanation by remember(session.id) { mutableStateOf(false) }
    var highlighted by remember(session.id) { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var rowSize by remember(session.id) { mutableStateOf(IntSize.Zero) }
    val navigationClearancePx = with(LocalDensity.current) { LocalNavigationClearance.current.toPx() }
    LaunchedEffect(reveal, rowSize, navigationClearancePx) {
        if (reveal != null && rowSize != IntSize.Zero) {
            bringIntoViewRequester.bringIntoView(
                Rect(0f, 0f, rowSize.width.toFloat(), rowSize.height + navigationClearancePx),
            )
            highlighted = true
            onRevealHandled()
        }
    }
    LaunchedEffect(highlighted) {
        if (highlighted) {
            kotlinx.coroutines.delay(3500L)
            highlighted = false
        }
    }
    val selectedLabel = stringResource(R.string.history_selected_session)
    val highlight = if (highlighted) Modifier
        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
        .semantics { stateDescription = selectedLabel } else Modifier
    val contribution = session.cloudContribution
    val hasMark = cloudReaderConfigured && contribution.hasRecordedContribution()
    val recovery = contribution.recoveredSharedPlay
    val timing = contribution.timingInformedSteamPlay
    val markLabel = listOfNotNull(
        if (recovery == ContributionState.FULL || recovery == ContributionState.PARTIAL) {
            stringResource(if (recovery == ContributionState.PARTIAL)
                R.string.history_cloud_recovered_partial else R.string.history_cloud_recovered)
        } else null,
        if (timing == ContributionState.FULL || timing == ContributionState.PARTIAL) {
            stringResource(if (timing == ContributionState.PARTIAL)
                R.string.history_cloud_timed_partial else R.string.history_cloud_timed)
        } else null,
    )
    val accessibilityLabel = if (markLabel.size == 2) {
        stringResource(R.string.history_cloud_both_facts, markLabel[0], markLabel[1])
    } else markLabel.singleOrNull().orEmpty()
    Row(verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(bringIntoViewRequester)
            .onSizeChanged { rowSize = it }
            .testTag(historySessionTestTag(session.id)).then(highlight).padding(4.dp)) {
        Column(Modifier.weight(1f)) {
            val label = sessionLabel(session, fundedMinutes)
            ProvenanceDisclosure(
                ProvenanceFigure.PLAYTIME, stringResource(R.string.provenance_session_playtime),
                value = UiFormat.localizedMinutes(session.minutes), evidence = session.provenance,
            ) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ProvenanceDisclosure(
                ProvenanceFigure.SESSION_START, stringResource(R.string.provenance_session_start),
                value = UiFormat.timeOfDay(session.startAt),
            )
            if (fundedMinutes > 0) Text(stringResource(R.string.history_linked_funding,
                UiFormat.localizedMinutes(fundedMinutes)), style = MaterialTheme.typography.labelSmall)
        }
        if (hasMark) {
            TextButton(
                onClick = { showExplanation = true },
                modifier = Modifier.heightIn(min = 48.dp).testTag(TAG_HISTORY_CLOUD_MARK)
                    .semantics { contentDescription = accessibilityLabel },
            ) {
                Icon(TablerIcons.Cloud, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.history_cloud_mark), modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
    if (hasMark && showExplanation) {
        ModalBottomSheet(
            onDismissRequest = { showExplanation = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.history_cloud_explanation_title),
                    style = MaterialTheme.typography.titleLarge)
                if (recovery == ContributionState.FULL || recovery == ContributionState.PARTIAL) {
                    Text(stringResource(if (recovery == ContributionState.PARTIAL)
                        R.string.history_cloud_recovered_partial_body else R.string.history_cloud_recovered_body))
                }
                if (timing == ContributionState.FULL || timing == ContributionState.PARTIAL) {
                    Text(stringResource(if (timing == ContributionState.PARTIAL)
                        R.string.history_cloud_timed_partial_body else R.string.history_cloud_timed_body))
                }
                TextButton(onClick = { showExplanation = false }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.history_measurement_help_close))
                }
            }
        }
    }
}

/**
 * One dated unknown-time allocation rendered as a leaf: its minutes and an honest "exact session
 * times unavailable" label — deliberately no clock time and no open/closed state, since the
 * allocation has neither. The `!` control explains the recovery window and this day's share.
 */
@Composable
private fun HistoryAllocationRow(allocation: HistoryAllocationUi) {
    val accessibleDescription = stringResource(
        R.string.history_allocation_accessibility,
        UiFormat.localizedMinutes(allocation.minutes),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = accessibleDescription
            }
            .testTag(historyAllocationTestTag(allocation.placementId)),
    ) {
        ProvenanceDisclosure(
            ProvenanceFigure.PLAYTIME, accessibleDescription,
            modifier = Modifier.weight(1f), evidence = allocation.provenance,
        ) {
            Text(
                stringResource(R.string.history_allocation_leaf, UiFormat.localizedMinutes(allocation.minutes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        RecoveryExplanationControl(
            shares = recoveryShares(listOf(allocation)),
            label = stringResource(R.string.recovery_explanation_indicator_label),
            modifier = Modifier.testTag(TAG_HISTORY_ESTIMATE_HELP),
        )
    }
}

/** One game's row inside [DayGamesBlock]: a dot on the timeline, its icon, name, playtime, and chevron. */
@Composable
private fun GameRow(
    game: HistoryGameGroup,
    expanded: Boolean,
    dotColor: Color,
    onClick: () -> Unit,
    onDotPositioned: ((LayoutCoordinates) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val actionLabel = stringResource(
        if (expanded) R.string.history_collapse_game else R.string.history_expand_game,
    )
    val displayName = historyGameName(game)
    val amount = UiFormat.localizedMinutes(game.recordedMinutes)
    val iconSize = 40.dp
    val gameDescription = stringResource(R.string.history_game_accessibility, displayName, amount)
    val gameStateDescription = if (expanded) {
        stringResource(R.string.history_expanded)
    } else {
        stringResource(R.string.history_collapsed)
    }
    Column(modifier.fillMaxWidth().padding(end = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = gameDescription
                    stateDescription = gameStateDescription
                }
                .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.width(historyTimelineGutterWidth),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .let { m -> onDotPositioned?.let { m.onGloballyPositioned(it) } ?: m },
                )
            }
            GameIcon(game.iconUrl, iconSize = iconSize)
            Text(
                displayName, Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
                maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
            )
            Icon(
                imageVector = if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                contentDescription = null,
            )
        }
        ProvenanceDisclosure(
            ProvenanceFigure.PLAYTIME, displayName,
            modifier = Modifier.padding(start = historyTimelineGutterWidth + iconSize + 12.dp),
            value = amount, evidence = game.provenance,
        ) {
            Text(amount, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * "~12:43 AM · 23m played" (plus "· live" while open). Deliberately an approximate *start*, not a
 * start–end range: a two-endpoint range invites subtracting them into a "duration" that can
 * legitimately disagree with the tracked minutes once Steam's own counter lags, which reads as an
 * arithmetic error rather than two honest, different measurements (see `SessionDiffer`).
 */
@Composable
private fun sessionLabel(session: HistorySessionUi, fundedMinutes: Long): String {
    val start = UiFormat.timeOfDay(session.startAt)
    val label = stringResource(
        if (session.open) R.string.history_session_live else R.string.history_session,
        start,
        UiFormat.localizedMinutes(session.minutes),
    )
    val credited = session.creditedMinutes + fundedMinutes
    return if (credited == session.minutes.toLong()) label else stringResource(
        R.string.history_session_with_day_share,
        label,
        UiFormat.localizedMinutes(credited),
    )
}

@Composable
private fun daySummary(day: HistoryDayGroup): String {
    val minutes = if (day.games.isEmpty()) day.minutesPlayed?.toLong()
        else day.activity?.recordedMinutes ?: day.games.sumOf { it.recordedMinutes }
    return if (minutes == null) stringResource(R.string.history_playtime_unknown)
        else stringResource(R.string.history_day_summary, UiFormat.localizedMinutes(minutes))
}

@Composable
private fun historyGameName(game: HistoryGameGroup): String = if (game.detailAvailable) game.name
    else stringResource(R.string.activity_app_fallback, UiFormat.count(game.appId))
