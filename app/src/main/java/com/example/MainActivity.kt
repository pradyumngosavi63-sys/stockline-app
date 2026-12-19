package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.InventoryItem
import com.example.data.PoLineItem
import com.example.data.PoStatus
import com.example.data.StockLineRepository
import com.example.data.Vendor
import com.example.ui.StockLineViewModel
import com.example.ui.UiState
import com.example.ui.screens.AlertsDashboardScreen
import com.example.ui.screens.BarcodeScannerScreen
import com.example.ui.screens.CreatePoSheet
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.ItemEditorSheet
import com.example.ui.screens.PurchaseOrdersScreen
import com.example.ui.screens.VendorEditorSheet
import com.example.ui.screens.VendorsScreen
import com.example.ui.theme.StockLineTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            StockLineTheme {
                StockLineRoot()
            }
        }
    }
}

private enum class StockLineTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    ALERTS(R.string.nav_alerts, Icons.Filled.NotificationsActive, Icons.Outlined.NotificationsActive, "nav_alerts"),
    INVENTORY(R.string.nav_inventory, Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_inventory"),
    SCAN(R.string.nav_scan, Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner, "nav_scan"),
    VENDORS(R.string.nav_vendors, Icons.Filled.Storefront, Icons.Outlined.Storefront, "nav_vendors"),
    ORDERS(R.string.nav_orders, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_orders"),
}

@Composable
private fun StockLineRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            StockLineWorkspace(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email ?: "Kitchen Staff",
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockLineWorkspace(
    currentUserId: String,
    userDisplayName: String,
) {
    val viewModel: StockLineViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StockLineViewModel(StockLineRepository(db), currentUserId)
            }
        },
    )

    val inventoryState by viewModel.inventoryState.collectAsStateWithLifecycle()
    val vendorsState by viewModel.vendorsState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val alerts by viewModel.realTimeAlerts.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val inventory = (inventoryState as? UiState.Success)?.data ?: emptyList()
    val vendors = (vendorsState as? UiState.Success)?.data ?: emptyList()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var activeTab by remember { mutableStateOf(StockLineTab.ALERTS) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    // Modal sheet states
    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var showItemSheet by remember { mutableStateOf(false) }
    var prefilledSku by remember { mutableStateOf("") }

    var editingVendor by remember { mutableStateOf<Vendor?>(null) }
    var showVendorSheet by remember { mutableStateOf(false) }

    var showCreatePoSheet by remember { mutableStateOf(false) }
    var poInitialVendor by remember { mutableStateOf<Vendor?>(null) }
    var poInitialLines by remember { mutableStateOf<List<PoLineItem>>(emptyList()) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Handle system back on non-home tabs cleanly
    BackHandler(enabled = activeTab != StockLineTab.ALERTS) {
        activeTab = StockLineTab.ALERTS
    }

    val openNewItem: (String) -> Unit = { sku ->
        editingItem = null
        prefilledSku = sku
        showItemSheet = true
    }

    val openEditItem: (InventoryItem) -> Unit = { item ->
        editingItem = item
        prefilledSku = ""
        showItemSheet = true
    }

    val openPoBuilder: (Vendor?, List<PoLineItem>) -> Unit = { vendor, lines ->
        poInitialVendor = vendor
        poInitialLines = lines
        showCreatePoSheet = true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Inventory2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(7.dp)
                                        .size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = when (activeTab) {
                                        StockLineTab.ALERTS -> "Live Kitchen Alerts"
                                        StockLineTab.INVENTORY -> "Ingredients & Supplies"
                                        StockLineTab.SCAN -> "Barcode Scanner"
                                        StockLineTab.VENDORS -> "Supplier Directory"
                                        StockLineTab.ORDERS -> "Purchase Orders"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier.testTag("sign_out_menu_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(R.string.sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        StockLineTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        alertCount = if (tab == StockLineTab.ALERTS) alerts.size else 0,
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                when (activeTab) {
                    StockLineTab.INVENTORY, StockLineTab.ALERTS -> {
                        FloatingActionButton(
                            onClick = { openNewItem("") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_item"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_add_item))
                        }
                    }
                    StockLineTab.VENDORS -> {
                        FloatingActionButton(
                            onClick = {
                                editingVendor = null
                                showVendorSheet = true
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_vendor"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_add_vendor))
                        }
                    }
                    StockLineTab.ORDERS -> {
                        FloatingActionButton(
                            onClick = { openPoBuilder(null, emptyList()) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_create_po"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.action_new_po))
                        }
                    }
                    StockLineTab.SCAN -> Unit
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        StockLineTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        alertCount = if (tab == StockLineTab.ALERTS) alerts.size else 0,
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (activeTab) {
                        StockLineTab.ALERTS -> {
                            AlertsDashboardScreen(
                                inventoryState = inventoryState,
                                ordersState = ordersState,
                                alerts = alerts,
                                onEditItem = openEditItem,
                                onZeroOutWaste = { item ->
                                    viewModel.setQuantity(item, 0.0, "Logged waste: ${item.name} zeroed out")
                                },
                                onQuickRestockToPar = { item ->
                                    val target = if (item.parLevel > item.quantity) item.parLevel else item.quantity + 1.0
                                    viewModel.setQuantity(item, target, "Restocked ${item.name} to par")
                                },
                                onCreatePoForItem = { item ->
                                    val linkedVendor = vendors.firstOrNull { it.id == item.vendorId }
                                    val line = PoLineItem(
                                        itemId = item.id,
                                        itemName = item.name,
                                        sku = item.sku,
                                        unit = item.unit,
                                        quantity = item.recommendedOrderQty(),
                                        unitCost = item.unitCost,
                                    )
                                    openPoBuilder(linkedVendor, listOf(line))
                                },
                                onGenerateAllLowStockPo = {
                                    val lowLines = inventory
                                        .filter { it.outOfStock() || it.lowStock() }
                                        .take(50)
                                        .map { item ->
                                            PoLineItem(
                                                itemId = item.id,
                                                itemName = item.name,
                                                sku = item.sku,
                                                unit = item.unit,
                                                quantity = item.recommendedOrderQty(),
                                                unitCost = item.unitCost,
                                            )
                                        }
                                    val firstVendorId = inventory.firstOrNull {
                                        (it.outOfStock() || it.lowStock()) && it.vendorId.isNotBlank()
                                    }?.vendorId
                                    val defaultVendor = vendors.firstOrNull { it.id == firstVendorId }
                                    openPoBuilder(defaultVendor, lowLines)
                                },
                                onAddFirstItem = { openNewItem("") },
                            )
                        }
                        StockLineTab.INVENTORY -> {
                            InventoryScreen(
                                inventoryState = inventoryState,
                                onAdjustQuantity = { item, delta -> viewModel.adjustQuantity(item, delta) },
                                onEditItem = openEditItem,
                                onAddItem = { openNewItem("") },
                                onOpenScanner = { activeTab = StockLineTab.SCAN },
                            )
                        }
                        StockLineTab.SCAN -> {
                            BarcodeScannerScreen(
                                inventory = inventory,
                                onAdjustQuantity = { item, delta -> viewModel.adjustQuantity(item, delta) },
                                onEditItem = openEditItem,
                                onCreateWithSku = { sku -> openNewItem(sku) },
                            )
                        }
                        StockLineTab.VENDORS -> {
                            VendorsScreen(
                                vendorsState = vendorsState,
                                inventory = inventory,
                                onAddVendor = {
                                    editingVendor = null
                                    showVendorSheet = true
                                },
                                onEditVendor = { vendor ->
                                    editingVendor = vendor
                                    showVendorSheet = true
                                },
                                onCreatePoForVendor = { vendor ->
                                    val vendorItems = inventory.filter { it.vendorId == vendor.id }
                                    val lowOrAll = vendorItems.filter { it.outOfStock() || it.lowStock() }
                                        .ifEmpty { vendorItems }
                                        .take(50)
                                        .map { item ->
                                            PoLineItem(
                                                itemId = item.id,
                                                itemName = item.name,
                                                sku = item.sku,
                                                unit = item.unit,
                                                quantity = item.recommendedOrderQty(),
                                                unitCost = item.unitCost,
                                            )
                                        }
                                    openPoBuilder(vendor, lowOrAll)
                                },
                            )
                        }
                        StockLineTab.ORDERS -> {
                            PurchaseOrdersScreen(
                                ordersState = ordersState,
                                onCreateOrder = { openPoBuilder(null, emptyList()) },
                                onMarkSent = { order -> viewModel.updatePurchaseOrderStatus(order, PoStatus.SENT) },
                                onReceiveOrder = { order -> viewModel.receivePurchaseOrder(order) },
                                onCancelOrder = { order -> viewModel.updatePurchaseOrderStatus(order, PoStatus.CANCELLED) },
                                onDeleteOrder = { order -> viewModel.deletePurchaseOrder(order) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showItemSheet) {
        ItemEditorSheet(
            existingItem = editingItem,
            prefilledSku = prefilledSku,
            vendors = vendors,
            isSaving = isSaving,
            onSave = { item ->
                viewModel.saveInventoryItem(item) {
                    showItemSheet = false
                    editingItem = null
                    prefilledSku = ""
                }
            },
            onDelete = if (editingItem != null) {
                { item ->
                    viewModel.deleteInventoryItem(item) {
                        showItemSheet = false
                        editingItem = null
                    }
                }
            } else null,
            onScanBarcodeRequested = {
                showItemSheet = false
                activeTab = StockLineTab.SCAN
            },
            onDismiss = {
                showItemSheet = false
                editingItem = null
                prefilledSku = ""
            },
        )
    }

    if (showVendorSheet) {
        VendorEditorSheet(
            existingVendor = editingVendor,
            isSaving = isSaving,
            onSave = { vendor ->
                viewModel.saveVendor(vendor) {
                    showVendorSheet = false
                    editingVendor = null
                }
            },
            onDelete = if (editingVendor != null) {
                { vendor ->
                    viewModel.deleteVendor(vendor) {
                        showVendorSheet = false
                        editingVendor = null
                    }
                }
            } else null,
            onDismiss = {
                showVendorSheet = false
                editingVendor = null
            },
        )
    }

    if (showCreatePoSheet) {
        CreatePoSheet(
            vendors = vendors,
            inventory = inventory,
            initialVendor = poInitialVendor,
            initialLines = poInitialLines,
            isSaving = isSaving,
            onCreatePo = { vendorId, vendorName, lines, notes, status ->
                viewModel.createPurchaseOrder(
                    vendorId = vendorId,
                    vendorName = vendorName,
                    lines = lines,
                    notes = notes,
                    initialStatus = status,
                ) {
                    showCreatePoSheet = false
                    activeTab = StockLineTab.ORDERS
                }
            },
            onDismiss = { showCreatePoSheet = false },
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Sign out of StockLine?") },
            text = { Text("Signed in as $userDisplayName. Your inventory and purchase orders remain safely synced in the cloud.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        signOut(credentialManager = credentialManager, scope = scope)
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button"),
                ) {
                    Text(stringResource(R.string.sign_out), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Stay Signed In")
                }
            },
        )
    }
}

@Composable
private fun TabIconWithBadge(
    tab: StockLineTab,
    selected: Boolean,
    alertCount: Int,
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (alertCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ) {
                    Text(if (alertCount > 99) "99+" else alertCount.toString())
                }
            },
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
    } else {
        Icon(imageVector = icon, contentDescription = null)
    }
}
