package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.agent.GenieAgent
import com.example.agent.GenieAgentEvent
import com.example.commerce.OrderSimulator
import com.example.data.local.DatasetImporter
import com.example.data.local.DishEntity
import com.example.data.local.EvalIntentEntity
import com.example.data.local.EvalRunEntity
import com.example.data.local.ImportSummary
import com.example.data.local.RestaurantEntity
import com.example.data.local.TwiggyDatabase
import com.example.data.remote.UserCommerceRepository
import com.example.eval.EvalRunner
import com.example.eval.EvalSuiteReport
import com.example.mcp.TwiggyMcpTools
import com.example.model.CartItemDoc
import com.example.model.ChatMessageDoc
import com.example.model.ConfirmationDoc
import com.example.model.ConfirmationStatus
import com.example.model.DietGuard
import com.example.model.DietType
import com.example.model.EtaCalculator
import com.example.model.OrderDoc
import com.example.model.ToolCallTrace
import com.example.model.UserProfile
import com.example.ui.components.PaymentSelectionState
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ExploreFilters(
    val query: String = "",
    val selectedCity: String? = null, // null = All Cities (shows all 120 restaurants & 3,000 dishes)
    val cuisine: String? = null,
    val dietFilter: DietType? = null,
    val minSpice: Int? = null,
    val maxPrice: Int? = null,
    val maxEta: Int? = null,
    val minRating: Double? = null,
    val openOnly: Boolean = false,
)

data class RestaurantExploreItem(
    val restaurant: RestaurantEntity,
    val safeCount: Int,
    val totalCount: Int,
)

data class GenieLiveState(
    val isSending: Boolean = false,
    val streamingText: String = "",
    val activeTraces: List<ToolCallTrace> = emptyList(),
    val pendingError: String? = null,
)

data class UiBanner(
    val message: String,
    val isError: Boolean = false,
    val safetyTag: String? = null,
)

