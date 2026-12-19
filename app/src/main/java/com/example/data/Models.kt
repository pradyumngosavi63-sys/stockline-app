package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

enum class InventoryCategory(val label: String) {
    PRODUCE("Produce"),
    DAIRY("Dairy"),
    DRY_GOODS("Dry Goods"),
    COFFEE_TEA("Coffee & Tea"),
    PROTEIN("Protein"),
    BEVERAGE("Beverages"),
    SUPPLIES("Supplies"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): InventoryCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class StorageLocation(val label: String) {
    WALK_IN("Walk-In"),
    DRY_STORAGE("Dry Pantry"),
    FREEZER("Freezer"),
    BAR_STATION("Bar Station"),
    PREP_LINE("Prep Line");

    companion object {
        fun fromRaw(raw: String): StorageLocation =
            entries.firstOrNull { it.name == raw } ?: DRY_STORAGE
    }
}

enum class ShelfLifeType(val label: String) {
    EXPIRY("Use By / Expiry"),
    BEST_BEFORE("Best Before"),
    NONE("No Date Tracked");

    companion object {
        fun fromRaw(raw: String): ShelfLifeType =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class PoStatus(val label: String) {
    DRAFT("Draft"),
    SENT("Sent"),
    RECEIVED("Received"),
    CANCELLED("Cancelled");

    val terminal: Boolean
        get() = this == RECEIVED || this == CANCELLED

    companion object {
        fun fromRaw(raw: String): PoStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val sku: String = "",
    val category: String = InventoryCategory.OTHER.name,
    val storageLocation: String = StorageLocation.DRY_STORAGE.name,
    val quantity: Double = 0.0,
    val parLevel: Double = 10.0,
    val reorderPoint: Double = 3.0,
    val unit: String = "pcs",
    val unitCost: Double = 0.0,
    val dateType: String = ShelfLifeType.NONE.name,
    val expiryDateMillis: Long? = null,
    val vendorId: String = "",
    val vendorName: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun categoryEnum(): InventoryCategory = InventoryCategory.fromRaw(category)
    fun locationEnum(): StorageLocation = StorageLocation.fromRaw(storageLocation)
    fun shelfLifeEnum(): ShelfLifeType = ShelfLifeType.fromRaw(dateType)

    fun outOfStock(): Boolean = quantity <= 0.0001
    fun lowStock(): Boolean = !outOfStock() && quantity <= reorderPoint

    fun daysUntilExpiry(nowMillis: Long = System.currentTimeMillis()): Int? {
        val exp = expiryDateMillis ?: return null
        if (shelfLifeEnum() == ShelfLifeType.NONE) return null
        val diff = exp - nowMillis
        return if (diff < 0L) {
            -(((-diff) / TimeUnit.DAYS.toMillis(1)).toInt() + 1)
        } else {
            (diff / TimeUnit.DAYS.toMillis(1)).toInt()
        }
    }

    fun recommendedOrderQty(): Double {
        val deficit = parLevel - quantity
        return if (deficit > 0.0) ceil(deficit) else 1.0
    }
}

@Keep
@IgnoreExtraProperties
data class Vendor(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val contactName: String = "",
    val phone: String = "",
    val email: String = "",
    val category: String = "",
    val leadTimeDays: Long = 1L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PoLineItem(
    val itemId: String = "",
    val itemName: String = "",
    val sku: String = "",
    val unit: String = "pcs",
    val quantity: Double = 1.0,
    val unitCost: Double = 0.0,
) {
    fun lineTotal(): Double = quantity * unitCost

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "itemId" to itemId,
        "itemName" to itemName,
        "sku" to sku,
        "unit" to unit,
        "quantity" to quantity,
        "unitCost" to unitCost,
    )
}

@Keep
@IgnoreExtraProperties
data class PurchaseOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val poNumber: String = "",
    val vendorId: String = "",
    val vendorName: String = "",
    val status: String = PoStatus.DRAFT.name,
    val lines: List<PoLineItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun statusEnum(): PoStatus = PoStatus.fromRaw(status)
}

enum class AlertSeverity(val priority: Int) {
    CRITICAL(0),
    WARNING(1),
}

enum class AlertType {
    EXPIRED,
    EXPIRING_SOON,
    OUT_OF_STOCK,
    LOW_STOCK,
}

data class StockAlert(
    val id: String,
    val item: InventoryItem,
    val type: AlertType,
    val severity: AlertSeverity,
    val title: String,
    val subtitle: String,
    val badgeText: String,
)

fun formatQuantity(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

fun formatCurrency(value: Double): String {
    return String.format(Locale.US, "$%.2f", value)
}

fun formatDateShort(millis: Long): String {
    val formatter = SimpleDateFormat("MMM d, yyyy", Locale.US)
    return formatter.format(Date(millis))
}

fun computeRealTimeAlerts(
    items: List<InventoryItem>,
    nowMillis: Long = System.currentTimeMillis(),
): List<StockAlert> {
    val alerts = mutableListOf<StockAlert>()

    for (item in items) {
        val days = item.daysUntilExpiry(nowMillis)
        val shelfType = item.shelfLifeEnum()
        if (days != null && shelfType != ShelfLifeType.NONE) {
            when {
                days < 0 -> {
                    val overdueDays = -days
                    val label = if (shelfType == ShelfLifeType.EXPIRY) "EXPIRED" else "PAST BBE"
                    alerts.add(
                        StockAlert(
                            id = "exp_${item.id}",
                            item = item,
                            type = AlertType.EXPIRED,
                            severity = AlertSeverity.CRITICAL,
                            title = item.name,
                            subtitle = "${item.locationEnum().label} • ${formatQuantity(item.quantity)} ${item.unit} on hand • $overdueDays d overdue",
                            badgeText = label,
                        )
                    )
                }
                days <= 3 -> {
                    val severity = if (days == 0 && shelfType == ShelfLifeType.EXPIRY) {
                        AlertSeverity.CRITICAL
                    } else {
                        AlertSeverity.WARNING
                    }
                    val prefix = if (shelfType == ShelfLifeType.EXPIRY) "Expires" else "Best before"
                    val whenText = when (days) {
                        0 -> "today"
                        1 -> "tomorrow"
                        else -> "in ${days}d"
                    }
                    alerts.add(
                        StockAlert(
                            id = "soon_${item.id}",
                            item = item,
                            type = AlertType.EXPIRING_SOON,
                            severity = severity,
                            title = item.name,
                            subtitle = "$prefix $whenText • ${item.locationEnum().label} • ${formatQuantity(item.quantity)} ${item.unit}",
                            badgeText = if (days == 0) "TODAY" else "${days}D LEFT",
                        )
                    )
                }
            }
        }

        when {
            item.outOfStock() -> {
                alerts.add(
                    StockAlert(
                        id = "oos_${item.id}",
                        item = item,
                        type = AlertType.OUT_OF_STOCK,
                        severity = AlertSeverity.CRITICAL,
                        title = item.name,
                        subtitle = "0 ${item.unit} remaining • Par ${formatQuantity(item.parLevel)} ${item.unit}" +
                            if (item.vendorName.isNotBlank()) " • ${item.vendorName}" else "",
                        badgeText = "OUT OF STOCK",
                    )
                )
            }
            item.lowStock() -> {
                alerts.add(
                    StockAlert(
                        id = "low_${item.id}",
                        item = item,
                        type = AlertType.LOW_STOCK,
                        severity = AlertSeverity.WARNING,
                        title = item.name,
                        subtitle = "${formatQuantity(item.quantity)} / ${formatQuantity(item.reorderPoint)} ${item.unit} alert floor" +
                            if (item.vendorName.isNotBlank()) " • ${item.vendorName}" else "",
                        badgeText = "LOW STOCK",
                    )
                )
            }
        }
    }

    return alerts.sortedWith(
        compareBy<StockAlert> { it.severity.priority }
            .thenBy { it.type.ordinal }
            .thenBy { it.item.name.lowercase(Locale.US) }
    )
}
