package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RemoveShoppingCart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AlertSeverity
import com.example.data.AlertType
import com.example.data.InventoryItem
import com.example.data.PoStatus
import com.example.data.PurchaseOrder
import com.example.data.StockAlert
import com.example.data.formatCurrency
import com.example.data.formatQuantity
import com.example.ui.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.LoadingStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalExtendedColors

private enum class AlertFilter(val label: String) {
    ALL("All Alerts"),
    EXPIRY("Expiry & BBE"),
    STOCK("Low / Out"),
}

@Composable
fun AlertsDashboardScreen(
    inventoryState: UiState<List<InventoryItem>>,
    ordersState: UiState<List<PurchaseOrder>>,
    alerts: List<StockAlert>,
    onEditItem: (InventoryItem) -> Unit,
    onZeroOutWaste: (InventoryItem) -> Unit,
    onQuickRestockToPar: (InventoryItem) -> Unit,
    onCreatePoForItem: (InventoryItem) -> Unit,
    onGenerateAllLowStockPo: () -> Unit,
    onAddFirstItem: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = LocalExtendedColors.current
    var filter by remember { mutableStateOf(AlertFilter.ALL) }

    val inventory = (inventoryState as? UiState.Success)?.data ?: emptyList()
    val orders = (ordersState as? UiState.Success)?.data ?: emptyList()

    val criticalCount = remember(alerts) { alerts.count { it.severity == AlertSeverity.CRITICAL } }
    val expiryCount = remember(alerts) {
        alerts.count { it.type == AlertType.EXPIRED || it.type == AlertType.EXPIRING_SOON }
    }
    val lowStockCount = remember(alerts) {
        alerts.count { it.type == AlertType.OUT_OF_STOCK || it.type == AlertType.LOW_STOCK }
    }
    val openPoCount = remember(orders) {
        orders.count { it.statusEnum() == PoStatus.DRAFT || it.statusEnum() == PoStatus.SENT }
    }
    val totalValue = remember(inventory) {
        inventory.sumOf { it.quantity * it.unitCost }
    }

    val filteredAlerts = remember(alerts, filter) {
        when (filter) {
            AlertFilter.ALL -> alerts
            AlertFilter.EXPIRY -> alerts.filter {
                it.type == AlertType.EXPIRED || it.type == AlertType.EXPIRING_SOON
            }
            AlertFilter.STOCK -> alerts.filter {
                it.type == AlertType.OUT_OF_STOCK || it.type == AlertType.LOW_STOCK
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        // Real-Time KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    KpiMetricTile(
                        label = "Critical Alerts",
                        value = criticalCount.toString(),
                        icon = Icons.Filled.WarningAmber,
                        accentColor = if (criticalCount > 0) MaterialTheme.colorScheme.error else extended.healthy,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricTile(
                        label = "Expiry / BBE ≤3d",
                        value = expiryCount.toString(),
                        icon = Icons.Filled.Schedule,
                        accentColor = if (expiryCount > 0) extended.warning else extended.healthy,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    KpiMetricTile(
                        label = "Open POs",
                        value = openPoCount.toString(),
                        icon = Icons.Filled.ReceiptLong,
                        accentColor = extended.info,
                        modifier = Modifier.weight(1f),
                    )
                    KpiMetricTile(
                        label = "Stock Value",
                        value = formatCurrency(totalValue),
                        icon = Icons.Filled.Inventory2,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // One-tap Auto-PO banner whenever items are low or out of stock
        if (lowStockCount > 0) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$lowStockCount item(s) below alert floor",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "Build a replenishment purchase order pre-filled to par levels.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = onGenerateAllLowStockPo,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("auto_generate_low_stock_po_button"),
                        ) {
                            Text("Build PO")
                        }
                    }
                }
            }
        }

        // Filter row
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AlertFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }

        when (inventoryState) {
            is UiState.Loading -> item { LoadingStatePanel("Monitoring live alerts...") }
            is UiState.Error -> item { ErrorBanner(inventoryState.message) }
            is UiState.Success -> {
                if (inventory.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Filled.Inventory2,
                            title = "No kitchen items tracked yet",
                            subtitle = "Add ingredients with par levels and Use-By / Best-Before dates to unlock real-time prep-line alerts.",
                            ctaLabel = "Add First Item",
                            onCtaClick = onAddFirstItem,
                        )
                    }
                } else if (filteredAlerts.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Filled.CheckCircleOutline,
                            title = "Kitchen line is clear",
                            subtitle = "No active stock shortages or upcoming expiry warnings in this view.",
                        )
                    }
                } else {
                    items(filteredAlerts, key = { it.id }) { alert ->
                        AlertActionCard(
                            alert = alert,
                            onEditItem = { onEditItem(alert.item) },
                            onZeroOutWaste = { onZeroOutWaste(alert.item) },
                            onQuickRestockToPar = { onQuickRestockToPar(alert.item) },
                            onCreatePoForItem = { onCreatePoForItem(alert.item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertActionCard(
    alert: StockAlert,
    onEditItem: () -> Unit,
    onZeroOutWaste: () -> Unit,
    onQuickRestockToPar: () -> Unit,
    onCreatePoForItem: () -> Unit,
) {
    val extended = LocalExtendedColors.current
    val isCritical = alert.severity == AlertSeverity.CRITICAL
    val accent = if (isCritical) MaterialTheme.colorScheme.error else extended.warning
    val badgeBg = if (isCritical) MaterialTheme.colorScheme.errorContainer else extended.warningContainer

    val icon = when (alert.type) {
        AlertType.EXPIRED -> Icons.Filled.EventBusy
        AlertType.EXPIRING_SOON -> Icons.Filled.Schedule
        AlertType.OUT_OF_STOCK -> Icons.Filled.RemoveShoppingCart
        AlertType.LOW_STOCK -> Icons.Filled.WarningAmber
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alert_card_${alert.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = alert.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = alert.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = alert.badgeText,
                    containerColor = badgeBg,
                    contentColor = accent,
                )
            }

            // Contextual one-tap kitchen staff action buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (alert.type == AlertType.EXPIRED || alert.type == AlertType.EXPIRING_SOON) {
                    OutlinedButton(
                        onClick = onEditItem,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.EditCalendar, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rotate Batch")
                    }
                    if (alert.item.quantity > 0.0) {
                        Button(
                            onClick = onZeroOutWaste,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Zero Out Waste")
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onQuickRestockToPar,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Set to Par (${formatQuantity(alert.item.parLevel)})")
                    }
                    Button(
                        onClick = onCreatePoForItem,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Order PO")
                    }
                }
            }
        }
    }
}
