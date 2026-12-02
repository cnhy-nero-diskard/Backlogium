package com.example.backlogium.ui.gamedetail

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.example.backlogium.R
import com.example.backlogium.ui.util.rememberReducedMotion
import compose.icons.TablerIcons
import compose.icons.tablericons.Heart

@Composable
fun GameFavoriteAction(state: FavoriteActionState, onToggle: () -> Unit) {
    val selected = state.favorite?.isFavorite == true
    val action = stringResource(if (selected) R.string.favorite_remove else R.string.favorite_add)
    val description = stringResource(if (selected) R.string.favorite_on else R.string.favorite_off)
    val identity = state.favorite?.let { it.steamId to it.appId }
    val initialCommit = remember(identity) { state.commitCount }
    val scale = remember(identity) { Animatable(1f) }
    val reducedMotion = rememberReducedMotion()
    LaunchedEffect(identity, state.commitCount, reducedMotion) {
        scale.snapTo(1f)
        if (!reducedMotion && state.commitCount > initialCommit) {
            scale.animateTo(1.18f, tween(85))
            scale.animateTo(1f, tween(120))
        }
    }
    IconButton(
        onClick = onToggle,
        enabled = state.favorite != null && !state.pending,
        modifier = Modifier.testTag("game-favorite").semantics { stateDescription = description },
    ) {
        if (selected) {
            Icon(painterResource(R.drawable.ic_favorite), action, Modifier.scale(scale.value),
                tint = MaterialTheme.colorScheme.primary)
        } else {
            Icon(TablerIcons.Heart, action, Modifier.scale(scale.value),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun FavoriteFailure(state: FavoriteActionState, retry: () -> Unit) {
    state.feedback?.let {
        Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        if (state.favorite != null) TextButton(onClick = retry, enabled = !state.pending) {
            Text(stringResource(R.string.favorite_retry))
        }
    }
}
