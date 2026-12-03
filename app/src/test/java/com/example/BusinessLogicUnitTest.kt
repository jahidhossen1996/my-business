package com.example

import com.example.data.db.CustomerEntity
import com.example.data.db.CustomerSummary
import com.example.data.db.OrderEntity
import com.example.data.db.OrderItemEntity
import com.example.data.db.OrderWithItems
import com.example.data.db.PaymentEntity
import com.example.data.db.PaymentMethod
import com.example.data.export.ExportManager
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.SettingsRepository
import com.example.ui.i18n.BanglaStrings
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class BusinessLogicUnitTest {

    @Test
    fun `pin hashing verifies matching pin and rejects wrong pin`() {
        val hash = SettingsRepository.hashPin("4829")
        assertTrue(SettingsRepository.verifyPin("4829", hash))
        assertFalse(SettingsRepository.verifyPin("0000", hash))
        assertFalse(SettingsRepository.verifyPin("4829", ""))
    }

    @Test
    fun `customer summary clamps outstanding due at zero`() {
        val cust = CustomerEntity(id = 1, name = "A", mobile = "01700000000")
        val dueSummary = CustomerSummary(cust, orderCount = 2, totalQuantityKg = 10.0, totalBilled = 5000.0, totalPaid = 3200.0)
        assertEquals(1800.0, dueSummary.outstandingDue, 0.001)

        val clearedSummary = CustomerSummary(cust, orderCount = 1, totalQuantityKg = 5.0, totalBilled = 2000.0, totalPaid = 2500.0)
        assertEquals(0.0, clearedSummary.outstandingDue, 0.001)
    }

    @Test
    fun `payment methods parse safely with fallback`() {
        assertEquals(PaymentMethod.BKASH, PaymentMethod.fromCode("bkash"))
        assertEquals(PaymentMethod.NAGAD, PaymentMethod.fromCode("NAGAD"))
        assertEquals(PaymentMethod.ROCKET, PaymentMethod.fromCode("Rocket"))
        assertEquals(PaymentMethod.BANK, PaymentMethod.fromCode("Bank"))
        assertEquals(PaymentMethod.OTHER, PaymentMethod.fromCode("unknown_method"))
    }

    @Test
    fun `bangla and english strings provide non-blank labels`() {
        val en = stringsFor(AppLanguage.ENGLISH)
        val bn = stringsFor(AppLanguage.BANGLA)
        assertEquals("MY BUSINESS", en.appTitle)
        assertEquals("আমার ব্যবসা", bn.appTitle)
        assertTrue(bn.totalSales.isNotBlank())
        assertTrue(bn.outstandingDues.isNotBlank())
        assertEquals(EnglishStrings.currencyCode, BanglaStrings.currencyCode)
    }

    @Test
    fun `csv export writes utf8 bom and escapes commas and quotes`() {
        val order = OrderEntity(
            id = 1,
            orderCode = "ORD-20261202-0001",
            customerId = 1,
            customerNameSnapshot = "Karim, \"VIP\"",
            customerMobileSnapshot = "01711111111",
            orderDateMillis = 1764700000000L,
            totalAmount = 2400.0,
            totalQuantityKg = 2.0,
            notes = "Note, line"
        )
        val item = OrderItemEntity(
            id = 1,
            orderId = 1,
            productId = 1,
            productNameSnapshot = "MEDJOOL",
            quantityKg = 2.0,
            pricePerKg = 1200.0,
            lineTotal = 2400.0
        )
        val ordersOut = ByteArrayOutputStream()
        ExportManager.writeOrdersCsv(ordersOut, listOf(OrderWithItems(order, listOf(item))))
        val ordersCsv = ordersOut.toString(Charsets.UTF_8.name())
        assertTrue(ordersCsv.startsWith("\uFEFF"))
        assertTrue(ordersCsv.contains("\"Karim, \"\"VIP\"\"\""))
        assertTrue(ordersCsv.contains("\"MEDJOOL\""))

        val paymentsOut = ByteArrayOutputStream()
        ExportManager.writePaymentsCsv(
            paymentsOut,
            listOf(
                PaymentEntity(
                    id = 10,
                    customerId = 1,
                    customerNameSnapshot = "Karim",
                    customerMobileSnapshot = "01711111111",
                    amount = 1000.0,
                    paymentDateMillis = 1764700000000L,
                    method = "BKASH",
                    transactionId = "TRX99"
                )
            )
        )
        val paymentsCsv = paymentsOut.toString(Charsets.UTF_8.name())
        assertTrue(paymentsCsv.contains("\"PAY-10\""))
        assertTrue(paymentsCsv.contains("\"TRX99\""))
    }
}
