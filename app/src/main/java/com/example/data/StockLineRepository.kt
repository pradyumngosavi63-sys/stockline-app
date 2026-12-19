package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StockLineRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun inventoryCollection(uid: String) =
        db.collection("users").document(uid).collection("inventory_items")

    private fun vendorsCollection(uid: String) =
        db.collection("users").document(uid).collection("vendors")

    private fun ordersCollection(uid: String) =
        db.collection("users").document(uid).collection("purchase_orders")

    // --- Real-Time Streams ---

    fun observeInventory(userId: String): Flow<List<InventoryItem>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/inventory_items"
        emitAll(
            inventoryCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        InventoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase(Locale.US) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeVendors(userId: String): Flow<List<Vendor>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/vendors"
        emitAll(
            vendorsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Vendor::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase(Locale.US) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePurchaseOrders(userId: String): Flow<List<PurchaseOrder>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/purchase_orders"
        emitAll(
            ordersCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PurchaseOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- Inventory Mutations ---

    suspend fun saveInventoryItem(item: InventoryItem): Result<Unit> {
        val isEdit = item.id.isNotBlank()
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/inventory_items/${item.id}"
        return try {
            val uid = requireUserId()
            val trimmedName = item.name.trim()
            val trimmedUnit = item.unit.trim()
            require(trimmedName.length in 1..100) { "Item name must be 1 to 100 characters" }
            require(trimmedUnit.length in 1..24) { "Unit must be 1 to 24 characters" }
            val safeQty = item.quantity.coerceIn(0.0, 1_000_000.0)
            val safePar = item.parLevel.coerceIn(0.0, 1_000_000.0)
            val safeReorder = item.reorderPoint.coerceIn(0.0, 1_000_000.0)
            val safeCost = item.unitCost.coerceIn(0.0, 1_000_000.0)
            val safeDateType = item.shelfLifeEnum().name
            val safeExpiry = if (safeDateType == ShelfLifeType.NONE.name) null else item.expiryDateMillis

            val docRef = if (isEdit) {
                inventoryCollection(uid).document(item.id)
            } else {
                inventoryCollection(uid).document()
            }
            docPath = docRef.path

            if (isEdit) {
                val updateMap = mutableMapOf<String, Any>(
                    "name" to trimmedName,
                    "sku" to item.sku.trim().take(64),
                    "category" to item.categoryEnum().name,
                    "storageLocation" to item.locationEnum().name,
                    "quantity" to safeQty,
                    "parLevel" to safePar,
                    "reorderPoint" to safeReorder,
                    "unit" to trimmedUnit,
                    "unitCost" to safeCost,
                    "dateType" to safeDateType,
                    "vendorId" to item.vendorId.trim().take(128),
                    "vendorName" to item.vendorName.trim().take(100),
                    "notes" to item.notes.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (safeExpiry != null && safeExpiry >= 0L) {
                    updateMap["expiryDateMillis"] = safeExpiry
                } else {
                    updateMap["expiryDateMillis"] = FieldValue.delete()
                }
                docRef.update(updateMap).await()
            } else {
                val createMap = mapOf<String, Any?>(
                    "userId" to uid,
                    "name" to trimmedName,
                    "sku" to item.sku.trim().take(64),
                    "category" to item.categoryEnum().name,
                    "storageLocation" to item.locationEnum().name,
                    "quantity" to safeQty,
                    "parLevel" to safePar,
                    "reorderPoint" to safeReorder,
                    "unit" to trimmedUnit,
                    "unitCost" to safeCost,
                    "dateType" to safeDateType,
                    "expiryDateMillis" to safeExpiry?.takeIf { it >= 0L },
                    "vendorId" to item.vendorId.trim().take(128),
                    "vendorName" to item.vendorName.trim().take(100),
                    "notes" to item.notes.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isEdit) OperationType.UPDATE else OperationType.CREATE,
                docPath,
            )
            Result.failure(e)
        }
    }

    suspend fun adjustInventoryQuantity(itemId: String, newQuantity: Double): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/inventory_items/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank()) { "Item ID must not be blank" }
            val safeQty = newQuantity.coerceIn(0.0, 1_000_000.0)
            val docRef = inventoryCollection(uid).document(itemId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "quantity" to safeQty,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteInventoryItem(itemId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/inventory_items/$itemId"
        return try {
            val uid = requireUserId()
            require(itemId.isNotBlank()) { "Item ID must not be blank" }
            val docRef = inventoryCollection(uid).document(itemId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Vendor Mutations ---

    suspend fun saveVendor(vendor: Vendor): Result<Unit> {
        val isEdit = vendor.id.isNotBlank()
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vendors/${vendor.id}"
        return try {
            val uid = requireUserId()
            val trimmedName = vendor.name.trim()
            require(trimmedName.length in 1..100) { "Vendor name must be 1 to 100 characters" }
            val safeLeadTime = vendor.leadTimeDays.coerceIn(0L, 365L)

            val docRef = if (isEdit) {
                vendorsCollection(uid).document(vendor.id)
            } else {
                vendorsCollection(uid).document()
            }
            docPath = docRef.path

            if (isEdit) {
                docRef.update(
                    mapOf(
                        "name" to trimmedName,
                        "contactName" to vendor.contactName.trim().take(80),
                        "phone" to vendor.phone.trim().take(40),
                        "email" to vendor.email.trim().take(120),
                        "category" to vendor.category.trim().take(50),
                        "leadTimeDays" to safeLeadTime,
                        "notes" to vendor.notes.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to trimmedName,
                        "contactName" to vendor.contactName.trim().take(80),
                        "phone" to vendor.phone.trim().take(40),
                        "email" to vendor.email.trim().take(120),
                        "category" to vendor.category.trim().take(50),
                        "leadTimeDays" to safeLeadTime,
                        "notes" to vendor.notes.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isEdit) OperationType.UPDATE else OperationType.CREATE,
                docPath,
            )
            Result.failure(e)
        }
    }

    suspend fun deleteVendor(vendorId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vendors/$vendorId"
        return try {
            val uid = requireUserId()
            require(vendorId.isNotBlank()) { "Vendor ID must not be blank" }
            val docRef = vendorsCollection(uid).document(vendorId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Purchase Order Mutations ---

    suspend fun createPurchaseOrder(
        vendorId: String,
        vendorName: String,
        lines: List<PoLineItem>,
        notes: String,
        initialStatus: PoStatus = PoStatus.DRAFT,
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/purchase_orders"
        return try {
            val uid = requireUserId()
            val trimmedVendor = vendorName.trim()
            require(trimmedVendor.length in 1..100) { "Vendor name is required" }
            require(lines.isNotEmpty() && lines.size <= 50) { "Purchase order must have 1 to 50 line items" }
            val safeStatus = if (initialStatus == PoStatus.SENT) PoStatus.SENT else PoStatus.DRAFT
            val poNumber = generatePoNumber()
            val totalAmount = lines.sumOf { it.lineTotal() }.coerceIn(0.0, 10_000_000.0)

            val docRef = ordersCollection(uid).document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "poNumber" to poNumber,
                    "vendorId" to vendorId.trim().take(128),
                    "vendorName" to trimmedVendor,
                    "status" to safeStatus.name,
                    "lines" to lines.map { it.toFirestoreMap() },
                    "totalAmount" to totalAmount,
                    "notes" to notes.trim().take(400),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(poNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePurchaseOrderStatus(orderId: String, newStatus: PoStatus): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/purchase_orders/$orderId"
        return try {
            val uid = requireUserId()
            require(orderId.isNotBlank()) { "Order ID must not be blank" }
            val docRef = ordersCollection(uid).document(orderId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun receivePurchaseOrderAndRestock(
        order: PurchaseOrder,
        currentInventory: List<InventoryItem>,
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/purchase_orders/${order.id}"
        return try {
            val uid = requireUserId()
            require(order.id.isNotBlank()) { "Order ID must not be blank" }
            val orderRef = ordersCollection(uid).document(order.id)
            docPath = orderRef.path

            val inventoryById = currentInventory.associateBy { it.id }
            val batch = db.batch()
            batch.update(
                orderRef,
                mapOf(
                    "status" to PoStatus.RECEIVED.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            var restockedCount = 0
            for (line in order.lines) {
                val existingItem = inventoryById[line.itemId]
                if (existingItem != null && line.quantity > 0.0) {
                    val itemRef = inventoryCollection(uid).document(existingItem.id)
                    val updatedQty = (existingItem.quantity + line.quantity).coerceIn(0.0, 1_000_000.0)
                    batch.update(
                        itemRef,
                        mapOf(
                            "quantity" to updatedQty,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    restockedCount++
                }
            }

            batch.commit().await()
            Result.success(restockedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePurchaseOrder(orderId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/purchase_orders/$orderId"
        return try {
            val uid = requireUserId()
            require(orderId.isNotBlank()) { "Order ID must not be blank" }
            val docRef = ordersCollection(uid).document(orderId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun generatePoNumber(): String {
        val stamp = SimpleDateFormat("yyMMdd-HHmm", Locale.US).format(Date())
        val suffix = (10..99).random()
        return "PO-$stamp-$suffix"
    }
}
