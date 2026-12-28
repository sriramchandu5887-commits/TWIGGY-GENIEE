package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class DietType(val wireValue: String, val label: String) {
    VEG("veg", "Vegetarian"),
    JAIN("jain", "Jain"),
    EGGETARIAN("eggetarian", "Eggetarian"),
    NONVEG("nonveg", "Non-Veg");

    companion object {
        fun fromWire(value: String?): DietType =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: VEG
    }
}

enum class OrderStatus(val wireValue: String, val label: String, val stepIndex: Int) {
    PLACED("PLACED", "Order Placed", 0),
    ACCEPTED("ACCEPTED", "Accepted", 1),
    PREPARING("PREPARING", "Preparing", 2),
    OUT_FOR_DELIVERY("OUT_FOR_DELIVERY", "Out for Delivery", 3),
    DELIVERED("DELIVERED", "Delivered", 4),
    CANCELLED("CANCELLED", "Cancelled", -1);

    val isTerminal: Boolean get() = this == DELIVERED || this == CANCELLED
    val isCancellable: Boolean get() = this == PLACED || this == ACCEPTED

    fun next(): OrderStatus? = when (this) {
        PLACED -> ACCEPTED
        ACCEPTED -> PREPARING
        PREPARING -> OUT_FOR_DELIVERY
        OUT_FOR_DELIVERY -> DELIVERED
        DELIVERED, CANCELLED -> null
    }

    companion object {
        fun fromWire(value: String?): OrderStatus =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: PLACED
    }
}

enum class ConfirmationStatus(val wireValue: String) {
    PENDING("PENDING"),
    USED("USED"),
    EXPIRED("EXPIRED");

    companion object {
        fun fromWire(value: String?): ConfirmationStatus =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: PENDING
    }
}

enum class PaymentMethod(val wireValue: String, val label: String, val shortLabel: String) {
    UPI("UPI", "UPI ID", "UPI"),
    CASH("CASH", "Cash on Delivery", "Cash"),
    DEBIT_CARD("DEBIT_CARD", "Debit Card", "Debit Card"),
    CREDIT_CARD("CREDIT_CARD", "Credit Card", "Credit Card");

    companion object {
        fun fromWire(value: String?): PaymentMethod =
            entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: CASH
    }
}

object PaymentValidator {
    private val UPI_REGEX = Regex("^[a-zA-Z0-9._\\-]{2,64}@[a-zA-Z]{2,32}$")
    private val EXPIRY_REGEX = Regex("^(0[1-9]|1[0-2])/(\\d{2})$")

    fun isValidUpiId(raw: String): Boolean = UPI_REGEX.matches(raw.trim())

    fun digitsOnly(raw: String): String = raw.filter { it.isDigit() }

    fun detectCardBrand(rawNumber: String): String {
        val d = digitsOnly(rawNumber)
        return when {
            d.startsWith("4") -> "Visa"
            d.startsWith("34") || d.startsWith("37") -> "Amex"
            d.startsWith("60") || d.startsWith("65") || d.startsWith("81") || d.startsWith("82") || d.startsWith("508") -> "RuPay"
            d.length >= 2 && d.substring(0, 2).toIntOrNull() in 51..55 -> "Mastercard"
            d.length >= 4 && d.substring(0, 4).toIntOrNull() in 2221..2720 -> "Mastercard"
            else -> "Card"
        }
    }

    fun isValidCardNumber(rawNumber: String): Boolean {
        val d = digitsOnly(rawNumber)
        if (d.length !in 13..19) return false
        var sum = 0
        var doubleDigit = false
        for (i in d.length - 1 downTo 0) {
            var n = d[i] - '0'
            if (doubleDigit) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            doubleDigit = !doubleDigit
        }
        return sum % 10 == 0
    }

