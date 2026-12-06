package com.example.backlogium.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.CollectionAccent
import com.example.backlogium.domain.WishlistBundleComparison
import com.example.backlogium.domain.WishlistBundleContent
import com.example.backlogium.domain.WishlistBundleOffer
import com.example.backlogium.domain.WishlistBundlePrice
import com.example.backlogium.domain.WishlistBundleType
import com.example.backlogium.ui.theme.collectionAccentColor
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowDown
import compose.icons.tablericons.ArrowUp
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Clock
import compose.icons.tablericons.DeviceGamepad
import compose.icons.tablericons.Equal
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.InfoCircle
import compose.icons.tablericons.Music
import compose.icons.tablericons.Package
import compose.icons.tablericons.Puzzle
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import kotlin.math.absoluteValue

@Composable
internal fun WishlistBundleDisclosure(
    entry: WishlistEntryUi,
    expandedAppId: Long?,
    onToggle: (Long) -> Unit,
    compact: Boolean = false,
) {
    if (entry.bundles.isEmpty()) return
    val pastOnly = entry.bundles.none { it.current }
    val count = entry.bundles.size
    val label = pluralStringResource(
        if (pastOnly) R.plurals.wishlist_bundles_previous_count else R.plurals.wishlist_bundles_count,
        count, count,
    )
    val expanded = expandedAppId == entry.appId
    val description = stringResource(R.string.wishlist_bundle_disclosure, label, entry.name)
    val state = stringResource(if (expanded) R.string.wishlist_bundle_expanded else R.string.wishlist_bundle_collapsed)
    val colors = MaterialTheme.colorScheme
    val contentColor = if (expanded) colors.onPrimaryContainer else colors.onSurface
    HorizontalDivider()
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(if (expanded) colors.primaryContainer else colors.surfaceContainerHigh)
            .clickable(role = Role.Button) { onToggle(entry.appId) }
            .semantics {
                contentDescription = description
                stateDescription = state
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = if (compact) 6.dp else 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!compact) {
            Icon(
                if (pastOnly) TablerIcons.Clock else TablerIcons.Package,
                contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp),
            )
        }
        Text(
            label,
            modifier = Modifier.weight(1f).clearAndSetSemantics {},
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = contentColor,
        )
        Icon(
            if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
            contentDescription = null, tint = contentColor, modifier = Modifier.size(if (compact) 14.dp else 16.dp),
        )
    }
}

@Composable
internal fun WishlistBundleDetailsPanel(entry: WishlistEntryUi, expanded: Boolean, onOpenStore: (String) -> Unit) {
    BundleDropdown(expanded, modifier = Modifier.testTag("wishlist-bundles-${entry.appId}")) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            entry.bundles.forEach { offer ->
                key(offer.bundleId) { WishlistBundleDetail(offer, enabled = expanded, onOpenStore = onOpenStore) }
            }
        }
    }
}

@Composable
private fun BundleDropdown(expanded: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = expanded,
        modifier = if (expanded) modifier else modifier.semantics { hideFromAccessibility() },
        enter = expandVertically(tween(220), expandFrom = Alignment.Top) + fadeIn(tween(160)),
        exit = shrinkVertically(tween(220), shrinkTowards = Alignment.Top) + fadeOut(tween(140)),
    ) {
        content()
    }
}

@Composable
private fun WishlistBundleDetail(offer: WishlistBundleOffer, enabled: Boolean, onOpenStore: (String) -> Unit) {
    var showPriceDetails by rememberSaveable { mutableStateOf(false) }
    val price = offer.details.price
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    OutlinedCard(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = colors.surfaceContainerLow,
            contentColor = colors.onSurface,
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    offer.name,
                    modifier = Modifier.weight(1f).semantics { heading() },
                    style = typography.titleMedium,
                )
                IconButton(onClick = { onOpenStore(offer.storeUrl) }, enabled = enabled) {
                    Icon(
                        TablerIcons.ExternalLink, stringResource(R.string.wishlist_open_on_steam, offer.name),
                        tint = colors.primary, modifier = Modifier.size(18.dp),
                    )
                }
            }
            val priceDetailsLabel = stringResource(R.string.wishlist_bundle_price_details_for, offer.name)
            Column(
                modifier = Modifier.fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(enabled = enabled, role = Role.Button) { showPriceDetails = true }
                    .semantics { contentDescription = priceDetailsLabel }
                    .heightIn(min = 48.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val seen = if (offer.current) null else UiFormat.date(offer.observedAt)
                    if (price != null) {
                        val reference = price.reference
                        val discount = reference?.percent ?: price.standingDiscountPercent ?: 0
                        val discountLabel = if (reference?.basis == WishlistBundlePrice.Reference.Basis.COMBINED) {
                            R.string.wishlist_bundle_combined_badge
                        } else R.string.wishlist_bundle_standing_badge
                        PriceCapsule(
                            formatted = price.formatted,
                            listFormatted = reference?.formatted,
                            discountPercent = discount,
                            previousPrice = seen?.let { stringResource(R.string.wishlist_previous_price, it) },
                            modifier = Modifier.weight(1f, fill = false),
                            bundle = true,
                            discountLabel = stringResource(discountLabel, discount),
                        )
                    } else {
                        Text(
                            seen?.let { stringResource(R.string.wishlist_previous_unavailable, it) }
                                ?: stringResource(R.string.wishlist_bundle_price_unknown),
                            modifier = Modifier.weight(1f, fill = false),
                            style = typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Icon(TablerIcons.InfoCircle, null, tint = colors.tertiary, modifier = Modifier.size(16.dp))
                }
                val comparison = offer.comparison
                val currency = offer.currency
                if (offer.current && comparison != null && currency != null) {
                    WishlistBundlePriceDifference(comparison, currency)
                }
            }
            WishlistBundleContents(offer, enabled, onOpenStore)
        }
    }
    if (enabled && showPriceDetails) WishlistBundlePriceDetails(offer) { showPriceDetails = false }
}

