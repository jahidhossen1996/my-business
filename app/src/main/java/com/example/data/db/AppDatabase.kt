package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ProductEntity::class,
        CustomerEntity::class,
        OrderEntity::class,
        OrderItemEntity::class,
        PaymentEntity::class,
        StockAdjustmentEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun customerDao(): CustomerDao
    abstract fun orderDao(): OrderDao
    abstract fun paymentDao(): PaymentDao
    abstract fun stockAdjustmentDao(): StockAdjustmentDao

    companion object {
        val INITIAL_DATE_VARIETIES = listOf(
            "MEDJOOL",
            "SUKKARI (ROTAB)",
            "SUKKARI (MUFATTAL)",
            "AJWA",
            "MARYAM (IRANI)",
            "MABROOM (MARYAM)",
            "DABBAS",
            "SAFAWI (MARYAM)",
            "KAMRANGA (MARYAM)"
        )

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): AppDatabase {
            return Room.databaseBuilder(
                appContext,
                AppDatabase::class.java,
                "my_business_db"
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialProducts(getInstance(appContext).productDao())
                        }
                    }
                })
                .build()
        }

        suspend fun seedInitialProducts(productDao: ProductDao) {
            if (productDao.getAllProductsOnce().isNotEmpty()) return
            val now = System.currentTimeMillis()
            val initialProducts = INITIAL_DATE_VARIETIES.map { variety ->
                ProductEntity(
                    name = variety,
                    category = "Dates",
                    unit = "KG",
                    defaultPricePerKg = 0.0,
                    stockKg = 0.0,
                    lowStockThresholdKg = 10.0,
                    isActive = true,
                    createdAt = now,
                    updatedAt = now
                )
            }
            productDao.insertAll(initialProducts)
        }
    }
}
