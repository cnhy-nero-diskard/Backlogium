package com.example.backlogium.ui.gamedetail

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.domain.GameArtworkVariant
import compose.icons.TablerIcons
import compose.icons.tablericons.Edit

/**
 * The cover affordance, drawn on the banner it changes so it never sits between the player and
 * their progress. A placeholder banner gets a labeled button in its middle; a banner showing a
 * saved choice gets a corner edit button, with the choice itself and Reset inside the chooser.
 */
@Composable
internal fun BoxScope.GameArtworkControls(
    appId: Long,
    placeholder: Boolean,
    state: ArtworkActionState,
    onSelect: (GameArtworkVariant?) -> Unit,
) {
    var chooser by rememberSaveable(appId) { mutableStateOf(false) }
    val selected = state.preference?.variant
    val enabled = state.preference != null && !state.pending
    val label = when {
        state.pending -> "Saving cover…"
        selected == null -> "Choose cover"
        else -> "Manage cover"
    }
    // Opaque surface behind the control, like the player-count capsule: art underneath is arbitrary.
    val container = MaterialTheme.colorScheme.surface
    val content = MaterialTheme.colorScheme.onSurface
    if (placeholder) {
        FilledTonalButton(
            onClick = { chooser = true },
            enabled = enabled,
            modifier = Modifier.align(Alignment.Center),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = container, contentColor = content),
        ) { Text(label) }
    } else if (selected != null || state.pending) {
        FilledIconButton(
            onClick = { chooser = true },
            enabled = enabled,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = container,
            ),
        ) {
            if (state.pending) {
                CircularProgressIndicator(
                    Modifier.size(20.dp).semantics { contentDescription = label },
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(TablerIcons.Edit, contentDescription = label, modifier = Modifier.size(20.dp))
            }
        }
    }
    if (chooser) {
        SteamArtworkChooser(appId, selected, state.pending, onDismiss = { chooser = false },
            onSelect = { onSelect(it); chooser = false })
    }
}

/** A failed cover write, reported just below the banner whose control started it. */
@Composable
internal fun GameArtworkFailure(state: ArtworkActionState) {
    state.error?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun SteamArtworkChooser(
    appId: Long,
    selected: GameArtworkVariant?,
    pending: Boolean,
    onDismiss: () -> Unit,
    onSelect: (GameArtworkVariant?) -> Unit,
) {
    val context = LocalContext.current
    val online = remember {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Steam cover") },
        text = {
            Column {
                Text(if (online) "Available Steam artwork for this game." else "Offline: only cached covers are available.")
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GameArtworkVariant.entries, key = { it.name }) { variant ->
                        val url = SteamIconMapper.artworkUrl(appId, variant)
                        var available by remember(url) { mutableStateOf(false) }
                        var failed by remember(url) { mutableStateOf(false) }
                        val request = remember(url, online) {
                            ImageRequest.Builder(context).data(url)
                                .networkCachePolicy(if (online) CachePolicy.ENABLED else CachePolicy.DISABLED).build()
                        }
                        OutlinedCard(onClick = { onSelect(variant) }, enabled = available && !pending,
                            modifier = Modifier.fillMaxWidth().testTag("steam-cover-${variant.name}")) {
                            Column(Modifier.padding(8.dp)) {
                                SubcomposeAsyncImage(model = request, contentDescription = "${variant.label} preview",
                                    modifier = Modifier.fillMaxWidth().height(80.dp), contentScale = ContentScale.Crop,
                                    onSuccess = { available = true; failed = false },
                                    onError = { failed = true; available = false },
                                    loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading preview…") } },
                                    error = { Box(Modifier.fillMaxSize()) })
                                Text(variant.label + if (variant == selected) " · Selected" else "")
                                Text(when {
                                    available -> "Available · Tap to select"
                                    failed && !online -> "Unavailable offline"
                                    failed -> "Unavailable"
                                    else -> "Checking availability…"
                                }, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = {
            if (selected != null) TextButton(onClick = { onSelect(null) }, enabled = !pending) { Text("Reset cover") }
        },
    )
}

internal val GameArtworkVariant.label: String get() = when (this) {
    GameArtworkVariant.HEADER -> "Store header"
    GameArtworkVariant.LIBRARY_HERO -> "Library hero"
    GameArtworkVariant.WIDE_CAPSULE -> "Wide capsule"
    GameArtworkVariant.HERO_CAPSULE -> "Hero capsule"
    GameArtworkVariant.LIBRARY_CAPSULE -> "Library capsule"
}
