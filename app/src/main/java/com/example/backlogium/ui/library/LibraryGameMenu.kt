package com.example.backlogium.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.backlogium.R
import compose.icons.TablerIcons
import compose.icons.tablericons.DotsVertical

@Composable
internal fun LibraryGameMenu(name: String, isFocus: Boolean, onManageFocus: () -> Unit,
    onCompletionTimes: () -> Unit, onAddCollection: () -> Unit,
    modifier: Modifier = Modifier, buttonModifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { expanded = true }, modifier = buttonModifier) {
            Icon(TablerIcons.DotsVertical, contentDescription = stringResource(R.string.library_game_actions, name))
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.library_add_to_collection)) }, onClick = {
                expanded = false; onAddCollection()
            })
            DropdownMenuItem(text = {
                Text(stringResource(
                    if (isFocus) R.string.library_remove_from_focus else R.string.library_add_to_focus,
                ))
            }, onClick = {
                expanded = false; onManageFocus()
            })
            DropdownMenuItem(text = { Text(stringResource(R.string.library_completion_times)) }, onClick = {
                expanded = false; onCompletionTimes()
            })
        }
    }
}
