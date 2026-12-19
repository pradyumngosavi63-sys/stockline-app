package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.InventoryItem
import com.example.data.Vendor
import com.example.ui.UiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalExtendedColors
import java.util.Locale

@Composable
fun VendorsScreen(
    vendorsState: UiState<List<Vendor>>,
    inventory: List<InventoryItem>,
    onAddVendor: () -> Unit,
    onEditVendor: (Vendor) -> Unit,
    onCreatePoForVendor: (Vendor) -> Unit,
    modifier: Modifier = Modifier,
) {
    var search by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search suppliers, categories, contacts...") },
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("vendor_search_input"),
        )

        when (vendorsState) {
            is UiState.Loading -> LoadingStatePanel("Loading supplier directory...")
            is UiState.Error -> Column(Modifier.padding(16.dp)) { ErrorBanner(vendorsState.message) }
            is UiState.Success -> {
                val allVendors = vendorsState.data
                val filtered = remember(allVendors, search) {
                    val q = search.trim().lowercase(Locale.US)
                    if (q.isEmpty()) allVendors
                    else allVendors.filter {
                        it.name.lowercase(Locale.US).contains(q) ||
                            it.category.lowercase(Locale.US).contains(q) ||
                            it.contactName.lowercase(Locale.US).contains(q)
                    }
                }

                if (allVendors.isEmpty()) {
                    LazyColumn(contentPadding = PaddingValues(16.dp), modifier = Modifier.fillMaxSize()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Filled.Storefront,
                                title = "No suppliers added yet",
                                subtitle = "Add your coffee roasters, dairy farms, produce wholesalers, and packaging distributors to generate one-tap POs.",
                                ctaLabel = "Add First Vendor",
                                onCtaClick = onAddVendor,
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(filtered, key = { it.id }) { vendor ->
                            val linkedItems = remember(inventory, vendor.id) {
                                inventory.filter { it.vendorId == vendor.id }
                            }
                            val lowCount = remember(linkedItems) {
                                linkedItems.count { it.outOfStock() || it.lowStock() }
                            }
                            VendorCard(
                                vendor = vendor,
                                linkedItemCount = linkedItems.size,
                                lowStockCount = lowCount,
                                onEdit = { onEditVendor(vendor) },
                                onCreatePo = { onCreatePoForVendor(vendor) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VendorCard(
    vendor: Vendor,
    linkedItemCount: Int,
    lowStockCount: Int,
    onEdit: () -> Unit,
    onCreatePo: () -> Unit,
) {
    val context = LocalContext.current
    val extended = LocalExtendedColors.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onEdit)
            .testTag("vendor_card_${vendor.id}"),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = vendor.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = listOf(vendor.category, vendor.contactName)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                            .ifBlank { "General Supplier" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    text = "${vendor.leadTimeDays}D LEAD",
                    containerColor = extended.infoContainer,
                    contentColor = extended.info,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = "$linkedItemCount SKU${if (linkedItemCount == 1) "" else "S"}",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (lowStockCount > 0) {
                    StatusPill(
                        text = "$lowStockCount LOW STOCK",
                        containerColor = extended.warningContainer,
                        contentColor = extended.warning,
                    )
                }
            }

            if (vendor.notes.isNotBlank()) {
                Text(
                    text = vendor.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (vendor.phone.isNotBlank()) {
                    IconButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${vendor.phone}"))
                            runCatching { context.startActivity(intent) }
                        },
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = "Call ${vendor.name}",
                                tint = extended.healthy,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(18.dp),
                            )
                        }
                    }
                }
                if (vendor.email.isNotBlank()) {
                    IconButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${vendor.email}"))
                            runCatching { context.startActivity(intent) }
                        },
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Email,
                                contentDescription = "Email ${vendor.name}",
                                tint = extended.info,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(18.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onCreatePo,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("vendor_create_po_${vendor.id}"),
                ) {
                    Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (lowStockCount > 0) "Order $lowStockCount Low" else "Create PO")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VendorEditorSheet(
    existingVendor: Vendor?,
    isSaving: Boolean,
    onSave: (Vendor) -> Unit,
    onDelete: ((Vendor) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = existingVendor != null && existingVendor.id.isNotBlank()

    var name by remember(existingVendor) { mutableStateOf(existingVendor?.name ?: "") }
    var contactName by remember(existingVendor) { mutableStateOf(existingVendor?.contactName ?: "") }
    var phone by remember(existingVendor) { mutableStateOf(existingVendor?.phone ?: "") }
    var email by remember(existingVendor) { mutableStateOf(existingVendor?.email ?: "") }
    var category by remember(existingVendor) { mutableStateOf(existingVendor?.category ?: "") }
    var leadTimeText by remember(existingVendor) {
        mutableStateOf((existingVendor?.leadTimeDays ?: 2L).toString())
    }
    var notes by remember(existingVendor) { mutableStateOf(existingVendor?.notes ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocalShipping,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isEdit) "Edit Vendor" else "New Vendor",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                if (isEdit && onDelete != null) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete vendor",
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
                label = { Text("Vendor / Supplier Name *") },
                placeholder = { Text("e.g., RoastCraft Roasters, Valley Produce") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vendor_name_input"),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = category,
                    onValueChange = { if (it.length <= 50) category = it },
                    label = { Text("Specialty") },
                    placeholder = { Text("Dairy, Produce") },
                    singleLine = true,
                    modifier = Modifier.weight(1.5f),
                )
                OutlinedTextField(
                    value = leadTimeText,
                    onValueChange = { leadTimeText = it },
                    label = { Text("Lead (Days)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = contactName,
                onValueChange = { if (it.length <= 80) contactName = it },
                label = { Text("Contact Rep") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { if (it.length <= 40) phone = it },
                    label = { Text("Phone") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { if (it.length <= 120) email = it },
                    label = { Text("Order Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { if (it.length <= 300) notes = it },
                label = { Text("Delivery Windows & Terms") },
                placeholder = { Text("Cutoff time, min order, account #...") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    val trimmed = name.trim()
                    val leadDays = leadTimeText.toLongOrNull()
                    when {
                        trimmed.isEmpty() -> validationError = "Please enter a vendor name."
                        leadDays == null || leadDays < 0L || leadDays > 365L ->
                            validationError = "Lead time must be between 0 and 365 days."
                        else -> {
                            validationError = null
                            onSave(
                                Vendor(
                                    id = existingVendor?.id ?: "",
                                    userId = existingVendor?.userId ?: "",
                                    name = trimmed,
                                    contactName = contactName.trim(),
                                    phone = phone.trim(),
                                    email = email.trim(),
                                    category = category.trim(),
                                    leadTimeDays = leadDays,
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
                    .testTag("save_vendor_button"),
            ) {
                Text(if (isEdit) "Save Vendor" else "Add Vendor")
            }
        }
    }

    if (showDeleteConfirm && existingVendor != null && onDelete != null) {
        ConfirmDeleteDialog(
            title = "Remove ${existingVendor.name}?",
            body = "This removes the vendor from your supplier directory.",
            onConfirm = {
                showDeleteConfirm = false
                onDelete(existingVendor)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