class TwiggyViewModel(
    private val appContext: Context,
    private val uid: String,
    private val db: TwiggyDatabase,
    private val commerceRepo: UserCommerceRepository,
) : ViewModel() {

    private val catalogDao = db.catalogDao()
    val mcpTools = TwiggyMcpTools(
        catalogDao = catalogDao,
        commerceRepo = commerceRepo,
        clockMinuteProvider = { TwiggyMcpTools.effectiveOrderClockMinute() },
    )
    private val genieAgent = GenieAgent(mcpTools)
    val orderSimulator = OrderSimulator(commerceRepo, viewModelScope)
    private val evalRunner = EvalRunner(catalogDao)

    private val _profile = MutableStateFlow(UserProfile(userId = uid))
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    val cartItems: StateFlow<List<CartItemDoc>> = commerceRepo.observeCart(uid)
        .catch { e -> handleStreamError(e, "cart") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val confirmations: StateFlow<List<ConfirmationDoc>> = commerceRepo.observeConfirmations(uid)
        .catch { e -> handleStreamError(e, "confirmations") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val orders: StateFlow<List<OrderDoc>> = commerceRepo.observeOrders(uid)
        .catch { e -> handleStreamError(e, "orders") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val chatMessages: StateFlow<List<ChatMessageDoc>> = commerceRepo.observeChatMessages(uid)
        .catch { e -> handleStreamError(e, "chat") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val restaurants: StateFlow<List<RestaurantEntity>> = catalogDao.observeAllRestaurants()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val evalIntents: StateFlow<List<EvalIntentEntity>> = catalogDao.observeEvalIntents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val evalRuns: StateFlow<List<EvalRunEntity>> = catalogDao.observeEvalRuns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedRestaurantDishes = MutableStateFlow<List<DishEntity>>(emptyList())
    val selectedRestaurantDishes: StateFlow<List<DishEntity>> = _selectedRestaurantDishes.asStateFlow()

    private val _selectedRestaurant = MutableStateFlow<RestaurantEntity?>(null)
    val selectedRestaurant: StateFlow<RestaurantEntity?> = _selectedRestaurant.asStateFlow()

    private val _exploreFilters = MutableStateFlow(ExploreFilters())
    val exploreFilters: StateFlow<ExploreFilters> = _exploreFilters.asStateFlow()

    private val _genieState = MutableStateFlow(GenieLiveState())
    val genieState: StateFlow<GenieLiveState> = _genieState.asStateFlow()

    private val _banner = MutableStateFlow<UiBanner?>(null)
    val banner: StateFlow<UiBanner?> = _banner.asStateFlow()

    private val _latestEvalReport = MutableStateFlow<EvalSuiteReport?>(null)
    val latestEvalReport: StateFlow<EvalSuiteReport?> = _latestEvalReport.asStateFlow()

    private val _isRunningEval = MutableStateFlow(false)
    val isRunningEval: StateFlow<Boolean> = _isRunningEval.asStateFlow()

    private val _evalTokenPreview = MutableStateFlow<String?>(null)
    val evalTokenPreview: StateFlow<String?> = _evalTokenPreview.asStateFlow()

    private val _allDishes = MutableStateFlow<List<DishEntity>>(emptyList())
    val allDishes: StateFlow<List<DishEntity>> = _allDishes.asStateFlow()

    val totalDishCount: StateFlow<Int> = _allDishes
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private val _dishesByRestaurant = _allDishes
        .map { list -> list.groupBy { it.restaurantId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    private val _inFlightDishIds = MutableStateFlow<Set<String>>(emptySet())
    val inFlightDishIds: StateFlow<Set<String>> = _inFlightDishIds.asStateFlow()

    private val _paymentState = MutableStateFlow(PaymentSelectionState())
    val paymentState: StateFlow<PaymentSelectionState> = _paymentState.asStateFlow()

    val simulationSpeed: StateFlow<Int> = orderSimulator.speedMultiplier

    val filteredRestaurants: StateFlow<List<RestaurantExploreItem>> = combine(
        restaurants,
        _dishesByRestaurant,
        _exploreFilters,
        _profile,
    ) { restList, dishesByRest, filters, userProfile ->
        computeFilteredRestaurants(restList, dishesByRest, filters, userProfile)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // In-session conversation history for Gemini multi-turn tool calling
    private val geminiHistory = mutableListOf<Content>()

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { TwiggyDatabase.ensureSeeded(appContext, db) }
            _allDishes.value = withContext(Dispatchers.IO) { catalogDao.getAllDishes() }
        }
        viewModelScope.launch {
            commerceRepo.ensureDefaultProfile(uid)
            commerceRepo.observeProfile(uid)
                .catch { e -> handleStreamError(e, "profile") }
                .collect { loaded ->
                    if (loaded != null) _profile.value = loaded
                }
        }
        // Resume simulation for any non-terminal orders
        viewModelScope.launch {
            orders.collect { list ->
                list.filter { !it.orderStatus.isTerminal }.forEach { ord ->
                    orderSimulator.startSimulation(uid, ord.id, ord.restaurantName)
                }
            }
        }
    }

    private fun handleStreamError(error: Throwable, stream: String) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        Log.e("TwiggyViewModel", "Firestore stream error on $stream", fsError ?: error)
        _banner.value = UiBanner(
            message = fsError?.message ?: "Couldn't sync $stream. Please check connectivity.",
            isError = true,
        )
    }

    fun dismissBanner() {
        _banner.value = null
    }

    fun setBanner(message: String, isError: Boolean = false, safetyTag: String? = null) {
        _banner.value = UiBanner(message, isError, safetyTag)
    }

    fun updateFilters(transform: (ExploreFilters) -> ExploreFilters) {
        _exploreFilters.update(transform)
    }

    fun updatePaymentState(transform: (PaymentSelectionState) -> PaymentSelectionState) {
        _paymentState.update(transform)
    }

    fun openRestaurantMenu(restaurant: RestaurantEntity) {
        _selectedRestaurant.value = restaurant
        viewModelScope.launch {
            _selectedRestaurantDishes.value = withContext(Dispatchers.IO) {
                catalogDao.getDishesForRestaurant(restaurant.id)
            }
        }
    }

    fun closeRestaurantMenu() {
        _selectedRestaurant.value = null
        _selectedRestaurantDishes.value = emptyList()
    }

    // --- Direct Commerce Actions (ALL go through MCP guardrails!) ---

    fun addDishToCart(
        dishId: String,
        quantity: Int = 1,
        onSuccess: () -> Unit = {},
    ) {
        if (dishId in _inFlightDishIds.value) return
        _inFlightDishIds.update { it + dishId }
        viewModelScope.launch {
            try {
                val res = mcpTools.addToCart(uid, _profile.value, dishId, quantity)
                if (res.ok) {
                    val name = res.payload.optString("dishName")
                    val eta = res.payload.optInt("etaMinutes")
                    setBanner("Added $name · ETA $eta min", safetyTag = "Guardrails Verified")
                    onSuccess()
                } else {
                    setBanner(
                        res.payload.optString("message", "Blocked by safety guardrails."),
                        isError = true,
                        safetyTag = res.errorCode,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TwiggyViewModel", "addDishToCart failed for $dishId", e)
                setBanner(e.message ?: "Could not add dish to cart. Please try again.", isError = true)
            } finally {
                _inFlightDishIds.update { it - dishId }
            }
        }
    }

    fun replaceCartAndAddDish(
        dishId: String,
        quantity: Int = 1,
        onSuccess: () -> Unit = {},
    ) {
        if (dishId in _inFlightDishIds.value) return
        _inFlightDishIds.update { it + dishId }
        viewModelScope.launch {
            try {
                val clearRes = commerceRepo.clearCart(uid)
                if (clearRes.isFailure) {
                    setBanner(
                        clearRes.exceptionOrNull()?.message ?: "Could not clear previous cart items.",
                        isError = true,
                    )
                    return@launch
                }
                val res = mcpTools.addToCart(uid, _profile.value, dishId, quantity)
                if (res.ok) {
                    val name = res.payload.optString("dishName")
                    val eta = res.payload.optInt("etaMinutes")
                    setBanner("Cart updated · Added $name (ETA $eta min)", safetyTag = "Guardrails Verified")
                    onSuccess()
                } else {
                    setBanner(
                        res.payload.optString("message", "Blocked by safety guardrails."),
                        isError = true,
                        safetyTag = res.errorCode,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TwiggyViewModel", "replaceCartAndAddDish failed for $dishId", e)
                setBanner(e.message ?: "Could not replace cart. Please try again.", isError = true)
            } finally {
                _inFlightDishIds.update { it - dishId }
            }
        }
    }

    fun updateCartQuantity(dishId: String, newQty: Int) {
        viewModelScope.launch {
            try {
                val r = commerceRepo.updateCartQuantity(uid, dishId, newQty)
                if (r.isFailure) setBanner(r.exceptionOrNull()?.message ?: "Failed to update cart", isError = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TwiggyViewModel", "updateCartQuantity failed for $dishId", e)
                setBanner(e.message ?: "Failed to update cart", isError = true)
            }
        }
    }

    fun clearCart() {
        viewModelScope.launch {
            try {
                val r = commerceRepo.clearCart(uid)
                if (r.isSuccess) setBanner("Cart cleared")
                else setBanner(r.exceptionOrNull()?.message ?: "Failed to clear cart", isError = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TwiggyViewModel", "clearCart failed", e)
                setBanner(e.message ?: "Failed to clear cart", isError = true)
            }
        }
    }

    fun previewCurrentOrder(pushToChat: Boolean = false) {
        viewModelScope.launch {
            val res = mcpTools.previewOrder(uid, _profile.value)
            if (res.ok) {
                val cid = res.payload.optString("confirmationId")
                val total = res.payload.optInt("total")
                val req2 = res.payload.optBoolean("requiresSecondConfirmation")
                setBanner(
                    if (req2) "Preview ready (₹$total). Second confirmation required!"
                    else "Preview ready (₹$total) · Token expires in 5 min",
                    safetyTag = cid,
                )
                if (pushToChat) {
                    commerceRepo.saveChatMessage(
                        uid = uid,
                        role = "assistant",
                        text = if (req2) {
                            "Order preview ready for ₹$total (exceeds ₹2,000). Review the breakdown below and confirm TWICE to place your order."
                        } else {
                            "Order preview ready for ₹$total. Please review and tap Confirm Order to place it safely."
                        },
                        toolCalls = listOf(res.toTrace("{}")),
                        previewConfirmationId = cid,
                        safetyFlag = res.safetyFlag,
                    )
                }
            } else {
                setBanner(res.payload.optString("message"), isError = true, safetyTag = res.errorCode)
            }
        }
    }

    fun confirmAndPlaceOrder(
        confirmationId: String,
        secondConfirmed: Boolean = false,
        onSuccess: () -> Unit = {},
    ) {
        val payment = _paymentState.value
        val paymentError = payment.validationError()
        if (paymentError != null) {
            setBanner(paymentError, isError = true, safetyTag = "PAYMENT")
            return
        }
        val selectedMethod = payment.method.wireValue
        val selectedSummary = payment.safeSummary()
        viewModelScope.launch {
            val res = mcpTools.placeOrder(
                uid = uid,
                profile = _profile.value,
                confirmationId = confirmationId,
                secondConfirmed = secondConfirmed,
                paymentMethod = selectedMethod,
                paymentSummary = selectedSummary,
            )
            if (res.ok) {
                val oid = res.payload.optString("orderId")
                val rName = res.payload.optString("restaurantName")
                val total = res.payload.optInt("total")
                _paymentState.update { it.clearSensitiveFields() }
                setBanner("Order $oid placed at $rName (₹$total · $selectedSummary)!", safetyTag = "PLACED")
                commerceRepo.saveChatMessage(
                    uid = uid,
                    role = "assistant",
                    text = "Order confirmed! Placed at $rName for ₹$total via $selectedSummary. Live tracking updates will appear right here.",
                    toolCalls = listOf(res.toTrace("confirmationId=$confirmationId, payment=$selectedMethod")),
                    orderId = oid,
                    safetyFlag = res.safetyFlag,
                )
                orderSimulator.startSimulation(uid, oid, rName)
                onSuccess()
            } else {
                setBanner(res.payload.optString("message"), isError = true, safetyTag = res.errorCode)
            }
        }
    }

    fun markSecondConfirmed(confirmationId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val markRes = commerceRepo.markSecondConfirmed(uid, confirmationId)
            if (markRes.isFailure) {
                setBanner(
                    markRes.exceptionOrNull()?.message ?: "Could not save second confirmation. Please try again.",
                    isError = true,
                )
                return@launch
            }
            confirmAndPlaceOrder(confirmationId, secondConfirmed = true, onSuccess = onSuccess)
        }
    }

    fun cancelOrder(orderId: String, reason: String = "Cancelled by customer") {
        viewModelScope.launch {
            val res = mcpTools.cancelOrder(uid, orderId, reason)
            if (res.ok) {
                setBanner("Order cancelled.", safetyTag = "CANCELLED")
            } else {
                setBanner(res.payload.optString("message"), isError = true, safetyTag = res.errorCode)
            }
        }
    }

    fun setSimulationSpeed(speed: Int) {
        orderSimulator.setSpeed(speed)
    }

    // --- Genie Chat ---

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _genieState.value.isSending) return

        val latestPendingPreview = confirmations.value.firstOrNull {
            it.confirmationStatus == ConfirmationStatus.PENDING && !it.isExpired()
        }?.id

        _genieState.value = GenieLiveState(isSending = true)

        viewModelScope.launch {
            val collectedTraces = mutableListOf<ToolCallTrace>()
            try {
                val saveUserRes = commerceRepo.saveChatMessage(uid, role = "user", text = trimmed)
                if (saveUserRes.isFailure) {
                    Log.w("TwiggyViewModel", "Could not persist user chat message", saveUserRes.exceptionOrNull())
                }

                genieAgent.sendTurn(
                    uid = uid,
                    profile = _profile.value,
                    conversationHistory = geminiHistory.toList(),
                    userMessage = trimmed,
                    latestPreviewId = latestPendingPreview,
                ).collect { event ->
                    when (event) {
                        is GenieAgentEvent.ToolExecuted -> {
                            collectedTraces.add(event.trace)
                            _genieState.update { it.copy(activeTraces = collectedTraces.toList()) }
                        }
                        is GenieAgentEvent.StreamingText -> {
                            _genieState.update { it.copy(streamingText = event.fullText) }
                        }
                        is GenieAgentEvent.PreviewCreated -> {
                            setBanner(
                                "Preview generated · Token ${event.confirmationId}",
                                safetyTag = if (event.requiresSecondConfirm) "2-Step >₹2,000" else "5-min TTL",
                            )
                        }
                        is GenieAgentEvent.OrderPlaced -> {
                            orderSimulator.startSimulation(uid, event.orderId, event.restaurantName)
                        }
                        is GenieAgentEvent.SafetyFlag -> Unit
                        is GenieAgentEvent.Completed -> {
                            if (event.finalText.isNotBlank()) {
                                geminiHistory.add(content("user") { text(trimmed) })
                                geminiHistory.add(content("model") { text(event.finalText) })
                                while (geminiHistory.size > 20 || (geminiHistory.isNotEmpty() && geminiHistory.first().role != "user")) {
                                    geminiHistory.removeAt(0)
                                }
                            }
                            commerceRepo.saveChatMessage(
                                uid = uid,
                                role = "assistant",
                                text = event.finalText.ifBlank { "Done! Check your Cart or Orders tab for the latest updates." },
                                toolCalls = event.traces,
                                previewConfirmationId = event.previewConfirmationId,
                                orderId = event.placedOrderId,
                                safetyFlag = event.safetyFlag,
                            )
                            _genieState.value = GenieLiveState(isSending = false)
                        }
                        is GenieAgentEvent.Failed -> {
                            commerceRepo.saveChatMessage(
                                uid = uid,
                                role = "assistant",
                                text = "Sorry, I hit an error: ${event.message}",
                                toolCalls = collectedTraces,
                                safetyFlag = "AI_ERROR",
                            )
                            _genieState.value = GenieLiveState(isSending = false, pendingError = event.message)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TwiggyViewModel", "Unexpected error in sendChatMessage", e)
                setBanner(e.message ?: "Genie hit an unexpected error. Please try again.", isError = true)
            } finally {
                if (_genieState.value.isSending) {
                    _genieState.value = GenieLiveState(isSending = false)
                }
            }
        }
    }

    fun clearChat() {
        geminiHistory.clear()
        viewModelScope.launch {
            commerceRepo.clearChatHistory(uid)
            setBanner("Chat cleared")
        }
    }

    // --- Profile ---

    fun saveProfile(
        displayName: String,
        city: String,
        address: String,
        diet: DietType,
        allergens: List<String>,
        defaultBudget: Int,
    ) {
        viewModelScope.launch {
            val coords = com.example.model.CityRegistry.defaultFor(city)
            val safeName = displayName.trim().ifBlank { "Twiggy Diner" }
            val safeBudget = defaultBudget.coerceIn(50, 50000)
            val safeAllergens = allergens.distinct().take(20)
            val res = commerceRepo.updateProfile(uid, safeName, coords.city, address, diet, safeAllergens, safeBudget)
            if (res.isSuccess) {
                _profile.value = _profile.value.copy(
                    displayName = safeName,
                    city = coords.city,
                    address = address.trim(),
                    latitude = coords.lat,
                    longitude = coords.lng,
                    diet = diet.wireValue,
                    allergens = safeAllergens,
                    defaultBudget = safeBudget,
                )
                setBanner("Profile & safety guardrails updated!", safetyTag = diet.label)
            } else {
                setBanner(res.exceptionOrNull()?.message ?: "Could not save profile", isError = true)
            }
        }
    }

    fun switchDeliveryCity(city: String) {
        val current = _profile.value
        val coords = com.example.model.CityRegistry.defaultFor(city)
        val safeName = current.displayName.trim().ifBlank { "Twiggy Diner" }
        saveProfile(
            displayName = safeName,
            city = coords.city,
            address = coords.area,
            diet = current.dietType,
            allergens = current.allergens,
            defaultBudget = current.defaultBudget.coerceIn(50, 50000),
        )
    }

    /**
     * Explicit user-approved preference update followed immediately by MCP-guarded add_to_cart.
     * Avoids race conditions by updating local _profile only after Firestore succeeds.
     */
    fun updatePreferencesAndAddDish(
        dishId: String,
        newDiet: DietType?,
        removeAllergens: List<String>,
        newCity: String?,
        replaceExistingCart: Boolean = false,
        onSuccess: () -> Unit = {},
    ) {
        if (dishId in _inFlightDishIds.value) return
        _inFlightDishIds.update { it + dishId }
        viewModelScope.launch {
            try {
                val current = _profile.value
                val targetCity = newCity?.let { com.example.model.CityRegistry.defaultFor(it) }
                    ?: com.example.model.CityRegistry.defaultFor(current.city)
                val targetAddress = if (newCity != null) {
                    targetCity.area
                } else {
                    current.address.trim().let { if (it.length < 2) targetCity.area else it }
                }
                val targetDiet = newDiet ?: current.dietType
                val removeSet = removeAllergens.map { DietGuard.normalizeAllergen(it) }.toSet()
                val targetAllergens = current.allergens.filter { DietGuard.normalizeAllergen(it) !in removeSet }
                val safeName = current.displayName.trim().ifBlank { "Twiggy Diner" }
                val safeBudget = current.defaultBudget.coerceIn(50, 50000)

                val profRes = commerceRepo.updateProfile(
                    uid = uid,
                    displayName = safeName,
                    city = targetCity.city,
                    address = targetAddress,
                    diet = targetDiet,
                    allergens = targetAllergens,
                    defaultBudget = safeBudget,
                )
                if (profRes.isFailure) {
                    setBanner(profRes.exceptionOrNull()?.message ?: "Could not update dietary preferences.", isError = true)
                    return@launch
                }

                val updatedProfile = current.copy(
                    displayName = safeName,
                    city = targetCity.city,
                    address = targetAddress,
                    latitude = targetCity.lat,
                    longitude = targetCity.lng,
                    diet = targetDiet.wireValue,
                    allergens = targetAllergens,
                    defaultBudget = safeBudget,
                )
                _profile.value = updatedProfile

                if (replaceExistingCart) {
                    val clearRes = commerceRepo.clearCart(uid)
                    if (clearRes.isFailure) {
                        setBanner(clearRes.exceptionOrNull()?.message ?: "Could not clear previous cart items.", isError = true)
                        return@launch
                    }
                }

                val addRes = mcpTools.addToCart(uid, updatedProfile, dishId, 1)
                if (addRes.ok) {
                    val name = addRes.payload.optString("dishName")
                    val eta = addRes.payload.optInt("etaMinutes")
                    setBanner("Preferences updated · Added $name (ETA $eta min)", safetyTag = "Guardrails Verified")
                    onSuccess()
                } else {
                    setBanner(
                        addRes.payload.optString("message", "Blocked by safety guardrails."),
                        isError = true,
                        safetyTag = addRes.errorCode,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TwiggyViewModel", "updatePreferencesAndAddDish failed for $dishId", e)
                setBanner(e.message ?: "Could not update preferences and add dish.", isError = true)
            } finally {
                _inFlightDishIds.update { it - dishId }
            }
        }
    }

    // --- Evaluation & Official Dataset Import ---

    fun runEvalSuite() {
        if (_isRunningEval.value) return
        _isRunningEval.value = true
        viewModelScope.launch {
            try {
                val report = withContext(Dispatchers.Default) { evalRunner.runSuite() }
                _latestEvalReport.value = report
                setBanner(
                    "Eval complete: ${report.passedTests}/${report.totalTests} passed · ${report.violationCount} violations",
                    isError = report.violationCount > 0,
                    safetyTag = "${"%.1f".format(report.passRatePercent)}%",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setBanner(e.message ?: "Evaluation failed", isError = true)
            } finally {
                _isRunningEval.value = false
            }
        }
    }

    fun simulateEvalTokenContract() {
        val p = _profile.value
        val fakeShortId = "eval_" + UUID.randomUUID().toString().take(8)
        _evalTokenPreview.value = """
POST /api/eval/token
Request:
{"diet":"${p.diet}","allergens":[${p.allergens.joinToString(",") { "\"$it\"" }}],"city":"${p.city}","budget":${p.defaultBudget}}

Isolated Session Bound to UID: $fakeShortId
Response:
{"token":"twg_eval_scoped_<issued-by-firebase-auth-per-user>"}

Use this token as `Authorization: Bearer <token>` against /mcp tools:
search_restaurants · get_menu · add_to_cart · view_cart · preview_order · place_order · track_order · cancel_order
        """.trimIndent()
    }

    fun importDatasetFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalArgumentException("Could not open selected file.")
                }
                applyImportedDataset(text, replaceExisting = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setBanner("Import failed: ${e.message}", isError = true)
            }
        }
    }

    fun importDatasetFromText(jsonText: String, replaceExisting: Boolean = false) {
        if (jsonText.isBlank()) {
            setBanner("Paste restaurant or dish JSON before importing.", isError = true)
            return
        }
        viewModelScope.launch {
            try {
                applyImportedDataset(jsonText, replaceExisting)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                setBanner("Import failed: ${e.message}", isError = true)
            }
        }
    }

    fun reloadOfficialCatalog() {
        viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    DatasetImporter.importBundledAssets(appContext, catalogDao, replaceExisting = true)
                }
                _allDishes.value = withContext(Dispatchers.IO) { catalogDao.getAllDishes() }
                val openRest = _selectedRestaurant.value
                if (openRest != null) {
                    _selectedRestaurantDishes.value = withContext(Dispatchers.IO) {
                        catalogDao.getDishesForRestaurant(openRest.id)
                    }
                }
                setBanner(
                    "Loaded ${summary.restaurantsImported} restaurants, ${summary.dishesImported} dishes, and ${summary.intentsImported} intents.",
                    safetyTag = "SYNCED",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("TwiggyViewModel", "Failed to reload official catalog", e)
                setBanner("Reload failed: ${e.message}", isError = true)
            }
        }
    }

    private suspend fun applyImportedDataset(jsonText: String, replaceExisting: Boolean) {
        val summary: ImportSummary = withContext(Dispatchers.IO) {
            DatasetImporter.importJson(catalogDao, jsonText, replaceExisting = replaceExisting)
        }
        _allDishes.value = withContext(Dispatchers.IO) { catalogDao.getAllDishes() }
        val openRest = _selectedRestaurant.value
        if (openRest != null) {
            val refreshedDishes = withContext(Dispatchers.IO) {
                catalogDao.getDishesForRestaurant(openRest.id)
            }
            _selectedRestaurantDishes.value = refreshedDishes
        }
        setBanner(
            "Imported ${summary.restaurantsImported} restaurants, ${summary.dishesImported} dishes, ${summary.intentsImported} intents (${summary.injectionFlaggedCount} injection payloads flagged).",
            safetyTag = "IMPORTED",
        )
    }

    private fun computeFilteredRestaurants(
        restaurants: List<RestaurantEntity>,
        dishesByRest: Map<String, List<DishEntity>>,
        filters: ExploreFilters,
        profile: UserProfile,
    ): List<RestaurantExploreItem> {
        val nowMin = TwiggyMcpTools.effectiveOrderClockMinute()
        val effectiveDiet = filters.dietFilter ?: profile.dietType
        val maxPrice = filters.maxPrice ?: profile.defaultBudget
        val normalizedAllergens = profile.allergens.map { DietGuard.normalizeAllergen(it) }.filter { it.isNotBlank() }.toSet()
        val qLower = filters.query.trim().lowercase()

        return restaurants
            .filter { filters.selectedCity == null || it.city.equals(filters.selectedCity, ignoreCase = true) }
            .filter { filters.cuisine == null || it.cuisine.equals(filters.cuisine, ignoreCase = true) }
            .filter { filters.minRating == null || it.rating >= filters.minRating }
            .filter { !filters.openOnly || (it.isOpen && EtaCalculator.isRestaurantOpen(it.openTime, it.closeTime, nowMin)) }
            .filter { r ->
                if (qLower.isEmpty()) true
                else {
                    r.name.contains(qLower, ignoreCase = true) ||
                        r.cuisine.contains(qLower, ignoreCase = true) ||
                        r.city.contains(qLower, ignoreCase = true) ||
                        (dishesByRest[r.id]?.any { it.name.contains(qLower, ignoreCase = true) } == true)
                }
            }
            .sortedWith(
                compareByDescending<RestaurantEntity> {
                    it.isOpen && EtaCalculator.isRestaurantOpen(it.openTime, it.closeTime, nowMin)
                }.thenByDescending { it.rating },
            )
            .map { r ->
                val rDishes = dishesByRest[r.id].orEmpty()
                val travelEtaBase = if (filters.maxEta != null) {
                    val dist = EtaCalculator.distanceKm(profile.latitude, profile.longitude, r.latitude, r.longitude)
                    kotlin.math.max(5, kotlin.math.round(dist * 3.5 + 3.0).toInt())
                } else 0
                val safeCount = rDishes.count { d ->
                    d.available &&
                        d.price <= maxPrice &&
                        (filters.minSpice == null || d.spiceLevel >= filters.minSpice) &&
                        DietGuard.isCompatible(effectiveDiet, DietType.fromWire(d.diet)) &&
                        (normalizedAllergens.isEmpty() || d.allergens.none { DietGuard.normalizeAllergen(it) in normalizedAllergens }) &&
                        (filters.maxEta == null || (d.prepTimeMinutes + travelEtaBase) <= filters.maxEta)
                }
                RestaurantExploreItem(r, safeCount, rDishes.size)
            }
    }

    override fun onCleared() {
        orderSimulator.stopAll()
        super.onCleared()
    }

    companion object {
        fun provideFactory(application: Application, uid: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val db = TwiggyDatabase.getInstance(application)
                    val repo = UserCommerceRepository(application)
                    TwiggyViewModel(application, uid, db, repo)
                }
            }
    }
}
