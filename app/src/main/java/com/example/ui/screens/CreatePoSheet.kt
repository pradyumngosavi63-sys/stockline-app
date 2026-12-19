package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.InventoryItem
import com.example.data.PoLineItem
import com.example.data.PoStatus
import com.example.data.Vendor
import com.example.data.formatCurrency
import com.example.data.formatQuantity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePoSheet(
    vendors: List<Vendor>,
    inventory: List<InventoryItem>,
    initialVendor: Vendor? = null,
    initialLines: List<PoLineItem> = emptyList(),
    isSaving: Boolean,
    onCreatePo: (vendorId: String, vendorName: String, lines: List<PoLineItem>, notes: String, status: PoStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedVendorId by remember { mutableStateOf(initialVendor?.id ?: "") }
    var vendorName by remember { mutableStateOf(initialVendor?.name ?: "") }
    var notes by remember { mutableStateOf("") }
    var vendorMenuExpanded by remember { mutableStateOf(false) }
    var itemPickerExpanded by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val lines = remember {
        mutableStateListOf<PoLineItem>().apply { addAll(initialLines) }
    }

    val totalAmount = lines.sumOf { it.lineTotal() }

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
            Text(
                text = "Generate Purchase Order",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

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

            // Vendor picker or manual vendor name
            if (vendors.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = vendorMenuExpanded,
                    onExpandedChange = { vendorMenuExpanded = !vendorMenuExpanded },
                ) {
                    OutlinedTextField(
                        value = vendorName,
                        onValueChange = {
                            if (it.length <= 100) {
                                vendorName = it
                                selectedVendorId = ""
                            }
                        },
                        label = { Text("Supplier / Vendor *") },
                        placeholder = { Text("Select a vendor or type name") },
                        singleLine = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = vendorMenuExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryEditable)
                            .testTag("po_vendor_input"),
                    )
                    ExposedDropdownMenu(
                        expanded = vendorMenuExpanded,
                        onDismissRequest = { vendorMenuExpanded = false },
                    ) {
                        vendors.forEach { vendor ->
                            DropdownMenuItem(
                                text = { Text("${vendor.name} (${vendor.leadTimeDays}d lead)") },
                                onClick = {
                                    selectedVendorId = vendor.id
                                    vendorName = vendor.name
                                    vendorMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = vendorName,
                    onValueChange = { if (it.length <= 100) vendorName = it },
                    label = { Text("Supplier / Vendor Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("po_vendor_input"),
                )
            }

            // Auto-fill low stock & Add item controls
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = {
                        val candidates = inventory.filter { item ->
                            val isLow = item.outOfStock() || item.lowStock()
                            val matchesVendor = selectedVendorId.isBlank() || item.vendorId == selectedVendorId
                            isLow && matchesVendor
                        }.ifEmpty {
                            inventory.filter { it.outOfStock() || it.lowStock() }
                        }
                        if (candidates.isEmpty()) {
                            validationError = "All matching items are currently above their alert floor."
                        } else {
                            validationError = null
                            candidates.take(50).forEach { item ->
                                if (lines.none { it.itemId == item.id }) {
                                    lines.add(
                                        PoLineItem(
                                            itemId = item.id,
                                            itemName = item.name,
                                            sku = item.sku,
                                            unit = item.unit,
                                            quantity = item.recommendedOrderQty(),
                                            unitCost = item.unitCost,
                                        )
                                    )
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("po_autofill_low_stock_button"),
                ) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Auto-Fill Low Stock")
                }
            }

            if (inventory.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = itemPickerExpanded,
                    onExpandedChange = { itemPickerExpanded = !itemPickerExpanded },
                ) {
                    OutlinedTextField(
                        value = "Add Ingredient / Supply to Order...",
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = itemPickerExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = itemPickerExpanded,
                        onDismissRequest = { itemPickerExpanded = false },
                    ) {
                        inventory.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Text("${item.name} (${formatQuantity(item.quantity)}/${formatQuantity(item.parLevel)} ${item.unit})")
                                },
                                onClick = {
                                    if (lines.size < 50 && lines.none { it.itemId == item.id }) {
                                        lines.add(
                                            PoLineItem(
                                                itemId = item.id,
                                                itemName = item.name,
                                                sku = item.sku,
                                                unit = item.unit,
                                                quantity = item.recommendedOrderQty(),
                                                unitCost = item.unitCost,
                                            )
                                        )
                                    }
                                    itemPickerExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            // Selected Line Items
            if (lines.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Tap \"Auto-Fill Low Stock\" or pick ingredients above to build your purchase order.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        lines.forEachIndexed { index, line ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = line.itemName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${formatCurrency(line.unitCost)} / ${line.unit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            if (line.quantity > 1.0) {
                                                lines[index] = line.copy(quantity = line.quantity - 1.0)
                                            }
                                        },
                                    ) {
                                        Icon(
                                            Icons.Filled.Remove,
                                            contentDescription = "Decrease order quantity",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    Text(
                                        text = "${formatQuantity(line.quantity)} ${line.unit}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    IconButton(
                                        onClick = {
                                            lines[index] = line.copy(quantity = line.quantity + 1.0)
                                        },
                                    ) {
                                        Icon(
                                            Icons.Filled.Add,
                                            contentDescription = "Increase order quantity",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { lines.removeAt(index) },
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Remove line",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            if (index < lines.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Estimated Total", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = formatCurrency(totalAmount),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 400) notes = it },
                label = { Text("Delivery Instructions / Notes") },
                placeholder = { Text("Deliver before 7am service, back dock...") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = {
                        when {
                            vendorName.trim().isEmpty() -> validationError = "Please enter or select a vendor."
                            lines.isEmpty() -> validationError = "Add at least one item to the purchase order."
                            else -> {
                                validationError = null
                                onCreatePo(selectedVendorId, vendorName.trim(), lines.toList(), notes.trim(), PoStatus.DRAFT)
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("save_po_draft_button"),
                ) {
                    Text("Save Draft")
                }

                Button(
                    onClick = {
                        when {
                            vendorName.trim().isEmpty() -> validationError = "Please enter or select a vendor."
                            lines.isEmpty() -> validationError = "Add at least one item to the purchase order."
                            else -> {
                                validationError = null
                                onCreatePo(selectedVendorId, vendorName.trim(), lines.toList(), notes.trim(), PoStatus.SENT)
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("create_send_po_button"),
                ) {
                    Text("Create & Send")
                }
            }
        }
    }
}