@Composable
private fun WishlistBundleContents(offer: WishlistBundleOffer, enabled: Boolean, onOpenStore: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val contents = offer.details.contents
    val contentsLabel = stringResource(R.string.wishlist_bundle_contents_for, offer.name)
    val contentsState = stringResource(if (expanded) R.string.wishlist_bundle_expanded else R.string.wishlist_bundle_collapsed)
    val games = contents.count { it.type == WishlistBundleContent.Type.GAME }
    val dlc = contents.count { it.type == WishlistBundleContent.Type.DLC }
    val soundtracks = contents.count { it.type == WishlistBundleContent.Type.SOUNDTRACK }
    val other = contents.size - games - dlc - soundtracks
    val counts = listOfNotNull(
        if (games > 0) pluralStringResource(R.plurals.wishlist_bundle_games, games, games) else null,
        if (dlc > 0) pluralStringResource(R.plurals.wishlist_bundle_dlcs, dlc, dlc) else null,
        if (soundtracks > 0) pluralStringResource(R.plurals.wishlist_bundle_soundtracks, soundtracks, soundtracks) else null,
        if (other > 0) pluralStringResource(R.plurals.wishlist_bundle_other_items, other, other) else null,
    )
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.labelMedium
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(colors.surfaceContainer)) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .clickable(enabled = enabled, role = Role.Button) { expanded = !expanded }
                .semantics {
                    contentDescription = contentsLabel
                    stateDescription = contentsState
                }
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(counts.joinToString(" · "), Modifier.weight(1f), style = style)
            Icon(
                if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                contentDescription = null, modifier = Modifier.size(16.dp),
            )
        }
        BundleDropdown(expanded) {
            val titles = contents.associate { it.appId to it.name }
            Column {
                contents.forEach { content ->
                    HorizontalDivider(Modifier.padding(horizontal = 8.dp))
                    WishlistBundleItem(
                        content = content,
                        parentName = titles[content.parentAppId],
                        owned = content.appId in offer.ownedAppIds,
                        wishlisted = content.appId in offer.wishlistedAppIds,
                        enabled = enabled && expanded,
                        onOpenStore = onOpenStore,
                    )
                }
            }
        }
    }
}

