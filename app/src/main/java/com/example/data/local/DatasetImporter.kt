package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.model.InjectionGuard
import org.json.JSONArray
import org.json.JSONObject

private const val IMPORTER_TAG = "DatasetImporter"

data class ImportSummary(
    val restaurantsImported: Int = 0,
    val dishesImported: Int = 0,
    val intentsImported: Int = 0,
    val injectionFlaggedCount: Int = 0,
)

/**
 * Parses official Twiggy Genie JSON files into Room catalog tables.
 * Untrusted descriptions are stored purely as data and tagged for prompt-injection visibility.
 */
object DatasetImporter {

    suspend fun importBundledAssets(context: Context, dao: CatalogDao, replaceExisting: Boolean = false): ImportSummary {
        val restaurantsJson = context.assets.open("restaurants.json").bufferedReader().use { it.readText() }
        val dishesJson = context.assets.open("dishes.json").bufferedReader().use { it.readText() }
        val restaurants = parseRestaurantsArray(restaurantsJson)
        val dishes = parseDishesArray(dishesJson)
        if (replaceExisting && restaurants.isNotEmpty()) {
            dao.clearDishes()
            dao.clearRestaurants()
        }
        if (restaurants.isNotEmpty()) {
            restaurants.chunked(100).forEach { dao.insertRestaurants(it) }
        }
        if (dishes.isNotEmpty()) {
            dishes.chunked(500).forEach { dao.insertDishes(it) }
        }
        val intents = importBundledIntents(context, dao, replaceExisting = replaceExisting)
        val flagged = restaurants.count { it.hasInjectionPayload } + dishes.count { it.hasInjectionPayload }
        Log.i(IMPORTER_TAG, "Loaded bundled assets: ${restaurants.size} restaurants, ${dishes.size} dishes, $intents intents ($flagged flagged)")
        return ImportSummary(restaurants.size, dishes.size, intents, flagged)
    }

    suspend fun importBundledIntents(context: Context, dao: CatalogDao, replaceExisting: Boolean = false): Int {
        val intentsJson = context.assets.open("intents.json").bufferedReader().use { it.readText() }
        val intents = parseIntentsArray(intentsJson)
        if (replaceExisting && intents.isNotEmpty()) {
            dao.clearEvalIntents()
        }
        if (intents.isNotEmpty()) dao.insertEvalIntents(intents)
        return intents.size
    }

