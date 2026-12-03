package com.example.data.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.data.db.CustomerSummary
import com.example.data.db.OrderWithItems
import com.example.data.db.PaymentEntity
import com.example.data.preferences.AppSettings
import java.io.OutputStream
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportManager {

    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.US)
    private val numFormat = DecimalFormat("#,##0.##")
    private val moneyFormat = DecimalFormat("#,##0.00")

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun writeOrdersCsv(outputStream: OutputStream, orders: List<OrderWithItems>) {
        outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            // UTF-8 BOM for clean Excel compatibility (including Bangla script)
            writer.write("\uFEFF")
            writer.appendLine("Order ID,Order Date,Customer Name,Mobile,Product,Category/Unit,Quantity (KG),Price per KG (BDT),Line Total (BDT),Order Total (BDT),Notes")
            for (orderWithItems in orders) {
                val order = orderWithItems.order
                val dateStr = dateFormat.format(Date(order.orderDateMillis))
                if (orderWithItems.items.isEmpty()) {
                    writer.appendLine(
                        listOf(
                            order.orderCode,
                            dateStr,
                            order.customerNameSnapshot,
                            order.customerMobileSnapshot,
                            "",
                            "KG",
                            "0",
                            "0",
                            "0",
                            moneyFormat.format(order.totalAmount).replace(",", ""),
                            order.notes
                        ).joinToString(",") { csvEscape(it) }
                    )
                } else {
                    for (item in orderWithItems.items) {
                        writer.appendLine(
                            listOf(
                                order.orderCode,
                                dateStr,
                                order.customerNameSnapshot,
                                order.customerMobileSnapshot,
                                item.productNameSnapshot,
                                "KG",
                                numFormat.format(item.quantityKg).replace(",", ""),
                                moneyFormat.format(item.pricePerKg).replace(",", ""),
                                moneyFormat.format(item.lineTotal).replace(",", ""),
                                moneyFormat.format(order.totalAmount).replace(",", ""),
                                order.notes
                            ).joinToString(",") { csvEscape(it) }
                        )
                    }
                }
            }
        }
    }

    fun writePaymentsCsv(outputStream: OutputStream, payments: List<PaymentEntity>) {
        outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write("\uFEFF")
            writer.appendLine("Payment ID,Date,Customer Name,Mobile,Amount (BDT),Method,Transaction ID,Notes")
            for (p in payments) {
                writer.appendLine(
                    listOf(
                        "PAY-${p.id}",
                        dateFormat.format(Date(p.paymentDateMillis)),
                        p.customerNameSnapshot,
                        p.customerMobileSnapshot,
                        moneyFormat.format(p.amount).replace(",", ""),
                        p.method,
                        p.transactionId,
                        p.notes
                    ).joinToString(",") { csvEscape(it) }
                )
            }
        }
    }

    fun writeBusinessReportPdf(
        outputStream: OutputStream,
        settings: AppSettings,
        orders: List<OrderWithItems>,
        payments: List<PaymentEntity>,
        customers: List<CustomerSummary>
    ) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f

        val titlePaint = Paint().apply {
            color = Color.rgb(19, 78, 58)
            textSize = 20f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val headingPaint = Paint().apply {
            color = Color.rgb(19, 78, 58)
            textSize = 13f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(32, 36, 34)
            textSize = 10f
            isAntiAlias = true
        }
        val mutedPaint = Paint().apply {
            color = Color.rgb(100, 110, 105)
            textSize = 9.5f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(215, 220, 217)
            strokeWidth = 1f
        }

        var pageNumber = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas: Canvas = page.canvas
        var y = 44f

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 40f) {
                doc.finishPage(page)
                pageNumber++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = 44f
            }
        }

        // Header
        canvas.drawText(settings.businessName.ifBlank { "My Business" }, margin, y, titlePaint)
        y += 16f
        val subInfo = listOfNotNull(
            settings.businessPhone.takeIf { it.isNotBlank() },
            settings.businessAddress.takeIf { it.isNotBlank() },
            "Report Date: ${dateFormat.format(Date())}"
        ).joinToString("  |  ")
        canvas.drawText(subInfo, margin, y, mutedPaint)
        y += 14f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 20f

        // Summary KPIs
        val totalSales = orders.sumOf { it.order.totalAmount }
        val totalQty = orders.sumOf { it.order.totalQuantityKg }
        val totalPaid = payments.sumOf { it.amount }
        val totalDue = customers.sumOf { it.outstandingDue }

        canvas.drawText("EXECUTIVE SUMMARY (BDT)", margin, y, headingPaint)
        y += 16f
        canvas.drawText("Total Sales: BDT ${moneyFormat.format(totalSales)}   |   Total Orders: ${orders.size}   |   Qty Sold: ${numFormat.format(totalQty)} KG", margin, y, bodyPaint)
        y += 14f
        canvas.drawText("Collected Payments: BDT ${moneyFormat.format(totalPaid)}   |   Outstanding Dues: BDT ${moneyFormat.format(totalDue)}", margin, y, bodyPaint)
        y += 22f

        // Orders Section
        canvas.drawText("RECENT & RECORDED ORDERS (${orders.size})", margin, y, headingPaint)
        y += 14f
        canvas.drawText("Order ID | Date | Customer | Qty (KG) | Total (BDT)", margin, y, mutedPaint)
        y += 6f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 12f
        for (o in orders.take(80)) {
            ensureSpace(26f)
            val line = "${o.order.orderCode} | ${dateFormat.format(Date(o.order.orderDateMillis))} | ${o.order.customerNameSnapshot.take(18)} (${o.order.customerMobileSnapshot}) | ${numFormat.format(o.order.totalQuantityKg)} KG | BDT ${moneyFormat.format(o.order.totalAmount)}"
            canvas.drawText(line, margin, y, bodyPaint)
            y += 13f
            val productsText = o.items.joinToString(", ") { "${it.productNameSnapshot} (${numFormat.format(it.quantityKg)}kg x ${numFormat.format(it.pricePerKg)})" }
            if (productsText.isNotBlank()) {
                canvas.drawText("   Items: ${productsText.take(88)}", margin, y, mutedPaint)
                y += 12f
            }
        }
        y += 14f

        // Customer Dues Section
        ensureSpace(40f)
        canvas.drawText("CUSTOMER LEDGER (${customers.size})", margin, y, headingPaint)
        y += 14f
        for (c in customers.take(80)) {
            ensureSpace(16f)
            val cLine = "${c.customer.name.take(20)} (${c.customer.mobile})  |  Billed: ${moneyFormat.format(c.totalBilled)}  |  Paid: ${moneyFormat.format(c.totalPaid)}  |  Due: ${moneyFormat.format(c.outstandingDue)}"
            canvas.drawText(cLine, margin, y, bodyPaint)
            y += 14f
        }
        y += 14f

        // Payments Section
        ensureSpace(40f)
        canvas.drawText("PAYMENT HISTORY (${payments.size})", margin, y, headingPaint)
        y += 14f
        for (p in payments.take(80)) {
            ensureSpace(16f)
            val tx = if (p.transactionId.isNotBlank()) " [TX: ${p.transactionId}]" else ""
            val pLine = "${dateFormat.format(Date(p.paymentDateMillis))} | ${p.customerNameSnapshot.take(18)} | ${p.method}$tx | BDT ${moneyFormat.format(p.amount)}"
            canvas.drawText(pLine, margin, y, bodyPaint)
            y += 14f
        }

        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }

    fun writeOrderInvoicePdf(
        outputStream: OutputStream,
        settings: AppSettings,
        orderWithItems: OrderWithItems
    ) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(19, 78, 58)
            textSize = 22f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val headingPaint = Paint().apply {
            color = Color.rgb(19, 78, 58)
            textSize = 13f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(30, 34, 32)
            textSize = 11f
            isAntiAlias = true
        }
        val mutedPaint = Paint().apply {
            color = Color.rgb(100, 110, 105)
            textSize = 10f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(210, 215, 212)
            strokeWidth = 1f
        }

        val order = orderWithItems.order
        var y = 52f
        canvas.drawText(settings.businessName.ifBlank { "My Business" }, margin, y, titlePaint)
        y += 18f
        if (settings.businessPhone.isNotBlank() || settings.businessAddress.isNotBlank()) {
            canvas.drawText("${settings.businessPhone}  ${settings.businessAddress}".trim(), margin, y, mutedPaint)
            y += 16f
        }
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 24f

        canvas.drawText("ORDER INVOICE: ${order.orderCode}", margin, y, headingPaint)
        y += 18f
        canvas.drawText("Date: ${dateFormat.format(Date(order.orderDateMillis))}", margin, y, bodyPaint)
        y += 16f
        canvas.drawText("Customer: ${order.customerNameSnapshot} (${order.customerMobileSnapshot})", margin, y, bodyPaint)
        y += 24f

        canvas.drawText("Product", margin, y, headingPaint)
        canvas.drawText("Qty (KG)", 300f, y, headingPaint)
        canvas.drawText("Rate/KG", 385f, y, headingPaint)
        canvas.drawText("Total (BDT)", 470f, y, headingPaint)
        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 18f

        for (item in orderWithItems.items) {
            canvas.drawText(item.productNameSnapshot.take(30), margin, y, bodyPaint)
            canvas.drawText(numFormat.format(item.quantityKg), 300f, y, bodyPaint)
            canvas.drawText(moneyFormat.format(item.pricePerKg), 385f, y, bodyPaint)
            canvas.drawText(moneyFormat.format(item.lineTotal), 470f, y, bodyPaint)
            y += 20f
        }

        y += 8f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 22f
        canvas.drawText("Total Weight: ${numFormat.format(order.totalQuantityKg)} KG", margin, y, headingPaint)
        canvas.drawText("Grand Total: BDT ${moneyFormat.format(order.totalAmount)}", 340f, y, headingPaint)
        if (order.notes.isNotBlank()) {
            y += 24f
            canvas.drawText("Notes: ${order.notes}", margin, y, mutedPaint)
        }

        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }
}
