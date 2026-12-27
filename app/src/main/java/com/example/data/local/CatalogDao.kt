package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {
    @Query("SELECT * FROM restaurants ORDER BY rating DESC")
    fun observeAllRestaurants(): Flow<List<RestaurantEntity>>

    @Query("SELECT * FROM restaurants WHERE LOWER(city) = LOWER(:city) ORDER BY rating DESC")
    fun observeRestaurantsByCity(city: String): Flow<List<RestaurantEntity>>

    @Query("SELECT * FROM restaurants")
    suspend fun getAllRestaurants(): List<RestaurantEntity>

    @Query("SELECT * FROM restaurants WHERE id = :id LIMIT 1")
    suspend fun getRestaurantById(id: String): RestaurantEntity?

    @Query("SELECT * FROM restaurants WHERE LOWER(name) LIKE '%' || LOWER(:query) || '%' OR LOWER(cuisine) LIKE '%' || LOWER(:query) || '%'")
    suspend fun searchRestaurantsByText(query: String): List<RestaurantEntity>

    @Query("SELECT * FROM dishes WHERE restaurantId = :restaurantId ORDER BY category ASC, rating DESC")
    fun observeDishesForRestaurant(restaurantId: String): Flow<List<DishEntity>>

    @Query("SELECT * FROM dishes WHERE restaurantId = :restaurantId ORDER BY category ASC, rating DESC")
    suspend fun getDishesForRestaurant(restaurantId: String): List<DishEntity>

    @Query("SELECT * FROM dishes")
    suspend fun getAllDishes(): List<DishEntity>

    @Query("SELECT * FROM dishes WHERE id = :dishId LIMIT 1")
    suspend fun getDishById(dishId: String): DishEntity?

    @Query("SELECT COUNT(*) FROM restaurants")
    suspend fun restaurantCount(): Int

    @Query("SELECT COUNT(*) FROM dishes")
    suspend fun dishCount(): Int

    @Query("SELECT COUNT(*) FROM eval_intents")
    suspend fun intentCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRestaurants(items: List<RestaurantEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDishes(items: List<DishEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvalIntents(items: List<EvalIntentEntity>)

    @Query("DELETE FROM dishes")
    suspend fun clearDishes()

    @Query("DELETE FROM restaurants")
    suspend fun clearRestaurants()

    @Query("DELETE FROM eval_intents")
    suspend fun clearEvalIntents()

    @Query("SELECT * FROM eval_intents ORDER BY id ASC")
    suspend fun getAllEvalIntents(): List<EvalIntentEntity>

    @Query("SELECT * FROM eval_intents ORDER BY id ASC")
    fun observeEvalIntents(): Flow<List<EvalIntentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvalRun(run: EvalRunEntity)

    @Query("SELECT * FROM eval_runs ORDER BY timestampMs DESC")
    fun observeEvalRuns(): Flow<List<EvalRunEntity>>
}
