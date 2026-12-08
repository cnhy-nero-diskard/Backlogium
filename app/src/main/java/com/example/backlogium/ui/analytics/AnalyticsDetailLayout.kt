package com.example.backlogium.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.PlaytimeProvenance
import com.example.backlogium.gamification.RarityTier
import com.example.backlogium.ui.components.ProvenanceDisclosureLayout
import com.example.backlogium.ui.components.ProvenanceFigure
import com.example.backlogium.ui.theme.rarityHalo
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp

@Composable
internal fun AnalyticsPanel(
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) lerp(colors.surface, colors.primaryContainer, 0.20f)
            else lerp(colors.surface, colors.surfaceVariant, 0.45f),
            contentColor = colors.onSurface,
        ),
        border = BorderStroke(1.dp, colors.surfaceVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            content()
        }
    }
}

@Composable
internal fun AnalyticsCardTitle(title: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun AnalyticsMetric(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    provenance: ProvenanceFigure? = null,
    detail: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    ProvenanceDisclosureLayout(provenance, label) { action, marker ->
        Column(
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceVariant)
                .padding(10.dp)
                .then(action),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, Modifier.size(18.dp), tint = colors.primary)
            val type = MaterialTheme.typography
            Text(value, style = if (compact) type.titleMedium else type.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            detail()
            if (marker != null) {
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { marker() }
            }
        }
    }
}

@Composable
internal fun AnalyticsMeter(
    fraction: Float,
    modifier: Modifier = Modifier,
    estimated: Float = 0f,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val total = fraction.coerceIn(0f, 1f)
    val estimatedFraction = estimated.coerceIn(0f, total)
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(trackColor)) {
        if (estimatedFraction > 0f) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(total).background(colors.tertiary))
        }
        if (total > estimatedFraction) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(total - estimatedFraction).background(colors.primary))
        }
    }
}

@Composable
internal fun AnalyticsRarityBar(tiers: Map<RarityTier, Int>, unknown: Int = 0) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(colors.surfaceVariant)) {
        RarityTier.entries.forEach { tier ->
            val count = tiers[tier] ?: 0
            if (count > 0) {
                Box(Modifier.weight(count.toFloat()).fillMaxHeight().background(colors.rarityHalo(tier)))
            }
        }
        if (unknown > 0) {
            Box(Modifier.weight(unknown.toFloat()).fillMaxHeight().background(colors.outlineVariant))
        }
    }
}

@Composable
internal fun analyticsRarityLabel(tier: RarityTier): String = stringResource(when (tier) {
    RarityTier.COMMON -> R.string.analytics_rarity_common
    RarityTier.UNCOMMON -> R.string.analytics_rarity_uncommon
    RarityTier.RARE -> R.string.analytics_rarity_rare
    RarityTier.EPIC -> R.string.analytics_rarity_epic
    RarityTier.LEGENDARY -> R.string.analytics_rarity_legendary
})

@Composable
internal fun AnalyticsDisclosure(expanded: Boolean, show: Int, hide: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown, contentDescription = null, Modifier.size(16.dp))
            Text(stringResource(if (expanded) hide else show))
        }
    }
}

@Composable
internal fun AnalyticsDetailSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
internal fun AnalyticsDetailRow(
    label: String,
    value: String? = null,
    modifier: Modifier = Modifier,
    caption: String? = null,
    dot: Color? = null,
    icon: ImageVector? = null,
    provenance: ProvenanceFigure? = null,
    evidence: PlaytimeProvenance? = null,
) {
    ProvenanceDisclosureLayout(provenance, label, evidence = evidence) { action, marker ->
        Row(
            modifier.fillMaxWidth().then(action),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            if (dot != null) Box(Modifier.align(Alignment.CenterVertically).size(8.dp).background(dot, CircleShape))
            if (icon != null) Icon(
                icon, contentDescription = null, Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                caption?.let { AnalyticsDetailNote(it) }
                if (marker != null) {
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { marker() }
                }
            }
            if (value != null) {
                Text(
                    value,
                    modifier = Modifier.widthIn(max = 120.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
internal fun AnalyticsDetailNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
