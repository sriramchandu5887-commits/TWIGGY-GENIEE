package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.CartItemDoc
import com.example.model.ChatMessageDoc
import com.example.model.CityRegistry
import com.example.model.ConfirmationDoc
import com.example.model.ConfirmationStatus
import com.example.model.DietType
import com.example.model.OrderDoc
import com.example.model.OrderStatus
import com.example.model.ToolCallTrace
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class UserCommerceRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private val auth = Firebase.auth
    private val random = SecureRandom()

    fun requireUserId(): String = auth.currentUser?.uid
        ?: throw IllegalStateException("User must be signed in with Google before accessing Twiggy Genie data.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun cartCol(uid: String) = userDoc(uid).collection("cartItems")
    private fun confirmationsCol(uid: String) = userDoc(uid).collection("confirmations")
    private fun ordersCol(uid: String) = userDoc(uid).collection("orders")
    private fun messagesCol(uid: String) = userDoc(uid).collection("chatMessages")

    private fun generateSafeId(prefix: String): String {
        val bytes = ByteArray(8)
        random.nextBytes(bytes)
        return "${prefix}_" + bytes.joinToString("") { "%02x".format(it) }
    }

    // --- Profile ---

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "UID cannot be blank" }
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                },
        )
    }

    suspend fun ensureDefaultProfile(uid: String): Result<UserProfile> {
        val path = "users/$uid"
        return try {
            val snap = userDoc(uid).get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val currentUser = auth.currentUser
            val city = CityRegistry.defaultFor("Bengaluru")
            val email = currentUser?.email?.takeIf { it.isNotBlank() } ?: "user@twiggygenie.app"
            val displayName = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Twiggy Diner"
            val payload = mapOf(
                "userId" to uid,
                "displayName" to displayName.take(80),
                "email" to email.take(120),
                "city" to city.city,
                "address" to city.area,
                "latitude" to city.lat,
                "longitude" to city.lng,
                "diet" to DietType.VEG.wireValue,
                "allergens" to listOf("peanut"),
                "defaultBudget" to 500,
                "preferredRestaurants" to emptyList<String>(),
                "frequentDishes" to emptyList<String>(),
                "commonSpiceLevel" to 3,
                "typicalBudget" to 300,
                "completedOrdersCount" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            userDoc(uid).set(payload).await()
            Result.success(
                UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = displayName,
                    email = email,
                    city = city.city,
                    address = city.area,
                    latitude = city.lat,
                    longitude = city.lng,
                    diet = DietType.VEG.wireValue,
                    allergens = listOf("peanut"),
                    defaultBudget = 500,
                    commonSpiceLevel = 3,
                    typicalBudget = 300,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun getProfileOnce(uid: String): UserProfile? {
        val path = "users/$uid"
        return try {
            val snap = userDoc(uid).get().await()
            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    suspend fun updateProfile(
        uid: String,
        displayName: String,
        city: String,
        address: String,
        diet: DietType,
        allergens: List<String>,
        defaultBudget: Int,
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val coords = CityRegistry.defaultFor(city)
            val cleanName = displayName.trim().ifBlank { "Twiggy Diner" }.take(80)
            val cleanAddress = address.trim().let { if (it.length < 2) coords.area else it }.take(240)
            require(defaultBudget in 50..50000) { "Budget must be between ₹50 and ₹50,000." }
            val updates = mapOf(
                "displayName" to cleanName,
                "city" to coords.city,
                "address" to cleanAddress,
                "latitude" to coords.lat,
                "longitude" to coords.lng,
                "diet" to diet.wireValue,
                "allergens" to allergens.distinct().take(20),
                "defaultBudget" to defaultBudget,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val existingSnap = userDoc(uid).get().await()
            if (!existingSnap.exists()) {
                ensureDefaultProfile(uid).getOrThrow()
            }
            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordOrderMemory(
        uid: String,
        restaurantName: String,
        dishNames: List<String>,
        orderTotal: Int,
        avgSpiceLevel: Int,
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val current = getProfileOnce(uid) ?: return Result.success(Unit)
            val restaurants = (listOf(restaurantName) + current.preferredRestaurants).distinct().take(10)
            val dishes = (dishNames + current.frequentDishes).distinct().take(15)
            val count = current.completedOrdersCount + 1
            val typical = ((current.typicalBudget * current.completedOrdersCount + orderTotal) / count)
                .coerceIn(50, 50000)
            userDoc(uid).update(
                mapOf(
                    "preferredRestaurants" to restaurants,
                    "frequentDishes" to dishes,
                    "commonSpiceLevel" to avgSpiceLevel.coerceIn(0, 4),
                    "typicalBudget" to typical,
                    "completedOrdersCount" to count,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Cart ---

    fun observeCart(uid: String): Flow<List<CartItemDoc>> = flow {
        val path = "users/$uid/cartItems"
        emitAll(
            cartCol(uid).snapshots()
                .map { snap -> snap.toObjects(CartItemDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun getCartResult(uid: String): Result<List<CartItemDoc>> {
        val path = "users/$uid/cartItems"
        return try {
            val items = cartCol(uid).get().await()
                .toObjects(CartItemDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getCartOnce(uid: String): List<CartItemDoc> =
        getCartResult(uid).getOrDefault(emptyList())

    suspend fun upsertCartItem(
        uid: String,
        item: CartItemDoc,
        incrementQuantity: Int? = null,
    ): Result<Int> {
        val cleanDishId = item.dishId.trim()
        val cleanRestaurantId = item.restaurantId.trim()
        if (cleanDishId.isBlank() || cleanRestaurantId.isBlank()) {
            return Result.failure(IllegalArgumentException("Dish ID and restaurant ID are required."))
        }
        val docRef = cartCol(uid).document(cleanDishId)
        val cleanAllergens = item.allergens
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(20)
        val cleanNotes = item.notes?.trim()?.takeIf { it.isNotBlank() }?.take(200)
        val cleanEta = item.etaMinutes.coerceIn(1, 240)
        val cleanPrep = item.prepTimeMinutes.coerceIn(1, 180)
        val cleanPrice = item.price.coerceIn(1, 50000)
        val cleanSpice = item.spiceLevel.coerceIn(0, 4)
        val cleanDiet = DietType.fromWire(item.diet).wireValue
        val cleanRestaurantName = item.restaurantName.trim().ifBlank { "Restaurant" }.take(100)
        val cleanRestaurantCity = item.restaurantCity.trim().let { if (it.length < 2) "Bengaluru" else it }.take(60)
        val cleanDishName = item.dishName.trim().ifBlank { "Dish" }.take(120)

        return try {
            val savedQty = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    val existingQty = (snap.get("quantity") as? Number)?.toInt() ?: 0
                    val nextQty = if (incrementQuantity != null) {
                        (existingQty + incrementQuantity.coerceAtLeast(1)).coerceIn(1, 25)
                    } else {
                        item.quantity.coerceIn(1, 25)
                    }
                    val updates = mutableMapOf<String, Any>(
                        "quantity" to nextQty,
                        "etaMinutes" to cleanEta,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (cleanNotes != null) updates["notes"] = cleanNotes
                    tx.update(docRef, updates)
                    nextQty
                } else {
                    val initialQty = (incrementQuantity ?: item.quantity).coerceIn(1, 25)
                    val payload = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "restaurantId" to cleanRestaurantId,
                        "restaurantName" to cleanRestaurantName,
                        "restaurantCity" to cleanRestaurantCity,
                        "dishId" to cleanDishId,
                        "dishName" to cleanDishName,
                        "diet" to cleanDiet,
                        "spiceLevel" to cleanSpice,
                        "allergens" to cleanAllergens,
                        "price" to cleanPrice,
                        "quantity" to initialQty,
                        "prepTimeMinutes" to cleanPrep,
                        "etaMinutes" to cleanEta,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (cleanNotes != null) payload["notes"] = cleanNotes
                    tx.set(docRef, payload)
                    initialQty
                }
            }.await()
            Result.success(savedQty)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateCartQuantity(uid: String, dishId: String, newQty: Int): Result<Unit> {
        val cleanDishId = dishId.trim()
        if (cleanDishId.isBlank()) {
            return Result.failure(IllegalArgumentException("Dish ID cannot be blank."))
        }
        val docRef = cartCol(uid).document(cleanDishId)
        return try {
            if (newQty <= 0) {
                docRef.delete().await()
            } else {
                docRef.update(
                    mapOf(
                        "quantity" to newQty.coerceIn(1, 25),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearCart(uid: String): Result<Unit> {
        val path = "users/$uid/cartItems"
        return try {
            val docs = cartCol(uid).get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Confirmations (One-Time Tokens) ---

    fun observeConfirmations(uid: String): Flow<List<ConfirmationDoc>> = flow {
        val path = "users/$uid/confirmations"
        emitAll(
            confirmationsCol(uid)
                .orderBy("expiresAtMs", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ConfirmationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun createConfirmation(uid: String, confirmation: ConfirmationDoc): Result<ConfirmationDoc> {
        val id = generateSafeId("cfm")
        val docRef = confirmationsCol(uid).document(id)
        return try {
            val payload = mapOf(
                "userId" to uid,
                "restaurantId" to confirmation.restaurantId,
                "restaurantName" to confirmation.restaurantName.take(100),
                "cartHash" to confirmation.cartHash,
                "subtotal" to confirmation.subtotal,
                "tax" to confirmation.tax,
                "deliveryFee" to confirmation.deliveryFee,
                "total" to confirmation.total,
                "itemCount" to confirmation.itemCount,
                "etaMinutes" to confirmation.etaMinutes,
                "status" to ConfirmationStatus.PENDING.wireValue,
                "requiresSecondConfirm" to confirmation.requiresSecondConfirm,
                "secondConfirmed" to false,
                "expiresAtMs" to confirmation.expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(confirmation.copy(id = id, userId = uid, status = ConfirmationStatus.PENDING.wireValue))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun getConfirmationOnce(uid: String, confirmationId: String): ConfirmationDoc? {
        val docRef = confirmationsCol(uid).document(confirmationId)
        return try {
            val snap = docRef.get().await()
            snap.toObject(ConfirmationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            null
        }
    }

    suspend fun markSecondConfirmed(uid: String, confirmationId: String): Result<Unit> {
        val docRef = confirmationsCol(uid).document(confirmationId)
        return try {
            docRef.update(
                mapOf(
                    "secondConfirmed" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    /**
     * Atomically verifies and consumes a one-time confirmation ID, creates the Order doc,
     * and clears cart items in a single Firestore transaction.
     */
    suspend fun atomicPlaceOrder(
        uid: String,
        confirmationId: String,
        expectedCartHash: String,
        expectedTotal: Int,
        orderDraft: OrderDoc,
        cartDishIds: List<String>,
        nowMs: Long,
        secondConfirmationProvided: Boolean,
    ): Result<OrderDoc> {
        val confRef = confirmationsCol(uid).document(confirmationId)
        val newOrderId = generateSafeId("ord")
        val orderRef = ordersCol(uid).document(newOrderId)
        return try {
            db.runTransaction { tx ->
                val confSnap = tx.get(confRef)
                if (!confSnap.exists()) {
                    throw McpGuardException("CONFIRMATION_MISSING", "Confirmation token was not found for your account.")
                }
                val confUser = confSnap.getString("userId")
                if (confUser != uid) {
                    throw McpGuardException("UNAUTHORIZED", "Confirmation token does not belong to you.")
                }
                val status = confSnap.getString("status") ?: "PENDING"
                if (status == ConfirmationStatus.USED.wireValue) {
                    throw McpGuardException("CONFIRMATION_USED", "This confirmation token has already been used.")
                }
                val expiresAtMs = confSnap.getLong("expiresAtMs") ?: 0L
                if (nowMs > expiresAtMs || status == ConfirmationStatus.EXPIRED.wireValue) {
                    throw McpGuardException("CONFIRMATION_EXPIRED", "Order preview expired (5-min limit). Please preview your order again.")
                }
                val storedHash = confSnap.getString("cartHash") ?: ""
                val storedTotal = (confSnap.get("total") as? Number)?.toInt() ?: -1
                if (storedHash != expectedCartHash || storedTotal != expectedTotal) {
                    throw McpGuardException("CONFIRMATION_MISMATCH", "Your cart changed since the last preview. Please run preview_order again.")
                }
                val requiresSecond = confSnap.getBoolean("requiresSecondConfirm") ?: false
                val alreadySecondConfirmed = confSnap.getBoolean("secondConfirmed") ?: false
                if (requiresSecond && !alreadySecondConfirmed && !secondConfirmationProvided) {
                    throw McpGuardException(
                        "SECOND_CONFIRMATION_REQUIRED",
                        "Orders above ₹2,000 require a second explicit confirmation before placement.",
                    )
                }

                // Atomically consume confirmation token
                tx.update(
                    confRef,
                    mapOf(
                        "status" to ConfirmationStatus.USED.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )

                // Create order record
                val safePaymentMethod = com.example.model.PaymentMethod.fromWire(orderDraft.paymentMethod).wireValue
                val safePaymentSummary = orderDraft.paymentSummary.trim().ifBlank { "Cash on Delivery" }.take(80)
                val orderPayload = mapOf(
                    "userId" to uid,
                    "restaurantId" to orderDraft.restaurantId,
                    "restaurantName" to orderDraft.restaurantName.take(100),
                    "confirmationId" to confirmationId,
                    "items" to orderDraft.items,
                    "itemsSummary" to orderDraft.itemsSummary.take(500),
                    "itemCount" to orderDraft.itemCount,
                    "subtotal" to orderDraft.subtotal,
                    "tax" to orderDraft.tax,
                    "deliveryFee" to orderDraft.deliveryFee,
                    "total" to orderDraft.total,
                    "etaMinutes" to orderDraft.etaMinutes,
                    "status" to OrderStatus.PLACED.wireValue,
                    "placedAtMs" to nowMs,
                    "statusUpdatedAtMs" to nowMs,
                    "paymentMethod" to safePaymentMethod,
                    "paymentSummary" to safePaymentSummary,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                tx.set(orderRef, orderPayload)

                // Clear cart items atomically
                cartDishIds.forEach { dishId ->
                    tx.delete(cartCol(uid).document(dishId))
                }
            }.await()

            Result.success(
                orderDraft.copy(
                    id = newOrderId,
                    userId = uid,
                    confirmationId = confirmationId,
                    status = OrderStatus.PLACED.wireValue,
                    placedAtMs = nowMs,
                    statusUpdatedAtMs = nowMs,
                ),
            )
        } catch (e: McpGuardException) {
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, orderRef.path)
            Result.failure(e)
        }
    }

    // --- Orders ---

    fun observeOrders(uid: String): Flow<List<OrderDoc>> = flow {
        val path = "users/$uid/orders"
        emitAll(
            ordersCol(uid)
                .orderBy("placedAtMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(OrderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun getOrderOnce(uid: String, orderId: String): OrderDoc? {
        val docRef = ordersCol(uid).document(orderId)
        return try {
            docRef.get().await()
                .toObject(OrderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            null
        }
    }

    suspend fun getOrdersOnce(uid: String): List<OrderDoc> {
        val path = "users/$uid/orders"
        return try {
            ordersCol(uid).orderBy("placedAtMs", Query.Direction.DESCENDING).get().await()
                .toObjects(OrderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    suspend fun updateOrderStatus(
        uid: String,
        orderId: String,
        newStatus: OrderStatus,
        nowMs: Long = System.currentTimeMillis(),
    ): Result<Unit> {
        val docRef = ordersCol(uid).document(orderId)
        return try {
            docRef.update(
                mapOf(
                    "status" to newStatus.wireValue,
                    "statusUpdatedAtMs" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelOrder(
        uid: String,
        orderId: String,
        reason: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Result<OrderDoc> {
        val docRef = ordersCol(uid).document(orderId)
        return try {
            val current = getOrderOnce(uid, orderId)
                ?: return Result.failure(McpGuardException("NOT_FOUND", "Order $orderId not found."))
            if (!current.orderStatus.isCancellable) {
                return Result.failure(
                    McpGuardException(
                        "CANCEL_NOT_ALLOWED",
                        "Order cannot be cancelled once it is ${current.orderStatus.label}.",
                    ),
                )
            }
            val safeReason = reason.trim().ifBlank { "Cancelled by customer" }.take(200)
            docRef.update(
                mapOf(
                    "status" to OrderStatus.CANCELLED.wireValue,
                    "statusUpdatedAtMs" to nowMs,
                    "cancelReason" to safeReason,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(
                current.copy(
                    status = OrderStatus.CANCELLED.wireValue,
                    statusUpdatedAtMs = nowMs,
                    cancelReason = safeReason,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Chat Messages ---

    fun observeChatMessages(uid: String): Flow<List<ChatMessageDoc>> = flow {
        val path = "users/$uid/chatMessages"
        emitAll(
            messagesCol(uid)
                .orderBy("timestampMs", Query.Direction.ASCENDING)
                .limitToLast(80)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun saveChatMessage(
        uid: String,
        role: String,
        text: String,
        toolCalls: List<ToolCallTrace> = emptyList(),
        previewConfirmationId: String? = null,
        orderId: String? = null,
        safetyFlag: String? = null,
    ): Result<String> {
        val id = generateSafeId("msg")
        val docRef = messagesCol(uid).document(id)
        return try {
            val payload = mapOf(
                "userId" to uid,
                "role" to role,
                "text" to text.take(8000),
                "toolCalls" to toolCalls.take(16).map { it.toMap() },
                "previewConfirmationId" to previewConfirmationId?.take(128),
                "orderId" to orderId?.take(128),
                "safetyFlag" to safetyFlag?.take(240),
                "timestampMs" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(uid: String): Result<Unit> {
        val path = "users/$uid/chatMessages"
        return try {
            val docs = messagesCol(uid).get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

class McpGuardException(val errorCode: String, override val message: String) : Exception(message)