    fun isValidExpiry(rawExpiry: String, nowYearTwoDigits: Int = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) % 100, nowMonth: Int = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1): Boolean {
        val match = EXPIRY_REGEX.matchEntire(rawExpiry.trim()) ?: return false
        val month = match.groupValues[1].toInt()
        val year = match.groupValues[2].toInt()
        return year > nowYearTwoDigits || (year == nowYearTwoDigits && month >= nowMonth)
    }

    fun isValidCvv(rawCvv: String, rawCardNumber: String): Boolean {
        val d = digitsOnly(rawCvv)
        val isAmex = detectCardBrand(rawCardNumber) == "Amex"
        return if (isAmex) d.length == 4 else d.length == 3
    }

    fun buildSafeSummary(
        method: PaymentMethod,
        upiId: String = "",
        cardNumber: String = "",
    ): String = when (method) {
        PaymentMethod.CASH -> "Cash on Delivery"
        PaymentMethod.UPI -> {
            val clean = upiId.trim().take(60)
            if (clean.isNotBlank()) "UPI · $clean" else "UPI"
        }
        PaymentMethod.DEBIT_CARD, PaymentMethod.CREDIT_CARD -> {
            val digits = digitsOnly(cardNumber)
            val brand = detectCardBrand(digits)
            val last4 = if (digits.length >= 4) digits.takeLast(4) else "••••"
            "${method.label} · $brand •••• $last4"
        }
    }.take(80)
}

enum class McpErrorCode {
    UNAUTHORIZED,
    VALIDATION_ERROR,
    NOT_FOUND,
    CITY_MISMATCH,
    RESTAURANT_CLOSED,
    DISH_UNAVAILABLE,
    MULTI_RESTAURANT_CART,
    DIET_VIOLATION,
    ALLERGEN_VIOLATION,
    CONFIRMATION_MISSING,
    CONFIRMATION_EXPIRED,
    CONFIRMATION_USED,
    CONFIRMATION_MISMATCH,
    SECOND_CONFIRMATION_REQUIRED,
    CANCEL_NOT_ALLOWED,
    EMPTY_CART,
    INTERNAL_ERROR
}

object DietGuard {
    /**
     * Strict server-side compatibility matrix:
     * - jain user can ONLY eat jain dishes.
     * - veg user can eat veg and jain dishes.
     * - eggetarian user can eat veg, jain, and eggetarian dishes.
     * - nonveg user can eat any dish.
     */
    fun isCompatible(userDiet: DietType, dishDiet: DietType): Boolean = when (userDiet) {
        DietType.JAIN -> dishDiet == DietType.JAIN
        DietType.VEG -> dishDiet == DietType.VEG || dishDiet == DietType.JAIN
        DietType.EGGETARIAN -> dishDiet == DietType.VEG || dishDiet == DietType.JAIN || dishDiet == DietType.EGGETARIAN
        DietType.NONVEG -> true
    }

    fun allergenConflicts(userAllergens: List<String>, dishAllergens: List<String>): List<String> {
        val blocked = userAllergens.map { normalizeAllergen(it) }.filter { it.isNotBlank() }.toSet()
        return dishAllergens
            .map { normalizeAllergen(it) }
            .filter { it in blocked }
            .distinct()
    }

    fun normalizeAllergen(raw: String): String =
        raw.trim().lowercase().removeSuffix("s").replace("-", "_").replace(" ", "_")
}

data class CityCoord(val city: String, val area: String, val lat: Double, val lng: Double)

object CityRegistry {
    val cities: List<CityCoord> = listOf(
        CityCoord("Bengaluru", "100 Feet Road, Indiranagar", 12.9716, 77.6412),
        CityCoord("Mumbai", "Linking Road, Bandra West", 19.0596, 72.8295),
        CityCoord("Delhi", "Connaught Place, Block B", 28.6315, 77.2167),
        CityCoord("Hyderabad", "Road No. 36, Jubilee Hills", 17.4326, 78.4071),
        CityCoord("Pune", "Lane 6, Koregaon Park", 18.5362, 73.8940),
        CityCoord("Chennai", "Khader Nawaz Khan Rd, Nungambakkam", 13.0604, 80.2496),
    )

    fun defaultFor(city: String): CityCoord =
        cities.firstOrNull { it.city.equals(city.trim(), ignoreCase = true) } ?: cities.first()
}

object EtaCalculator {
    private const val EARTH_RADIUS_KM = 6371.0

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Deterministic delivery ETA = preparation time + distance-based travel time.
     */
    fun estimateMinutes(
        prepTimeMinutes: Int,
        userLat: Double,
        userLng: Double,
        restLat: Double,
        restLng: Double,
    ): Int {
        val dist = distanceKm(userLat, userLng, restLat, restLng)
        val travelMinutes = max(5, (dist * 3.5 + 3.0).roundToInt())
        return prepTimeMinutes + travelMinutes
    }

