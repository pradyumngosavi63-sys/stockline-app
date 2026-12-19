package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.PoStatus
import com.example.data.PurchaseOrder
import com.example.data.formatCurrency
import com.example.data.formatDateShort
import com.example.data.formatQuantity
import com.example.ui.UiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalExtendedColors

@Composable
fun PurchaseOrdersScreen(
    ordersState: UiState<List<PurchaseOrder>>,
    onCreateOrder: () -> Unit,
    onMarkSent: (PurchaseOrder) -> Unit,
    onReceiveOrder: (PurchaseOrder) -> Unit,
    onCancelOrder: (PurchaseOrder) -> Unit,
    onDeleteOrder: (PurchaseOrder) -> Unit,
    modifier: Modifier = Modifier,
) {
    var statusFilter by remember { mutableStateOf<PoStatus?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("All POs") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
            items(PoStatus.entries) { status ->
                FilterChip(
                    selected = statusFilter == status,
                    onClick = { statusFilter = if (statusFilter == status) null else status },
                    label = { Text(status.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        when (ordersState) {
            is UiState.Loading -> LoadingStatePanel("Loading purchase orders...")
            is UiState.Error -> Column(Modifier.padding(16.dp)) { ErrorBanner(ordersState.message) }
            is UiState.Success -> {
                val allOrders = ordersState.data
                val filtered = remember(allOrders, statusFilter) {
                    if (statusFilter == null) allOrders
                    else allOrders.filter { it.statusEnum() == statusFilter }
                }

                if (allOrders.isEmpty()) {
                    LazyColumn(contentPadding = PaddingValues(16.dp), modifier = Modifier.fillMaxSize()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.ReceiptLong,
                                title = "No purchase orders yet",
                                subtitle = "Generate a purchase order from low-stock ingredients or select a vendor, share it, and receive deliveries to auto-restock your pantry.",
                                ctaLabel = "Generate Purchase Order",
                                onCtaClick = onCreateOrder,
                            )
                        }
                    }
                } else if (filtered.isEmpty()) {
                    LazyColumn(contentPadding = PaddingValues(16.dp), modifier = Modifier.fillMaxSize()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.ReceiptLong,
                                title = "No ${statusFilter?.label?.lowercase() ?: ""} orders",
                                subtitle = "Switch filter tabs or create a new purchase order.",
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filtered, key = { it.id }) { order ->
                            PurchaseOrderCard(
                                order = order,
                                onMarkSent = { onMarkSent(order) },
                                onReceive = { onReceiveOrder(order) },
                                onCancel = { onCancelOrder(order) },
                                onDelete = { onDeleteOrder(order) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PurchaseOrderCard(
    order: PurchaseOrder,
    onMarkSent: () -> Unit,
    onReceive: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val extended = LocalExtendedColors.current
    val status = order.statusEnum()
    var expanded by remember { mutableStateOf(status == PoStatus.DRAFT || status == PoStatus.SENT) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val (badgeBg, badgeFg) = when (status) {
        PoStatus.DRAFT -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        PoStatus.SENT -> extended.infoContainer to extended.info
        PoStatus.RECEIVED -> extended.healthyContainer to extended.healthy
        PoStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
    }

    val createdDateStr = order.createdAt?.toDate()?.time?.let { formatDateShort(it) } ?: "Just now"

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("po_card_${order.id}"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded },
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = order.poNumber,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            text = status.label.uppercase(),
                            containerColor = badgeBg,
                            contentColor = badgeFg,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = order.vendorName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${order.lines.size} line(s) • $createdDateStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatCurrency(order.totalAmount),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse details" else "Expand details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    order.lines.forEach { line ->
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = line.itemName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (line.sku.isNotBlank()) {
                                    Text(
                                        text = "SKU ${line.sku}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = "${formatQuantity(line.quantity)} ${line.unit}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = formatCurrency(line.lineTotal()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (order.notes.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Note: ${order.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Action bar
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (status == PoStatus.DRAFT) {
                            OutlinedButton(
                                onClick = onMarkSent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Sent")
                            }
                        }

                        if (!status.terminal) {
                            Button(
                                onClick = onReceive,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extended.healthy,
                                    contentColor = MaterialTheme.colorScheme.onSecondary,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("receive_po_${order.id}"),
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Receive")
                            }
                        }

                        IconButton(
                            onClick = {
                                val text = buildShareablePoText(order)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Purchase Order ${order.poNumber} - ${order.vendorName}")
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Purchase Order"))
                                }
                            },
                            modifier = Modifier.testTag("share_po_${order.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share purchase order",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }

                        if (!status.terminal) {
                            IconButton(onClick = onCancel) {
                                Icon(
                                    imageVector = Icons.Filled.Cancel,
                                    contentDescription = "Cancel purchase order",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        } else {
                            IconButton(onClick = { showDeleteConfirm = true }) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete purchase order",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        ConfirmDeleteDialog(
            title = "Delete ${order.poNumber}?",
            body = "This permanently removes this purchase order record.",
            onConfirm = {
                showDeleteConfirm = false
                onDelete()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}

private fun buildShareablePoText(order: PurchaseOrder): String = buildString {
    appendLine("PURCHASE ORDER: ${order.poNumber}")
    appendLine("Vendor: ${order.vendorName}")
    appendLine("Status: ${order.statusEnum().label}")
    appendLine("--------------------------------")
    order.lines.forEach { line ->
        append("• ${line.itemName}: ${formatQuantity(line.quantity)} ${line.unit}")
        if (line.unitCost > 0.0) {
            append(" @ ${formatCurrency(line.unitCost)} = ${formatCurrency(line.lineTotal())}")
        }
        appendLine()
    }
    appendLine("--------------------------------")
    appendLine("Estimated Total: ${formatCurrency(order.totalAmount)}")
    if (order.notes.isNotBlank()) {
        appendLine("Notes: ${order.notes}")
    }
}
