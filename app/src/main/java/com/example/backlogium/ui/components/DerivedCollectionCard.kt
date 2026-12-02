package com.example.backlogium.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import compose.icons.TablerIcons
import compose.icons.tablericons.Lock
import com.example.backlogium.domain.SmartCollectionId
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.domain.DerivedCollectionArtwork
import com.example.backlogium.ui.util.UiFormat

@Composable
internal fun smartCollectionCaption(id: SmartCollectionId): String = when (id) {
    SmartCollectionId.FAVORITES -> stringResource(R.string.home_smart_rule_favorites)
    SmartCollectionId.PLAYED_RECENTLY -> stringResource(R.string.home_smart_rule_played_recently)
    SmartCollectionId.QUICK_WINS -> stringResource(R.string.home_smart_rule_quick_wins)
    SmartCollectionId.NEVER_STARTED -> stringResource(R.string.home_smart_rule_never_started)
    SmartCollectionId.ALMOST_DONE -> stringResource(R.string.home_smart_rule_almost_done)
    SmartCollectionId.DROPPED -> stringResource(R.string.home_smart_rule_dropped)
    SmartCollectionId.COMPLETED -> stringResource(R.string.home_smart_rule_completed)
}

/** Shared read-only card; flexible text remains readable at large font scale. */
@Composable
fun DerivedCollectionCard(name: String, caption: String, memberCount: Int,
    artwork: List<DerivedCollectionArtwork>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val openDescription = stringResource(R.string.home_open_derived_collection, name)
    val count = pluralStringResource(R.plurals.home_collection_games, memberCount, UiFormat.count(memberCount))
    val readOnly = stringResource(R.string.smart_membership_locked)
    Card(onClick = onClick, modifier = modifier.semantics {
        contentDescription = "$openDescription, $count"
    }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(TablerIcons.Lock, readOnly, Modifier.size(18.dp))
            }
            if (memberCount > 0) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(minOf(memberCount, 3)) { index ->
                    val cover = artwork.getOrNull(index)
                    Box(
                        Modifier.weight(1f).aspectRatio(2.1f).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (cover != null) SteamArtworkWithFallback(
                            listOf(cover.headerUrl) + SteamIconMapper.coverUrls(cover.appId),
                            ContentScale.Crop, Alignment.Center, Modifier.fillMaxSize(),
                            loading = {}, failure = {},
                        )
                        if (index == 2 && memberCount > 3) {
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.68f)),
                                contentAlignment = Alignment.Center) {
                                Text(stringResource(R.string.smart_overflow, UiFormat.count(memberCount - index)),
                                    color = Color.White, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
