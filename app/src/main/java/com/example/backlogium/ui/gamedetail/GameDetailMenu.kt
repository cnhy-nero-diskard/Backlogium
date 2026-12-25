package com.example.backlogium.ui.gamedetail

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import compose.icons.TablerIcons
import compose.icons.tablericons.BrandSteam
import compose.icons.tablericons.DotsVertical
import compose.icons.tablericons.EyeOff
import compose.icons.tablericons.FolderPlus
import compose.icons.tablericons.InfoCircle
import compose.icons.tablericons.Photo
import compose.icons.tablericons.Refresh
import compose.icons.tablericons.Target

internal enum class GameDetailMenuAction(@get:StringRes val label: Int, val icon: ImageVector) {
    VIEW_ON_STEAM(R.string.detail_view_on_steam, TablerIcons.BrandSteam),
    ADD_TO_COLLECTION(R.string.detail_add_to_collection, TablerIcons.FolderPlus),
    ADD_TO_FOCUS(R.string.detail_add_to_focus, TablerIcons.Target),
    REMOVE_FROM_FOCUS(R.string.detail_remove_from_focus, TablerIcons.Target),
    CHANGE_COVER(R.string.detail_change_cover, TablerIcons.Photo),
    ASK_JEV_AGAIN(R.string.detail_jev_again, TablerIcons.Refresh),
    JEV_WAITING(R.string.detail_jev_waiting, TablerIcons.Refresh),
    ABOUT_NUMBERS(R.string.provenance_about, TablerIcons.InfoCircle),
    HIDE(R.string.detail_hide_game, TablerIcons.EyeOff),
}

internal data class GameDetailMenuItem(
    val action: GameDetailMenuAction,
    val enabled: Boolean = true,
)

internal fun gameDetailMenuItems(
    savedCover: Boolean,
    isFocus: Boolean,
    hidePending: Boolean,
    jev: JevAgainOffer? = null,
) = buildList {
    add(GameDetailMenuItem(GameDetailMenuAction.VIEW_ON_STEAM))
    add(GameDetailMenuItem(GameDetailMenuAction.ADD_TO_COLLECTION))
    add(GameDetailMenuItem(if (isFocus) GameDetailMenuAction.REMOVE_FROM_FOCUS else GameDetailMenuAction.ADD_TO_FOCUS))
    if (savedCover) add(GameDetailMenuItem(GameDetailMenuAction.CHANGE_COVER))
    when {
        jev == null -> Unit
        // Usable only when lookups have stopped, because it then leads to the page that says why.
        jev.isWaiting -> add(GameDetailMenuItem(GameDetailMenuAction.JEV_WAITING, enabled = jev.isStopped))
        else -> add(GameDetailMenuItem(GameDetailMenuAction.ASK_JEV_AGAIN))
    }
    add(GameDetailMenuItem(GameDetailMenuAction.ABOUT_NUMBERS))
    add(GameDetailMenuItem(GameDetailMenuAction.HIDE, enabled = !hidePending))
}

@Composable
internal fun BoxScope.GameDetailMenu(
    gameName: String,
    savedCover: Boolean,
    isFocus: Boolean,
    hidePending: Boolean,
    coverPending: Boolean,
    onViewOnSteam: () -> Unit,
    onChangeCover: () -> Unit,
    onHide: () -> Unit,
    onAddToCollection: () -> Unit,
    onToggleFocus: (() -> Unit)?,
    onAboutNumbers: () -> Unit,
    jev: JevAgainOffer? = null,
    onAskJevAgain: () -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val label = stringResource(R.string.detail_more_actions, gameName)
    val pendingLabel = when {
        hidePending -> stringResource(R.string.detail_checking_hide)
        coverPending -> stringResource(R.string.detail_saving_cover)
        else -> null
    }
    Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
        FilledIconButton(
            onClick = { expanded = true },
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.semantics {
                contentDescription = label
                if (pendingLabel != null) stateDescription = pendingLabel
            },
        ) {
            if (pendingLabel != null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(TablerIcons.DotsVertical, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for ((action, enabled) in gameDetailMenuItems(savedCover, isFocus, hidePending, jev)) {
                val onClick = when (action) {
                    GameDetailMenuAction.VIEW_ON_STEAM -> onViewOnSteam
                    GameDetailMenuAction.ADD_TO_COLLECTION -> onAddToCollection
                    GameDetailMenuAction.ADD_TO_FOCUS, GameDetailMenuAction.REMOVE_FROM_FOCUS -> onToggleFocus
                    GameDetailMenuAction.CHANGE_COVER -> onChangeCover.takeUnless { coverPending }
                    GameDetailMenuAction.ASK_JEV_AGAIN, GameDetailMenuAction.JEV_WAITING -> onAskJevAgain
                    GameDetailMenuAction.ABOUT_NUMBERS -> onAboutNumbers
                    GameDetailMenuAction.HIDE -> onHide
                }
                if (action == GameDetailMenuAction.HIDE) HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(action.label)) },
                    leadingIcon = { Icon(action.icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    enabled = enabled && onClick != null,
                    onClick = {
                        expanded = false
                        onClick?.invoke()
                    },
                )
            }
        }
    }
}
