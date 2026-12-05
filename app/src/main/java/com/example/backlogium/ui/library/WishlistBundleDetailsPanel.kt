package com.example.backlogium.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.domain.WishlistBundleComparison
import com.example.backlogium.domain.WishlistBundleContent
import com.example.backlogium.domain.WishlistBundleOffer
import com.example.backlogium.domain.WishlistBundlePrice
import com.example.backlogium.domain.WishlistBundleType
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.Clock
import compose.icons.tablericons.ExternalLink
import compose.icons.tablericons.Package
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import kotlin.math.absoluteValue

@Composable
internal fun WishlistBundleDisclosure(
    entry: WishlistEntryUi,
    expandedAppId: Long?,
    onToggle: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onArtwork: Boolean = false,
) {
    if (entry.bundles.isEmpty()) return
    val available = entry.bundles.count { it.current }
    val count = if (available > 0) available else entry.bundles.size
    val label = if (available > 0) {
        pluralStringResource(R.plurals.wishlist_bundles_available, count, count)
    } else {
        pluralStringResource(R.plurals.wishlist_bundles_previous_count, count, count)
    }
    val expanded = expandedAppId == entry.appId
    val description = stringResource(R.string.wishlist_bundle_disclosure, label, entry.name)
    val state = stringResource(if (expanded) R.string.wishlist_bundle_expanded else R.string.wishlist_bundle_collapsed)
    val colors = MaterialTheme.colorScheme
    val contentColor = if (expanded) colors.onPrimaryContainer else colors.onSurface
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) { onToggle(entry.appId) }
            .semantics {
                contentDescription = description
                stateDescription = state
            },
        contentAlignment = if (onArtwork) Alignment.TopEnd else Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .padding(top = if (onArtwork) 4.dp else 0.dp, end = if (onArtwork) 7.dp else 6.dp)
                .background(
                    if (expanded) colors.primaryContainer else colors.surface.copy(alpha = 0.94f),
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (available > 0) TablerIcons.Package else TablerIcons.Clock,
                contentDescription = null, tint = contentColor, modifier = Modifier.size(14.dp),
            )
            Text(
                if (onArtwork) stringResource(R.string.wishlist_bundle_count, count) else label,
                modifier = Modifier.clearAndSetSemantics {},
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
            )
        }
    }
}

