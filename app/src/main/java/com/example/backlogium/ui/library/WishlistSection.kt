package com.example.backlogium.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.backlogium.R
import com.example.backlogium.data.remote.SteamIconMapper
import com.example.backlogium.data.repo.WishlistAvailability
import com.example.backlogium.domain.GameListDensity
import com.example.backlogium.domain.WishlistSaleCountdown
import com.example.backlogium.ui.components.GameHeaderBackdrop
import com.example.backlogium.ui.components.GameHeroCapsule
import com.example.backlogium.ui.theme.saleDeadlineUrgent
import com.example.backlogium.ui.theme.saleDeadlineWarning
import com.example.backlogium.ui.util.UiFormat
import compose.icons.TablerIcons
import compose.icons.tablericons.ArrowsSort
import compose.icons.tablericons.Check
import compose.icons.tablericons.ChevronDown
import compose.icons.tablericons.ChevronUp
import compose.icons.tablericons.ExternalLink

/**
 * The wishlist, as a section of the Library.
 *
 * Collapsed by default and placed above the owned lists, which is what lets it be reachable
 * without displacing them: a wishlist of any size costs one header row until the player asks for
 * it, and the owned lists keep the position, sorting, grouping, density, and search they have
 * today. Expanding is also the "opened" event the refresh policy hangs off.
 *
 * Entries follow the Library's own density control, so switching to grid does not leave a list of
 * wanted games sitting under a grid of owned ones.
 *
 * The section heading identifies the games. Each card keeps the price and the sale deadline
 * in separate areas that follow the same hierarchy across densities.
 */