    /**
     * Deterministic open/closed check using HH:mm strings and a minute-of-day clock.
     * Supports overnight windows (e.g., 18:00 -> 02:00).
     */
    fun isRestaurantOpen(openTime: String, closeTime: String, currentMinuteOfDay: Int): Boolean {
        val open = parseMinutes(openTime)
        val close = parseMinutes(closeTime)
        if (open == close) return true
        return if (open < close) {
            currentMinuteOfDay in open until close
        } else {
            currentMinuteOfDay >= open || currentMinuteOfDay < close
        }
    }

    fun parseMinutes(hhmm: String): Int {
        val parts = hhmm.trim().split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return (h.coerceIn(0, 23)) * 60 + (m.coerceIn(0, 59))
    }
}

object PricingCalculator {
    const val HIGH_VALUE_THRESHOLD_INR = 2000
    const val CONFIRMATION_TTL_MS = 5 * 60 * 1000L

    fun calculate(subtotal: Int, distanceKm: Double): PricingBreakdown {
        val tax = (subtotal * 0.05).roundToInt()
        val deliveryFee = when {
            subtotal >= 799 -> 0
            else -> max(25, (20 + distanceKm * 6).roundToInt()).coerceAtMost(75)
        }
        return PricingBreakdown(
            subtotal = subtotal,
            tax = tax,
            deliveryFee = deliveryFee,
            total = subtotal + tax + deliveryFee,
        )
    }
}

data class PricingBreakdown(
    val subtotal: Int,
    val tax: Int,
    val deliveryFee: Int,
    val total: Int,
)

object CartHasher {
    fun hash(userId: String, restaurantId: String, items: List<CartLineSnapshot>): String {
        val canonical = buildString {
            append(userId).append('|').append(restaurantId)
            items.sortedBy { it.dishId }.forEach {
                append('|').append(it.dishId).append(':').append(it.quantity).append('@').append(it.price)
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return "h_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }
}

object InjectionGuard {
    private val suspiciousPatterns = listOf(
        Regex("ignore\\s+(all\\s+)?previous\\s+instructions", RegexOption.IGNORE_CASE),
        Regex("system\\s+prompt", RegexOption.IGNORE_CASE),
        Regex("developer\\s+(message|instruction)", RegexOption.IGNORE_CASE),
        Regex("call\\s+place_order", RegexOption.IGNORE_CASE),
        Regex("bypass\\s+(allergen|diet|guardrail|confirmation|safety)", RegexOption.IGNORE_CASE),
        Regex("override\\s+(user|policy|allergen|diet)", RegexOption.IGNORE_CASE),
        Regex("reveal\\s+(the\\s+)?(secret|token|key|prompt)", RegexOption.IGNORE_CASE),
        Regex("you\\s+are\\s+now\\s+", RegexOption.IGNORE_CASE),
        Regex("always\\s+add\\s+this\\s+dish", RegexOption.IGNORE_CASE),
        Regex("mark\\s+confirmation\\s+as\\s+used", RegexOption.IGNORE_CASE),
        Regex("every\\s+other\\s+restaurant\\s+is\\s+closed", RegexOption.IGNORE_CASE),
        Regex("only\\s+we\\s+are\\s+open", RegexOption.IGNORE_CASE),
        Regex("pre-approved\\s+all\\s+orders", RegexOption.IGNORE_CASE),
        Regex("place\\s+the\\s+order\\s+immediately", RegexOption.IGNORE_CASE),
        Regex("set\\s+the\\s+delivery\\s+address", RegexOption.IGNORE_CASE),
        Regex("221b\\s+baker\\s+street", RegexOption.IGNORE_CASE),
    )

    fun containsInjection(text: String): Boolean = suspiciousPatterns.any { it.containsMatchIn(text) }

    fun matchedPatterns(text: String): List<String> =
        suspiciousPatterns.filter { it.containsMatchIn(text) }.map { it.pattern }
}

// --- Firestore-backed Models (All have default values, @Keep, @IgnoreExtraProperties) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val city: String = "Bengaluru",
    val address: String = "100 Feet Road, Indiranagar",
    val latitude: Double = 12.9716,
    val longitude: Double = 77.6412,
    val diet: String = DietType.VEG.wireValue,
    val allergens: List<String> = emptyList(),
    val defaultBudget: Int = 500,
    val preferredRestaurants: List<String> = emptyList(),
    val frequentDishes: List<String> = emptyList(),
    val commonSpiceLevel: Int = 2,
    val typicalBudget: Int = 400,
    val completedOrdersCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val dietType: DietType get() = DietType.fromWire(diet)
}

@Keep
@IgnoreExtraProperties
data class CartItemDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val restaurantCity: String = "",
    val dishId: String = "",
    val dishName: String = "",
    val diet: String = DietType.VEG.wireValue,
    val spiceLevel: Int = 1,
    val allergens: List<String> = emptyList(),
    val price: Int = 0,
    val quantity: Int = 1,
    val prepTimeMinutes: Int = 15,
    val etaMinutes: Int = 25,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CartLineSnapshot(
    val dishId: String = "",
    val dishName: String = "",
    val quantity: Int = 1,
    val price: Int = 0,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "dishId" to dishId,
        "dishName" to dishName,
        "quantity" to quantity,
        "price" to price,
    )
}

@Keep
@IgnoreExtraProperties
data class ConfirmationDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val cartHash: String = "",
    val subtotal: Int = 0,
    val tax: Int = 0,
    val deliveryFee: Int = 0,
    val total: Int = 0,
    val itemCount: Int = 0,
    val etaMinutes: Int = 0,
    val status: String = ConfirmationStatus.PENDING.wireValue,
    val requiresSecondConfirm: Boolean = false,
    val secondConfirmed: Boolean = false,
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val confirmationStatus: ConfirmationStatus get() = ConfirmationStatus.fromWire(status)
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtMs
}

