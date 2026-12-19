package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.InventoryCategory
import com.example.data.InventoryItem
import com.example.data.ShelfLifeType
import com.example.data.StorageLocation
import com.example.data.Vendor
import com.example.data.formatDateShort
import com.example.data.formatQuantity
import com.example.ui.components.ConfirmDeleteDialog
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemEditorSheet(
    existingItem: InventoryItem?,
    prefilledSku: String = "",
    vendors: List<Vendor>,
    isSaving: Boolean,
    onSave: (InventoryItem) -> Unit,
    onDelete: ((InventoryItem) -> Unit)? = null,
    onScanBarcodeRequested: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = existingItem != null && existingItem.id.isNotBlank()

    var name by remember(existingItem) { mutableStateOf(existingItem?.name ?: "") }
    var sku by remember(existingItem, prefilledSku) {
        mutableStateOf(existingItem?.sku?.ifBlank { prefilledSku } ?: prefilledSku)
    }
    var category by remember(existingItem) {
        mutableStateOf(existingItem?.categoryEnum() ?: InventoryCategory.PRODUCE)
    }
    var location by remember(existingItem) {
        mutableStateOf(existingItem?.locationEnum() ?: StorageLocation.WALK_IN)
    }
    var quantityText by remember(existingItem) {
        mutableStateOf(existingItem?.let { formatQuantity(it.quantity) } ?: "10")
    }
    var parText by remember(existingItem) {
        mutableStateOf(existingItem?.let { formatQuantity(it.parLevel) } ?: "20")
    }
    var reorderText by remember(existingItem) {
        mutableStateOf(existingItem?.let { formatQuantity(it.reorderPoint) } ?: "5")
    }
    var unit by remember(existingItem) { mutableStateOf(existingItem?.unit ?: "kg") }
    var costText by remember(existingItem) {
        mutableStateOf(existingItem?.unitCost?.takeIf { it > 0.0 }?.toString() ?: "")
    }
    var shelfLifeType by remember(existingItem) {
        mutableStateOf(existingItem?.shelfLifeEnum() ?: ShelfLifeType.EXPIRY)
    }
    var expiryMillis by remember(existingItem) {
        mutableStateOf(
            existingItem?.expiryDateMillis ?: (System.currentTimeMillis() + TimeUnit.DAYS.toMillis(7))
        )
    }
    var selectedVendorId by remember(existingItem) { mutableStateOf(existingItem?.vendorId ?: "") }
    var selectedVendorName by remember(existingItem) { mutableStateOf(existingItem?.vendorName ?: "") }
    var notes by remember(existingItem) { mutableStateOf(existingItem?.notes ?: "") }

    var vendorDropdownExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (isEdit) "Edit Ingredient / Supply" else "New Ingredient / Supply",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (isEdit && onDelete != null) {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("delete_item_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete item",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            if (validationError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 100) name = it },
                label = { Text("Item Name *") },
                placeholder = { Text("e.g., Barista Oat Milk, Espresso Beans") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_name_input"),
            )

            OutlinedTextField(
                value = sku,
                onValueChange = { if (it.length <= 64) sku = it },
                label = { Text("Barcode / SKU") },
                placeholder = { Text("Scan or type UPC / EAN / internal code") },
                singleLine = true,
                trailingIcon = if (onScanBarcodeRequested != null) {
                    {
                        IconButton(onClick = onScanBarcodeRequested) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = "Scan barcode",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("item_sku_input"),
            )

            // Category chips
            Text("Category", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                InventoryCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) },
                    )
                }
            }

            // Storage Zone chips
            Text("Storage Zone", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StorageLocation.entries.forEach { loc ->
                    FilterChip(
                        selected = location == loc,
                        onClick = { location = loc },
                        label = { Text(loc.label) },
                    )
                }
            }

            // Stock levels row
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it },
                    label = { Text("On Hand *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("item_quantity_input"),
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { if (it.length <= 24) unit = it },
                    label = { Text("Unit *") },
                    placeholder = { Text("kg, L, pcs") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("item_unit_input"),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = reorderText,
                    onValueChange = { reorderText = it },
                    label = { Text("Alert Floor") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = parText,
                    onValueChange = { parText = it },
                    label = { Text("Par Level") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it },
                    label = { Text("Unit $") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }

            // Expiry / Best Before Tracking
            Text("Shelf Life & Expiry Tracking", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ShelfLifeType.entries.forEach { type ->
                    FilterChip(
                        selected = shelfLifeType == type,
                        onClick = { shelfLifeType = type },
                        label = { Text(type.label) },
                    )
                }
            }

            if (shelfLifeType != ShelfLifeType.NONE) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Text(
                                    text = if (shelfLifeType == ShelfLifeType.EXPIRY) "Use By / Expiry Date" else "Best Before Date",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = formatDateShort(expiryMillis),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("pick_expiry_date_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Change")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(2 to "+2d", 5 to "+5d", 14 to "+14d", 30 to "+30d").forEach { (days, label) ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        expiryMillis = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(days.toLong())
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }

            // Vendor selector
            if (vendors.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = vendorDropdownExpanded,
                    onExpandedChange = { vendorDropdownExpanded = !vendorDropdownExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedVendorName.ifBlank { "No Vendor Assigned" },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Preferred Vendor") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = vendorDropdownExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = vendorDropdownExpanded,
                        onDismissRequest = { vendorDropdownExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("No Vendor Assigned") },
                            onClick = {
                                selectedVendorId = ""
                                selectedVendorName = ""
                                vendorDropdownExpanded = false
                            },
                        )
                        vendors.forEach { vendor ->
                            DropdownMenuItem(
                                text = { Text("${vendor.name} (${vendor.leadTimeDays}d lead)") },
                                onClick = {
                                    selectedVendorId = vendor.id
                                    selectedVendorName = vendor.name
                                    vendorDropdownExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 300) notes = it },
                label = { Text("Kitchen / Batch Notes") },
                placeholder = { Text("FIFO rotation, lot #, prep instructions...") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    val trimmedName = name.trim()
                    val trimmedUnit = unit.trim()
                    val qty = quantityText.toDoubleOrNull()
                    val par = parText.toDoubleOrNull() ?: 0.0
                    val reorder = reorderText.toDoubleOrNull() ?: 0.0
                    val cost = costText.toDoubleOrNull() ?: 0.0

                    when {
                        trimmedName.isEmpty() -> validationError = "Please enter an item name."
                        trimmedUnit.isEmpty() -> validationError = "Please enter a unit (e.g., kg, L, pcs)."
                        qty == null || qty < 0.0 -> validationError = "Quantity must be 0 or greater."
                        par < 0.0 || reorder < 0.0 || cost < 0.0 -> validationError = "Numeric fields cannot be negative."
                        else -> {
                            validationError = null
                            onSave(
                                InventoryItem(
                                    id = existingItem?.id ?: "",
                                    userId = existingItem?.userId ?: "",
                                    name = trimmedName,
                                    sku = sku.trim(),
                                    category = category.name,
                                    storageLocation = location.name,
                                    quantity = qty,
                                    parLevel = par,
                                    reorderPoint = reorder,
                                    unit = trimmedUnit,
                                    unitCost = cost,
                                    dateType = shelfLifeType.name,
                                    expiryDateMillis = if (shelfLifeType == ShelfLifeType.NONE) null else expiryMillis,
                                    vendorId = selectedVendorId,
                                    vendorName = selectedVendorName,
                                    notes = notes.trim(),
                                )
                            )
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_item_button"),
            ) {
                Text(if (isEdit) "Save Changes" else "Add to Inventory")
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = expiryMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { expiryMillis = it }
                        showDatePicker = false
                    }
                ) { Text("Set Date") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm && existingItem != null && onDelete != null) {
        ConfirmDeleteDialog(
            title = "Remove ${existingItem.name}?",
            body = "This removes the ingredient from your live stock inventory.",
            onConfirm = {
                showDeleteConfirm = false
                onDelete(existingItem)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
