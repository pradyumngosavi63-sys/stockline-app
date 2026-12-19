package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.InventoryCategory
import com.example.data.InventoryItem
import com.example.data.ShelfLifeType
import com.example.data.formatDateShort
import com.example.data.formatQuantity
import com.example.ui.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalExtendedColors
import java.util.Locale

private enum class InventorySort(val label: String) {
    NAME("A–Z"),
    LOWEST("Low Stock"),
    EXPIRY("Expiry Soon"),
}

@Composable
fun InventoryScreen(
    inventoryState: UiState<List<InventoryItem>>,
    onAdjustQuantity: (InventoryItem, Double) -> Unit,
    onEditItem: (InventoryItem) -> Unit,
    onAddItem: () -> Unit,
    onOpenScanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<InventoryCategory?>(null) }
    var sortMode by remember { mutableStateOf(InventorySort.NAME) }

    Column(modifier = modifier.fillMaxSize()) {
        // Search + Sort bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search ingredient, SKU, vendor...") },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onOpenScanner,
                            modifier = Modifier.testTag("inventory_quick_scan_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = "Scan barcode",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("inventory_search_input"),
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = {
                    val values = InventorySort.entries
                    sortMode = values[(sortMode.ordinal + 1) % values.size]
                },
                modifier = Modifier.testTag("inventory_sort_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapVert,
                        contentDescription = "Sort inventory",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = sortMode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // Category filter chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
            items(InventoryCategory.entries) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = {
                        selectedCategory = if (selectedCategory == category) null else category
                    },
                    label = { Text(category.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        when (inventoryState) {
            is UiState.Loading -> LoadingStatePanel("Loading stock levels...")
            is UiState.Error -> BoxErrorWrapper(inventoryState.message)
            is UiState.Success -> {
                val allItems = inventoryState.data
                val filtered = remember(allItems, searchQuery, selectedCategory, sortMode) {
                    val q = searchQuery.trim().lowercase(Locale.US)
                    val base = allItems.filter { item ->
                        val matchesCat = selectedCategory == null || item.categoryEnum() == selectedCategory
                        val matchesQuery = q.isEmpty() ||
                            item.name.lowercase(Locale.US).contains(q) ||
                            item.sku.lowercase(Locale.US).contains(q) ||
                            item.vendorName.lowercase(Locale.US).contains(q) ||
                            item.locationEnum().label.lowercase(Locale.US).contains(q)
                        matchesCat && matchesQuery
                    }
                    when (sortMode) {
                        InventorySort.NAME -> base.sortedBy { it.name.lowercase(Locale.US) }
                        InventorySort.LOWEST -> base.sortedBy {
                            if (it.parLevel > 0.0) it.quantity / it.parLevel else it.quantity
                        }
                        InventorySort.EXPIRY -> base.sortedBy {
                            it.expiryDateMillis ?: Long.MAX_VALUE
                        }
                    }
                }

                if (allItems.isEmpty()) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.Inventory2,
                                title = "Your pantry ledger is empty",
                                subtitle = "Add ingredients, coffee beans, dairy, or cafe supplies—or scan a delivery barcode to begin tracking stock & expiry dates.",
                                ctaLabel = "Add First Item",
                                onCtaClick = onAddItem,
                            )
                        }
                    }
                } else if (filtered.isEmpty()) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.Search,
                                title = "No matching items",
                                subtitle = "Try clearing your category filter or search terms.",
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 96.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            InventoryItemCard(
                                item = item,
                                onDecrement = { onAdjustQuantity(item, -1.0) },
                                onIncrement = { onAdjustQuantity(item, 1.0) },
                                onClick = { onEditItem(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxErrorWrapper(message: String) {
    Column(modifier = Modifier.padding(16.dp)) {
        ErrorBanner(message)
    }
}

@Composable
private fun InventoryItemCard(
    item: InventoryItem,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onClick: () -> Unit,
) {
    val extended = LocalExtendedColors.current
    val daysLeft = item.daysUntilExpiry()
    val stockRatio = if (item.parLevel > 0.0) {
        (item.quantity / item.parLevel).toFloat().coerceIn(0f, 1f)
    } else {
        if (item.quantity > 0.0) 1f else 0f
    }

    val stockColor = when {
        item.outOfStock() -> MaterialTheme.colorScheme.error
        item.lowStock() -> extended.warning
        else -> extended.healthy
    }

    val stockBadge = when {
        item.outOfStock() -> Triple("OUT", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error)
        item.lowStock() -> Triple("LOW", extended.warningContainer, extended.warning)
        else -> Triple("IN STOCK", extended.healthyContainer, extended.healthy)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (item.outOfStock() || (daysLeft != null && daysLeft < 0)) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("inventory_card_${item.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = buildString {
                            append(item.categoryEnum().label)
                            append(" • ")
                            append(item.locationEnum().label)
                            if (item.vendorName.isNotBlank()) {
                                append(" • ")
                                append(item.vendorName)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = stockBadge.first,
                    containerColor = stockBadge.second,
                    contentColor = stockBadge.third,
                )
            }

            Spacer(Modifier.height(12.dp))

            // Progress bar vs par level
            LinearProgressIndicator(
                progress = { stockRatio },
                color = stockColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp)),
            )

            Spacer(Modifier.height(12.dp))

            // Bottom metadata + stepper controls (48dp touch targets)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${formatQuantity(item.quantity)} ${item.unit}",
                            style = MaterialTheme.typography.titleLarge,
                            color = stockColor,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "/ Par ${formatQuantity(item.parLevel)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Expiry / Best Before & SKU metadata row
                    val shelfType = item.shelfLifeEnum()
                    if (shelfType != ShelfLifeType.NONE && item.expiryDateMillis != null) {
                        val expColor = when {
                            daysLeft != null && daysLeft < 0 -> MaterialTheme.colorScheme.error
                            daysLeft != null && daysLeft <= 3 -> extended.warning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val prefix = if (shelfType == ShelfLifeType.EXPIRY) "EXP" else "BBE"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = expColor,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "$prefix ${formatDateShort(item.expiryDateMillis)}" +
                                    when {
                                        daysLeft == null -> ""
                                        daysLeft < 0 -> " (Expired)"
                                        daysLeft == 0 -> " (Today)"
                                        daysLeft <= 3 -> " (${daysLeft}d)"
                                        else -> ""
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = expColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else if (item.sku.isNotBlank()) {
                        Text(
                            text = "SKU ${item.sku}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                // Stepper controls (full 48.dp touch targets via unsized IconButton)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = onDecrement,
                        enabled = item.quantity > 0.0,
                        modifier = Modifier.testTag("decrement_${item.id}"),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Remove,
                                contentDescription = "Decrease ${item.name} quantity",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onIncrement,
                        modifier = Modifier.testTag("increment_${item.id}"),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Increase ${item.name} quantity",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