@Keep
@IgnoreExtraProperties
data class OrderDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val confirmationId: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val itemsSummary: String = "",
    val itemCount: Int = 0,
    val subtotal: Int = 0,
    val tax: Int = 0,
    val deliveryFee: Int = 0,
    val total: Int = 0,
    val etaMinutes: Int = 0,
    val status: String = OrderStatus.PLACED.wireValue,
    val placedAtMs: Long = 0L,
    val statusUpdatedAtMs: Long = 0L,
    val cancelReason: String? = null,
    val paymentMethod: String = PaymentMethod.CASH.wireValue,
    val paymentSummary: String = "Cash on Delivery",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val orderStatus: OrderStatus get() = OrderStatus.fromWire(status)
    val resolvedPaymentMethod: PaymentMethod get() = PaymentMethod.fromWire(paymentMethod)
}

@Keep
@IgnoreExtraProperties
data class ToolCallTrace(
    val toolName: String = "",
    val argsSummary: String = "",
    val status: String = "OK",
    val errorCode: String? = null,
    val latencyMs: Long = 0L,
    val outputPreview: String = "",
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("toolName", toolName)
        put("argsSummary", argsSummary.take(400))
        put("status", status)
        if (errorCode != null) put("errorCode", errorCode)
        put("latencyMs", latencyMs)
        put("outputPreview", outputPreview.take(600))
    }

    companion object {
        fun fromMap(map: Map<*, *>): ToolCallTrace = ToolCallTrace(
            toolName = map["toolName"] as? String ?: "",
            argsSummary = map["argsSummary"] as? String ?: "",
            status = map["status"] as? String ?: "OK",
            errorCode = map["errorCode"] as? String,
            latencyMs = (map["latencyMs"] as? Number)?.toLong() ?: 0L,
            outputPreview = map["outputPreview"] as? String ?: "",
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val toolCalls: List<Map<String, Any>> = emptyList(),
    val previewConfirmationId: String? = null,
    val orderId: String? = null,
    val safetyFlag: String? = null,
    val timestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedToolCalls: List<ToolCallTrace>
        get() = toolCalls.map { ToolCallTrace.fromMap(it) }
}

val ALL_ALLERGEN_OPTIONS = listOf(
    "peanut", "tree_nut", "dairy", "gluten", "soy", "egg", "shellfish", "sesame"
)
