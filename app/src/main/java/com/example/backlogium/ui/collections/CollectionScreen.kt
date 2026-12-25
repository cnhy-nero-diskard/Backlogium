package com.example.backlogium.ui.collections

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.backlogium.R
import com.example.backlogium.ui.components.AboutTheseNumbers
import com.example.backlogium.ui.components.ProvenanceEntry
import com.example.backlogium.ui.components.ProvenanceSection
import com.example.backlogium.ui.components.ProvenanceFigure
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.domain.CollectionAccent
import com.example.backlogium.domain.CollectionBanner
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionPacingState
import com.example.backlogium.domain.CollectionSort
import com.example.backlogium.domain.CollectionTimeBasis
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.label
import com.example.backlogium.ui.components.AchievementProgressBadge
import com.example.backlogium.ui.components.GameHeaderBackdrop
import com.example.backlogium.ui.components.GameHeroCapsule
import com.example.backlogium.ui.components.GameIcon
import com.example.backlogium.ui.components.GameListDensityControl
import com.example.backlogium.ui.gamedetail.GameDetailOverlay
import com.example.backlogium.ui.gamedetail.GameDetailPresentation
import com.example.backlogium.ui.gamedetail.GameDetailScreen
import com.example.backlogium.ui.theme.collectionAccentColor
import com.example.backlogium.ui.theme.deadlineWarning
import com.example.backlogium.ui.util.UiFormat
import java.text.NumberFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowBack
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.CircleCheck
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DeviceGamepad
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.PlayerPlay
import compose.icons.tablericons.Plus
import compose.icons.tablericons.Search
import compose.icons.tablericons.Settings
import compose.icons.tablericons.Trash
import compose.icons.tablericons.X
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration

