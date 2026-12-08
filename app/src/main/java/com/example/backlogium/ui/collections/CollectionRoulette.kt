package com.example.backlogium.ui.collections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.CollectionMode
import com.example.backlogium.domain.CollectionRoulettePick
import com.example.backlogium.domain.CollectionRoulettePool
import com.example.backlogium.domain.MoveNextResult
import com.example.backlogium.ui.util.HapticIntent
import com.example.backlogium.ui.util.HapticPlayer
import com.example.backlogium.ui.util.rememberHaptics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.random.Random

private data class RouletteVisit(val pick: CollectionRoulettePick?, val invalidated: Boolean = false) {
    val visiblePick: CollectionRoulettePick? get() = pick?.takeUnless { invalidated }

    fun revalidate(pool: CollectionRoulettePool?): RouletteVisit {
        val appId = visiblePick?.game?.appId ?: return this
        return if (pool?.eligible?.any { it.appId == appId } == true) this else copy(invalidated = true)
    }
}

internal data class RouletteFeedback(@get:StringRes val message: Int, val error: Boolean = false)

@Composable
internal fun CollectionRoulette(
    collectionId: Long,
    memberActions: CollectionMemberActionsViewModel,
    operable: Boolean,
    onOpenGame: (Long) -> Unit,
    onQueueMoved: () -> Unit,
    haptics: HapticPlayer = rememberHaptics(),
    nextIndex: (Int) -> Int = Random.Default::nextInt,
    readPool: suspend () -> CollectionRoulettePool? = { memberActions.roulettePool(collectionId) },
    overview: @Composable ((() -> Unit)?) -> Unit,
) {
    var pool by remember(collectionId) { mutableStateOf<CollectionRoulettePool?>(null) }
    var visit by remember(collectionId) { mutableStateOf<RouletteVisit?>(null) }
    var feedback by remember(collectionId) { mutableStateOf<RouletteFeedback?>(null) }
    var busy by remember(collectionId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun updatePool(current: CollectionRoulettePool?) {
        pool = current
        val previous = visit ?: return
        val updated = previous.revalidate(current)
        if (!previous.invalidated && updated.invalidated) feedback = null
        visit = updated
    }

    LaunchedEffect(collectionId, memberActions) {
        memberActions.observeRoulettePool(collectionId).collect { updatePool(it) }
    }

    fun runAction(@StringRes failure: Int, appId: Long? = null, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        feedback = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (appId == null || visit?.visiblePick?.game?.appId == appId) {
                    if (visit == null) visit = RouletteVisit(null)
                    feedback = RouletteFeedback(failure, error = true)
                }
            } finally {
                busy = false
            }
        }
    }

    fun spin() = runAction(R.string.collection_roulette_read_failed) {
        // Read the current revision at reveal. The pick carries the disclosure for that spin.
        val current = readPool()
        updatePool(current)
        if (current?.canSpin == true) {
            visit = RouletteVisit(current.spin(visit?.pick?.game?.appId, nextIndex))
        } else if (visit == null) {
            visit = RouletteVisit(null)
        }
    }

    val canSpin = operable && pool?.canSpin == true
    overview(if (canSpin) ::spin else null)
    visit?.let { result ->
        CollectionRouletteDialog(
            pick = result.visiblePick,
            canSpin = canSpin,
            canMoveNext = operable && pool?.mode == CollectionMode.ORDERED_QUEUE,
            busy = busy,
            feedback = feedback,
            onSpin = ::spin,
            onOpenGame = { appId ->
                runAction(R.string.collection_roulette_read_failed, appId) {
                    updatePool(readPool())
                    if (visit?.visiblePick?.game?.appId == appId) {
                        visit = null
                        onOpenGame(appId)
                    }
                }
            },
            onMoveNext = moveNext@{ appId ->
                if (visit?.visiblePick?.game?.appId != appId) return@moveNext
                runAction(R.string.collection_roulette_move_failed, appId) {
                    val message = when (memberActions.moveNext(collectionId, appId)) {
                        MoveNextResult.MOVED -> {
                            haptics.play(HapticIntent.Confirm)
                            onQueueMoved()
                            R.string.collection_roulette_moved
                        }
                        MoveNextResult.ALREADY_NEXT -> R.string.collection_roulette_already_next
                        MoveNextResult.INELIGIBLE -> {
                            updatePool(readPool())
                            feedback = RouletteFeedback(R.string.collection_roulette_changed, error = true)
                            return@runAction
                        }
                    }
                    if (visit?.visiblePick?.game?.appId == appId) feedback = RouletteFeedback(message)
                }
            },
            onDismiss = { if (!busy) visit = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CollectionRouletteDialog(
    pick: CollectionRoulettePick?,
    canSpin: Boolean,
    canMoveNext: Boolean,
    busy: Boolean,
    feedback: RouletteFeedback?,
    onSpin: () -> Unit,
    onOpenGame: (Long) -> Unit,
    onMoveNext: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val textButtonColors = ButtonDefaults.textButtonColors(contentColor = colors.secondary)
    val actionModifier = Modifier.heightIn(min = 48.dp)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collection_roulette_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (pick != null) {
                    Text(
                        text = pick.game.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                    Text(pluralStringResource(R.plurals.collection_roulette_sampled, pick.sampledCount, pick.sampledCount))
                    if (pick.doneCount > 0) {
                        Text(pluralStringResource(R.plurals.collection_roulette_excluded_done, pick.doneCount, pick.doneCount))
                    }
                    if (pick.unavailableCount > 0) {
                        Text(pluralStringResource(R.plurals.collection_roulette_excluded_unavailable,
                            pick.unavailableCount, pick.unavailableCount))
                    }
                    if (pick.previousExcluded) Text(stringResource(R.string.collection_roulette_excluded_previous))
                }
                val message = feedback ?: if (pick == null) RouletteFeedback(R.string.collection_roulette_changed) else null
                message?.let {
                    Text(
                        text = stringResource(it.message),
                        color = if (it.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            ) {
                if (pick != null) {
                    Button(
                        onClick = { onOpenGame(pick.game.appId) },
                        modifier = actionModifier,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onSecondary),
                    ) {
                        Text(stringResource(R.string.collection_roulette_open))
                    }
                    if (canMoveNext) {
                        TextButton(onClick = { onMoveNext(pick.game.appId) }, modifier = actionModifier,
                            enabled = !busy, colors = textButtonColors) {
                            Text(stringResource(R.string.collection_roulette_move))
                        }
                    }
                }
                TextButton(onClick = onSpin, modifier = actionModifier, enabled = canSpin && !busy, colors = textButtonColors) {
                    Text(stringResource(R.string.collection_roulette_spin_again))
                }
                TextButton(onClick = onDismiss, modifier = actionModifier, enabled = !busy, colors = textButtonColors) {
                    Text(stringResource(R.string.collection_roulette_close))
                }
            }
        },
    )
}
