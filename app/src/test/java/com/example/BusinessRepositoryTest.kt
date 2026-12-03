package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.PaymentMethod
import com.example.data.export.ExportManager
import com.example.data.preferences.AppSettings
import com.example.data.repository.BusinessError
import com.example.data.repository.BusinessRepository
import com.example.data.repository.OperationResult
import com.example.data.repository.OrderLineDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BusinessRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: BusinessRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = BusinessRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `seedInitialProducts inserts exact 9 date varieties with zero fake orders`() = runBlocking {
        AppDatabase.seedInitialProducts(db.productDao())
        val products = repo.activeProductsFlow.first()
        val orders = repo.ordersWithItemsFlow.first()
        val payments = repo.paymentsFlow.first()

        assertEquals(9, products.size)
        assertTrue(products.any { it.name == "MEDJOOL" })
        assertTrue(products.any { it.name == "KAMRANGA (MARYAM)" })
        assertEquals(0, orders.size)
        assertEquals(0, payments.size)
    }

    @Test
    fun `create edit delete order updates stock atomically and prevents invalid payment`() = runBlocking {
        AppDatabase.seedInitialProducts(db.productDao())
        val medjool = db.productDao().getProductByName("MEDJOOL")!!
        val ajwa = db.productDao().getProductByName("AJWA")!!

        // Add initial stock
        repo.adjustStock(medjool.id, 50.0, isRestock = true, notes = "Arrival")
        repo.adjustStock(ajwa.id, 30.0, isRestock = true, notes = "Arrival")

        // Create multi-product order
        val orderRes = repo.saveOrder(
            editingOrderId = null,
            customerName = "Rahim Traders",
            customerMobile = "01711223344",
            orderDateMillis = System.currentTimeMillis(),
            notes = "Urgent",
            lines = listOf(
                OrderLineDraft(medjool.id, 10.0, 1200.0),
                OrderLineDraft(ajwa.id, 5.0, 1400.0)
            )
        )
        assertTrue(orderRes is OperationResult.Success)
        val orderId = (orderRes as OperationResult.Success).data

        // Stock deducted
        assertEquals(40.0, db.productDao().getProductById(medjool.id)!!.stockKg, 0.001)
        assertEquals(25.0, db.productDao().getProductById(ajwa.id)!!.stockKg, 0.001)

        // Total billed = 10*1200 + 5*1400 = 19,000 BDT
        val orders = repo.ordersWithItemsFlow.first()
        assertEquals(1, orders.size)
        assertEquals(19000.0, orders.first().order.totalAmount, 0.01)

        // Overpayment rejected
        val badPay = repo.savePayment(
            editingPaymentId = null,
            customerName = "Rahim Traders",
            customerMobile = "01711223344",
            amount = 20000.0,
            paymentDateMillis = System.currentTimeMillis(),
            method = PaymentMethod.BKASH,
            transactionId = "TX123",
            notes = ""
        )
        assertTrue(badPay is OperationResult.Error)
        assertEquals(BusinessError.PAYMENT_EXCEEDS_DUE, (badPay as OperationResult.Error).errorCode)

        // Valid partial payment
        val okPay = repo.savePayment(
            editingPaymentId = null,
            customerName = "Rahim Traders",
            customerMobile = "01711223344",
            amount = 10000.0,
            paymentDateMillis = System.currentTimeMillis(),
            method = PaymentMethod.BKASH,
            transactionId = "TX123",
            notes = ""
        )
        assertTrue(okPay is OperationResult.Success)
        val custSummary = repo.customerSummariesFlow.first().first()
        assertEquals(9000.0, custSummary.outstandingDue, 0.01)

        // Delete order restores stock
        val delRes = repo.deleteOrder(orderId)
        assertTrue(delRes is OperationResult.Success)
        assertEquals(50.0, db.productDao().getProductById(medjool.id)!!.stockKg, 0.001)
        assertEquals(30.0, db.productDao().getProductById(ajwa.id)!!.stockKg, 0.001)
    }

    @Test
    fun `json backup export restore and validation work reliably`() = runBlocking {
        AppDatabase.seedInitialProducts(db.productDao())
        val medjool = db.productDao().getProductByName("MEDJOOL")!!
        repo.saveOrder(
            editingOrderId = null,
            customerName = "Karim",
            customerMobile = "01812345678",
            orderDateMillis = System.currentTimeMillis(),
            notes = "",
            lines = listOf(OrderLineDraft(medjool.id, 4.0, 1000.0))
        )

        val backupJson = repo.exportToJson(AppSettings(businessName = "Dhaka Dates"))

        // Invalid JSON must fail without wiping DB
        val badRestore = repo.importFromJson("{invalid}") { _, _, _ -> }
        assertTrue(badRestore is OperationResult.Error)
        assertEquals(1, repo.ordersWithItemsFlow.first().size)

        // Clear DB and restore valid JSON
        repo.clearBusinessRecords(keepProducts = false)
        assertEquals(0, repo.ordersWithItemsFlow.first().size)

        var restoredName = ""
        val restoreRes = repo.importFromJson(backupJson) { name, _, _ -> restoredName = name }
        assertTrue(restoreRes is OperationResult.Success)
        assertEquals("Dhaka Dates", restoredName)
        assertEquals(1, repo.ordersWithItemsFlow.first().size)

        // Verify CSV export includes UTF-8 BOM and order data
        val out = ByteArrayOutputStream()
        ExportManager.writeOrdersCsv(out, repo.ordersWithItemsFlow.first())
        val csv = out.toString(Charsets.UTF_8.name())
        assertTrue(csv.startsWith("\uFEFFOrder ID"))
        assertTrue(csv.contains("MEDJOOL"))
    }
}
