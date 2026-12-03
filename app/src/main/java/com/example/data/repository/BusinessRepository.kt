package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.db.AppDatabase
import com.example.data.db.CustomerEntity
import com.example.data.db.CustomerSummary
import com.example.data.db.OrderEntity
import com.example.data.db.OrderItemEntity
import com.example.data.db.OrderWithItems
import com.example.data.db.PaymentEntity
import com.example.data.db.PaymentMethod
import com.example.data.db.ProductEntity
import com.example.data.db.StockAdjustmentEntity
import com.example.data.preferences.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class OrderLineDraft(
    val productId: Long,
    val quantityKg: Double,
    val pricePerKg: Double
)

sealed class OperationResult<out T> {
    data class Success<T>(val data: T) : OperationResult<T>()
    data class Error(val errorCode: BusinessError, val detail: String = "") : OperationResult<Nothing>()
}

enum class BusinessError {
    INVALID_CUSTOMER_NAME,
    INVALID_MOBILE,
    EMPTY_ORDER_ITEMS,
    INVALID_QUANTITY,
    INVALID_PRICE,
    PRODUCT_NOT_FOUND,
    DUPLICATE_PRODUCT_NAME,
    PRODUCT_IN_USE,
    ORDER_NOT_FOUND,
    INVALID_PAYMENT_AMOUNT,
    CUSTOMER_NO_ORDERS,
    PAYMENT_EXCEEDS_DUE,
    PAYMENT_NOT_FOUND,
    NEGATIVE_STOCK_NOT_ALLOWED,
    INVALID_BACKUP_FORMAT,
    UNKNOWN_ERROR
}

data class BackupRestoreSummary(
    val productsCount: Int,
    val customersCount: Int,
    val ordersCount: Int,
    val paymentsCount: Int
)

class BusinessRepository(private val database: AppDatabase) {

    private val productDao = database.productDao()
    private val customerDao = database.customerDao()
    private val orderDao = database.orderDao()
    private val paymentDao = database.paymentDao()
    private val stockAdjustmentDao = database.stockAdjustmentDao()

    val activeProductsFlow: Flow<List<ProductEntity>> = productDao.observeActiveProducts()
    val allProductsFlow: Flow<List<ProductEntity>> = productDao.observeAllProducts()
    val customersFlow: Flow<List<CustomerEntity>> = customerDao.observeAllCustomers()
    val ordersWithItemsFlow: Flow<List<OrderWithItems>> = orderDao.observeAllOrdersWithItems()
    val paymentsFlow: Flow<List<PaymentEntity>> = paymentDao.observeAllPayments()
    val stockAdjustmentsFlow: Flow<List<StockAdjustmentEntity>> = stockAdjustmentDao.observeAllAdjustments()

    val customerSummariesFlow: Flow<List<CustomerSummary>> = combine(
        customersFlow,
        ordersWithItemsFlow,
        paymentsFlow
    ) { customers, orders, payments ->
        val ordersByCustomer = orders.groupBy { it.order.customerId }
        val paymentsByCustomer = payments.groupBy { it.customerId }
        customers.map { customer ->
            val custOrders = ordersByCustomer[customer.id].orEmpty()
            val custPayments = paymentsByCustomer[customer.id].orEmpty()
            CustomerSummary(
                customer = customer,
                orderCount = custOrders.size,
                totalQuantityKg = custOrders.sumOf { it.order.totalQuantityKg },
                totalBilled = custOrders.sumOf { it.order.totalAmount },
                totalPaid = custPayments.sumOf { it.amount }
            )
        }.sortedByDescending { it.outstandingDue }
    }

    fun normalizeMobile(raw: String): String {
        val cleaned = raw.trim().replace(" ", "").replace("-", "")
        return cleaned
    }

    private fun roundCurrency(value: Double): Double =
        (value * 100.0).roundToLong() / 100.0

    private fun roundKg(value: Double): Double =
        (value * 1000.0).roundToLong() / 1000.0