@Composable
internal fun WishlistBundleDetailsPanel(offers: List<WishlistBundleOffer>, onOpenBundle: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        offers.forEachIndexed { index, offer ->
            if (index > 0) HorizontalDivider()
            key(offer.bundleId) { WishlistBundleDetail(offer, onOpenBundle) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WishlistBundleDetail(offer: WishlistBundleOffer, onOpenBundle: (String) -> Unit) {
    val details = offer.details
    val price = details.price
    var contentsExpanded by rememberSaveable { mutableStateOf(false) }
    val supporting = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodySmall
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                offer.name,
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            val openLabel = stringResource(R.string.wishlist_bundle_open_named, offer.name)
            TextButton(
                onClick = { onOpenBundle(offer.storeUrl) },
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.semantics { contentDescription = openLabel },
            ) {
                Text(stringResource(R.string.wishlist_bundle_open), Modifier.clearAndSetSemantics {})
                Icon(TablerIcons.ExternalLink, contentDescription = null, modifier = Modifier.padding(start = 4.dp).size(14.dp))
            }
        }
        val region = offer.currency?.let { stringResource(R.string.wishlist_bundle_currency_scope, offer.country, it) }
            ?: if (price != null) stringResource(R.string.wishlist_bundle_unknown_currency, offer.country) else offer.country
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                price?.formatted ?: stringResource(R.string.wishlist_bundle_price_unknown),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            val scope = when {
                price == null -> region
                details.type == WishlistBundleType.MUST_PURCHASE_TOGETHER ->
                    stringResource(R.string.wishlist_bundle_public_set_price, region)
                else -> stringResource(R.string.wishlist_bundle_public_price, region)
            }
            Text(scope, style = small, color = supporting, modifier = Modifier.align(Alignment.CenterVertically))
            if (!offer.current) {
                Text(
                    stringResource(R.string.wishlist_bundle_previously_observed, UiFormat.date(offer.observedAt)),
                    style = small, color = supporting, modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
        val comparison = offer.comparison
        val currency = offer.currency
        if (comparison != null && currency != null) WishlistBundlePriceDifference(comparison, currency)

        val purchaseType = when (details.type) {
            WishlistBundleType.COMPLETE_THE_SET -> R.string.wishlist_bundle_complete_the_set
            WishlistBundleType.MUST_PURCHASE_TOGETHER -> R.string.wishlist_bundle_purchase_together
            WishlistBundleType.UNKNOWN -> R.string.wishlist_bundle_unknown_type
        }
        Text(stringResource(purchaseType), style = small, color = supporting)
        if (price != null) WishlistBundleDiscount(price)

        val contentsLabel = stringResource(R.string.wishlist_bundle_contents_for, offer.name)
        val contentsState = stringResource(
            if (contentsExpanded) R.string.wishlist_bundle_expanded else R.string.wishlist_bundle_collapsed,
        )
        val games = details.contents.count { it.type == WishlistBundleContent.Type.GAME }
        val dlc = details.contents.count { it.type == WishlistBundleContent.Type.DLC }
        val other = details.contents.size - games - dlc
        Row(
            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(role = Role.Button) { contentsExpanded = !contentsExpanded }
                .semantics {
                    contentDescription = contentsLabel
                    stateDescription = contentsState
                }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val counts = listOfNotNull(
                if (games > 0) pluralStringResource(R.plurals.wishlist_bundle_games, games, games) else null,
                if (dlc > 0) pluralStringResource(R.plurals.wishlist_bundle_dlcs, dlc, dlc) else null,
                if (other > 0) pluralStringResource(R.plurals.wishlist_bundle_other_items, other, other) else null,
            )
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(counts.joinToString(" · "), style = small)
                Text(stringResource(R.string.wishlist_bundle_overlap, offer.wantedCount), style = small, color = supporting)
            }
            Icon(
                if (contentsExpanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                contentDescription = null, modifier = Modifier.size(16.dp),
            )
        }
        if (contentsExpanded) {
            val titles = details.contents.associate { it.appId to it.name }
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                details.contents.forEach { content ->
                    val name = content.name ?: stringResource(R.string.wishlist_bundle_app, content.appId)
                    val type = when (content.type) {
                        WishlistBundleContent.Type.GAME -> stringResource(R.string.wishlist_bundle_game)
                        WishlistBundleContent.Type.DLC -> {
                            val parentId = content.parentAppId
                            if (parentId == null) stringResource(R.string.wishlist_bundle_dlc)
                            else stringResource(
                                R.string.wishlist_bundle_dlc_requires,
                                titles[parentId] ?: stringResource(R.string.wishlist_bundle_app, parentId),
                            )
                        }
                        WishlistBundleContent.Type.SOUNDTRACK -> stringResource(R.string.wishlist_bundle_soundtrack)
                        WishlistBundleContent.Type.OTHER -> stringResource(R.string.wishlist_bundle_other)
                        WishlistBundleContent.Type.UNKNOWN -> stringResource(R.string.wishlist_bundle_unknown_content)
                    }
                    Text(stringResource(R.string.wishlist_bundle_content, name, type), style = small, color = supporting)
                }
            }
        }
    }
}

@Composable
private fun WishlistBundleDiscount(price: WishlistBundlePrice) {
    val standing = price.standingDiscountPercent
    val reference = price.reference
    val style = MaterialTheme.typography.bodySmall
    if (reference != null) {
        val description = when (reference.basis) {
            WishlistBundlePrice.Reference.Basis.STANDING -> R.string.wishlist_bundle_standing_reference
            WishlistBundlePrice.Reference.Basis.COMBINED -> R.string.wishlist_bundle_combined_reference
        }
        Text(stringResource(description, reference.percent, reference.formatted), style = style)
    }
    if (standing != null && reference?.basis != WishlistBundlePrice.Reference.Basis.STANDING) {
        Text(stringResource(R.string.wishlist_bundle_standing_discount, standing), style = style)
    }
}

@Composable
private fun WishlistBundlePriceDifference(comparison: WishlistBundleComparison, code: String) {
    val difference = comparison.minorUnitsDifference
    val price = if (difference == 0L) stringResource(R.string.wishlist_bundle_equal_price) else {
        val currency = Currency.getInstance(code)
        val scale = currency.defaultFractionDigits
        val display = NumberFormat.getCurrencyInstance().run {
            this.currency = currency
            minimumFractionDigits = scale
            maximumFractionDigits = scale
            format(BigDecimal.valueOf(difference.absoluteValue, scale))
        }
        val direction = if (difference > 0) R.string.wishlist_bundle_price_more else R.string.wishlist_bundle_price_less
        stringResource(direction, display)
    }
    val count = comparison.additionalItems
    Text(
        stringResource(R.string.wishlist_bundle_content_comparison, price, pluralStringResource(R.plurals.wishlist_bundle_extra, count, count)),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
    )
}