fun LazyListScope.wishlistSection(
    state: WishlistUiState,
    density: GameListDensity,
    onToggle: (Boolean) -> Unit,
    onSortChange: (WishlistSortMode) -> Unit,
    onOpenStore: (WishlistEntryUi) -> Unit,
    searching: Boolean = false,
    onToggleBundles: (Long) -> Unit = {},
    onOpenStoreUrl: (String) -> Unit = {},
) {
    if (!state.configured) return

    item(key = "wishlist-header") {
        if (searching) {
            Column(Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) { heading() }) {
                Text(
                    text = "Wishlist results",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                val count = state.entries.size
                if (count > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.library_wishlist_match_count, count, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else WishlistSectionHeader(
            expanded = state.expanded,
            count = state.entries.size,
            refreshing = state.refreshing,
            onToggle = { onToggle(!state.expanded) },
        )
    }

    if (!state.expanded) return

    if (!searching) {
        item(key = "wishlist-sort") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                WishlistSortControl(state.sortMode, onSortChange)
            }
        }
    }

    if (state.staleNotice) {
        item(key = "wishlist-notice") { WishlistNotice(state.availability, hasEntries = true) }
    } else if (searching && state.entries.isNotEmpty() && state.availability == WishlistAvailability.UNKNOWN) {
        item(key = "wishlist-notice") {
            WishlistMessage("Wishlist not refreshed", "Showing cached matches and last-seen prices.")
        }
    }

    if (state.entries.isEmpty()) {
        item(key = "wishlist-empty") {
            when {
                state.isEmpty -> WishlistMessage(
                    title = if (searching) "No cached wishlist matches" else "Nothing wishlisted",
                    message = if (searching) "No cached wishlist-only titles match your search."
                        else "Games you add to your Steam wishlist show up here.",
                )

                state.availability == WishlistAvailability.NOT_READABLE ||
                    state.availability == WishlistAvailability.UNREACHABLE ->
                    WishlistNotice(state.availability, hasEntries = false)

                state.refreshing -> WishlistMessage(
                    title = "Checking your wishlist",
                    message = "Reading it from Steam.",
                )

                else -> WishlistMessage(
                    title = "Wishlist not loaded yet",
                    message = if (searching) "Clear your search and open Wishlist to read it from Steam."
                        else "It is read from Steam when this section is opened.",
                )
            }
        }
        return
    }

    wishlistRows(state, density, searching).forEach { row ->
        item(key = row.key) {
            when (row) {
                is WishlistRow.GroupHeading -> WishlistGroupHeading(row.group)
                is WishlistRow.Games -> {
                    Column {
                        if (density.isGrid) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.entries.forEach { entry ->
                                    WishlistEntryCell(
                                        entry, density, onOpenStore, state.expandedBundleAppId, onToggleBundles,
                                        Modifier.weight(1f),
                                    )
                                }
                                repeat(density.columns - row.entries.size) { Spacer(Modifier.weight(1f)) }
                            }
                        } else {
                            WishlistEntryRow(row.entries.single(), onOpenStore, state.expandedBundleAppId, onToggleBundles)
                        }
                        row.entries.forEach { entry ->
                            if (entry.bundles.isNotEmpty()) {
                                key(entry.appId) {
                                    WishlistBundleDetailsPanel(
                                        entry = entry,
                                        expanded = entry.appId == state.expandedBundleAppId,
                                        onOpenStore = onOpenStoreUrl,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal sealed interface WishlistRow {
    val key: String

    data class GroupHeading(val group: WishlistPriceGroup?) : WishlistRow {
        override val key = when {
            group == null -> "wishlist-price-unranked"
            group.current -> "wishlist-price-current-${group.currency}"
            else -> "wishlist-price-retained-${group.currency}"
        }
    }

    data class Games(override val key: String, val entries: List<WishlistEntryUi>) : WishlistRow
}

/** Both the lazy section and its scroll anchors use these same group and game rows. */
internal fun wishlistRows(
    state: WishlistUiState,
    density: GameListDensity,
    searching: Boolean,
): List<WishlistRow> = buildList {
    val showGroups = !searching && state.sortMode != WishlistSortMode.DEALS_FIRST
    val groups = if (showGroups) state.entries.groupBy { it.priceGroup }
    else mapOf(null to state.entries)
    for ((group, entries) in groups) {
        if (showGroups) add(WishlistRow.GroupHeading(group))
        for (row in entries.chunked(density.columns)) {
            val prefix = if (density.isGrid) "wishlist-grid-row" else "wishlist"
            add(WishlistRow.Games("$prefix-${row.first().appId}", row))
        }
    }
}

@Composable
private fun WishlistSortControl(mode: WishlistSortMode, onSortChange: (WishlistSortMode) -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    val controlLabel = stringResource(R.string.wishlist_sort)
    val modeLabel = stringResource(mode.labelRes)
    Box {
        TextButton(
            onClick = { menuOpen = true },
            modifier = Modifier.semantics {
                contentDescription = controlLabel
                stateDescription = modeLabel
            },
        ) {
            Icon(TablerIcons.ArrowsSort, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(modeLabel, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            WishlistSortMode.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.labelRes)) },
                    onClick = {
                        onSortChange(option)
                        menuOpen = false
                    },
                    modifier = Modifier.semantics { selected = option == mode },
                    trailingIcon = if (option == mode) {
                        { Icon(TablerIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                )
            }
        }
    }
}

@Composable
private fun WishlistGroupHeading(group: WishlistPriceGroup?) {
    val label = when {
        group == null -> stringResource(R.string.wishlist_price_group_unranked)
        group.current -> stringResource(R.string.wishlist_price_group_current, group.currency)
        else -> stringResource(R.string.wishlist_price_group_retained, group.currency)
    }
    Text(
        text = label,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun WishlistSectionHeader(
    expanded: Boolean,
    count: Int,
    refreshing: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Wishlist",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onToggle) {
            Text(
                text = when {
                    refreshing -> "Checking…"
                    // The count is only meaningful once something has been read; a bare "0"
                    // before the first read would assert an empty wishlist that is not known yet.
                    count > 0 -> "$count wanted"
                    else -> "Show"
                },
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) TablerIcons.ChevronUp else TablerIcons.ChevronDown,
                contentDescription = if (expanded) "Hide wishlist" else "Show wishlist",
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** The game and its bundle disclosure are separate touch and focus targets in the same card. */
@Composable
private fun WishlistEntryRow(
    entry: WishlistEntryUi,
    onOpenStore: (WishlistEntryUi) -> Unit,
    expandedBundleAppId: Long?,
    onToggleBundles: (Long) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.fillMaxWidth().wishlistGameLink(entry, onOpenStore)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                GameHeaderBackdrop(
                    headerUrl = entry.artworkUrl,
                    fallbackUrls = SteamIconMapper.listBackgroundFallbackUrls(entry.appId),
                    modifier = Modifier.matchParentSize(),
                )
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = entry.name, style = MaterialTheme.typography.bodyLarge)
                        WishlistPrice(price = entry.price, modifier = Modifier.padding(top = 6.dp))
                    }
                    Icon(
                        imageVector = TablerIcons.ExternalLink,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            WishlistSaleFooter(entry.price, inline = true)
        }
        WishlistBundleDisclosure(entry, expandedBundleAppId, onToggleBundles)
    }
}

/**
 * A wanted game uses the owned tile's shape and baseline proportions, with extra height when
 * its dated price or sale deadline wraps.
 */
@Composable
private fun WishlistEntryCell(
    entry: WishlistEntryUi,
    density: GameListDensity,
    onOpenStore: (WishlistEntryUi) -> Unit,
    expandedBundleAppId: Long?,
    onToggleBundles: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val compact = density == GameListDensity.COMPACT_GRID
    val tileRatio = if (compact) 0.62f else 0.56f
    val tileShape = RoundedCornerShape(18.dp)
    val heroShape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    Card(
        modifier = modifier.padding(vertical = 4.dp),
        shape = tileShape,
        elevation = CardDefaults.cardElevation(defaultElevation = if (compact) 1.dp else 2.dp),
    ) {
        BoxWithConstraints {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = maxWidth / tileRatio)
                    .height(IntrinsicSize.Min),
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().wishlistGameLink(entry, onOpenStore),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .height(24.dp)
                            .clip(heroShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        GameHeroCapsule(
                            heroCapsuleUrl = SteamIconMapper.heroCapsuleUrl(entry.appId),
                            fallbackUrls = SteamIconMapper.gridArtworkFallbackUrls(entry.appId),
                            modifier = Modifier.matchParentSize(),
                            shape = heroShape,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (compact) 9.dp else 12.dp, vertical = 9.dp),
                        horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        Text(
                            text = entry.name,
                            style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = if (compact) TextAlign.Center else TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        WishlistPrice(
                            price = entry.price,
                            compact = compact,
                            modifier = Modifier.padding(top = if (compact) 4.dp else 5.dp),
                        )
                    }
                    WishlistSaleFooter(entry.price, compact = compact)
                }
                WishlistBundleDisclosure(entry, expandedBundleAppId, onToggleBundles, compact = compact)
            }
        }
    }
}

@Composable
private fun Modifier.wishlistGameLink(entry: WishlistEntryUi, onOpenStore: (WishlistEntryUi) -> Unit): Modifier {
    val label = stringResource(R.string.wishlist_open_on_steam, entry.name)
    return clickable(role = Role.Button) { onOpenStore(entry) }.semantics { contentDescription = label }
}

/** Show observed amounts in a capsule and unavailable prices in plain text. */
@Composable
private fun WishlistPrice(
    price: WishlistPriceUi,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    when (price) {
        is WishlistPriceUi.Current -> PriceCapsule(
            formatted = price.formatted,
            listFormatted = price.listFormatted,
            discountPercent = price.discountPercent,
            compact = compact,
            modifier = modifier,
        )

        is WishlistPriceUi.Retained -> PriceCapsule(
            formatted = price.formatted,
            listFormatted = price.listFormatted,
            discountPercent = price.discountPercent,
            previousPrice = stringResource(R.string.wishlist_previous_price, UiFormat.date(price.observedAt)),
            compact = compact,
            modifier = modifier,
        )

        WishlistPriceUi.Unavailable -> AbsentPrice("No price available", modifier, compact)
        is WishlistPriceUi.RetainedUnavailable -> AbsentPrice(
            stringResource(R.string.wishlist_previous_unavailable, UiFormat.date(price.observedAt)),
            modifier, compact,
        )
        WishlistPriceUi.NeverObserved -> AbsentPrice("Price not checked yet", modifier, compact)
    }
}

// Keep AM/PM with the time on narrow cards, regardless of the locale data's space character.
private val saleDayPeriodSpace = Regex("[ \u00a0\u202f](?=[AP]M$)")

internal fun wishlistSaleEndDateTime(endsAt: Long, compact: Boolean = false): String = if (compact) {
    val time = UiFormat.timeOfDay(endsAt).replace(saleDayPeriodSpace, "\u202f")
    "${UiFormat.date(endsAt)}\n$time"
} else {
    UiFormat.dateTime(endsAt).replace(saleDayPeriodSpace, "\u202f")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WishlistSaleFooter(
    price: WishlistPriceUi,
    inline: Boolean = false,
    compact: Boolean = false,
) {
    if (price !is WishlistPriceUi.Current || price.discountPercent <= 0) return
    val countdown = price.saleCountdown
    val colors = MaterialTheme.colorScheme
    val color = when (countdown?.urgency) {
        WishlistSaleCountdown.Urgency.SOON -> colors.saleDeadlineWarning
        WishlistSaleCountdown.Urgency.IMMINENT -> colors.saleDeadlineUrgent
        else -> colors.onSurfaceVariant
    }
    val deadlineLabel = when {
        countdown == null -> stringResource(R.string.wishlist_sale_end_unknown)
        compact -> wishlistSaleEndDateTime(countdown.endsAt, compact = true)
        else -> stringResource(R.string.wishlist_sale_ends_at, wishlistSaleEndDateTime(countdown.endsAt))
    }
    val style = MaterialTheme.typography.labelSmall
    val textAlign = if (compact) TextAlign.Center else TextAlign.Start
    val footer = Modifier.fillMaxWidth().background(colors.surfaceVariant)
        .padding(horizontal = if (compact) 4.dp else 12.dp, vertical = 6.dp)
    val labelModifier = if (inline) Modifier else Modifier.fillMaxWidth()
    val labels: @Composable () -> Unit = {
        if (countdown != null) {
            Text(
                text = saleTimeLeft(countdown.minutesLeft),
                modifier = labelModifier,
                style = style,
                color = color,
                fontWeight = FontWeight.SemiBold,
                textAlign = textAlign,
            )
        }
        Text(deadlineLabel, labelModifier, style = style, color = color, textAlign = textAlign)
    }
    if (inline) {
        FlowRow(footer, Arrangement.SpaceBetween, Arrangement.spacedBy(2.dp)) { labels() }
    } else {
        Column(footer, verticalArrangement = Arrangement.spacedBy(2.dp)) { labels() }
    }
}

@Composable
private fun saleTimeLeft(minutes: Long): String {
    val hours = minutes / 60
    val days = hours / 24
    return when {
        days > 0 && hours % 24 > 0 -> stringResource(R.string.wishlist_sale_days_hours_left, days, hours % 24)
        days > 0 -> stringResource(R.string.wishlist_sale_days_left, days)
        hours > 0 -> stringResource(R.string.wishlist_sale_hours_left, hours)
        minutes > 0 -> stringResource(R.string.wishlist_sale_minutes_left, minutes)
        else -> stringResource(R.string.wishlist_sale_under_minute_left)
    }
}

@Composable
private fun AbsentPrice(text: String, modifier: Modifier, compact: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (compact) TextAlign.Center else TextAlign.Start,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PriceCapsule(
    formatted: String,
    listFormatted: String?,
    discountPercent: Int,
    previousPrice: String? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    bundle: Boolean = false,
    discountLabel: String? = null,
) {
    val discounted = discountPercent > 0
    // The compact grid exposes the percentage through the spoken price label.
    val spoken = if (discounted) "$formatted, ${discountLabel ?: "$discountPercent% off"}" else formatted
    val colors = MaterialTheme.colorScheme
    val container = when {
        previousPrice != null -> colors.surfaceVariant
        bundle -> colors.primaryContainer
        discounted -> colors.tertiary
        else -> colors.secondaryContainer
    }
    val onContainer = when {
        previousPrice != null -> colors.onSurfaceVariant
        bundle -> colors.onPrimaryContainer
        discounted -> colors.onTertiary
        else -> colors.onSecondaryContainer
    }

    Column(
        modifier = modifier,
        horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        val prices: @Composable RowScope.() -> Unit = {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .clip(RoundedCornerShape(6.dp))
                    .background(container)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .semantics(mergeDescendants = true) { contentDescription = spoken },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (discounted && !compact) {
                    Text(
                        text = discountLabel ?: "-$discountPercent%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onContainer,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = formatted,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = onContainer,
                    maxLines = if (compact || bundle) Int.MAX_VALUE else 1,
                    softWrap = compact || bundle,
                )
            }
            if (discounted && listFormatted != null && !compact) {
                Text(
                    text = listFormatted,
                    modifier = Modifier.align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    textDecoration = TextDecoration.LineThrough,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (bundle) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                prices()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = prices)
        }
        if (previousPrice != null) {
            Text(
                text = previousPrice,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                textAlign = if (compact) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Why the section could not be refreshed. An unreadable wishlist and an unreachable Steam are
 * different problems with different fixes, and neither may be left to look like an empty wishlist.
 */
@Composable
private fun WishlistNotice(availability: WishlistAvailability, hasEntries: Boolean) {
    val message = when (availability) {
        WishlistAvailability.NOT_READABLE ->
            "Steam will not share this wishlist. It is private, or its profile is."

        WishlistAvailability.UNREACHABLE ->
            "Steam could not be reached."

        WishlistAvailability.AVAILABLE, WishlistAvailability.UNKNOWN -> return
    }
    if (hasEntries) {
        Text(
            text = "$message Showing what was last seen.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
    } else {
        WishlistMessage(title = "Wishlist unavailable", message = message)
    }
}

@Composable
private fun WishlistMessage(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
