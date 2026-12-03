package com.example.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "products",
    indices = [Index(value = ["name"], unique = true), Index(value = ["category"])]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String = "Dates",
    val unit: String = "KG",
    val defaultPricePerKg: Double = 0.0,
    val stockKg: Double = 0.0,
    val lowStockThresholdKg: Double = 10.0,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "customers",
    indices = [Index(value = ["mobile"], unique = true), Index(value = ["name"])]
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mobile: String,
    val address: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "orders",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["customerId"]), Index(value = ["orderDateMillis"]), Index(value = ["orderCode"], unique = true)]
)
data class OrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderCode: String,
    val customerId: Long,
    val customerNameSnapshot: String,
    val customerMobileSnapshot: String,
    val orderDateMillis: Long,
    val totalAmount: Double,
    val totalQuantityKg: Double,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "order_items",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["orderId"]), Index(value = ["productId"])]
)
data class OrderItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: Long,
    val productId: Long,
    val productNameSnapshot: String,
    val quantityKg: Double,
    val pricePerKg: Double,
    val lineTotal: Double
)

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["customerId"]), Index(value = ["paymentDateMillis"]), Index(value = ["method"])]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val customerNameSnapshot: String,
    val customerMobileSnapshot: String,
    val orderId: Long? = null,
    val amount: Double,
    val paymentDateMillis: Long,
    val method: String, // CASH, BKASH, NAGAD, ROCKET, BANK, OTHER
    val transactionId: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "stock_adjustments",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["productId"]), Index(value = ["timestampMillis"])]
)
data class StockAdjustmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val productNameSnapshot: String,
    val deltaKg: Double,
    val resultingStockKg: Double,
    val reason: String, // INITIAL, RESTOCK, SALE, ORDER_EDIT, ORDER_DELETE, MANUAL_ADJUSTMENT
    val referenceOrderId: Long? = null,
    val notes: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

data class OrderWithItems(
    @Embedded val order: OrderEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "orderId"
    )
    val items: List<OrderItemEntity>
)

data class CustomerSummary(
    val customer: CustomerEntity,
    val orderCount: Int,
    val totalQuantityKg: Double,
    val totalBilled: Double,
    val totalPaid: Double
) {
    val outstandingDue: Double
        get() = (totalBilled - totalPaid).coerceAtLeast(0.0)
}

enum class PaymentMethod(val code: String) {
    CASH("CASH"),
    BKASH("BKASH"),
    NAGAD("NAGAD"),
    ROCKET("ROCKET"),
    BANK("BANK"),
    OTHER("OTHER");

    companion object {
        fun fromCode(code: String): PaymentMethod =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: OTHER
    }
}
