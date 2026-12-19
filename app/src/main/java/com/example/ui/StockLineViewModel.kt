package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.InventoryItem
import com.example.data.PoLineItem
import com.example.data.PoStatus
import com.example.data.PurchaseOrder
import com.example.data.StockAlert
import com.example.data.StockLineRepository
import com.example.data.Vendor
import com.example.data.computeRealTimeAlerts
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class StockLineViewModel(
    private val repository: StockLineRepository,
    val currentUserId: String,
) : ViewModel() {

    val inventoryState: StateFlow<UiState<List<InventoryItem>>> =
        repository.observeInventory(currentUserId)
            .map<List<InventoryItem>, UiState<List<InventoryItem>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing inventory", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to sync inventory"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val vendorsState: StateFlow<UiState<List<Vendor>>> =
        repository.observeVendors(currentUserId)
            .map<List<Vendor>, UiState<List<Vendor>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing vendors", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to sync vendors"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val ordersState: StateFlow<UiState<List<PurchaseOrder>>> =
        repository.observePurchaseOrders(currentUserId)
            .map<List<PurchaseOrder>, UiState<List<PurchaseOrder>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing purchase orders", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to sync purchase orders"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val realTimeAlerts: StateFlow<List<StockAlert>> = inventoryState
        .map { state ->
            when (state) {
                is UiState.Success -> computeRealTimeAlerts(state.data)
                else -> emptyList()
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun saveInventoryItem(item: InventoryItem, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveInventoryItem(item)
            _isSaving.value = false
            result.onSuccess {
                _events.tryEmit(if (item.id.isBlank()) "Added ${item.name}" else "Updated ${item.name}")
                onSaved()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Could not save item")
            }
        }
    }

    fun adjustQuantity(item: InventoryItem, delta: Double) {
        val nextQty = (item.quantity + delta).coerceAtLeast(0.0)
        viewModelScope.launch {
            repository.adjustInventoryQuantity(item.id, nextQty)
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not update stock count")
                }
        }
    }

    fun setQuantity(item: InventoryItem, newQuantity: Double, label: String? = null) {
        val safeQty = newQuantity.coerceAtLeast(0.0)
        viewModelScope.launch {
            repository.adjustInventoryQuantity(item.id, safeQty)
                .onSuccess {
                    if (label != null) _events.tryEmit(label)
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not update stock count")
                }
        }
    }

    fun deleteInventoryItem(item: InventoryItem, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteInventoryItem(item.id)
                .onSuccess {
                    _events.tryEmit("Removed ${item.name}")
                    onDeleted()
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not delete item")
                }
        }
    }

    fun saveVendor(vendor: Vendor, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveVendor(vendor)
            _isSaving.value = false
            result.onSuccess {
                _events.tryEmit(if (vendor.id.isBlank()) "Added vendor ${vendor.name}" else "Updated ${vendor.name}")
                onSaved()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Could not save vendor")
            }
        }
    }

    fun deleteVendor(vendor: Vendor, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteVendor(vendor.id)
                .onSuccess {
                    _events.tryEmit("Removed ${vendor.name}")
                    onDeleted()
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not delete vendor")
                }
        }
    }

    fun createPurchaseOrder(
        vendorId: String,
        vendorName: String,
        lines: List<PoLineItem>,
        notes: String,
        initialStatus: PoStatus,
        onCreated: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.createPurchaseOrder(
                vendorId = vendorId,
                vendorName = vendorName,
                lines = lines,
                notes = notes,
                initialStatus = initialStatus,
            )
            _isSaving.value = false
            result.onSuccess { poNum ->
                _events.tryEmit("Created $poNum for $vendorName")
                onCreated()
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Could not create purchase order")
            }
        }
    }

    fun updatePurchaseOrderStatus(order: PurchaseOrder, newStatus: PoStatus) {
        viewModelScope.launch {
            repository.updatePurchaseOrderStatus(order.id, newStatus)
                .onSuccess {
                    _events.tryEmit("${order.poNumber} marked ${newStatus.label}")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not update order status")
                }
        }
    }

    fun receivePurchaseOrder(order: PurchaseOrder) {
        val currentItems = (inventoryState.value as? UiState.Success)?.data ?: emptyList()
        viewModelScope.launch {
            repository.receivePurchaseOrderAndRestock(order, currentItems)
                .onSuccess { count ->
                    val suffix = if (count > 0) " • restocked $count item(s)" else ""
                    _events.tryEmit("${order.poNumber} received$suffix")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not receive order")
                }
        }
    }

    fun deletePurchaseOrder(order: PurchaseOrder) {
        viewModelScope.launch {
            repository.deletePurchaseOrder(order.id)
                .onSuccess {
                    _events.tryEmit("Deleted ${order.poNumber}")
                }
                .onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not delete order")
                }
        }
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val TAG = "StockLineVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
