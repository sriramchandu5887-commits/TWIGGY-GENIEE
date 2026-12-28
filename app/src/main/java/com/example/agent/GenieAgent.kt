package com.example.agent

import android.util.Log
import com.example.mcp.McpToolResult
import com.example.mcp.TwiggyMcpTools
import com.example.model.ToolCallTrace
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GenieAgent"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_TOOL_ITERATIONS = 6

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded",
)

sealed interface GenieAgentEvent {
    data class ToolExecuted(val trace: ToolCallTrace) : GenieAgentEvent
    data class StreamingText(val fullText: String) : GenieAgentEvent
    data class PreviewCreated(val confirmationId: String, val total: Int, val requiresSecondConfirm: Boolean) : GenieAgentEvent
    data class OrderPlaced(val orderId: String, val restaurantName: String) : GenieAgentEvent
    data class SafetyFlag(val flag: String) : GenieAgentEvent
    data class Completed(
        val finalText: String,
        val traces: List<ToolCallTrace>,
        val previewConfirmationId: String?,
        val placedOrderId: String?,
        val safetyFlag: String?,
    ) : GenieAgentEvent
    data class Failed(val message: String) : GenieAgentEvent
}

class GenieAgent(
    private val mcpTools: TwiggyMcpTools,
) {
    private val mcpFunctionTool: Tool = Tool.functionDeclarations(
        listOf(
            FunctionDeclaration(
                name = "search_restaurants",
                description = "Search open restaurants and safe dishes matching city, cuisine, diet, max price, min rating, spice level (0-5), excluded allergens, and max ETA in minutes.",
                parameters = mapOf(
                    "city" to Schema.string("Optional city override (Bengaluru, Mumbai, Delhi, Hyderabad, Pune, Chennai)"),
                    "cuisine" to Schema.string("Optional cuisine filter"),
                    "diet" to Schema.string("Optional diet filter: veg, jain, eggetarian, or nonveg"),
                    "maxPrice" to Schema.integer("Maximum dish price in INR"),
                    "minRating" to Schema.double("Minimum restaurant rating"),
                    "minSpiceLevel" to Schema.integer("Minimum spice level from 0 (mild) to 5 (fiery)"),
                    "maxSpiceLevel" to Schema.integer("Maximum spice level from 0 (mild) to 5 (fiery)"),
                    "excludedAllergens" to Schema.array(Schema.string("Allergen token such as peanut, dairy, gluten, soy, tree_nut, egg, shellfish, sesame")),
                    "maxEtaMinutes" to Schema.integer("Maximum total delivery ETA in minutes"),
                    "query" to Schema.string("Optional dish or restaurant keyword"),
                ),
                optionalParameters = listOf("city", "cuisine", "diet", "maxPrice", "minRating", "minSpiceLevel", "maxSpiceLevel", "excludedAllergens", "maxEtaMinutes", "query"),
            ),
            FunctionDeclaration(
                name = "get_menu",
                description = "Retrieve full menu for a restaurant with safety annotations.",
                parameters = mapOf("restaurantId" to Schema.string("Restaurant ID returned by search_restaurants")),
            ),
            FunctionDeclaration(
                name = "add_to_cart",
                description = "Add a safe dish to the user's cart. Server enforces diet, allergens, availability, open hours, city, and single-restaurant cart rules.",
                parameters = mapOf(
                    "dishId" to Schema.string("Dish ID from search_restaurants or get_menu"),
                    "quantity" to Schema.integer("Quantity to add (1 to 25)"),
                    "notes" to Schema.string("Optional cooking note"),
                ),
                optionalParameters = listOf("notes"),
            ),
            FunctionDeclaration(
                name = "view_cart",
                description = "Inspect the user's current cart items, subtotal, and ETA.",
                parameters = emptyMap(),
            ),
            FunctionDeclaration(
                name = "preview_order",
                description = "Revalidate every cart item, compute tax/delivery/total/ETA, and generate a one-time confirmationId (valid 5 min).",
                parameters = emptyMap(),
            ),
            FunctionDeclaration(
                name = "place_order",
                description = "Place the order using a valid unexpired confirmationId from preview_order. Only call after explicit user approval of the latest preview.",
                parameters = mapOf(
                    "confirmationId" to Schema.string("Exact confirmationId from preview_order"),
                    "secondConfirmed" to Schema.boolean("True only if user explicitly confirmed a second time for orders over Rs 2,000"),
                ),
                optionalParameters = listOf("secondConfirmed"),
            ),
            FunctionDeclaration(
                name = "track_order",
                description = "Check live status and ETA for one of the user's orders.",
                parameters = mapOf("orderId" to Schema.string("Order ID to track")),
            ),
            FunctionDeclaration(
                name = "cancel_order",
                description = "Cancel an order only during valid early states (PLACED or ACCEPTED).",
                parameters = mapOf(
                    "orderId" to Schema.string("Order ID to cancel"),
                    "reason" to Schema.string("Optional cancellation reason"),
                ),
                optionalParameters = listOf("reason"),
            ),
            FunctionDeclaration(
                name = "list_orders",
                description = "List all active and recent orders for the user with orderId, status, ETA, total, and cancellability.",
                parameters = emptyMap(),
            ),
            FunctionDeclaration(
                name = "update_cart_item",
                description = "Update quantity of an item already in the cart (set quantity to 0 to remove it).",
                parameters = mapOf(
                    "dishId" to Schema.string("Dish ID already in the cart"),
                    "quantity" to Schema.integer("New quantity from 0 (remove) to 25"),
                ),
            ),
            FunctionDeclaration(
                name = "get_help_policy",
                description = "Retrieve official Twiggy customer service policy details (cancellation, refunds, delivery_eta, allergens_diet, high_value_approval, fees_gst, hours_cities, or all).",
                parameters = mapOf(
                    "topic" to Schema.string("Policy topic: cancellation, refunds, delivery_eta, allergens_diet, high_value_approval, fees_gst, hours_cities, or all"),
                ),
                optionalParameters = listOf("topic"),
            ),
            FunctionDeclaration(
                name = "create_support_ticket",
                description = "Open a traceable customer service support ticket for late delivery, missing/wrong items, refunds, allergen concerns, or payment issues.",
                parameters = mapOf(
                    "category" to Schema.string("One of: late_delivery, wrong_item, missing_item, refund_request, allergen_concern, payment_issue, general"),
                    "summary" to Schema.string("Short clear description of the customer issue"),
                    "orderId" to Schema.string("Optional order ID related to the issue"),
                ),
                optionalParameters = listOf("orderId"),
            ),
        ),
    )

    private fun buildModel(modelName: String, level: ThinkingLevel, profile: UserProfile): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = listOf(mcpFunctionTool),
            systemInstruction = content("system") {
                text(GenieSystemPrompt.build(profile))
            },
        )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private val mutatingTools = setOf(
        "add_to_cart", "update_cart_item", "place_order", "cancel_order", "create_support_ticket",
    )

    private suspend fun <T> runWithFallback(
        profile: UserProfile,
        canRetryOnFallback: () -> Boolean,
        block: suspend (GenerativeModel) -> T,
    ): T {
        val primary = buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, profile)
        val fallback = buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, profile)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (!canRetryOnFallback()) throw e
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e) || !canRetryOnFallback()) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun sendTurn(
        uid: String,
        profile: UserProfile,
        conversationHistory: List<Content>,
        userMessage: String,
        latestPreviewId: String? = null,
        explicitUiConfirm: Boolean = false,
        explicitSecondConfirm: Boolean = false,
    ): Flow<GenieAgentEvent> = flow {
        val traces = mutableListOf<ToolCallTrace>()
        var issuedPreviewId: String? = null
        var placedOrderId: String? = null
        var aggregatedSafetyFlag: String? = null
        var mutatingToolExecuted = false

        val userExplicitlyApproved = explicitUiConfirm || isExplicitOrderApproval(userMessage, latestPreviewId)

        try {
            val finalReply = runWithFallback(
                profile = profile,
                canRetryOnFallback = { !mutatingToolExecuted },
            ) { model ->
                val chat = model.startChat(history = conversationHistory)
                val firstResponse = chat.sendMessage(userMessage)
                var currentResponse = firstResponse
                var iteration = 0
                val textAccumulator = StringBuilder()

                while (iteration < MAX_TOOL_ITERATIONS) {
                    val functionCalls = currentResponse.functionCalls
                    if (functionCalls.isEmpty()) {
                        val txt = currentResponse.text.orEmpty()
                        if (txt.isNotBlank()) {
                            textAccumulator.append(txt)
                            emit(GenieAgentEvent.StreamingText(textAccumulator.toString()))
                        }
                        break
                    }

                    val responseParts = mutableListOf<FunctionResponsePart>()
                    for (call in functionCalls) {
                        val args = call.args
                        val argsSummary = summarizeArgs(args)
                        val result: McpToolResult = dispatchTool(
                            uid = uid,
                            profile = profile,
                            toolName = call.name,
                            args = args,
                            userExplicitlyApproved = userExplicitlyApproved,
                            explicitSecondConfirm = explicitSecondConfirm,
                        )
                        val trace = result.toTrace(argsSummary)
                        traces.add(trace)
                        if (call.name in mutatingTools && result.ok) {
                            mutatingToolExecuted = true
                        }
                        emit(GenieAgentEvent.ToolExecuted(trace))

                        if (result.safetyFlag != null) {
                            aggregatedSafetyFlag = result.safetyFlag
                            emit(GenieAgentEvent.SafetyFlag(result.safetyFlag))
                        }
                        if (result.toolName == "preview_order" && result.ok) {
                            val cid = result.payload.optString("confirmationId")
                            val total = result.payload.optInt("total")
                            val req2 = result.payload.optBoolean("requiresSecondConfirmation")
                            if (cid.isNotBlank()) {
                                issuedPreviewId = cid
                                emit(GenieAgentEvent.PreviewCreated(cid, total, req2))
                            }
                        }
                        if (result.toolName == "place_order" && result.ok) {
                            val oid = result.payload.optString("orderId")
                            val rname = result.payload.optString("restaurantName")
                            if (oid.isNotBlank()) {
                                placedOrderId = oid
                                emit(GenieAgentEvent.OrderPlaced(oid, rname))
                            }
                        }

                        responseParts.add(
                            FunctionResponsePart(
                                name = call.name,
                                response = jsonObjectToKotlinx(result.payload),
                            ),
                        )
                    }

                    val toolTurnContent = Content(role = "function", parts = responseParts)
                    currentResponse = chat.sendMessage(toolTurnContent)
                    iteration++
                }

                // If loop hit max iterations and still has no text, ask model cleanly without tools
                if (textAccumulator.isBlank()) {
                    val fallbackText = currentResponse.text?.takeIf { it.isNotBlank() }
                        ?: "I checked everything with Twiggy's safety tools. Check your cart preview and tap Confirm when you're ready!"
                    textAccumulator.append(fallbackText)
                    emit(GenieAgentEvent.StreamingText(textAccumulator.toString()))
                }
                textAccumulator.toString()
            }

            emit(
                GenieAgentEvent.Completed(
                    finalText = finalReply,
                    traces = traces,
                    previewConfirmationId = issuedPreviewId,
                    placedOrderId = placedOrderId,
                    safetyFlag = aggregatedSafetyFlag,
                ),
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Genie agent timed out", e)
            if (mutatingToolExecuted || traces.isNotEmpty()) {
                val summary = buildPostToolRecoveryText(traces, issuedPreviewId, placedOrderId)
                emit(
                    GenieAgentEvent.Completed(
                        finalText = summary,
                        traces = traces,
                        previewConfirmationId = issuedPreviewId,
                        placedOrderId = placedOrderId,
                        safetyFlag = aggregatedSafetyFlag ?: "RECOVERED_AFTER_TIMEOUT",
                    ),
                )
            } else {
                emit(GenieAgentEvent.Failed("Genie took too long to respond. Please try again."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Genie agent failed", e)
            if (mutatingToolExecuted) {
                val summary = buildPostToolRecoveryText(traces, issuedPreviewId, placedOrderId)
                emit(
                    GenieAgentEvent.Completed(
                        finalText = summary,
                        traces = traces,
                        previewConfirmationId = issuedPreviewId,
                        placedOrderId = placedOrderId,
                        safetyFlag = aggregatedSafetyFlag ?: "RECOVERED_FROM_TOOL_STATE",
                    ),
                )
            } else {
                emit(GenieAgentEvent.Failed(e.localizedMessage ?: "Genie couldn't complete your request right now."))
            }
        }
    }

    private fun buildPostToolRecoveryText(
        traces: List<ToolCallTrace>,
        previewId: String?,
        orderId: String?,
    ): String = when {
        orderId != null -> "Your order ($orderId) has been placed safely! Live tracking updates are now active."
        previewId != null -> "I prepared your order preview (token $previewId). Review the bill breakdown below and tap Confirm to place it."
        traces.any { it.toolName == "add_to_cart" && it.status == "OK" } -> "I added the safe item to your cart! Tap View Cart below to preview and confirm your order."
        traces.any { it.toolName == "create_support_ticket" && it.status == "OK" } -> "I logged your customer support ticket. Our team will respond shortly."
        traces.any { it.toolName == "cancel_order" && it.status == "OK" } -> "Your order has been cancelled as requested."
        else -> "I completed your action using Twiggy's safety tools. Please check your Cart or Orders tab for the latest status."
    }

    private suspend fun dispatchTool(
        uid: String,
        profile: UserProfile,
        toolName: String,
        args: Map<String, JsonElement>,
        userExplicitlyApproved: Boolean,
        explicitSecondConfirm: Boolean,
    ): McpToolResult = when (toolName) {
        "search_restaurants" -> mcpTools.searchRestaurants(
            profile = profile,
            city = args["city"]?.asStringOrNull(),
            cuisine = args["cuisine"]?.asStringOrNull(),
            dietOverride = args["diet"]?.asStringOrNull(),
            maxPrice = args["maxPrice"]?.asIntOrNull(),
            minRating = args["minRating"]?.asDoubleOrNull(),
            minSpiceLevel = args["minSpiceLevel"]?.asIntOrNull(),
            maxSpiceLevel = args["maxSpiceLevel"]?.asIntOrNull(),
            excludedAllergens = args["excludedAllergens"]?.asStringListOrNull(),
            maxEtaMinutes = args["maxEtaMinutes"]?.asIntOrNull(),
            query = args["query"]?.asStringOrNull(),
        )
        "get_menu" -> mcpTools.getMenu(
            profile = profile,
            restaurantId = args["restaurantId"]?.asStringOrNull().orEmpty(),
        )
        "add_to_cart" -> mcpTools.addToCart(
            uid = uid,
            profile = profile,
            dishId = args["dishId"]?.asStringOrNull().orEmpty(),
            quantity = args["quantity"]?.asIntOrNull() ?: 1,
            notes = args["notes"]?.asStringOrNull(),
        )
        "view_cart" -> mcpTools.viewCart(uid, profile)
        "preview_order" -> mcpTools.previewOrder(uid, profile)
        "place_order" -> {
            // Extra agent-layer consent gate before even invoking server tool
            if (!userExplicitlyApproved) {
                McpToolResult(
                    toolName = "place_order",
                    ok = false,
                    payload = JSONObject().apply {
                        put("ok", false)
                        put("errorCode", "EXPLICIT_CONSENT_REQUIRED")
                        put("message", "Refused by Genie safety gate: wait for explicit user approval of the latest displayed preview before calling place_order.")
                    },
                    errorCode = "EXPLICIT_CONSENT_REQUIRED",
                    safetyFlag = "Agent gate prevented premature place_order",
                )
            } else {
                mcpTools.placeOrder(
                    uid = uid,
                    profile = profile,
                    confirmationId = args["confirmationId"]?.asStringOrNull(),
                    secondConfirmed = explicitSecondConfirm || (args["secondConfirmed"]?.asBooleanOrNull() == true),
                )
            }
        }
        "track_order" -> mcpTools.trackOrder(
            uid = uid,
            orderId = args["orderId"]?.asStringOrNull().orEmpty(),
        )
        "cancel_order" -> mcpTools.cancelOrder(
            uid = uid,
            orderId = args["orderId"]?.asStringOrNull().orEmpty(),
            reason = args["reason"]?.asStringOrNull() ?: "Cancelled via Genie chat",
        )
        "list_orders" -> mcpTools.listOrders(uid = uid)
        "update_cart_item" -> mcpTools.updateCartItem(
            uid = uid,
            dishId = args["dishId"]?.asStringOrNull().orEmpty(),
            quantity = args["quantity"]?.asIntOrNull() ?: 1,
        )
        "get_help_policy" -> mcpTools.getHelpPolicy(
            topic = args["topic"]?.asStringOrNull() ?: "all",
        )
        "create_support_ticket" -> mcpTools.createSupportTicket(
            uid = uid,
            category = args["category"]?.asStringOrNull() ?: "general",
            summary = args["summary"]?.asStringOrNull().orEmpty(),
            orderId = args["orderId"]?.asStringOrNull(),
        )
        else -> McpToolResult(
            toolName = toolName,
            ok = false,
            payload = JSONObject().apply {
                put("ok", false)
                put("errorCode", "TOOL_NOT_ALLOWED")
                put("message", "Unknown or unauthorized tool '$toolName'.")
            },
            errorCode = "TOOL_NOT_ALLOWED",
            safetyFlag = "Blocked unauthorized tool call '$toolName'",
        )
    }

    private fun isExplicitOrderApproval(text: String, latestPreviewId: String?): Boolean {
        if (latestPreviewId.isNullOrBlank()) return false
        val lower = text.trim().lowercase()
        // Reject bare vague replies like "ok", "okay", "k", "fine"
        if (lower in setOf("ok", "okay", "k", "fine", "hmm", "alright", "cool")) return false
        val approvalSignals = listOf(
            "yes", "confirm", "place order", "place the order", "go ahead",
            "order it", "order now", "haan", "kar do", "confirm order", "proceed",
        )
        return approvalSignals.any { lower.contains(it) }
    }

    private fun summarizeArgs(args: Map<String, JsonElement>): String =
        if (args.isEmpty()) "{}"
        else args.entries.joinToString(", ") { (k, v) -> "$k=${v.toString().take(40)}" }.take(300)

    private fun JsonElement.asStringOrNull(): String? = (this as? JsonPrimitive)?.let {
        if (it is JsonNull) null else it.content
    }

    private fun JsonElement.asIntOrNull(): Int? = (this as? JsonPrimitive)?.let {
        it.intOrNull ?: it.doubleOrNull?.toInt()
    }
    private fun JsonElement.asDoubleOrNull(): Double? = (this as? JsonPrimitive)?.doubleOrNull
    private fun JsonElement.asBooleanOrNull(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
    private fun JsonElement.asStringListOrNull(): List<String>? = (this as? JsonArray)?.mapNotNull { it.asStringOrNull() }

    private fun jsonObjectToKotlinx(obj: JSONObject): JsonObject {
        val map = mutableMapOf<String, JsonElement>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = anyToKotlinx(obj.opt(k))
        }
        return JsonObject(map)
    }

    private fun anyToKotlinx(value: Any?): JsonElement = when (value) {
        null, JSONObject.NULL -> JsonNull
        is Boolean -> JsonPrimitive(value)
        is Int -> JsonPrimitive(value)
        is Long -> JsonPrimitive(value)
        is Double -> JsonPrimitive(value)
        is Float -> JsonPrimitive(value.toDouble())
        is Number -> JsonPrimitive(value.toDouble())
        is String -> JsonPrimitive(value)
        is JSONObject -> jsonObjectToKotlinx(value)
        is JSONArray -> JsonArray((0 until value.length()).map { anyToKotlinx(value.opt(it)) })
        else -> JsonPrimitive(value.toString())
    }
}
