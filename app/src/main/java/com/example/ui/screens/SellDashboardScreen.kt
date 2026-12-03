package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.PaymentMethod
import com.example.ui.components.ChartBarPoint
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HorizontalShareBar
import com.example.ui.components.KpiCard
import com.example.ui.components.SalesBarChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatBdt
import com.example.ui.components.formatKg
import com.example.ui.components.startOfDayMillis
import com.example.ui.components.startOfMonthMillis
import com.example.ui.components.startOfWeekMillis
import com.example.ui.i18n.LocalStrings
import com.example.ui.state.BusinessUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class DashboardPeriod { DAILY, WEEKLY, MONTHLY, ALL_TIME }

private data class ProductSalesRow(
    val productName: String,
    val totalKg: Double,
    val totalRevenue: Double
)

private data class CustomerSalesRow(
    val customerName: String,
    val mobile: String,
    val ordersCount: Int,
    val totalKg: Double,
    val totalAmount: Double
)

@Composable
fun SellDashboardScreen(
    state: BusinessUiState,
    onExportPdfReport: () -> Unit
) {
    val strings = LocalStrings.current
    var period by remember { mutableStateOf(DashboardPeriod.MONTHLY) }

    val now = System.currentTimeMillis()
    val minMillis = remember(period, now) {
        when (period) {
            DashboardPeriod.DAILY -> startOfDayMillis(now)
            DashboardPeriod.WEEKLY -> startOfWeekMillis(now)
            DashboardPeriod.MONTHLY -> startOfMonthMillis(now)
            DashboardPeriod.ALL_TIME -> 0L
        }
    }

    val periodOrders = remember(state.orders, minMillis) {
        state.orders.filter { it.order.orderDateMillis >= minMillis }
    }
    val periodPayments = remember(state.payments, minMillis) {
        state.payments.filter { it.paymentDateMillis >= minMillis }
    }

    val totalSales = periodOrders.sumOf { it.order.totalAmount }
    val totalQtyKg = periodOrders.sumOf { it.order.totalQuantityKg }
    val collectedPayments = periodPayments.sumOf { it.amount }
    val totalDues = state.totalOutstandingDues

    // Product-wise breakdown
    val productBreakdown = remember(periodOrders) {
        periodOrders.flatMap { it.items }
            .groupBy { it.productNameSnapshot }
            .map { (name, items) ->
                ProductSalesRow(
                    productName = name,
                    totalKg = items.sumOf { it.quantityKg },
                    totalRevenue = items.sumOf { it.lineTotal }
                )
            }
            .sortedByDescending { it.totalRevenue }
    }

    // Customer-wise breakdown
    val customerBreakdown = remember(periodOrders) {
        periodOrders.groupBy { it.order.customerId }
            .map { (_, orders) ->
                val first = orders.first().order
                CustomerSalesRow(
                    customerName = first.customerNameSnapshot,
                    mobile = first.customerMobileSnapshot,
                    ordersCount = orders.size,
                    totalKg = orders.sumOf { it.order.totalQuantityKg },
                    totalAmount = orders.sumOf { it.order.totalAmount }
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    // Payment method breakdown
    val paymentMethodBreakdown = remember(periodPayments) {
        PaymentMethod.entries.mapNotNull { method ->
            val sum = periodPayments.filter { it.method.equals(method.code, ignoreCase = true) }.sumOf { it.amount }
            if (sum > 0) method to sum else null
        }.sortedByDescending { it.second }
    }

    // Chart points (last 7 days for Daily/Weekly, last 6 months for Monthly/All-time)
    val chartPoints = remember(state.orders, period) {
        val dayFmt = SimpleDateFormat("dd/MM", Locale.US)
        val monthFmt = SimpleDateFormat("MMM", Locale.US)
        if (period == DashboardPeriod.DAILY || period == DashboardPeriod.WEEKLY) {
            val cal = Calendar.getInstance()
            val list = mutableListOf<ChartBarPoint>()
            for (offset in 6 downTo 0) {
                cal.timeInMillis = startOfDayMillis(now)
                cal.add(Calendar.DAY_OF_YEAR, -offset)
                val dayStart = cal.timeInMillis
                val dayEnd = dayStart + 86_400_000L
                val daySum = state.orders
                    .filter { it.order.orderDateMillis in dayStart until dayEnd }
                    .sumOf { it.order.totalAmount }
                list.add(ChartBarPoint(dayFmt.format(Date(dayStart)), daySum))
            }
            list
        } else {
            val cal = Calendar.getInstance()
            val list = mutableListOf<ChartBarPoint>()
            for (offset in 5 downTo 0) {
                cal.timeInMillis = startOfMonthMillis(now)
                cal.add(Calendar.MONTH, -offset)
                val mStart = cal.timeInMillis
                cal.add(Calendar.MONTH, 1)
                val mEnd = cal.timeInMillis
                val mSum = state.orders
                    .filter { it.order.orderDateMillis in mStart until mEnd }
                    .sumOf { it.order.totalAmount }
                list.add(ChartBarPoint(monthFmt.format(Date(mStart)), mSum))
            }
            list
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 900.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DashboardPeriod.entries.forEach { p ->
                            val label = when (p) {
                                DashboardPeriod.DAILY -> strings.today
                                DashboardPeriod.WEEKLY -> strings.thisWeek
                                DashboardPeriod.MONTHLY -> strings.thisMonth
                                DashboardPeriod.ALL_TIME -> strings.allTime
                            }
                            FilterChip(
                                selected = period == p,
                                onClick = { period = p },
                                label = { Text(label) },
                                modifier = Modifier.testTag("dashboard_period_${p.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onExportPdfReport,
                        modifier = Modifier.testTag("dashboard_export_pdf_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = strings.exportBusinessReportPdf, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.exportPdf)
                    }
                }
            }

            // KPI Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KpiCard(
                            title = strings.totalSales,
                            value = formatBdt(totalSales),
                            icon = Icons.Rounded.TrendingUp,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            title = strings.totalQtySold,
                            value = formatKg(totalQtyKg, strings.unitKg),
                            icon = Icons.Rounded.Scale,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        KpiCard(
                            title = strings.collectedPayments,
                            value = formatBdt(collectedPayments),
                            icon = Icons.Rounded.Payments,
                            accentColor = SemanticSuccess,
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            title = strings.outstandingDues,
                            value = formatBdt(totalDues),
                            icon = Icons.Rounded.AccountBalanceWallet,
                            accentColor = if (totalDues > 0) SemanticWarning else SemanticSuccess,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Sales Trend Bar Chart
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(title = strings.salesTrendChart)
                        SalesBarChart(points = chartPoints)
                    }
                }
            }

            // Product-wise Sales
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionHeader(title = strings.productWiseSales)
                        if (productBreakdown.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Rounded.BarChart,
                                title = strings.noDataTitle,
                                subtitle = strings.noOrdersYet
                            )
                        } else {
                            val topRev = productBreakdown.maxOf { it.totalRevenue }.coerceAtLeast(1.0)
                            productBreakdown.forEach { row ->
                                HorizontalShareBar(
                                    label = row.productName,
                                    valueText = formatBdt(row.totalRevenue),
                                    fraction = (row.totalRevenue / topRev).toFloat(),
                                    color = MaterialTheme.colorScheme.primary,
                                    subText = "${formatKg(row.totalKg, strings.unitKg)}"
                                )
                            }
                        }
                    }
                }
            }

            // Customer-wise Sales
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionHeader(title = strings.customerWiseSales)
                        if (customerBreakdown.isEmpty()) {
                            Text(
                                text = strings.noOrdersYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val topCust = customerBreakdown.maxOf { it.totalAmount }.coerceAtLeast(1.0)
                            customerBreakdown.forEach { row ->
                                HorizontalShareBar(
                                    label = "${row.customerName} (${row.mobile})",
                                    valueText = formatBdt(row.totalAmount),
                                    fraction = (row.totalAmount / topCust).toFloat(),
                                    color = MaterialTheme.colorScheme.secondary,
                                    subText = "${row.ordersCount} ${strings.ordersCountLabel} • ${formatKg(row.totalKg, strings.unitKg)}"
                                )
                            }
                        }
                    }
                }
            }

            // Payment Method Breakdown
            if (paymentMethodBreakdown.isNotEmpty()) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SectionHeader(title = strings.paymentMethodBreakdown)
                            val topPay = paymentMethodBreakdown.maxOf { it.second }.coerceAtLeast(1.0)
                            paymentMethodBreakdown.forEach { (method, sum) ->
                                HorizontalShareBar(
                                    label = strings.paymentMethodLabel(method),
                                    valueText = formatBdt(sum),
                                    fraction = (sum / topPay).toFloat(),
                                    color = SemanticSuccess
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
