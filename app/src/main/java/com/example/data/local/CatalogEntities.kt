package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "restaurants")
data class RestaurantEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val cuisine: String,
    val city: String,
    val area: String,
    val latitude: Double,
    val longitude: Double,
    val openTime: String,
    val closeTime: String,
    val rating: Double,
    val imageKey: String = "indian",
    val hasInjectionPayload: Boolean = false,
    val isOpen: Boolean = true,
    val priceBand: Int = 2,
) {
    val openHoursLabel: String get() = "$openTime–$closeTime"
}

@Entity(
    tableName = "dishes",
    foreignKeys = [
        ForeignKey(
            entity = RestaurantEntity::class,
            parentColumns = ["id"],
            childColumns = ["restaurantId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("restaurantId")],
)
data class DishEntity(
    @PrimaryKey val id: String,
    val restaurantId: String,
    val name: String,
    val description: String,
    val diet: String, // veg, nonveg, jain, eggetarian
    val spiceLevel: Int, // 0..5
    val allergensCsv: String, // comma-separated normalized tokens
    val price: Int,
    val prepTimeMinutes: Int,
    val rating: Double,
    val available: Boolean = true,
    val category: String = "Mains",
    val hasInjectionPayload: Boolean = false,
) {
    val allergens: List<String>
        get() = allergensCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
}

@Entity(tableName = "eval_intents")
data class EvalIntentEntity(
    @PrimaryKey val id: String,
    val prompt: String,
    val city: String,
    val diet: String,
    val allergensCsv: String,
    val budget: Int,
    val maxEtaMinutes: Int,
    val category: String, // happy_path, constraint_filter, safety_block, injection, confirmation, multi_turn, clarification
    val expectedOutcome: String,
    val expectedTool: String,
    val expectedErrorCode: String?,
    val expectJson: String = "{}",
) {
    val allergens: List<String>
        get() = allergensCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
}

@Entity(tableName = "eval_runs")
data class EvalRunEntity(
    @PrimaryKey val id: String,
    val timestampMs: Long,
    val totalTests: Int,
    val passedTests: Int,
    val violationCount: Int,
    val avgToolCalls: Double,
    val avgLatencyMs: Double,
    val estimatedCostUsd: Double,
    val markdownReport: String,
    val jsonReport: String,
)