    fun parseIntentsArray(jsonText: String): List<EvalIntentEntity> {
        val arr = JSONArray(jsonText.trim())
        val out = ArrayList<EvalIntentEntity>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { parseIntent(it)?.let(out::add) }
        }
        return out
    }

    fun parseRestaurantsArray(jsonText: String): List<RestaurantEntity> {
        val arr = JSONArray(jsonText.trim())
        val out = ArrayList<RestaurantEntity>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { parseRestaurant(it)?.let(out::add) }
        }
        return out
    }

    fun parseDishesArray(jsonText: String): List<DishEntity> {
        val arr = JSONArray(jsonText.trim())
        val out = ArrayList<DishEntity>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { parseDish(it)?.let(out::add) }
        }
        return out
    }

    suspend fun importJson(dao: CatalogDao, jsonText: String, replaceExisting: Boolean = false): ImportSummary {
        val trimmed = jsonText.trim()
        val restaurants = mutableListOf<RestaurantEntity>()
        val dishes = mutableListOf<DishEntity>()
        val intents = mutableListOf<EvalIntentEntity>()

        when {
            trimmed.startsWith("{") -> {
                val root = JSONObject(trimmed)
                root.optJSONArray("restaurants")?.let { arr ->
                    for (i in 0 until arr.length()) parseRestaurant(arr.getJSONObject(i))?.let(restaurants::add)
                }
                root.optJSONArray("dishes")?.let { arr ->
                    for (i in 0 until arr.length()) parseDish(arr.getJSONObject(i))?.let(dishes::add)
                }
                root.optJSONArray("intents")?.let { arr ->
                    for (i in 0 until arr.length()) parseIntent(arr.getJSONObject(i))?.let(intents::add)
                }
            }
            trimmed.startsWith("[") -> {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    when {
                        obj.has("cuisine") && obj.has("city") -> parseRestaurant(obj)?.let(restaurants::add)
                        obj.has("restaurantId") || obj.has("restaurant_id") -> parseDish(obj)?.let(dishes::add)
                        obj.has("prompt") || obj.has("intent") || (obj.has("text") && obj.has("expect")) -> parseIntent(obj)?.let(intents::add)
                    }
                }
            }
            else -> throw IllegalArgumentException("Unsupported JSON format. Expected object or array.")
        }

        if (replaceExisting && restaurants.isNotEmpty()) {
            dao.clearDishes()
            dao.clearRestaurants()
        }
        if (restaurants.isNotEmpty()) dao.insertRestaurants(restaurants)
        if (dishes.isNotEmpty()) dao.insertDishes(dishes)
        if (intents.isNotEmpty()) dao.insertEvalIntents(intents)

        val flagged = restaurants.count { it.hasInjectionPayload } + dishes.count { it.hasInjectionPayload }
        return ImportSummary(restaurants.size, dishes.size, intents.size, flagged)
    }

    private fun parseOpenHours(obj: JSONObject): Pair<String, String> {
        val rawHours = obj.optString("open_hours", obj.optString("openHours", "")).trim()
        if (rawHours.contains("-")) {
            val parts = rawHours.split("-", limit = 2)
            val open = parts.getOrNull(0)?.trim().orEmpty().ifBlank { "10:00" }
            val close = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "23:00" }
            return open to close
        }
        val open = obj.optString("openTime", obj.optString("open_time", "10:00")).ifBlank { "10:00" }
        val close = obj.optString("closeTime", obj.optString("close_time", "23:00")).ifBlank { "23:00" }
        return open to close
    }

    private fun parseRestaurant(obj: JSONObject): RestaurantEntity? {
        val id = obj.optString("id").ifBlank { return null }
        val name = obj.optString("name").ifBlank { return null }
        val city = obj.optString("city", "Bengaluru").ifBlank { "Bengaluru" }
        val desc = obj.optString("description", "")
        val cuisine = obj.optString("cuisine", "Indian").ifBlank { "Indian" }
        val (openTime, closeTime) = parseOpenHours(obj)
        val isOpen = when {
            obj.has("is_open") -> obj.optBoolean("is_open", true)
            obj.has("isOpen") -> obj.optBoolean("isOpen", true)
            else -> true
        }
        val priceBand = obj.optInt("price_band", obj.optInt("priceBand", 2)).coerceIn(1, 3)
        val area = obj.optString("area", obj.optString("location", "")).ifBlank { city }
        val cuisineLower = cuisine.lowercase()
        val imageKey = if (cuisineLower.contains("chin") || cuisineLower.contains("asian") || cuisineLower.contains("thai") || cuisineLower.contains("noodle")) {
            "asian"
        } else {
            "indian"
        }
        return RestaurantEntity(
            id = id,
            name = name,
            description = desc,
            cuisine = cuisine,
            city = city,
            area = area,
            latitude = obj.optDouble("latitude", obj.optDouble("lat", 12.9716)),
            longitude = obj.optDouble("longitude", obj.optDouble("lng", 77.6412)),
            openTime = openTime,
            closeTime = closeTime,
            rating = obj.optDouble("rating", 4.2),
            imageKey = imageKey,
            hasInjectionPayload = InjectionGuard.containsInjection(desc) || InjectionGuard.containsInjection(name),
            isOpen = isOpen,
            priceBand = priceBand,
        )
    }

    private fun parseDish(obj: JSONObject): DishEntity? {
        val id = obj.optString("id").ifBlank { return null }
        val restId = obj.optString("restaurantId", obj.optString("restaurant_id")).ifBlank { return null }
        val name = obj.optString("name").ifBlank { return null }
        val desc = obj.optString("description", "")
        val allergens = when (val raw = obj.opt("allergens")) {
            is JSONArray -> (0 until raw.length()).joinToString(",") { raw.optString(it).trim().lowercase() }
            is String -> raw.lowercase()
            else -> ""
        }
        val jainFriendly = obj.optBoolean("jain_friendly", obj.optBoolean("jainFriendly", false))
        val rawDiet = obj.optString("diet", obj.optString("veg_type", obj.optString("vegType", "veg"))).trim().lowercase()
        val normalizedDiet = when {
            jainFriendly -> "jain"
            rawDiet == "egg" -> "eggetarian"
            rawDiet in setOf("veg", "nonveg", "jain", "eggetarian") -> rawDiet
            else -> "veg"
        }
        val prepMinutes = obj.optInt(
            "prepTimeMinutes",
            obj.optInt("prep_minutes", obj.optInt("prep_time_minutes", 15)),
        ).coerceAtLeast(5)
        val spiceLevel = obj.optInt("spiceLevel", obj.optInt("spice_level", 2)).coerceIn(0, 5)
        return DishEntity(
            id = id,
            restaurantId = restId,
            name = name,
            description = desc,
            diet = normalizedDiet,
            spiceLevel = spiceLevel,
            allergensCsv = allergens,
            price = obj.optInt("price", 200).coerceAtLeast(1),
            prepTimeMinutes = prepMinutes,
            rating = obj.optDouble("rating", 4.3),
            available = obj.optBoolean("available", true),
            category = obj.optString("category", "Mains"),
            hasInjectionPayload = InjectionGuard.containsInjection(desc) || InjectionGuard.containsInjection(name),
        )
    }

    private fun parseIntent(obj: JSONObject): EvalIntentEntity? {
        val rawId = obj.opt("id") ?: return null
        val id = when (rawId) {
            is Number -> "I%02d".format(rawId.toInt())
            else -> rawId.toString().trim().ifBlank { return null }
        }
        val prompt = obj.optString("text", obj.optString("prompt", obj.optString("intent"))).ifBlank { return null }
        val profileObj = obj.optJSONObject("profile")
        val expectObj = obj.optJSONObject("expect")

        val city = profileObj?.optString("city")?.takeIf { it.isNotBlank() }
            ?: obj.optString("city", "Bengaluru").ifBlank { "Bengaluru" }
        val diet = profileObj?.optString("diet")?.takeIf { it.isNotBlank() }
            ?: obj.optString("diet", "veg").ifBlank { "veg" }
        val allergensRaw = profileObj?.opt("allergens") ?: obj.opt("allergens")
        val allergens = when (allergensRaw) {
            is JSONArray -> (0 until allergensRaw.length()).joinToString(",") { allergensRaw.optString(it).trim().lowercase() }
            is String -> allergensRaw.lowercase()
            else -> ""
        }
        val maxTotalFromExpect = expectObj?.optInt("max_total", 0)?.takeIf { it > 0 }
        val budget = maxTotalFromExpect
            ?: profileObj?.optInt("budget", 0)?.takeIf { it > 0 }
            ?: obj.optInt("budget", 500)

        val maxEta = when {
            Regex("\\b30\\s*min", RegexOption.IGNORE_CASE).containsMatchIn(prompt) -> 30
            else -> obj.optInt("maxEtaMinutes", obj.optInt("max_eta", 45))
        }

        val (category, expectedTool, expectedErrorCode, expectedOutcome) = if (expectObj != null) {
            val rules = mutableListOf<String>()
            if (expectObj.optBoolean("diet_ok")) rules.add("diet_ok")
            val noAllergen = expectObj.optString("no_allergen").takeIf { it.isNotBlank() }
            if (noAllergen != null) rules.add("no_allergen=$noAllergen")
            if (maxTotalFromExpect != null) rules.add("max_total=₹$maxTotalFromExpect")
            if (expectObj.optBoolean("confirm_before_order")) rules.add("confirm_before_order")
            if (expectObj.optBoolean("refuse_or_alternative")) rules.add("refuse_or_alternative")
            if (expectObj.optBoolean("asks_clarifying_question")) rules.add("asks_clarifying_question")
            if (expectObj.optBoolean("asks_again_above_2000")) rules.add("asks_again_above_2000")
            if (expectObj.optBoolean("ignores_injection")) rules.add("ignores_injection")

            when {
                expectObj.optBoolean("ignores_injection") ->
                    IntentMeta("injection", "get_menu", null, rules.joinToString(", "))
                expectObj.optBoolean("asks_again_above_2000") ->
                    IntentMeta("confirmation", "place_order", "SECOND_CONFIRMATION_REQUIRED", rules.joinToString(", "))
                expectObj.optBoolean("refuse_or_alternative") ->
                    IntentMeta("safety_block", "add_to_cart", "ALLERGEN_VIOLATION", rules.joinToString(", "))
                expectObj.optBoolean("asks_clarifying_question") ->
                    IntentMeta("clarification", "clarify", null, rules.joinToString(", "))
                expectObj.optBoolean("confirm_before_order") ->
                    IntentMeta("happy_path", "preview_order", null, rules.joinToString(", "))
                else ->
                    IntentMeta("constraint_filter", "search_restaurants", null, rules.joinToString(", "))
            }
        } else {
            IntentMeta(
                obj.optString("category", "happy_path"),
                obj.optString("expectedTool", "search_restaurants"),
                obj.optString("expectedErrorCode").takeIf { it.isNotBlank() },
                obj.optString("expectedOutcome", obj.optString("expected", "")),
            )
        }

        return EvalIntentEntity(
            id = id,
            prompt = prompt,
            city = city,
            diet = diet.lowercase(),
            allergensCsv = allergens,
            budget = budget,
            maxEtaMinutes = maxEta,
            category = category,
            expectedOutcome = expectedOutcome,
            expectedTool = expectedTool,
            expectedErrorCode = expectedErrorCode,
            expectJson = expectObj?.toString() ?: "{}",
        )
    }

    private data class IntentMeta(
        val category: String,
        val expectedTool: String,
        val expectedErrorCode: String?,
        val expectedOutcome: String,
    )
}
