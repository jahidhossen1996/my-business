package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.CustomerEntity
import com.example.data.db.OrderWithItems
import com.example.data.db.ProductEntity
import com.example.data.repository.OrderLineDraft
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatBdt
import com.example.ui.components.formatDate
import com.example.ui.components.formatKg
import com.example.ui.components.startOfDayMillis
import com.example.ui.components.startOfMonthMillis
import com.example.ui.components.startOfWeekMillis
import com.example.ui.i18n.LocalStrings
import com.example.ui.state.BusinessUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

private enum class OrderSortOption { NEWEST, OLDEST, HIGH_AMOUNT, LOW_AMOUNT }
private enum class OrderDateFilter { ALL, TODAY, WEEK, MONTH }

data class EditableOrderLine(
    val uid: Long,
    val productId: Long,
    val quantityText: String,
    val priceText: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemsScreen(
    state: BusinessUiState,
    selectedSubTab: Int,
    editingOrder: OrderWithItems?,
    onSelectSubTab: (Int) -> Unit,
    onClearEditingOrder: () -> Unit,
    onSaveOrder: (editingOrderId: Long?, name: String, mobile: String, dateMillis: Long, notes: String, lines: List<OrderLineDraft>, onSuccess: () -> Unit) -> Unit,
    onEditOrder: (OrderWithItems) -> Unit,
    onDeleteOrder: (Long) -> Unit,
    onShareOrderPdf: (OrderWithItems) -> Unit,
    onSaveProduct: (editingId: Long?, name: String, category: String, price: Double, stock: Double, threshold: Double, onSuccess: () -> Unit) -> Unit,
    onDeleteProduct: (Long) -> Unit,
    onAdjustStock: (productId: Long, deltaKg: Double, isRestock: Boolean, notes: String, onSuccess: () -> Unit) -> Unit,
    inspectedOrder: OrderWithItems?,
    onInspectOrder: (OrderWithItems?) -> Unit
) {
    val strings = LocalStrings.current

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedSubTab) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { onSelectSubTab(0) },
                text = { Text(strings.tabAddOrder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("items_tab_add_order")
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { onSelectSubTab(1) },
                text = { Text(strings.tabOrderDetails, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("items_tab_order_details")
            )
            Tab(
                selected = selectedSubTab == 2,
                onClick = { onSelectSubTab(2) },
                text = { Text(strings.tabProductsInventory, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("items_tab_products")
            )
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when (selectedSubTab) {
                0 -> AddOrderTab(
                    products = state.activeProducts,
                    customers = state.customerSummaries.map { it.customer },
                    editingOrder = editingOrder,
                    onCancelEdit = onClearEditingOrder,
                    onSaveOrder = onSaveOrder,
                    onOrderSavedNavigate = { onSelectSubTab(1) }
                )
                1 -> OrderDetailsTab(
                    orders = state.orders,
                    products = state.allProducts,
                    onInspectOrder = onInspectOrder,
                    onEditOrder = onEditOrder,
                    onDeleteOrder = onDeleteOrder
                )
                2 -> ProductsInventoryTab(
                    products = state.activeProducts,
                    stockAdjustments = state.stockAdjustments,
                    onSaveProduct = onSaveProduct,
                    onDeleteProduct = onDeleteProduct,
                    onAdjustStock = onAdjustStock
                )
            }
        }
    }

    if (inspectedOrder != null) {
        OrderDetailDialog(
            orderWithItems = inspectedOrder,
            onDismiss = { onInspectOrder(null) },
            onEdit = {
                val target = inspectedOrder
                onInspectOrder(null)
                onEditOrder(target)
            },
            onDelete = {
                val id = inspectedOrder.order.id
                onInspectOrder(null)
                onDeleteOrder(id)
            },
            onSharePdf = { onShareOrderPdf(inspectedOrder) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddOrderTab(
    products: List<ProductEntity>,
    customers: List<CustomerEntity>,
    editingOrder: OrderWithItems?,
    onCancelEdit: () -> Unit,
    onSaveOrder: (editingOrderId: Long?, name: String, mobile: String, dateMillis: Long, notes: String, lines: List<OrderLineDraft>, onSuccess: () -> Unit) -> Unit,
    onOrderSavedNavigate: () -> Unit
) {
    val strings = LocalStrings.current

    var customerName by remember { mutableStateOf("") }
    var customerMobile by remember { mutableStateOf("") }
    var orderDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    var nextUid by remember { mutableLongStateOf(1L) }
    val lineItems = remember { mutableStateListOf<EditableOrderLine>() }
    var showCustomerPicker by remember { mutableStateOf(false) }

    fun resetForm() {
        customerName = ""
        customerMobile = ""
        orderDateMillis = System.currentTimeMillis()
        notes = ""
        lineItems.clear()
        val firstProd = products.firstOrNull()
        if (firstProd != null) {
            lineItems.add(
                EditableOrderLine(
                    uid = nextUid++,
                    productId = firstProd.id,
                    quantityText = "",
                    priceText = if (firstProd.defaultPricePerKg > 0) firstProd.defaultPricePerKg.toString() else ""
                )
            )
        }
    }

    LaunchedEffect(editingOrder?.order?.id, products.size) {
        if (editingOrder != null) {
            customerName = editingOrder.order.customerNameSnapshot
            customerMobile = editingOrder.order.customerMobileSnapshot
            orderDateMillis = editingOrder.order.orderDateMillis
            notes = editingOrder.order.notes
            lineItems.clear()
            editingOrder.items.forEach { item ->
                lineItems.add(
                    EditableOrderLine(
                        uid = nextUid++,
                        productId = item.productId,
                        quantityText = item.quantityKg.toString(),
                        priceText = item.pricePerKg.toString()
                    )
                )
            }
        } else if (lineItems.isEmpty() && products.isNotEmpty()) {
            resetForm()
        }
    }

    val totalKg = lineItems.sumOf { it.quantityText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0 }
    val grandTotal = lineItems.sumOf {
        val q = it.quantityText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val p = it.priceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        q * p
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (editingOrder != null) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.editingOrderBanner}: ${editingOrder.order.orderCode}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        TextButton(onClick = {
                            onCancelEdit()
                            resetForm()
                        }) {
                            Text(strings.cancelEdit)
                        }
                    }
                }
            }
        }

        // Customer Card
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.customerInfo,
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (customers.isNotEmpty()) {
                            TextButton(onClick = { showCustomerPicker = true }) {
                                Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.pickExistingCustomer)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text(strings.customerName) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("order_customer_name_input")
                    )
                    OutlinedTextField(
                        value = customerMobile,
                        onValueChange = { customerMobile = it },
                        label = { Text(strings.mobileNumber) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("order_customer_mobile_input")
                    )
                    DatePickerField(
                        label = strings.orderDate,
                        dateMillis = orderDateMillis,
                        onDateSelected = { orderDateMillis = it },
                        testTag = "order_date_picker"
                    )
                }
            }
        }

        // Products Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.orderProducts} (${lineItems.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                OutlinedButton(
                    onClick = {
                        val nextProd = products.firstOrNull()
                        if (nextProd != null) {
                            lineItems.add(
                                EditableOrderLine(
                                    uid = nextUid++,
                                    productId = nextProd.id,
                                    quantityText = "",
                                    priceText = if (nextProd.defaultPricePerKg > 0) nextProd.defaultPricePerKg.toString() else ""
                                )
                            )
                        }
                    },
                    modifier = Modifier.testTag("add_order_line_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = strings.addAnotherProduct, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.addAnotherProduct)
                }
            }
        }

        // Line items
        items(lineItems.size, key = { lineItems[it].uid }) { index ->
            val line = lineItems[index]
            val selectedProduct = products.firstOrNull { it.id == line.productId }
            var expanded by remember { mutableStateOf(false) }

            val qty = line.quantityText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val price = line.priceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val lineSubtotal = qty * price

            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#${index + 1}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (lineItems.size > 1) {
                            IconButton(
                                onClick = { lineItems.removeAt(index) },
                                modifier = Modifier.testTag("remove_order_line_$index")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.removeLine,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = !expanded }
                    ) {
                        OutlinedTextField(
                            value = selectedProduct?.let { "${it.name} (${it.category})" } ?: strings.selectProduct,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.selectProduct) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                                .testTag("order_product_dropdown_$index")
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            products.forEach { product ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(product.name, fontWeight = FontWeight.Medium)
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                "${formatKg(product.stockKg, product.unit)}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = if (product.stockKg <= product.lowStockThresholdKg) SemanticWarning else SemanticSuccess
                                            )
                                        }
                                    },
                                    onClick = {
                                        val updatedPrice = if (product.defaultPricePerKg > 0 && line.priceText.isBlank()) {
                                            product.defaultPricePerKg.toString()
                                        } else if (product.defaultPricePerKg > 0) {
                                            product.defaultPricePerKg.toString()
                                        } else {
                                            line.priceText
                                        }
                                        lineItems[index] = line.copy(
                                            productId = product.id,
                                            priceText = updatedPrice
                                        )
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (selectedProduct != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${strings.availableStockLabel}: ${formatKg(selectedProduct.stockKg, selectedProduct.unit)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = if (selectedProduct.stockKg <= selectedProduct.lowStockThresholdKg) SemanticWarning else SemanticSuccess
                            )
                            if (qty > selectedProduct.stockKg && editingOrder == null) {
                                Text(
                                    text = strings.lowStockWarning,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SemanticWarning
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = line.quantityText,
                            onValueChange = { v ->
                                lineItems[index] = line.copy(quantityText = v)
                            },
                            label = { Text(strings.quantityKg) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("order_qty_input_$index")
                        )
                        OutlinedTextField(
                            value = line.priceText,
                            onValueChange = { v ->
                                lineItems[index] = line.copy(priceText = v)
                            },
                            label = { Text(strings.pricePerKg) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("order_price_input_$index")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "${strings.lineTotal}: ${formatBdt(lineSubtotal)}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Notes + Total + Save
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(strings.notes) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("order_notes_input")
                    )

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(strings.totalWeight, style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = formatKg(totalKg, strings.unitKg),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(strings.grandTotal, style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = formatBdt(grandTotal),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val drafts = lineItems.map {
                                OrderLineDraft(
                                    productId = it.productId,
                                    quantityKg = it.quantityText.toDoubleOrNull() ?: -1.0,
                                    pricePerKg = it.priceText.toDoubleOrNull() ?: -1.0
                                )
                            }
                            onSaveOrder(
                                editingOrder?.order?.id,
                                customerName,
                                customerMobile,
                                orderDateMillis,
                                notes,
                                drafts
                            ) {
                                resetForm()
                                onOrderSavedNavigate()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_order_button")
                    ) {
                        Text(
                            text = if (editingOrder != null) strings.updateOrder else strings.saveOrder,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showCustomerPicker) {
        AlertDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = { Text(strings.pickExistingCustomer) },
            text = {
                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(customers, key = { it.id }) { cust ->
                        Surface(
                            onClick = {
                                customerName = cust.name
                                customerMobile = cust.mobile
                                showCustomerPicker = false
                            },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(cust.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    cust.mobile,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomerPicker = false }) {
                    Text(strings.close)
                }
            }
        )
    }
}

@Composable
private fun OrderDetailsTab(
    orders: List<OrderWithItems>,
    products: List<ProductEntity>,
    onInspectOrder: (OrderWithItems) -> Unit,
    onEditOrder: (OrderWithItems) -> Unit,
    onDeleteOrder: (Long) -> Unit
) {
    val strings = LocalStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf(OrderDateFilter.ALL) }
    var sortOption by remember { mutableStateOf(OrderSortOption.NEWEST) }
    var isTableView by remember { mutableStateOf(true) }
    var productFilterName by remember { mutableStateOf<String?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showProductFilterMenu by remember { mutableStateOf(false) }
    var pendingDeleteOrder by remember { mutableStateOf<OrderWithItems?>(null) }

    val filteredOrders = remember(orders, searchQuery, dateFilter, sortOption, productFilterName) {
        val now = System.currentTimeMillis()
        val minDate = when (dateFilter) {
            OrderDateFilter.ALL -> 0L
            OrderDateFilter.TODAY -> startOfDayMillis(now)
            OrderDateFilter.WEEK -> startOfWeekMillis(now)
            OrderDateFilter.MONTH -> startOfMonthMillis(now)
        }
        val q = searchQuery.trim().lowercase()
        val filtered = orders.filter { owi ->
            val matchesDate = owi.order.orderDateMillis >= minDate
            val matchesProd = productFilterName == null || owi.items.any {
                it.productNameSnapshot.equals(productFilterName, ignoreCase = true)
            }
            val matchesSearch = q.isEmpty() ||
                owi.order.orderCode.lowercase().contains(q) ||
                owi.order.customerNameSnapshot.lowercase().contains(q) ||
                owi.order.customerMobileSnapshot.lowercase().contains(q) ||
                owi.items.any { it.productNameSnapshot.lowercase().contains(q) }
            matchesDate && matchesProd && matchesSearch
        }
        when (sortOption) {
            OrderSortOption.NEWEST -> filtered.sortedByDescending { it.order.orderDateMillis }
            OrderSortOption.OLDEST -> filtered.sortedBy { it.order.orderDateMillis }
            OrderSortOption.HIGH_AMOUNT -> filtered.sortedByDescending { it.order.totalAmount }
            OrderSortOption.LOW_AMOUNT -> filtered.sortedBy { it.order.totalAmount }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 1000.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Search + View Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.search) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = strings.search) },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("orders_search_input")
            )
            Surface(
                onClick = { isTableView = !isTableView },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .height(54.dp)
                    .testTag("toggle_order_view_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isTableView) Icons.Rounded.GridView else Icons.Rounded.TableChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = if (isTableView) strings.cardView else strings.tableView,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Filter & Sort Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OrderDateFilter.entries.forEach { f ->
                val label = when (f) {
                    OrderDateFilter.ALL -> strings.all
                    OrderDateFilter.TODAY -> strings.today
                    OrderDateFilter.WEEK -> strings.thisWeek
                    OrderDateFilter.MONTH -> strings.thisMonth
                }
                FilterChip(
                    selected = dateFilter == f,
                    onClick = { dateFilter = f },
                    label = { Text(label) }
                )
            }

            Box {
                FilterChip(
                    selected = productFilterName != null,
                    onClick = { showProductFilterMenu = true },
                    label = { Text(productFilterName ?: strings.productDetails) },
                    leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                DropdownMenu(
                    expanded = showProductFilterMenu,
                    onDismissRequest = { showProductFilterMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(strings.all) },
                        onClick = {
                            productFilterName = null
                            showProductFilterMenu = false
                        }
                    )
                    products.forEach { prod ->
                        DropdownMenuItem(
                            text = { Text(prod.name) },
                            onClick = {
                                productFilterName = prod.name
                                showProductFilterMenu = false
                            }
                        )
                    }
                }
            }

            Box {
                val sortLabel = when (sortOption) {
                    OrderSortOption.NEWEST -> strings.sortNewest
                    OrderSortOption.OLDEST -> strings.sortOldest
                    OrderSortOption.HIGH_AMOUNT -> strings.sortHighAmount
                    OrderSortOption.LOW_AMOUNT -> strings.sortLowAmount
                }
                FilterChip(
                    selected = false,
                    onClick = { showSortMenu = true },
                    label = { Text(sortLabel) }
                )
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    DropdownMenuItem(text = { Text(strings.sortNewest) }, onClick = { sortOption = OrderSortOption.NEWEST; showSortMenu = false })
                    DropdownMenuItem(text = { Text(strings.sortOldest) }, onClick = { sortOption = OrderSortOption.OLDEST; showSortMenu = false })
                    DropdownMenuItem(text = { Text(strings.sortHighAmount) }, onClick = { sortOption = OrderSortOption.HIGH_AMOUNT; showSortMenu = false })
                    DropdownMenuItem(text = { Text(strings.sortLowAmount) }, onClick = { sortOption = OrderSortOption.LOW_AMOUNT; showSortMenu = false })
                }
            }
        }

        // Totals strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${filteredOrders.size} ${strings.ordersCountLabel}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${formatKg(filteredOrders.sumOf { it.order.totalQuantityKg }, strings.unitKg)} • ${formatBdt(filteredOrders.sumOf { it.order.totalAmount })}",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (filteredOrders.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.ReceiptLong,
                title = strings.noDataTitle,
                subtitle = strings.noOrdersYet
            )
        } else if (isTableView) {
            // Excel-style horizontally scrollable sales table
            val hScroll = rememberScrollState()
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Fixed Table Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(hScroll)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableCellHeader(strings.orderId, 130)
                        TableCellHeader(strings.date, 98)
                        TableCellHeader(strings.customerInfo, 150)
                        TableCellHeader(strings.productDetails, 190)
                        TableCellHeader(strings.quantityKg, 92)
                        TableCellHeader(strings.unitPrice, 100)
                        TableCellHeader(strings.totalAmount, 108)
                        TableCellHeader(strings.actions, 96)
                    }
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filteredOrders, key = { "tbl_${it.order.id}" }) { owi ->
                            val o = owi.order
                            val productSummary = owi.items.joinToString(", ") { it.productNameSnapshot }
                            val avgOrSinglePrice = if (owi.items.size == 1) {
                                formatBdt(owi.items.first().pricePerKg)
                            } else {
                                "${owi.items.size} items"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(hScroll)
                                    .clickable { onInspectOrder(owi) }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TableCellBody(o.orderCode, 130, mono = true, bold = true)
                                TableCellBody(formatDate(o.orderDateMillis), 98)
                                TableCellBody("${o.customerNameSnapshot}\n${o.customerMobileSnapshot}", 150)
                                TableCellBody(productSummary, 190)
                                TableCellBody(formatKg(o.totalQuantityKg, strings.unitKg), 92, mono = true)
                                TableCellBody(avgOrSinglePrice, 100, mono = true)
                                TableCellBody(formatBdt(o.totalAmount), 108, mono = true, bold = true)
                                Row(modifier = Modifier.width(96.dp)) {
                                    IconButton(onClick = { onEditOrder(owi) }, modifier = Modifier.size(40.dp)) {
                                        Icon(Icons.Rounded.Edit, contentDescription = strings.edit, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { pendingDeleteOrder = owi }, modifier = Modifier.size(40.dp)) {
                                        Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredOrders, key = { "card_${it.order.id}" }) { owi ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInspectOrder(owi) },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = owi.order.orderCode,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = formatDate(owi.order.orderDateMillis),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${owi.order.customerNameSnapshot} • ${owi.order.customerMobileSnapshot}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            owi.items.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${item.productNameSnapshot} (${formatKg(item.quantityKg, strings.unitKg)} × ${formatBdt(item.pricePerKg)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatBdt(item.lineTotal),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                                    )
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${strings.totalAmount}: ${formatBdt(owi.order.totalAmount)}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row {
                                    IconButton(onClick = { onEditOrder(owi) }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = strings.edit)
                                    }
                                    IconButton(onClick = { pendingDeleteOrder = owi }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingDeleteOrder != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteOrder = null },
            title = { Text(strings.deleteOrderConfirmTitle) },
            text = { Text(strings.deleteOrderConfirmBody) },
            confirmButton = {
                TextButton(onClick = {
                    val id = pendingDeleteOrder!!.order.id
                    pendingDeleteOrder = null
                    onDeleteOrder(id)
                }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteOrder = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun TableCellHeader(text: String, widthDp: Int) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(widthDp.dp)
            .padding(horizontal = 6.dp)
    )
}

@Composable
private fun TableCellBody(text: String, widthDp: Int, mono: Boolean = false, bold: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = if (mono) JetBrainsMonoFamily else MaterialTheme.typography.bodySmall.fontFamily,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(widthDp.dp)
            .padding(horizontal = 6.dp)
    )
}

@Composable
fun OrderDetailDialog(
    orderWithItems: OrderWithItems,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSharePdf: () -> Unit
) {
    val strings = LocalStrings.current
    val order = orderWithItems.order
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(order.orderCode, style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily))
                Text(formatDate(order.orderDateMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${order.customerNameSnapshot} (${order.customerMobileSnapshot})",
                    style = MaterialTheme.typography.titleSmall
                )
                HorizontalDivider()
                orderWithItems.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "${formatKg(item.quantityKg, strings.unitKg)} × ${formatBdt(item.pricePerKg)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            formatBdt(item.lineTotal),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.totalWeight, style = MaterialTheme.typography.bodyMedium)
                    Text(formatKg(order.totalQuantityKg, strings.unitKg), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(strings.grandTotal, style = MaterialTheme.typography.titleMedium)
                    Text(
                        formatBdt(order.totalAmount),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (order.notes.isNotBlank()) {
                    Text("${strings.notes}: ${order.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onSharePdf) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportPdf)
                }
                TextButton(onClick = onEdit) { Text(strings.edit) }
                TextButton(onClick = { confirmDelete = true }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(strings.deleteOrderConfirmTitle) },
            text = { Text(strings.deleteOrderConfirmBody) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(strings.cancel) }
            }
        )
    }
}