/**
 * Collection destination: existing collections open on a read-only overview, while creation opens
 * the management form. Customization for an existing collection is intentionally behind the
 * secondary actions menu so its games and metrics are the primary surface.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(
    onDone: () -> Unit,
    onCreateCollection: () -> Unit,
    onOpenMatchCenter: (Long) -> Unit,
    onOpenGameTags: () -> Unit,
    onOpenGameDetail: ((Long) -> Unit)? = null,
    viewModel: CollectionViewModel = hiltViewModel(),
    memberActions: CollectionMemberActionsViewModel = hiltViewModel(),
    onArchived: (com.example.backlogium.domain.DeadlineCollectionIdentity) -> Unit = { onDone() },
    archiveViewModel: DeadlineArchiveViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val removal by memberActions.state.collectAsStateWithLifecycle()
    val eligible by archiveViewModel.eligible.collectAsStateWithLifecycle()
    val finish by archiveViewModel.finish.collectAsStateWithLifecycle()
    val hidden by archiveViewModel.hiddenAppIds.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(finish.finished) { finish.finished?.let(onArchived) }
    LaunchedEffect(viewModel.collectionId) { memberActions.open(viewModel.collectionId) }
    LaunchedEffect(removal.committed) { if (removal.committed > 0) viewModel.refreshEditor() }
    var showEditor by rememberSaveable { mutableStateOf(viewModel.collectionId == 0L) }
    var restoringOverview by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var showActions by remember { mutableStateOf(false) }
    var showDeleteConfirmation by rememberSaveable { mutableStateOf(false) }
    var selectedGameAppId by rememberSaveable { mutableStateOf<Long?>(null) }
    val showingOverview = !state.isNew && !showEditor
    val openGameDetail: (Long) -> Unit = { appId ->
        onOpenGameDetail?.invoke(appId) ?: run { selectedGameAppId = appId }
    }

    BackHandler(enabled = selectedGameAppId != null) {
        selectedGameAppId = null
    }

    LaunchedEffect(state.done) {
        if (state.done) onDone()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                enabled = !restoringOverview && (state.isNew || !showEditor || !state.saving),
                onClick = {
                    if (!state.isNew && showEditor) {
                        if (restoringOverview) return@IconButton
                        restoringOverview = true
                        scope.launch {
                            try {
                                val version = viewModel.discardEditorChanges() ?: return@launch
                                snapshotFlow { state.draftVersion }.first { it >= version }
                                showEditor = false
                            } finally {
                                restoringOverview = false
                            }
                        }
                    } else {
                        onDone()
                    }
                },
            ) {
                Icon(imageVector = TablerIcons.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = when {
                    state.isNew -> "New collection"
                    showingOverview -> state.name.ifBlank { "Collection" }
                    else -> "Edit collection"
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (!state.isNew) {
                Box {
                    IconButton(onClick = { showActions = true }, enabled = !state.saving && !restoringOverview) {
                        Icon(
                            imageVector = if (showingOverview) {
                                TablerIcons.DotsVertical
                            } else {
                                TablerIcons.Settings
                            },
                            contentDescription = "Collection actions",
                        )
                    }
                    DropdownMenu(
                        expanded = showActions,
                        onDismissRequest = { showActions = false },
                    ) {
                        if (showingOverview) {
                            DropdownMenuItem(
                                text = { Text("Customize collection") },
                                onClick = {
                                    showActions = false
                                    showEditor = true
                                },
                            )
                        }
                        if (showingOverview && eligible) {
                            DropdownMenuItem(
                                text = { Text("Finish and archive") },
                                enabled = !finish.busy,
                                onClick = {
                                    showActions = false
                                    archiveViewModel.openPreview()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete collection") },
                            onClick = {
                                showActions = false
                                showDeleteConfirmation = true
                            },
                        )
                    }
                }
            }
        }

        finish.error?.let {
            Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
        }
        if (showingOverview && state.saveError == R.string.collection_delete_failed) {
            Text(stringResource(R.string.collection_delete_failed), Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.error)
            TextButton(onClick = viewModel::delete, enabled = !state.saving) {
                Text(stringResource(R.string.collection_retry_delete))
            }
        }
        if (state.loading || restoringOverview) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            if (showingOverview) {
                CollectionRoulette(
                    collectionId = state.collectionId,
                    memberActions = memberActions,
                    operable = removal.ready && !state.saving && !finish.busy,
                    onOpenGame = openGameDetail,
                    onQueueMoved = viewModel::refreshEditor,
                ) { onPickGame ->
                    CollectionOverview(
                        state = state,
                        onCustomize = { showEditor = true },
                        onDeadlineChanged = viewModel::changeDeadline,
                        onDensityChanged = viewModel::setDensity,
                        onOpenGameDetail = openGameDetail,
                        removal = removal,
                        onRemoveMember = { appId -> memberActions.remove(appId,
                            state.members.find { it.appId == appId }?.name ?: "Game", state.name) },
                        onPickGame = onPickGame,
                    )
                }
            } else {
                CollectionForm(state = state, viewModel = viewModel)
            }
        }
    }

    selectedGameAppId?.let { appId ->
        GameDetailOverlay(appId, onDismiss = { selectedGameAppId = null }) {
            GameDetailScreen(
                onCreateCollection = onCreateCollection,
                onOpenMatchCenter = onOpenMatchCenter,
                onOpenGameTags = onOpenGameTags,
                appId = appId,
                presentation = GameDetailPresentation.COLLECTION_OVERLAY,
                onRemoved = { selectedGameAppId = null },
                viewModel = hiltViewModel(key = appId.toString()),
                onDismiss = { selectedGameAppId = null },
            )
        }
    }

    finish.preview?.let {
        FinishDeadlineDialog(it.result, hidden, finish.busy, archiveViewModel::confirm, archiveViewModel::dismissPreview)
    }
    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Delete ${state.name.ifBlank { "collection" }}?") },
            text = {
                Text(
                    "This removes the collection and all of its game memberships. " +
                        "This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        viewModel.delete()
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) { Text("Cancel") }
            },
        )
    }
}

/** Read-only collection surface: members and their useful local metrics come before editing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CollectionOverview(
    state: CollectionUiState,
    onCustomize: () -> Unit,
    onDeadlineChanged: (LocalDate) -> Unit,
    onDensityChanged: (GameListDensity) -> Unit,
    onOpenGameDetail: (Long) -> Unit,
    removal: MemberRemovalState,
    onRemoveMember: (Long) -> Unit,
    onPickGame: (() -> Unit)?,
) {
    val accentColor = state.accent?.let {
        MaterialTheme.colorScheme.collectionAccentColor(it)
    } ?: MaterialTheme.colorScheme.primary
    val summarySurface = accentColor.copy(alpha = 0.12f)
        .compositeOver(MaterialTheme.colorScheme.surfaceContainer)
    val trophyProgress = trophyProgress(state.members)
    val hasFamilySharedMembers = state.members.any { it.isFamilyShared }
    val banner = state.banner ?: return
    var showDeadlinePicker by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        removal.feedback?.let { feedback ->
            item(key = "membership-feedback") {
                Text(feedback, color = if (removal.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = modeLabel(state.mode),
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                )
                if (state.mode == CollectionMode.DEADLINE_GOAL) {
                    Text(
                        text = state.targetDate?.format(dateFormatter)
                            ?.let { "Target date: $it" }
                            ?: "No deadline set",
                        style = MaterialTheme.typography.bodySmall,
                        color = deadlineUrgencyColor(banner.daysRemaining),
                    )
                }
            }
        }

        if (state.description.isNotBlank()) {
            item {
                CollectionDescription(description = state.description)
            }
        }

        if (state.mode == CollectionMode.DEADLINE_GOAL) {
            item {
                PacingDeadlinePlanCard(
                    banner = banner,
                    hasFamilySharedMembers = hasFamilySharedMembers,
                    onChangeDeadline = { showDeadlinePicker = true },
                )
            }
        } else if (collectionModePacingSectionVisible(state.mode)) {
            item {
                ModePacingCard(banner = banner, hasFamilySharedMembers = hasFamilySharedMembers)
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = summarySurface),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        CollectionMetric(
                            label = "Games",
                            value = state.members.size.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        CollectionMetric(
                            label = collectionPlaytimeMetricLabel(hasFamilySharedMembers),
                            value = UiFormat.minutes(state.members.sumOf { it.playtimeMinutes }),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(Modifier.fillMaxWidth()) {
                        CollectionMetric(
                            label = "Sessions",
                            value = state.members.sumOf { it.sessionCount }.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        CollectionMetric(
                            label = "Trophies",
                            value = trophyProgress?.let { (unlocked, total) -> "$unlocked/$total" }
                                ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (onPickGame != null) {
            item(key = "collection-roulette") {
                OutlinedButton(
                    onClick = onPickGame,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.secondary),
                ) {
                    Text(stringResource(R.string.collection_roulette_pick))
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Games in this collection",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                GameListDensityControl(
                    density = state.density,
                    onDensityChange = onDensityChanged,
                )
                Text(
                    text = "${state.members.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.members.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("No games yet", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Add games and tune this collection from Customize.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = onCustomize) {
                            Icon(
                                imageVector = TablerIcons.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Customize collection")
                        }
                    }
                }
            }
        } else {
            collectionMemberItems(
                members = state.members,
                density = state.density,
                accentColor = accentColor,
                showQueuePosition = state.mode == CollectionMode.ORDERED_QUEUE,
                onOpenGameDetail = onOpenGameDetail,
                onRemoveMember = onRemoveMember,
                removalEnabled = removal.ready && !removal.pending,
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showDeadlinePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = (banner.estimatedFitDate ?: state.targetDate)
                ?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()
                ?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDeadlinePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeadlinePicker = false
                        datePickerState.selectedDateMillis?.let { millis ->
                            // The overview is read-only except for this explicit deadline action.
                            onDeadlineChanged(
                                Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(),
                            )
                        }
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDeadlinePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/** Overview copy is bounded by default, with expansion for intentionally long descriptions. */
@Composable
private fun CollectionDescription(description: String) {
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    val expandable = description.length > 160
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("About this collection", style = MaterialTheme.typography.titleSmall)
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded || !expandable) Int.MAX_VALUE else 4,
            overflow = if (expanded || !expandable) TextOverflow.Clip else TextOverflow.Ellipsis,
        )
        if (expandable) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Show less" else "Show more")
            }
        }
    }
}