@Composable
private fun WishlistBundleItem(
    content: WishlistBundleContent,
    parentName: String?,
    owned: Boolean,
    wishlisted: Boolean,
    enabled: Boolean,
    onOpenStore: (String) -> Unit,
) {
    val name = content.name ?: stringResource(R.string.wishlist_bundle_app, content.appId)
    val (icon, detail) = when (content.type) {
        WishlistBundleContent.Type.GAME -> TablerIcons.DeviceGamepad to null
        WishlistBundleContent.Type.DLC -> TablerIcons.Puzzle to if (content.parentAppId == null) {
            stringResource(R.string.wishlist_bundle_dlc)
        } else {
            stringResource(R.string.wishlist_bundle_dlc_requires, parentName ?: stringResource(R.string.wishlist_bundle_app, content.parentAppId))
        }
        WishlistBundleContent.Type.SOUNDTRACK -> TablerIcons.Music to null
        WishlistBundleContent.Type.OTHER, WishlistBundleContent.Type.UNKNOWN -> TablerIcons.Package to null
    }
    val openLabel = stringResource(R.string.wishlist_open_on_steam, name)
    val colors = MaterialTheme.colorScheme
    val status = when {
        owned -> stringResource(R.string.wishlist_bundle_owned)
        wishlisted -> stringResource(R.string.wishlist_bundle_wishlisted)
        else -> null
    }
    val iconColor = when {
        owned -> colors.collectionAccentColor(CollectionAccent.SAGE)
        wishlisted -> colors.primary
        else -> colors.onSurfaceVariant
    }
    val crossedOut = owned && (content.type == WishlistBundleContent.Type.GAME || content.type == WishlistBundleContent.Type.DLC)
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button) { onOpenStore(content.storeUrl) }
            .semantics {
                contentDescription = openLabel
                if (status != null) stateDescription = status
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val typeLabel = when (content.type) {
            WishlistBundleContent.Type.GAME -> stringResource(R.string.wishlist_bundle_game)
            WishlistBundleContent.Type.SOUNDTRACK -> stringResource(R.string.wishlist_bundle_soundtrack)
            else -> null
        }
        Icon(
            icon, typeLabel, tint = iconColor,
            modifier = Modifier.size(26.dp)
                .background(if (status == null) Color.Transparent else iconColor.copy(alpha = 0.16f), MaterialTheme.shapes.small)
                .padding(4.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                name, Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (crossedOut) TextDecoration.LineThrough else null,
                color = if (crossedOut) colors.onSurfaceVariant else colors.onSurface,
            )
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(TablerIcons.ExternalLink, null, tint = colors.tertiary, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun WishlistBundlePriceDetails(offer: WishlistBundleOffer, onDismiss: () -> Unit) {
    val price = offer.details.price
    val region = offer.currency?.let { stringResource(R.string.wishlist_bundle_currency_scope, offer.country, it) }
        ?: if (price != null) stringResource(R.string.wishlist_bundle_unknown_currency, offer.country) else offer.country
    val basis = when {
        price == null -> region
        offer.details.type == WishlistBundleType.MUST_PURCHASE_TOGETHER -> stringResource(R.string.wishlist_bundle_public_set_price, region)
        else -> stringResource(R.string.wishlist_bundle_public_price, region)
    }
    val type = when (offer.details.type) {
        WishlistBundleType.COMPLETE_THE_SET -> R.string.wishlist_bundle_complete_the_set
        WishlistBundleType.MUST_PURCHASE_TOGETHER -> R.string.wishlist_bundle_purchase_together
        WishlistBundleType.UNKNOWN -> R.string.wishlist_bundle_unknown_type
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wishlist_bundle_price_details)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(basis, fontWeight = FontWeight.SemiBold)
                Text(stringResource(type))
                val reference = price?.reference
                if (reference != null) {
                    val label = when (reference.basis) {
                        WishlistBundlePrice.Reference.Basis.STANDING -> R.string.wishlist_bundle_standing_reference
                        WishlistBundlePrice.Reference.Basis.COMBINED -> R.string.wishlist_bundle_combined_reference
                    }
                    Text(stringResource(label, reference.percent, reference.formatted))
                }
                val standing = price?.standingDiscountPercent
                if (standing != null && reference?.basis != WishlistBundlePrice.Reference.Basis.STANDING) {
                    Text(stringResource(R.string.wishlist_bundle_standing_discount, standing))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.wishlist_bundle_close)) } },
    )
}

@Composable
private fun WishlistBundlePriceDifference(comparison: WishlistBundleComparison, code: String) {
    val difference = comparison.minorUnitsDifference
    val price = if (difference == 0L) stringResource(R.string.wishlist_bundle_equal_price) else {
        val currency = Currency.getInstance(code)
        val scale = currency.defaultFractionDigits
        val display = NumberFormat.getCurrencyInstance().run {
            this.currency = currency
            minimumFractionDigits = 0
            maximumFractionDigits = scale
            format(BigDecimal.valueOf(difference.absoluteValue, scale))
        }
        val direction = if (difference > 0) R.string.wishlist_bundle_price_more else R.string.wishlist_bundle_price_less
        stringResource(direction, display)
    }
    val count = comparison.additionalItems
    val colors = MaterialTheme.colorScheme
    val (icon, color) = when {
        difference < 0L -> TablerIcons.ArrowDown to colors.collectionAccentColor(CollectionAccent.SAGE)
        difference > 0L -> TablerIcons.ArrowUp to colors.collectionAccentColor(CollectionAccent.CORAL)
        else -> TablerIcons.Equal to colors.onSurfaceVariant
    }
    Row(
        modifier = Modifier.background(color.copy(alpha = 0.12f), MaterialTheme.shapes.small)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, modifier = Modifier.size(12.dp), tint = color)
        Text(
            stringResource(
                R.string.wishlist_bundle_content_comparison,
                price,
                pluralStringResource(R.plurals.wishlist_bundle_extra, count, count),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
    }
}
