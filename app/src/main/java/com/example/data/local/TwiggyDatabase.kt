package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [
        RestaurantEntity::class,
        DishEntity::class,
        EvalIntentEntity::class,
        EvalRunEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class TwiggyDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao

    companion object {
        private const val TAG = "TwiggyDatabase"

        @Volatile
        private var instance: TwiggyDatabase? = null
        private val seedMutex = Mutex()

        fun getInstance(context: Context): TwiggyDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TwiggyDatabase::class.java,
                    "twiggy_genie_catalog.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }

        suspend fun ensureSeeded(context: Context, db: TwiggyDatabase) {
            seedMutex.withLock {
                val dao = db.catalogDao()
                val restCount = dao.restaurantCount()
                val dishCount = dao.dishCount()
                if (restCount < 120 || dishCount < 3000) {
                    try {
                        val summary = DatasetImporter.importBundledAssets(
                            context.applicationContext,
                            dao,
                            replaceExisting = restCount in 1..119 || dishCount in 1..2999,
                        )
                        Log.i(TAG, "Catalog seeded: ${summary.restaurantsImported} restaurants, ${summary.dishesImported} dishes, ${summary.intentsImported} intents")
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to load bundled official JSON assets", e)
                        if (dao.restaurantCount() == 0) {
                            dao.insertRestaurants(SeedDataset.restaurants)
                            dao.insertDishes(SeedDataset.dishes)
                        }
                    }
                }
                if (dao.intentCount() < 40) {
                    try {
                        DatasetImporter.importBundledIntents(context.applicationContext, dao, replaceExisting = true)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to load bundled official intents JSON", e)
                        if (dao.intentCount() == 0) {
                            dao.insertEvalIntents(SeedDataset.evalIntents)
                        }
                    }
                }
            }
        }
    }
}