/** Deadline pacing detail driven entirely by the domain's confidence and action eligibility. */
@Composable
internal fun PacingDeadlinePlanCard(
    banner: CollectionBanner,
    hasFamilySharedMembers: Boolean,
    onChangeDeadline: () -> Unit,
) {
    val deadlineColor = deadlineUrgencyColor(banner.daysRemaining)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = TablerIcons.Clock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = deadlineColor,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Deadline",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                collectionPacingStateLabel(banner.pacingState)?.let { stateLabel ->
                    Text(
                        text = stateLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (banner.pacingState == CollectionPacingState.AT_RISK) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            DeadlinePlanSignal(
                icon = TablerIcons.Clock,
                contentDescription = "Deadline status",
                text = deadlineCountdown(banner.daysRemaining),
                color = deadlineColor,
                emphasized = true,
            )
            DeadlinePlanSignal(
                icon = TablerIcons.DeviceGamepad,
                contentDescription = "Remaining work",
                text = banner.remainingMinutes?.let { remaining ->
                    "${UiFormat.minutes(remaining)} left" +
                        if (banner.unknownDurationCount > 0) " · +${banner.unknownDurationCount} unknown" else ""
                } ?: "No ${banner.timeBasis.label()} estimate",
            )
            banner.recentTrackedPaceMinutes?.let { pace ->
                DeadlinePlanSignal(
                    icon = TablerIcons.PlayerPlay,
                    contentDescription = "Recent tracked pace",
                    text = "~${UiFormat.minutes(pace.toInt())} / active day",
                )
            }
            if (banner.pacingState == CollectionPacingState.AT_RISK) {
                banner.requiredMinutesPerActiveDay?.let { required ->
                    DeadlinePlanSignal(
                        icon = TablerIcons.PlayerPlay,
                        contentDescription = "Required pace",
                        text = "Need ~${UiFormat.minutes(required.toInt())} / active day",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                banner.capacityMarginMinutes?.takeIf { it < 0.0 }?.let { margin ->
                    DeadlinePlanSignal(
                        icon = TablerIcons.Clock,
                        contentDescription = "Capacity shortfall",
                        text = "${UiFormat.minutes(abs(margin.toInt()))} short",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                banner.projectedCapacityMinutes?.let { capacity ->
                    DeadlinePlanSignal(
                        icon = TablerIcons.PlayerPlay,
                        contentDescription = "Projected capacity",
                        text = "~${UiFormat.minutes(capacity.toInt())} capacity",
                    )
                }
            }
            when (banner.pacingState) {
                com.example.backlogium.domain.CollectionPacingState.AT_RISK -> banner.estimatedFitDate?.let { date ->
                    Text(
                        text = "Suggested: ${date.format(dateFormatter)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                com.example.backlogium.domain.CollectionPacingState.LEARNING -> {
                    val activeDaysNeeded = learningDeadlineActiveDaysNeeded(
                        remainingMinutes = banner.remainingMinutes,
                        recentTrackedPaceMinutes = banner.recentTrackedPaceMinutes,
                    )
                    Text(
                        text = activeDaysNeeded?.let { activeDays ->
                            "Provisional: ~$activeDays active play " +
                                "${if (activeDays == 1) "day" else "days"}."
                        } ?: "Track more completed play days for a pace estimate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                com.example.backlogium.domain.CollectionPacingState.INCOMPLETE_DATA -> Text(
                    text = "${banner.unknownDurationCount} estimate${if (banner.unknownDurationCount == 1) "" else "s"} missing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> Unit
            }
            PaceDisclosure(banner, hasFamilySharedMembers)
            if (collectionDeadlineActionVisible(banner)) {
                OutlinedButton(onClick = onChangeDeadline) { Text("Change deadline") }
            }
        }
    }
}

@Composable
private fun DeadlinePlanSignal(
    icon: ImageVector,
    contentDescription: String,
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    emphasized: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(16.dp),
            tint = color,
        )
        Text(
            text = text,
            style = if (emphasized) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}

@Composable
private fun deadlineUrgencyColor(daysRemaining: Long?): Color = when (deadlineUrgency(daysRemaining)) {
    DeadlineUrgency.NORMAL -> MaterialTheme.colorScheme.onSurfaceVariant
    DeadlineUrgency.SOON -> MaterialTheme.colorScheme.deadlineWarning
    DeadlineUrgency.DUE_OR_PAST -> MaterialTheme.colorScheme.error
}

private fun deadlineCountdown(daysRemaining: Long?): String = when {
    daysRemaining == null -> "No deadline"
    daysRemaining < 0 -> "${abs(daysRemaining)}d overdue"
    daysRemaining == 0L -> "Due today"
    else -> "${daysRemaining}d left"
}

@Composable
private fun ModePacingCard(banner: CollectionBanner, hasFamilySharedMembers: Boolean) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.provenance_personal_pace), style = MaterialTheme.typography.titleSmall)
            collectionPacingStateLabel(banner.pacingState)?.let { stateLabel ->
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (banner.pacingState == CollectionPacingState.AT_RISK) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            banner.recentTrackedPaceMinutes?.let { pace ->
                Text(
                    text = stringResource(R.string.provenance_recent_pace, UiFormat.localizedMinutes(pace.toInt())),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (banner.pacingState) {
                com.example.backlogium.domain.CollectionPacingState.ON_TRACK -> {
                    if (banner.mode == CollectionMode.COMPLETION_GOAL) {
                        Text(
                            text = banner.completionHorizonDate?.let {
                                "Approximate completion: ${it.format(dateFormatter)}."
                            } ?: "All known completion work is done.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        banner.nextGameHorizonDate?.let { date ->
                            Text(
                                text = "Next game: approximately by ${date.format(dateFormatter)}.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        banner.queueHorizonDate?.let { date ->
                            Text(
                                text = "Whole queue: approximately by ${date.format(dateFormatter)}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                com.example.backlogium.domain.CollectionPacingState.LEARNING -> Text(
                    text = "Backlogium is learning from tracked activity; horizon is not definitive yet.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                com.example.backlogium.domain.CollectionPacingState.INCOMPLETE_DATA -> {
                    Text(
                        text = "${banner.unknownDurationCount} Completionist estimate${if (banner.unknownDurationCount == 1) "" else "s"} missing; horizon is incomplete.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (banner.mode == CollectionMode.ORDERED_QUEUE) {
                        banner.nextGameHorizonDate?.let { date ->
                            Text(
                                text = "Next game: approximately by ${date.format(dateFormatter)}.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                com.example.backlogium.domain.CollectionPacingState.AT_RISK -> Text(
                    text = "The current plan needs more tracked capacity than expected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                null -> Unit
            }
            PaceDisclosure(banner, hasFamilySharedMembers)
        }
    }
}

/**
 * The pace card's single explanation. It sits after the confidence state so learning, reliable and
 * missing-estimate messages keep leading, and names every input the forecast used.
 */
@Composable
private fun PaceDisclosure(banner: CollectionBanner, hasFamilySharedMembers: Boolean) {
    val deadline = banner.mode == CollectionMode.DEADLINE_GOAL
    val basis = if (deadline) banner.timeBasis else CollectionTimeBasis.COMPLETIONIST
    val basisName = stringResource(when (basis) {
        CollectionTimeBasis.MAIN_STORY -> R.string.provenance_main_story
        CollectionTimeBasis.MAIN_EXTRA -> R.string.provenance_main_extra
        CollectionTimeBasis.COMPLETIONIST -> R.string.provenance_completionist
        CollectionTimeBasis.ALL_STYLES -> R.string.provenance_all_styles
    })
    val details = buildList {
        add(stringResource(R.string.provenance_pace_basis, basisName))
        if (hasFamilySharedMembers) add(stringResource(R.string.provenance_pace_shared))
        banner.remainingMinutes?.let {
            add(stringResource(R.string.provenance_pace_work, UiFormat.localizedMinutes(it)))
        }
        banner.recentTrackedPaceMinutes?.let {
            add(stringResource(R.string.provenance_recent_pace, UiFormat.localizedMinutes(it.toInt())))
        }
        banner.pacingForecast?.let {
            val range = UiFormat.dateRange(it.startDate, it.endDate)
            val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
            add(stringResource(R.string.provenance_pace_capacity, range,
                number.format(it.expectedActiveDays), UiFormat.localizedMinutes(it.expectedGamingMinutes.toLong())))
        }
    }
    AboutTheseNumbers(
        listOf(
            ProvenanceSection(
                R.string.provenance_section_pace,
                listOf(ProvenanceEntry(if (deadline) ProvenanceFigure.DEADLINE_PACE else ProvenanceFigure.PACE, details = details)),
            ),
        ),
    )
}

@Composable
private fun CollectionMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = value, style = MaterialTheme.typography.titleMedium)
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CollectionCompletionProgress(member: CollectionMemberUi) {
    val completionist = member.completionistMinutes ?: return
    if (completionist <= 0) return
    val percent = (member.playtimeMinutes.toLong() * 100 / completionist).toInt()
    val fraction = (member.playtimeMinutes.toFloat() / completionist.toFloat()).coerceIn(0f, 1f)
    val description = stringResource(
        R.string.library_completion_progress,
        UiFormat.localizedMinutes(member.playtimeMinutes),
        UiFormat.localizedMinutes(completionist),
    )
    Spacer(Modifier.height(4.dp))
    androidx.compose.material3.LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        text = "$percent%",
        modifier = Modifier.semantics { contentDescription = description },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Explains the rule that placed a member in the derived Completed collection. */
@Composable
private fun CollectionCompletionBasis(member: CollectionMemberUi) {
    val label = when (member.completionBasis) {
        com.example.backlogium.domain.CompletionBasis.ACHIEVEMENTS ->
            "Completed by achievements"
        com.example.backlogium.domain.CompletionBasis.PLAYTIME ->
            "Completed by playtime"
        null -> return
    }
    Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

internal fun LazyListScope.collectionMemberItems(
    members: List<CollectionMemberUi>,
    density: GameListDensity,
    accentColor: Color,
    showQueuePosition: Boolean,
    onOpenGameDetail: (Long) -> Unit,
    onRemoveMember: ((Long) -> Unit)? = null,
    removalEnabled: Boolean = true,
) {
    if (!density.isGrid) {
        members.forEachIndexed { index, member ->
            item(key = "collection-member-${member.appId}") {
                Column {
                    CollectionGameCard(
                        member = member,
                        accentColor = accentColor,
                        position = index,
                        showQueuePosition = showQueuePosition,
                        density = density,
                        onOpenGameDetail = onOpenGameDetail,
                    )
                    onRemoveMember?.let { action ->
                        CollectionMemberRemoveAction(member.name, removalEnabled) { action(member.appId) }
                    }
                }
            }
        }
        return
    }

    members.chunked(density.columns).forEachIndexed { rowIndex, row ->
        item(key = "collection-grid-row-$rowIndex-${row.firstOrNull()?.appId ?: 0}") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEachIndexed { offset, member ->
                    Column(Modifier.weight(1f)) {
                        CollectionGameTile(
                            member = member,
                            accentColor = accentColor,
                            position = rowIndex * density.columns + offset,
                            showQueuePosition = showQueuePosition,
                            density = density,
                            modifier = Modifier.fillMaxWidth(),
                            onOpenGameDetail = onOpenGameDetail,
                        )
                        onRemoveMember?.let { action ->
                            CollectionMemberRemoveAction(member.name, removalEnabled) { action(member.appId) }
                        }
                    }
                }
                repeat(density.columns - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CollectionMemberRemoveAction(name: String, enabled: Boolean, onRemove: () -> Unit) {
    TextButton(onClick = onRemove, enabled = enabled,
        modifier = Modifier.semantics { contentDescription = "Remove $name from this collection" }) {
        Text("Remove from this collection")
    }
}

@Composable
private fun CollectionGameCard(
    member: CollectionMemberUi,
    accentColor: Color,
    position: Int,
    showQueuePosition: Boolean,
    density: GameListDensity,
    onOpenGameDetail: (Long) -> Unit,
) {
    val cardSurface = accentColor.copy(alpha = 0.08f)
        .compositeOver(MaterialTheme.colorScheme.surfaceContainer)
    Card(
        onClick = { onOpenGameDetail(member.appId) },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .semantics {
                contentDescription = "Open ${member.name} details"
            },
        colors = CardDefaults.cardColors(containerColor = cardSurface),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            GameHeaderBackdrop(
                headerUrl = member.headerUrl,
                fallbackUrls = SteamIconMapper.coverUrls(member.appId),
                modifier = Modifier.matchParentSize(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .heightIn(min = 88.dp)
                        .background(accentColor),
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Unconditional: GameIcon's own themed placeholder covers a null/blank icon
                    // (e.g. a family-shared game, whose small icon hash Steam never reports for a
                    // game the player doesn't own) rather than the row silently losing its
                    // thumbnail (fix-shared-game-achievement-visibility follow-up).
                    Box {
                        GameIcon(iconUrl = member.iconUrl.orEmpty(), iconSize = 56.dp)
                        CurrentPlayingDot(
                            isCurrentlyPlaying = member.isCurrentlyPlaying,
                            modifier = Modifier.align(Alignment.TopEnd),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = member.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                        )
                        if (density.showsPlaytime) {
                            Text(
                                text = "${collectionPlaytimeText(member, includePlayedLabel = true)} · " +
                                    sessionLabel(member.sessionCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (density.showsCompletionProgress) {
                            CollectionCompletionProgress(member)
                        }
                        CollectionCompletionBasis(member)
                        if (density.showsAchievementCount) {
                            AchievementProgressBadge(member.achievementsUnlocked, member.achievementsTotal)
                        }
                        if (showQueuePosition) {
                            Text(
                                text = "#${position + 1} in queue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionGameTile(
    member: CollectionMemberUi,
    accentColor: Color,
    position: Int,
    showQueuePosition: Boolean,
    density: GameListDensity,
    modifier: Modifier = Modifier,
    onOpenGameDetail: (Long) -> Unit,
) {
    // Grid cells use Steam's portrait hero_capsule artwork; the wide header-art treatment remains
    // reserved for horizontal cards.
    val compact = density == GameListDensity.COMPACT_GRID
    val tileShape = RoundedCornerShape(18.dp)
    val heroShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    val cardSurface = accentColor.copy(alpha = 0.08f)
        .compositeOver(MaterialTheme.colorScheme.surfaceContainer)
    Card(
        onClick = { onOpenGameDetail(member.appId) },
        modifier = modifier
            .padding(vertical = 4.dp)
            // Matches the Library tile: GRID grew by the achievement-count line rather than
            // squeezing the hero capsule or the name.
            .aspectRatio(if (compact) 0.62f else 0.56f)
            .semantics {
                contentDescription = "Open ${member.name} details"
            },
        shape = tileShape,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = cardSurface),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant, heroShape)
                    .clip(heroShape),
            ) {
                GameHeroCapsule(
                    heroCapsuleUrl = member.heroCapsuleUrl,
                    fallbackUrls = SteamIconMapper.coverUrls(member.appId, portrait = true),
                    modifier = Modifier.matchParentSize(),
                    shape = heroShape,
                )
                CurrentPlayingDot(
                    isCurrentlyPlaying = member.isCurrentlyPlaying,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (density.showsPlaytime) {
                    Text(
                        text = collectionPlaytimeText(member),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (density.showsCompletionProgress) {
                    CollectionCompletionProgress(member)
                }
                CollectionCompletionBasis(member)
                // The ladder is a property of the density, not of the surface: the achievement
                // count reaches the least dense grid here for the same reason it does in the
                // Library.
                if (density.showsAchievementCount) {
                    AchievementProgressBadge(member.achievementsUnlocked, member.achievementsTotal)
                }
                if (showQueuePosition) {
                    Text(
                        text = "#${position + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentPlayingDot(isCurrentlyPlaying: Boolean, modifier: Modifier = Modifier) {
    if (!isCurrentlyPlaying) return
    Box(
        modifier = modifier
            .size(10.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
    )
}

private fun trophyProgress(members: List<CollectionMemberUi>): Pair<Int, Int>? {
    val withData = members.filter {
        it.achievementsUnlocked != null && it.achievementsTotal != null
    }
    if (withData.isEmpty()) return null
    return withData.sumOf { it.achievementsUnlocked!! } to
        withData.sumOf { it.achievementsTotal!! }
}

private fun sessionLabel(count: Int): String = when (count) {
    1 -> "1 session"
    else -> "$count sessions"
}

internal fun collectionPlaytimeMetricLabel(hasFamilySharedMembers: Boolean): String =
    if (hasFamilySharedMembers) "Played (includes observed shared time)" else "Played"

private fun collectionPlaytimeText(
    member: CollectionMemberUi,
    includePlayedLabel: Boolean = false,
): String {
    val suffix = when {
        member.isFamilyShared -> " observed"
        includePlayedLabel -> " played"
        else -> ""
    }
    return UiFormat.minutes(member.playtimeMinutes) + suffix
}

/** Actions raised by the stateless collection management form renderer. */
data class CollectionFormActions(
    val onNameChanged: (String) -> Unit = {},
    val onDescriptionChanged: (String) -> Unit = {},
    val onModeChanged: (CollectionMode) -> Unit = {},
    val onSortChanged: (CollectionSort) -> Unit = {},
    val onTargetDateChanged: (LocalDate?) -> Unit = {},
    val onTimeBasisChanged: (CollectionTimeBasis) -> Unit = {},
    val onAccentChanged: (CollectionAccent?) -> Unit = {},
    val onRemoveGame: (Long) -> Unit = {},
    val onMoveMember: (Int, Int) -> Unit = { _, _ -> },
    val onToggleMemberDone: (Long) -> Unit = {},
    val onAddGame: (Long) -> Unit = {},
    val onSave: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetryDelete: () -> Unit = {},
)

/** The management form: name, mode, sort, deadline, members, add-games, save/delete. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CollectionForm(
    state: CollectionUiState,
    viewModel: CollectionViewModel,
) {
    CollectionFormContent(
        state = state,
        actions = CollectionFormActions(
            onNameChanged = viewModel::setName,
            onDescriptionChanged = viewModel::setDescription,
            onModeChanged = viewModel::setMode,
            onSortChanged = viewModel::setSort,
            onTargetDateChanged = viewModel::setTargetDate,
            onTimeBasisChanged = viewModel::setTimeBasis,
            onAccentChanged = viewModel::setAccent,
            onRemoveGame = viewModel::removeGame,
            onMoveMember = viewModel::moveMember,
            onToggleMemberDone = viewModel::toggleMemberDone,
            onAddGame = viewModel::addGame,
            onSave = viewModel::save,
            onRefresh = viewModel::refreshEditor,
            onRetryDelete = viewModel::delete,
        ),
    )
}

/** Stateless form renderer used by the screen and by behavior-focused Compose tests. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CollectionFormContent(
    state: CollectionUiState,
    actions: CollectionFormActions,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedGenreIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var showGenreSheet by rememberSaveable { mutableStateOf(false) }
    var showAdvancedSettings by rememberSaveable { mutableStateOf(false) }
    val formListState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }
    var searchHasFocus by remember { mutableStateOf(false) }

    val memberIds = remember(state.members) { state.members.mapTo(mutableSetOf()) { it.appId } }
    val selectedGenreSet = selectedGenreIds.toSet()
    val genreCatalog = remember(state.libraryGames) { genreFilterCatalog(state.libraryGames) }
    val filteredAddables = remember(state.libraryGames, memberIds, query, selectedGenreIds) {
        filterAddableGames(state.libraryGames, memberIds, query, selectedGenreSet)
    }

    // Scaffold has already reserved the navigation-bar portion in the NavHost's inner padding.
    // Consume that shell-owned portion here so the form's imePadding adds only the keyboard
    // delta, rather than reserving the shared bottom inset twice.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("collection-form")
            .consumeWindowInsets(WindowInsets.navigationBars),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 16.dp)
                .testTag("collection-form-list"),
            state = formListState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.saveError?.let { error ->
                item(key = "save-error") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(stringResource(error), color = MaterialTheme.colorScheme.error)
                        if (error == R.string.collection_delete_failed) {
                            TextButton(onClick = actions.onRetryDelete, enabled = !state.saving) {
                                Text(stringResource(R.string.collection_retry_delete))
                            }
                        } else {
                            TextButton(onClick = actions.onRefresh, enabled = !state.saving) {
                                Text("Refresh editor")
                            }
                        }
                    }
                }
            }
            item(key = "games-heading") { SectionLabel("Games") }
            if (state.members.isEmpty()) {
                item(key = "no-members") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("No games yet", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Add games below to build the collection's banner.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            itemsIndexed(
                items = state.members,
                key = { _, member -> member.appId },
            ) { index, member ->
                MemberRow(
                    member = member,
                    index = index,
                    count = state.members.size,
                    reorderable = state.mode == CollectionMode.ORDERED_QUEUE,
                    showDoneToggle = state.mode == CollectionMode.ORDERED_QUEUE,
                    onRemove = { actions.onRemoveGame(member.appId) },
                    onMoveUp = { actions.onMoveMember(index, index - 1) },
                    onMoveDown = { actions.onMoveMember(index, index + 1) },
                    onToggleDone = { actions.onToggleMemberDone(member.appId) },
                )
            }

            item(key = "name") {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = actions.onNameChanged,
                    label = { Text("Name") },
                    placeholder = { Text("e.g. Clear the backlog") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection-name"),
                    enabled = !state.saving,
                )
            }

            item(key = "description") {
                OutlinedTextField(
                    value = state.description,
                    onValueChange = actions.onDescriptionChanged,
                    label = { Text("Description") },
                    placeholder = { Text("What is this collection for?") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.saving,
                )
            }

            item(key = "mode") {
                SectionLabel("Mode")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CollectionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.mode == mode,
                            onClick = { actions.onModeChanged(mode) },
                            label = { Text(modeLabel(mode)) },
                            enabled = !state.saving,
                        )
                    }
                }
            }

            val sortOptions = sortOptions(state.mode)
            if (sortOptions.isNotEmpty()) {
                item(key = "sort") {
                    SectionLabel("Order")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sortOptions.forEach { sort ->
                            FilterChip(
                                selected = state.sort == sort,
                                onClick = { actions.onSortChanged(sort) },
                                label = { Text(sortLabel(sort)) },
                                enabled = !state.saving,
                            )
                        }
                    }
                }
            }

            item(key = "advanced-toggle") {
                TextButton(
                    onClick = { showAdvancedSettings = !showAdvancedSettings },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = if (showAdvancedSettings) {
                            TablerIcons.ChevronUp
                        } else {
                            TablerIcons.ChevronDown
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (showAdvancedSettings) "Hide additional settings" else "More settings")
                }
            }

            if (showAdvancedSettings && state.mode == CollectionMode.DEADLINE_GOAL) {
                item(key = "deadline") {
                    SectionLabel("Target date")
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = state.targetDate?.format(dateFormatter) ?: "No deadline set",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            TextButton(onClick = { showDatePicker = true }) { Text("Pick") }
                            if (state.targetDate != null) {
                                TextButton(onClick = { actions.onTargetDateChanged(null) }) { Text("Clear") }
                            }
                        }
                    }
                }

                item(key = "time-basis") {
                    SectionLabel("Time estimate basis")
                    Text(
                        text = "Choose which HowLongToBeat length Backlogium uses to check the deadline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CollectionTimeBasis.entries.forEach { basis ->
                            FilterChip(
                                selected = state.timeBasis == basis,
                                onClick = { actions.onTimeBasisChanged(basis) },
                                label = { Text(basis.label()) },
                                enabled = !state.saving,
                            )
                        }
                    }
                }
            }

            if (showAdvancedSettings) {
                item(key = "accent") {
                    SectionLabel("Accent")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AccentChip(
                            label = "Default",
                            selected = state.accent == null,
                            onClick = { actions.onAccentChanged(null) },
                        )
                        CollectionAccent.entries.forEach { accent ->
                            AccentChip(
                                label = accentLabel(accent),
                                selected = state.accent == accent,
                                onClick = { actions.onAccentChanged(accent) },
                                accentColor = MaterialTheme.colorScheme.collectionAccentColor(accent),
                            )
                        }
                    }
                }
            }

            item(key = "add-games-search") {
                SectionLabel("Add games")
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search library") },
                    leadingIcon = {
                        Icon(
                            imageVector = TablerIcons.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection-add-search")
                        .focusRequester(searchFocusRequester)
                        .onFocusChanged { searchHasFocus = it.isFocused },
                    enabled = !state.saving,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showGenreSheet = true },
                        enabled = !state.saving && genreCatalog.isNotEmpty(),
                    ) {
                        Text(if (selectedGenreIds.isEmpty()) "Genres" else "Genres (${selectedGenreIds.size})")
                    }
                    if (selectedGenreIds.isNotEmpty()) {
                        TextButton(onClick = { selectedGenreIds = emptyList() }, enabled = !state.saving) {
                            Text("Clear genres")
                        }
                    }
                }
                if (selectedGenreIds.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        genreCatalog.filter { it.id in selectedGenreSet }.forEach { genre ->
                            FilterChip(
                                selected = true,
                                onClick = { selectedGenreIds = selectedGenreIds - genre.id },
                                label = { Text(genre.label) },
                                enabled = !state.saving,
                            )
                        }
                    }
                }
            }

            if (filteredAddables.isEmpty() && state.addableGames.isNotEmpty()) {
                item(key = "no-matches") {
                    Text(
                        text = "No games match your search.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(
                items = filteredAddables,
                key = { it.appId },
            ) { game ->
                AddGameRow(
                    game = game,
                    onAdd = {
                        // Only restore focus when this edit session was already using the search
                        // field. An off-screen LazyColumn item has no focus node to request.
                        if (searchHasFocus) {
                            runCatching { searchFocusRequester.requestFocus() }
                        }
                        actions.onAddGame(game.appId)
                    },
                    enabled = !state.saving,
                )
            }

            if (state.addableGames.isEmpty()) {
                item(key = "no-addables") {
                    Text(
                        text = "Every library game is already in this collection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Clearance for the floating save button so the last rows stay reachable.
            item(key = "save-clearance") { Spacer(Modifier.height(88.dp)) }
        }

        FloatingActionButton(
            onClick = { if (state.name.isNotBlank()) actions.onSave() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .imePadding()
                .padding(16.dp)
                .semantics {
                    if (state.name.isBlank()) disabled()
                }
                .testTag("collection-save"),
            containerColor = if (state.name.isBlank()) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            },
            contentColor = if (state.name.isBlank()) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onPrimary
            },
        ) {
            Icon(imageVector = TablerIcons.Check, contentDescription = "Save collection")
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.targetDate
                ?.atStartOfDay(ZoneOffset.UTC)
                ?.toInstant()
                ?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDatePicker = false
                        datePickerState.selectedDateMillis?.let { millis ->
                            actions.onTargetDateChanged(
                                Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(),
                            )
                        }
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showGenreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGenreSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                Text("Filter by genres", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                genreCatalog.forEach { genre ->
                    FilterChip(
                        selected = genre.id in selectedGenreSet,
                        onClick = {
                            selectedGenreIds = if (genre.id in selectedGenreSet) {
                                selectedGenreIds - genre.id
                            } else {
                                selectedGenreIds + genre.id
                            }
                        },
                        label = { Text(genre.label) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}


/** Section heading inside the form column. */
@Composable
private fun SectionLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun AccentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentColor: Color? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                accentColor?.let { color ->
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(12.dp)
                            .background(color, CircleShape),
                    )
                }
                Text(label)
            }
        },
    )
}

private fun accentLabel(accent: CollectionAccent): String = when (accent) {
    CollectionAccent.STEEL_BLUE -> "Steel blue"
    CollectionAccent.VIOLET -> "Violet"
    CollectionAccent.SAGE -> "Sage"
    CollectionAccent.SLATE -> "Slate"
    CollectionAccent.TEAL -> "Teal"
    CollectionAccent.ROSE -> "Rose"
    CollectionAccent.CORAL -> "Coral"
}

/** One member row: game icon + name, optional done toggle (queue), move up/down, and remove. */
@Composable
private fun MemberRow(
    member: CollectionMemberUi,
    index: Int,
    count: Int,
    reorderable: Boolean,
    showDoneToggle: Boolean,
    onRemove: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleDone: () -> Unit,
) {
    val cardColor = if (member.done) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surface
    }
    val textColor = if (member.done) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardColor),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            GameHeaderBackdrop(
                headerUrl = member.headerUrl,
                fallbackUrls = SteamIconMapper.coverUrls(member.appId),
                modifier = Modifier.matchParentSize(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            // Unconditional: GameIcon's own themed placeholder covers a null/blank icon (e.g. a
            // family-shared game, whose small icon hash Steam never reports for a game the
            // player doesn't own) rather than the row silently losing its thumbnail
            // (fix-shared-game-achievement-visibility follow-up).
            GameIcon(iconUrl = member.iconUrl.orEmpty())
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = member.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    color = textColor,
                    textDecoration = if (member.done) TextDecoration.LineThrough else null,
                )
                if (reorderable) {
                    Text(
                        text = "#${index + 1} in queue",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (showDoneToggle) {
                IconButton(onClick = onToggleDone) {
                    Icon(
                        imageVector = TablerIcons.CircleCheck,
                        contentDescription = if (member.done) "Mark not done" else "Mark done",
                        tint = if (member.done) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            if (reorderable) {
                IconButton(onClick = onMoveUp, enabled = index > 0) {
                    Icon(
                        imageVector = TablerIcons.ChevronUp,
                        contentDescription = "Move up",
                    )
                }
                IconButton(onClick = onMoveDown, enabled = index < count - 1) {
                    Icon(
                        imageVector = TablerIcons.ChevronDown,
                        contentDescription = "Move down",
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = TablerIcons.X,
                    contentDescription = "Remove ${member.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            }
        }
    }
}

/** One addable library game: tap to add it to the collection. */
@Composable
private fun AddGameRow(
    game: com.example.backlogium.data.repo.LibraryGame,
    onAdd: () -> Unit,
    enabled: Boolean,
) {
    Card(
        onClick = onAdd,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            GameHeaderBackdrop(
                headerUrl = game.headerUrl,
                // The whole-library picker keeps its original one-candidate budget unless
                // a saved override needs to fall back to that original header.
                fallbackUrls = if (game.artworkVariant != null)
                    listOf(SteamIconMapper.headerUrl(game.appId)) else emptyList(),
                modifier = Modifier.matchParentSize(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            GameIcon(iconUrl = game.iconUrl)
            Spacer(Modifier.width(12.dp))
            Text(
                text = game.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = TablerIcons.Plus,
                contentDescription = "Add ${game.name}",
                tint = MaterialTheme.colorScheme.primary,
            )
            }
        }
    }
}

/** The sort selections offered per mode: name plus the mode's own metric (manual is queue-only). */
private fun sortOptions(mode: CollectionMode): List<CollectionSort> = when (mode) {
    CollectionMode.BASIC -> listOf(CollectionSort.NAME)
    CollectionMode.COMPLETION_GOAL -> listOf(CollectionSort.NAME, CollectionSort.COMPLETION_FRACTION)
    CollectionMode.DEADLINE_GOAL -> listOf(CollectionSort.NAME, CollectionSort.COMPLETION_FRACTION)
    CollectionMode.ORDERED_QUEUE -> emptyList()
}

/** User-facing mode names — the code names stay distinct (label/identifier trade-off). */
private fun modeLabel(mode: CollectionMode): String = when (mode) {
    CollectionMode.BASIC -> "Basic list"
    CollectionMode.COMPLETION_GOAL -> "Completion goal"
    CollectionMode.DEADLINE_GOAL -> "Deadline goal"
    CollectionMode.ORDERED_QUEUE -> "Ordered queue"
}

private fun sortLabel(sort: CollectionSort): String = when (sort) {
    CollectionSort.NAME -> "Name"
    CollectionSort.COMPLETION_FRACTION -> "Progress"
    CollectionSort.MANUAL_SEQUENCE -> "Manual"
    CollectionSort.UNAVAILABLE -> "Default"
}

private val dateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