    suspend fun saveOrder(
        editingOrderId: Long?,
        customerName: String,
        customerMobile: String,
        orderDateMillis: Long,
        notes: String,
        lines: List<OrderLineDraft>
    ): OperationResult<Long> {
        val trimmedName = customerName.trim()
        val normalizedMobile = normalizeMobile(customerMobile)
        if (trimmedName.isEmpty()) {
            return OperationResult.Error(BusinessError.INVALID_CUSTOMER_NAME)
        }
        if (normalizedMobile.length < 6) {
            return OperationResult.Error(BusinessError.INVALID_MOBILE)
        }
        if (lines.isEmpty()) {
            return OperationResult.Error(BusinessError.EMPTY_ORDER_ITEMS)
        }
        for (line in lines) {
            if (!line.quantityKg.isFinite() || line.quantityKg <= 0.0) {
                return OperationResult.Error(BusinessError.INVALID_QUANTITY)
            }
            if (!line.pricePerKg.isFinite() || line.pricePerKg < 0.0) {
                return OperationResult.Error(BusinessError.INVALID_PRICE)
            }
        }

        return try {
            val savedId = database.withTransaction {
                val now = System.currentTimeMillis()
                // Find or create customer by normalized mobile
                val existingCustomer = customerDao.getCustomerByMobile(normalizedMobile)
                val customerId = if (existingCustomer != null) {
                    if (existingCustomer.name != trimmedName) {
                        customerDao.updateCustomer(
                            existingCustomer.copy(name = trimmedName, updatedAt = now)
                        )
                    }
                    existingCustomer.id
                } else {
                    customerDao.insertCustomer(
                        CustomerEntity(
                            name = trimmedName,
                            mobile = normalizedMobile,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }

                // If editing an existing order, restore previous stock first
                val existingOrderWithItems = if (editingOrderId != null) {
                    orderDao.getOrderWithItemsById(editingOrderId)
                        ?: throw IllegalStateException("ORDER_NOT_FOUND")
                } else null

                if (existingOrderWithItems != null) {
                    for (oldItem in existingOrderWithItems.items) {
                        val prod = productDao.getProductById(oldItem.productId)
                        if (prod != null) {
                            val restored = roundKg(prod.stockKg + oldItem.quantityKg)
                            productDao.updateProduct(prod.copy(stockKg = restored, updatedAt = now))
                            stockAdjustmentDao.insertAdjustment(
                                StockAdjustmentEntity(
                                    productId = prod.id,
                                    productNameSnapshot = prod.name,
                                    deltaKg = oldItem.quantityKg,
                                    resultingStockKg = restored,
                                    reason = "ORDER_EDIT",
                                    referenceOrderId = existingOrderWithItems.order.id,
                                    notes = "Restored before edit ${existingOrderWithItems.order.orderCode}",
                                    timestampMillis = now
                                )
                            )
                        }
                    }
                    orderDao.deleteOrderItemsByOrderId(existingOrderWithItems.order.id)
                }

                // Validate products and build line items
                val resolvedItems = mutableListOf<OrderItemEntity>()
                var totalQty = 0.0
                var totalAmt = 0.0
                for (line in lines) {
                    val product = productDao.getProductById(line.productId)
                        ?: throw IllegalStateException("PRODUCT_NOT_FOUND")
                    val qty = roundKg(line.quantityKg)
                    val price = roundCurrency(line.pricePerKg)
                    val lineTotal = roundCurrency(qty * price)
                    totalQty = roundKg(totalQty + qty)
                    totalAmt = roundCurrency(totalAmt + lineTotal)
                    resolvedItems.add(
                        OrderItemEntity(
                            orderId = 0L,
                            productId = product.id,
                            productNameSnapshot = product.name,
                            quantityKg = qty,
                            pricePerKg = price,
                            lineTotal = lineTotal
                        )
                    )
                }

                val orderId = if (existingOrderWithItems != null) {
                    val updatedOrder = existingOrderWithItems.order.copy(
                        customerId = customerId,
                        customerNameSnapshot = trimmedName,
                        customerMobileSnapshot = normalizedMobile,
                        orderDateMillis = orderDateMillis,
                        totalAmount = totalAmt,
                        totalQuantityKg = totalQty,
                        notes = notes.trim(),
                        updatedAt = now
                    )
                    orderDao.updateOrder(updatedOrder)
                    updatedOrder.id
                } else {
                    val nextNum = (orderDao.getMaxOrderId() ?: 0L) + 1L
                    val dateTag = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(orderDateMillis))
                    val code = "ORD-$dateTag-${nextNum.toString().padStart(4, '0')}"
                    orderDao.insertOrder(
                        OrderEntity(
                            orderCode = code,
                            customerId = customerId,
                            customerNameSnapshot = trimmedName,
                            customerMobileSnapshot = normalizedMobile,
                            orderDateMillis = orderDateMillis,
                            totalAmount = totalAmt,
                            totalQuantityKg = totalQty,
                            notes = notes.trim(),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }

                val finalItems = resolvedItems.map { it.copy(orderId = orderId) }
                orderDao.insertOrderItems(finalItems)

                // Deduct stock for each line item
                val orderCodeRef = existingOrderWithItems?.order?.orderCode ?: "#$orderId"
                for (item in finalItems) {
                    val prod = productDao.getProductById(item.productId)!!
                    val newStock = roundKg(prod.stockKg - item.quantityKg)
                    productDao.updateProduct(prod.copy(stockKg = newStock, updatedAt = now))
                    stockAdjustmentDao.insertAdjustment(
                        StockAdjustmentEntity(
                            productId = prod.id,
                            productNameSnapshot = prod.name,
                            deltaKg = -item.quantityKg,
                            resultingStockKg = newStock,
                            reason = if (existingOrderWithItems != null) "ORDER_EDIT" else "SALE",
                            referenceOrderId = orderId,
                            notes = "Order $orderCodeRef",
                            timestampMillis = now
                        )
                    )
                }

                orderId
            }
            OperationResult.Success(savedId)
        } catch (e: IllegalStateException) {
            when (e.message) {
                "ORDER_NOT_FOUND" -> OperationResult.Error(BusinessError.ORDER_NOT_FOUND)
                "PRODUCT_NOT_FOUND" -> OperationResult.Error(BusinessError.PRODUCT_NOT_FOUND)
                else -> OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
            }
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
        }
    }

    suspend fun deleteOrder(orderId: Long): OperationResult<Unit> {
        return try {
            database.withTransaction {
                val existing = orderDao.getOrderWithItemsById(orderId)
                    ?: throw IllegalStateException("ORDER_NOT_FOUND")
                val now = System.currentTimeMillis()
                for (item in existing.items) {
                    val prod = productDao.getProductById(item.productId)
                    if (prod != null) {
                        val restored = roundKg(prod.stockKg + item.quantityKg)
                        productDao.updateProduct(prod.copy(stockKg = restored, updatedAt = now))
                        stockAdjustmentDao.insertAdjustment(
                            StockAdjustmentEntity(
                                productId = prod.id,
                                productNameSnapshot = prod.name,
                                deltaKg = item.quantityKg,
                                resultingStockKg = restored,
                                reason = "ORDER_DELETE",
                                referenceOrderId = null,
                                notes = "Deleted ${existing.order.orderCode}",
                                timestampMillis = now
                            )
                        )
                    }
                }
                orderDao.deleteOrderById(orderId)
            }
            OperationResult.Success(Unit)
        } catch (e: IllegalStateException) {
            if (e.message == "ORDER_NOT_FOUND") {
                OperationResult.Error(BusinessError.ORDER_NOT_FOUND)
            } else {
                OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
            }
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
        }
    }

    suspend fun saveProduct(
        editingProductId: Long?,
        name: String,
        category: String,
        defaultPricePerKg: Double,
        initialOrCurrentStockKg: Double,
        lowStockThresholdKg: Double
    ): OperationResult<Long> {
        val cleanName = name.trim()
        val cleanCategory = category.trim().ifBlank { "General" }
        if (cleanName.isEmpty()) {
            return OperationResult.Error(BusinessError.INVALID_PRICE, "Product name is required")
        }
        if (!defaultPricePerKg.isFinite() || defaultPricePerKg < 0.0) {
            return OperationResult.Error(BusinessError.INVALID_PRICE)
        }
        if (!initialOrCurrentStockKg.isFinite() || !lowStockThresholdKg.isFinite() || lowStockThresholdKg < 0.0) {
            return OperationResult.Error(BusinessError.INVALID_QUANTITY)
        }

        return try {
            val id = database.withTransaction {
                val now = System.currentTimeMillis()
                val duplicate = productDao.getProductByName(cleanName)
                if (duplicate != null && duplicate.id != editingProductId) {
                    throw IllegalStateException("DUPLICATE_PRODUCT_NAME")
                }

                if (editingProductId == null) {
                    val newId = productDao.insertProduct(
                        ProductEntity(
                            name = cleanName,
                            category = cleanCategory,
                            defaultPricePerKg = roundCurrency(defaultPricePerKg),
                            stockKg = roundKg(initialOrCurrentStockKg),
                            lowStockThresholdKg = roundKg(lowStockThresholdKg),
                            isActive = true,
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    if (initialOrCurrentStockKg != 0.0) {
                        stockAdjustmentDao.insertAdjustment(
                            StockAdjustmentEntity(
                                productId = newId,
                                productNameSnapshot = cleanName,
                                deltaKg = roundKg(initialOrCurrentStockKg),
                                resultingStockKg = roundKg(initialOrCurrentStockKg),
                                reason = "INITIAL",
                                notes = "Initial stock",
                                timestampMillis = now
                            )
                        )
                    }
                    newId
                } else {
                    val existing = productDao.getProductById(editingProductId)
                        ?: throw IllegalStateException("PRODUCT_NOT_FOUND")
                    val roundedStock = roundKg(initialOrCurrentStockKg)
                    val delta = roundKg(roundedStock - existing.stockKg)
                    productDao.updateProduct(
                        existing.copy(
                            name = cleanName,
                            category = cleanCategory,
                            defaultPricePerKg = roundCurrency(defaultPricePerKg),
                            stockKg = roundedStock,
                            lowStockThresholdKg = roundKg(lowStockThresholdKg),
                            isActive = true,
                            updatedAt = now
                        )
                    )
                    if (delta != 0.0) {
                        stockAdjustmentDao.insertAdjustment(
                            StockAdjustmentEntity(
                                productId = existing.id,
                                productNameSnapshot = cleanName,
                                deltaKg = delta,
                                resultingStockKg = roundedStock,
                                reason = "MANUAL_ADJUSTMENT",
                                notes = "Edited product stock",
                                timestampMillis = now
                            )
                        )
                    }
                    existing.id
                }
            }
            OperationResult.Success(id)
        } catch (e: IllegalStateException) {
            when (e.message) {
                "DUPLICATE_PRODUCT_NAME" -> OperationResult.Error(BusinessError.DUPLICATE_PRODUCT_NAME)
                "PRODUCT_NOT_FOUND" -> OperationResult.Error(BusinessError.PRODUCT_NOT_FOUND)
                else -> OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
            }
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
        }
    }

    suspend fun deleteProduct(productId: Long): OperationResult<Unit> {
        return try {
            database.withTransaction {
                val product = productDao.getProductById(productId)
                    ?: throw IllegalStateException("PRODUCT_NOT_FOUND")
                val usedCount = productDao.countOrderItemsForProduct(productId)
                if (usedCount > 0) {
                    // Archive instead of breaking historical order foreign keys
                    productDao.updateProduct(
                        product.copy(isActive = false, updatedAt = System.currentTimeMillis())
                    )
                } else {
                    productDao.deleteProductById(productId)
                }
            }
            OperationResult.Success(Unit)
        } catch (e: IllegalStateException) {
            if (e.message == "PRODUCT_NOT_FOUND") {
                OperationResult.Error(BusinessError.PRODUCT_NOT_FOUND)
            } else {
                OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
            }
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
        }
    }

    suspend fun adjustStock(
        productId: Long,
        deltaKg: Double,
        isRestock: Boolean,
        notes: String
    ): OperationResult<Unit> {
        if (!deltaKg.isFinite() || deltaKg <= 0.0) {
            return OperationResult.Error(BusinessError.INVALID_QUANTITY)
        }
        val signedDelta = if (isRestock) roundKg(deltaKg) else -roundKg(deltaKg)
        return try {
            database.withTransaction {
                val product = productDao.getProductById(productId)
                    ?: throw IllegalStateException("PRODUCT_NOT_FOUND")
                val nextStock = roundKg(product.stockKg + signedDelta)
                if (!isRestock && nextStock < 0.0) {
                    throw IllegalStateException("NEGATIVE_STOCK_NOT_ALLOWED")
                }
                val now = System.currentTimeMillis()
                productDao.updateProduct(product.copy(stockKg = nextStock, updatedAt = now))
                stockAdjustmentDao.insertAdjustment(
                    StockAdjustmentEntity(
                        productId = product.id,
                        productNameSnapshot = product.name,
                        deltaKg = signedDelta,
                        resultingStockKg = nextStock,
                        reason = if (isRestock) "RESTOCK" else "MANUAL_ADJUSTMENT",
                        notes = notes.trim(),
                        timestampMillis = now
                    )
                )
            }
            OperationResult.Success(Unit)
        } catch (e: IllegalStateException) {
            when (e.message) {
                "PRODUCT_NOT_FOUND" -> OperationResult.Error(BusinessError.PRODUCT_NOT_FOUND)
                "NEGATIVE_STOCK_NOT_ALLOWED" -> OperationResult.Error(BusinessError.NEGATIVE_STOCK_NOT_ALLOWED)
                else -> OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
            }
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
        }
    }

    suspend fun savePayment(
        editingPaymentId: Long?,
        customerName: String,
        customerMobile: String,
        amount: Double,
        paymentDateMillis: Long,
        method: PaymentMethod,
        transactionId: String,
        notes: String,
        orderId: Long? = null
    ): OperationResult<Long> {
        val trimmedName = customerName.trim()
        val normalizedMobile = normalizeMobile(customerMobile)
        if (trimmedName.isEmpty()) {
            return OperationResult.Error(BusinessError.INVALID_CUSTOMER_NAME)
        }
        if (normalizedMobile.length < 6) {
            return OperationResult.Error(BusinessError.INVALID_MOBILE)
        }
        if (!amount.isFinite() || amount <= 0.0) {
            return OperationResult.Error(BusinessError.INVALID_PAYMENT_AMOUNT)
        }

        val roundedAmount = roundCurrency(amount)

        return try {
            val savedId = database.withTransaction {
                val now = System.currentTimeMillis()
                val customer = customerDao.getCustomerByMobile(normalizedMobile)
                    ?: throw IllegalStateException("CUSTOMER_NO_ORDERS")

                val orderCount = orderDao.getOrderCountForCustomer(customer.id)
                if (orderCount == 0) {
                    throw IllegalStateException("CUSTOMER_NO_ORDERS")
                }

                val totalBilled = orderDao.getTotalBilledForCustomer(customer.id)
                val alreadyPaid = if (editingPaymentId != null) {
                    paymentDao.getTotalPaidForCustomerExcluding(customer.id, editingPaymentId)
                } else {
                    paymentDao.getTotalPaidForCustomer(customer.id)
                }
                val remainingDue = roundCurrency((totalBilled - alreadyPaid).coerceAtLeast(0.0))

                if (roundedAmount > remainingDue + 0.01) {
                    throw IllegalStateException("PAYMENT_EXCEEDS_DUE:$remainingDue")
                }

                if (editingPaymentId == null) {
                    paymentDao.insertPayment(
                        PaymentEntity(
                            customerId = customer.id,
                            customerNameSnapshot = customer.name,
                            customerMobileSnapshot = customer.mobile,
                            orderId = orderId,
                            amount = roundedAmount,
                            paymentDateMillis = paymentDateMillis,
                            method = method.code,
                            transactionId = transactionId.trim(),
                            notes = notes.trim(),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                } else {
                    val existing = paymentDao.getPaymentById(editingPaymentId)
                        ?: throw IllegalStateException("PAYMENT_NOT_FOUND")
                    paymentDao.updatePayment(
                        existing.copy(
                            customerId = customer.id,
                            customerNameSnapshot = customer.name,
                            customerMobileSnapshot = customer.mobile,
                            orderId = orderId,
                            amount = roundedAmount,
                            paymentDateMillis = paymentDateMillis,
                            method = method.code,
                            transactionId = transactionId.trim(),
                            notes = notes.trim(),
                            updatedAt = now
                        )
                    )
                    existing.id
                }
            }
            OperationResult.Success(savedId)
        } catch (e: IllegalStateException) {
            val msg = e.message.orEmpty()
            when {
                msg == "CUSTOMER_NO_ORDERS" -> OperationResult.Error(BusinessError.CUSTOMER_NO_ORDERS)
                msg == "PAYMENT_NOT_FOUND" -> OperationResult.Error(BusinessError.PAYMENT_NOT_FOUND)
                msg.startsWith("PAYMENT_EXCEEDS_DUE:") -> OperationResult.Error(
                    BusinessError.PAYMENT_EXCEEDS_DUE,
                    msg.removePrefix("PAYMENT_EXCEEDS_DUE:")
                )
                else -> OperationResult.Error(BusinessError.UNKNOWN_ERROR, msg)
            }
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
        }
    }

    suspend fun deletePayment(paymentId: Long): OperationResult<Unit> {
        return try {
            database.withTransaction {
                val existing = paymentDao.getPaymentById(paymentId)
                    ?: throw IllegalStateException("PAYMENT_NOT_FOUND")
                paymentDao.deletePaymentById(existing.id)
            }
            OperationResult.Success(Unit)
        } catch (e: IllegalStateException) {
            if (e.message == "PAYMENT_NOT_FOUND") {
                OperationResult.Error(BusinessError.PAYMENT_NOT_FOUND)
            } else {
                OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
            }
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
        }
    }

    suspend fun updateCustomerDetails(
        customerId: Long,
        name: String,
        mobile: String,
        address: String,
        notes: String
    ): OperationResult<Unit> {
        val cleanName = name.trim()
        val cleanMobile = normalizeMobile(mobile)
        if (cleanName.isEmpty()) return OperationResult.Error(BusinessError.INVALID_CUSTOMER_NAME)
        if (cleanMobile.length < 6) return OperationResult.Error(BusinessError.INVALID_MOBILE)
        return try {
            database.withTransaction {
                val existing = customerDao.getCustomerById(customerId)
                    ?: throw IllegalStateException("CUSTOMER_NO_ORDERS")
                customerDao.updateCustomer(
                    existing.copy(
                        name = cleanName,
                        mobile = cleanMobile,
                        address = address.trim(),
                        notes = notes.trim(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            OperationResult.Success(Unit)
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.UNKNOWN_ERROR, e.message.orEmpty())
        }
    }

    suspend fun clearBusinessRecords(keepProducts: Boolean) {
        database.withTransaction {
            stockAdjustmentDao.deleteAll()
            orderDao.deleteAllOrderItems()
            paymentDao.deleteAll()
            orderDao.deleteAllOrders()
            customerDao.deleteAll()
            if (!keepProducts) {
                productDao.deleteAll()
                AppDatabase.seedInitialProducts(productDao)
            } else {
                val now = System.currentTimeMillis()
                productDao.getAllProductsOnce().forEach { prod ->
                    productDao.updateProduct(prod.copy(stockKg = 0.0, updatedAt = now))
                }
            }
        }
    }

    suspend fun exportToJson(settings: AppSettings): String {
        val products = productDao.getAllProductsOnce()
        val customers = customerDao.getAllCustomersOnce()
        val orders = orderDao.getAllOrdersOnce()
        val orderItems = orderDao.getAllOrderItemsOnce()
        val payments = paymentDao.getAllPaymentsOnce()
        val stockAdjustments = stockAdjustmentDao.getAllAdjustmentsOnce()

        val root = JSONObject().apply {
            put("schemaVersion", 1)
            put("appName", "My Business")
            put("exportedAtMillis", System.currentTimeMillis())
            put("profile", JSONObject().apply {
                put("businessName", settings.businessName)
                put("businessPhone", settings.businessPhone)
                put("businessAddress", settings.businessAddress)
                put("currencyCode", settings.currencyCode)
            })
            put("products", JSONArray().apply {
                products.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("category", p.category)
                        put("unit", p.unit)
                        put("defaultPricePerKg", p.defaultPricePerKg)
                        put("stockKg", p.stockKg)
                        put("lowStockThresholdKg", p.lowStockThresholdKg)
                        put("isActive", p.isActive)
                        put("createdAt", p.createdAt)
                        put("updatedAt", p.updatedAt)
                    })
                }
            })
            put("customers", JSONArray().apply {
                customers.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("mobile", c.mobile)
                        put("address", c.address)
                        put("notes", c.notes)
                        put("createdAt", c.createdAt)
                        put("updatedAt", c.updatedAt)
                    })
                }
            })
            put("orders", JSONArray().apply {
                orders.forEach { o ->
                    put(JSONObject().apply {
                        put("id", o.id)
                        put("orderCode", o.orderCode)
                        put("customerId", o.customerId)
                        put("customerNameSnapshot", o.customerNameSnapshot)
                        put("customerMobileSnapshot", o.customerMobileSnapshot)
                        put("orderDateMillis", o.orderDateMillis)
                        put("totalAmount", o.totalAmount)
                        put("totalQuantityKg", o.totalQuantityKg)
                        put("notes", o.notes)
                        put("createdAt", o.createdAt)
                        put("updatedAt", o.updatedAt)
                    })
                }
            })
            put("orderItems", JSONArray().apply {
                orderItems.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("orderId", item.orderId)
                        put("productId", item.productId)
                        put("productNameSnapshot", item.productNameSnapshot)
                        put("quantityKg", item.quantityKg)
                        put("pricePerKg", item.pricePerKg)
                        put("lineTotal", item.lineTotal)
                    })
                }
            })
            put("payments", JSONArray().apply {
                payments.forEach { pay ->
                    put(JSONObject().apply {
                        put("id", pay.id)
                        put("customerId", pay.customerId)
                        put("customerNameSnapshot", pay.customerNameSnapshot)
                        put("customerMobileSnapshot", pay.customerMobileSnapshot)
                        if (pay.orderId != null) put("orderId", pay.orderId) else put("orderId", JSONObject.NULL)
                        put("amount", pay.amount)
                        put("paymentDateMillis", pay.paymentDateMillis)
                        put("method", pay.method)
                        put("transactionId", pay.transactionId)
                        put("notes", pay.notes)
                        put("createdAt", pay.createdAt)
                        put("updatedAt", pay.updatedAt)
                    })
                }
            })
            put("stockAdjustments", JSONArray().apply {
                stockAdjustments.forEach { adj ->
                    put(JSONObject().apply {
                        put("id", adj.id)
                        put("productId", adj.productId)
                        put("productNameSnapshot", adj.productNameSnapshot)
                        put("deltaKg", adj.deltaKg)
                        put("resultingStockKg", adj.resultingStockKg)
                        put("reason", adj.reason)
                        if (adj.referenceOrderId != null) put("referenceOrderId", adj.referenceOrderId) else put("referenceOrderId", JSONObject.NULL)
                        put("notes", adj.notes)
                        put("timestampMillis", adj.timestampMillis)
                    })
                }
            })
        }
        return root.toString(2)
    }

    suspend fun importFromJson(
        jsonString: String,
        onRestoreProfile: suspend (name: String, phone: String, address: String) -> Unit
    ): OperationResult<BackupRestoreSummary> {
        return try {
            val root = JSONObject(jsonString)
            val schemaVersion = root.optInt("schemaVersion", -1)
            if (schemaVersion != 1) {
                return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Unsupported schemaVersion: $schemaVersion")
            }

            val productsJson = root.optJSONArray("products")
                ?: return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Missing products array")
            val customersJson = root.optJSONArray("customers")
                ?: return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Missing customers array")
            val ordersJson = root.optJSONArray("orders")
                ?: return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Missing orders array")
            val orderItemsJson = root.optJSONArray("orderItems")
                ?: return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Missing orderItems array")
            val paymentsJson = root.optJSONArray("payments")
                ?: return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Missing payments array")
            val adjustmentsJson = root.optJSONArray("stockAdjustments") ?: JSONArray()

            val products = mutableListOf<ProductEntity>()
            val productIds = HashSet<Long>()
            for (i in 0 until productsJson.length()) {
                val obj = productsJson.getJSONObject(i)
                val id = obj.getLong("id")
                val name = obj.getString("name").trim()
                val price = obj.getDouble("defaultPricePerKg")
                val stock = obj.getDouble("stockKg")
                val threshold = obj.optDouble("lowStockThresholdKg", 10.0)
                if (id <= 0 || name.isEmpty() || !price.isFinite() || price < 0.0 || !stock.isFinite() || !threshold.isFinite() || threshold < 0.0) {
                    return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Invalid product at index $i")
                }
                productIds.add(id)
                products.add(
                    ProductEntity(
                        id = id,
                        name = name,
                        category = obj.optString("category", "Dates").ifBlank { "General" },
                        unit = obj.optString("unit", "KG").ifBlank { "KG" },
                        defaultPricePerKg = price,
                        stockKg = stock,
                        lowStockThresholdKg = threshold,
                        isActive = obj.optBoolean("isActive", true),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            val customers = mutableListOf<CustomerEntity>()
            val customerIds = HashSet<Long>()
            for (i in 0 until customersJson.length()) {
                val obj = customersJson.getJSONObject(i)
                val id = obj.getLong("id")
                val name = obj.getString("name").trim()
                val mobile = normalizeMobile(obj.getString("mobile"))
                if (id <= 0 || name.isEmpty() || mobile.length < 6) {
                    return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Invalid customer at index $i")
                }
                customerIds.add(id)
                customers.add(
                    CustomerEntity(
                        id = id,
                        name = name,
                        mobile = mobile,
                        address = obj.optString("address", ""),
                        notes = obj.optString("notes", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            val orders = mutableListOf<OrderEntity>()
            val orderIds = HashSet<Long>()
            for (i in 0 until ordersJson.length()) {
                val obj = ordersJson.getJSONObject(i)
                val id = obj.getLong("id")
                val customerId = obj.getLong("customerId")
                val code = obj.getString("orderCode").trim()
                val totalAmount = obj.getDouble("totalAmount")
                val totalQty = obj.getDouble("totalQuantityKg")
                if (id <= 0 || code.isEmpty() || !customerIds.contains(customerId) ||
                    !totalAmount.isFinite() || totalAmount < 0.0 || !totalQty.isFinite() || totalQty <= 0.0
                ) {
                    return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Invalid order at index $i")
                }
                orderIds.add(id)
                orders.add(
                    OrderEntity(
                        id = id,
                        orderCode = code,
                        customerId = customerId,
                        customerNameSnapshot = obj.getString("customerNameSnapshot"),
                        customerMobileSnapshot = obj.getString("customerMobileSnapshot"),
                        orderDateMillis = obj.getLong("orderDateMillis"),
                        totalAmount = totalAmount,
                        totalQuantityKg = totalQty,
                        notes = obj.optString("notes", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            val orderItems = mutableListOf<OrderItemEntity>()
            for (i in 0 until orderItemsJson.length()) {
                val obj = orderItemsJson.getJSONObject(i)
                val id = obj.getLong("id")
                val orderId = obj.getLong("orderId")
                val productId = obj.getLong("productId")
                val qty = obj.getDouble("quantityKg")
                val price = obj.getDouble("pricePerKg")
                val lineTotal = obj.getDouble("lineTotal")
                if (id <= 0 || !orderIds.contains(orderId) || !productIds.contains(productId) ||
                    !qty.isFinite() || qty <= 0.0 || !price.isFinite() || price < 0.0 || !lineTotal.isFinite() || lineTotal < 0.0
                ) {
                    return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Invalid orderItem at index $i")
                }
                orderItems.add(
                    OrderItemEntity(
                        id = id,
                        orderId = orderId,
                        productId = productId,
                        productNameSnapshot = obj.getString("productNameSnapshot"),
                        quantityKg = qty,
                        pricePerKg = price,
                        lineTotal = lineTotal
                    )
                )
            }

            val payments = mutableListOf<PaymentEntity>()
            for (i in 0 until paymentsJson.length()) {
                val obj = paymentsJson.getJSONObject(i)
                val id = obj.getLong("id")
                val customerId = obj.getLong("customerId")
                val amount = obj.getDouble("amount")
                if (id <= 0 || !customerIds.contains(customerId) || !amount.isFinite() || amount <= 0.0) {
                    return OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, "Invalid payment at index $i")
                }
                val orderIdVal = if (obj.isNull("orderId")) null else obj.optLong("orderId").takeIf { it > 0 }
                payments.add(
                    PaymentEntity(
                        id = id,
                        customerId = customerId,
                        customerNameSnapshot = obj.getString("customerNameSnapshot"),
                        customerMobileSnapshot = obj.getString("customerMobileSnapshot"),
                        orderId = orderIdVal,
                        amount = amount,
                        paymentDateMillis = obj.getLong("paymentDateMillis"),
                        method = PaymentMethod.fromCode(obj.getString("method")).code,
                        transactionId = obj.optString("transactionId", ""),
                        notes = obj.optString("notes", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
            }

            val adjustments = mutableListOf<StockAdjustmentEntity>()
            for (i in 0 until adjustmentsJson.length()) {
                val obj = adjustmentsJson.getJSONObject(i)
                val id = obj.getLong("id")
                val productId = obj.getLong("productId")
                if (id <= 0 || !productIds.contains(productId)) continue
                val refOrderId = if (obj.isNull("referenceOrderId")) null else obj.optLong("referenceOrderId").takeIf { it > 0 }
                adjustments.add(
                    StockAdjustmentEntity(
                        id = id,
                        productId = productId,
                        productNameSnapshot = obj.getString("productNameSnapshot"),
                        deltaKg = obj.getDouble("deltaKg"),
                        resultingStockKg = obj.getDouble("resultingStockKg"),
                        reason = obj.optString("reason", "MANUAL_ADJUSTMENT"),
                        referenceOrderId = refOrderId,
                        notes = obj.optString("notes", ""),
                        timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                    )
                )
            }

            database.withTransaction {
                stockAdjustmentDao.deleteAll()
                orderDao.deleteAllOrderItems()
                paymentDao.deleteAll()
                orderDao.deleteAllOrders()
                customerDao.deleteAll()
                productDao.deleteAll()

                productDao.insertAll(products)
                customerDao.insertAll(customers)
                orderDao.insertOrders(orders)
                orderDao.insertOrderItems(orderItems)
                paymentDao.insertAll(payments)
                stockAdjustmentDao.insertAll(adjustments)
            }

            root.optJSONObject("profile")?.let { profile ->
                onRestoreProfile(
                    profile.optString("businessName", "My Business"),
                    profile.optString("businessPhone", ""),
                    profile.optString("businessAddress", "")
                )
            }

            OperationResult.Success(
                BackupRestoreSummary(
                    productsCount = products.size,
                    customersCount = customers.size,
                    ordersCount = orders.size,
                    paymentsCount = payments.size
                )
            )
        } catch (e: Exception) {
            OperationResult.Error(BusinessError.INVALID_BACKUP_FORMAT, e.message.orEmpty())
        }
    }
}
