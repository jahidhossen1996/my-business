package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.db.CustomerSummary
import com.example.data.db.OrderWithItems
import com.example.data.db.PaymentEntity
import com.example.data.db.PaymentMethod
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatBdt
import com.example.ui.components.formatDate
import com.example.ui.components.formatKg
import com.example.ui.i18n.LocalStrings
import com.example.ui.state.BusinessUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentScreen(
    state: BusinessUiState,
    selectedSubTab: Int,
    prefilledCustomerId: Long?,
    editingPayment: PaymentEntity?,
    onSelectSubTab: (Int) -> Unit,
    onClearPrefilledCustomer: () -> Unit,
    onClearEditingPayment: () -> Unit,
    onSavePayment: (
        editingPaymentId: Long?,
        customerName: String,
        customerMobile: String,
        amount: Double,
        paymentDateMillis: Long,
        method: PaymentMethod,
        transactionId: String,
        notes: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onEditPayment: (PaymentEntity) -> Unit,
    onDeletePayment: (Long) -> Unit,
    onCollectPaymentForCustomer: (Long) -> Unit,
    onUpdateCustomer: (customerId: Long, name: String, mobile: String, address: String, notes: String, onSuccess: () -> Unit) -> Unit
) {
    val strings = LocalStrings.current

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedSubTab) {
            Tab(
                selected = selectedSubTab == 0,
                onClick = { onSelectSubTab(0) },
                text = { Text(strings.tabRecordPayment, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("payment_tab_add")
            )
            Tab(
                selected = selectedSubTab == 1,
                onClick = { onSelectSubTab(1) },
                text = { Text(strings.tabPaymentHistory, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("payment_tab_history")
            )
            Tab(
                selected = selectedSubTab == 2,
                onClick = { onSelectSubTab(2) },
                text = { Text(strings.tabCustomers, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.testTag("payment_tab_customers")
            )
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            when (selectedSubTab) {
                0 -> RecordPaymentTab(
                    customerSummaries = state.customerSummaries,
                    prefilledCustomerId = prefilledCustomerId,
                    editingPayment = editingPayment,
                    onClearPrefilledCustomer = onClearPrefilledCustomer,
                    onClearEditingPayment = onClearEditingPayment,
                    onSavePayment = onSavePayment,
                    onSavedNavigate = { onSelectSubTab(1) }
                )
                1 -> PaymentHistoryTab(
                    payments = state.payments,
                    onEditPayment = onEditPayment,
                    onDeletePayment = onDeletePayment
                )
                2 -> CustomersLedgerTab(
                    customerSummaries = state.customerSummaries,
                    orders = state.orders,
                    payments = state.payments,
                    onCollectPayment = onCollectPaymentForCustomer,
                    onUpdateCustomer = onUpdateCustomer
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecordPaymentTab(
    customerSummaries: List<CustomerSummary>,
    prefilledCustomerId: Long?,
    editingPayment: PaymentEntity?,
    onClearPrefilledCustomer: () -> Unit,
    onClearEditingPayment: () -> Unit,
    onSavePayment: (
        editingPaymentId: Long?,
        customerName: String,
        customerMobile: String,
        amount: Double,
        paymentDateMillis: Long,
        method: PaymentMethod,
        transactionId: String,
        notes: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onSavedNavigate: () -> Unit
) {
    val strings = LocalStrings.current

    var selectedCustomerId by remember { mutableStateOf<Long?>(null) }
    var customerDropdownExpanded by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var paymentDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var transactionId by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    fun resetForm() {
        selectedCustomerId = customerSummaries.firstOrNull { it.outstandingDue > 0 }?.customer?.id
            ?: customerSummaries.firstOrNull()?.customer?.id
        amountText = ""
        paymentDateMillis = System.currentTimeMillis()
        selectedMethod = PaymentMethod.CASH
        transactionId = ""
        notes = ""
    }

    LaunchedEffect(editingPayment?.id, prefilledCustomerId, customerSummaries.size) {
        if (editingPayment != null) {
            selectedCustomerId = editingPayment.customerId
            amountText = editingPayment.amount.toString()
            paymentDateMillis = editingPayment.paymentDateMillis
            selectedMethod = PaymentMethod.fromCode(editingPayment.method)
            transactionId = editingPayment.transactionId
            notes = editingPayment.notes
        } else if (prefilledCustomerId != null) {
            selectedCustomerId = prefilledCustomerId
            val summary = customerSummaries.firstOrNull { it.customer.id == prefilledCustomerId }
            if (summary != null && summary.outstandingDue > 0) {
                amountText = summary.outstandingDue.toString()
            }
            onClearPrefilledCustomer()
        } else if (selectedCustomerId == null && customerSummaries.isNotEmpty()) {
            resetForm()
        }
    }

    val selectedSummary = customerSummaries.firstOrNull { it.customer.id == selectedCustomerId }
    val effectivePaidBeforeThis = if (selectedSummary != null) {
        if (editingPayment != null && editingPayment.customerId == selectedSummary.customer.id) {
            (selectedSummary.totalPaid - editingPayment.amount).coerceAtLeast(0.0)
        } else {
            selectedSummary.totalPaid
        }
    } else 0.0
    val maxPayable = if (selectedSummary != null) {
        (selectedSummary.totalBilled - effectivePaidBeforeThis).coerceAtLeast(0.0)
    } else 0.0
    val enteredAmount = amountText.toDoubleOrNull() ?: 0.0
    val afterPaymentDue = (maxPayable - enteredAmount).coerceAtLeast(0.0)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (editingPayment != null) {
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
                            text = "${strings.editingPaymentBanner}: ${editingPayment.customerNameSnapshot}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        TextButton(onClick = {
                            onClearEditingPayment()
                            resetForm()
                        }) {
                            Text(strings.cancelEdit)
                        }
                    }
                }
            }
        }

        if (customerSummaries.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.People,
                    title = strings.noDataTitle,
                    subtitle = strings.noOrdersYet
                )
            }
        } else {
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
                        ExposedDropdownMenuBox(
                            expanded = customerDropdownExpanded,
                            onExpandedChange = { customerDropdownExpanded = !customerDropdownExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedSummary?.let {
                                    "${it.customer.name} (${it.customer.mobile})"
                                } ?: strings.selectCustomer,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(strings.selectCustomer) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                                    .testTag("payment_customer_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = customerDropdownExpanded,
                                onDismissRequest = { customerDropdownExpanded = false }
                            ) {
                                customerSummaries.forEach { summary ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(summary.customer.name, fontWeight = FontWeight.Medium)
                                                    Text(
                                                        summary.customer.mobile,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
                                                    )
                                                }
                                                Text(
                                                    text = formatBdt(summary.outstandingDue),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                                    color = if (summary.outstandingDue > 0) SemanticWarning else SemanticSuccess
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedCustomerId = summary.customer.id
                                            customerDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        if (selectedSummary != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(strings.totalBilled, style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            formatBdt(selectedSummary.totalBilled),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                                        )
                                    }
                                    Column {
                                        Text(strings.totalPaid, style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            formatBdt(effectivePaidBeforeThis),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            color = SemanticSuccess
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(strings.remainingDue, style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            formatBdt(maxPayable),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (maxPayable > 0) SemanticWarning else SemanticSuccess
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it },
                            label = { Text(strings.paymentAmount) },
                            supportingText = {
                                if (selectedSummary != null) {
                                    val isOver = enteredAmount > maxPayable + 0.01
                                    Text(
                                        text = if (isOver) {
                                            "${strings.maxPayableHint}: ${formatBdt(maxPayable)}"
                                        } else {
                                            "${strings.maxPayableHint}: ${formatBdt(maxPayable)} • ${strings.remainingDue}: ${formatBdt(afterPaymentDue)}"
                                        },
                                        color = if (isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            trailingIcon = {
                                if (maxPayable > 0) {
                                    TextButton(onClick = { amountText = maxPayable.toString() }) {
                                        Text("MAX")
                                    }
                                }
                            },
                            isError = enteredAmount > maxPayable + 0.01,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("payment_amount_input")
                        )

                        DatePickerField(
                            label = strings.paymentDate,
                            dateMillis = paymentDateMillis,
                            onDateSelected = { paymentDateMillis = it },
                            testTag = "payment_date_picker"
                        )

                        Text(strings.paymentMethod, style = MaterialTheme.typography.titleSmall)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PaymentMethod.entries.forEach { method ->
                                FilterChip(
                                    selected = selectedMethod == method,
                                    onClick = { selectedMethod = method },
                                    label = { Text(strings.paymentMethodLabel(method)) },
                                    modifier = Modifier.testTag("payment_method_${method.code.lowercase()}")
                                )
                            }
                        }

                        OutlinedTextField(
                            value = transactionId,
                            onValueChange = { transactionId = it },
                            label = { Text(strings.transactionId) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("payment_tx_input")
                        )

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(strings.notes) },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("payment_notes_input")
                        )

                        Button(
                            onClick = {
                                val cust = selectedSummary?.customer
                                onSavePayment(
                                    editingPayment?.id,
                                    cust?.name ?: "",
                                    cust?.mobile ?: "",
                                    amountText.toDoubleOrNull() ?: -1.0,
                                    paymentDateMillis,
                                    selectedMethod,
                                    transactionId,
                                    notes
                                ) {
                                    resetForm()
                                    onSavedNavigate()
                                }
                            },
                            enabled = selectedSummary != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_payment_button")
                        ) {
                            Text(
                                text = if (editingPayment != null) strings.updatePayment else strings.savePayment,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentHistoryTab(
    payments: List<PaymentEntity>,
    onEditPayment: (PaymentEntity) -> Unit,
    onDeletePayment: (Long) -> Unit
) {
    val strings = LocalStrings.current
    var search by remember { mutableStateOf("") }
    var methodFilter by remember { mutableStateOf<PaymentMethod?>(null) }
    var pendingDelete by remember { mutableStateOf<PaymentEntity?>(null) }

    val filtered = remember(payments, search, methodFilter) {
        val q = search.trim().lowercase()
        payments.filter { p ->
            val matchMethod = methodFilter == null || p.method.equals(methodFilter!!.code, ignoreCase = true)
            val matchSearch = q.isEmpty() ||
                p.customerNameSnapshot.lowercase().contains(q) ||
                p.customerMobileSnapshot.lowercase().contains(q) ||
                p.transactionId.lowercase().contains(q)
            matchMethod && matchSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text(strings.search) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = strings.search) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = methodFilter == null,
                onClick = { methodFilter = null },
                label = { Text(strings.all) }
            )
            PaymentMethod.entries.forEach { method ->
                FilterChip(
                    selected = methodFilter == method,
                    onClick = { methodFilter = method },
                    label = { Text(strings.paymentMethodLabel(method)) }
                )
            }
        }

        if (filtered.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Payments,
                title = strings.noDataTitle,
                subtitle = strings.noPaymentsYet
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { pay ->
                    val method = PaymentMethod.fromCode(pay.method)
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${pay.customerNameSnapshot} (${pay.customerMobileSnapshot})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${strings.paymentMethodLabel(method)} • ${formatDate(pay.paymentDateMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (pay.transactionId.isNotBlank()) {
                                    Text(
                                        text = "TX: ${pay.transactionId}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (pay.notes.isNotBlank()) {
                                    Text(pay.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatBdt(pay.amount),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SemanticSuccess
                                )
                                Row {
                                    IconButton(onClick = { onEditPayment(pay) }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = strings.edit)
                                    }
                                    IconButton(onClick = { pendingDelete = pay }) {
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

    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(strings.delete) },
            text = { Text(strings.deletePaymentConfirm) },
            confirmButton = {
                TextButton(onClick = {
                    val id = pendingDelete!!.id
                    pendingDelete = null
                    onDeletePayment(id)
                }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun CustomersLedgerTab(
    customerSummaries: List<CustomerSummary>,
    orders: List<OrderWithItems>,
    payments: List<PaymentEntity>,
    onCollectPayment: (Long) -> Unit,
    onUpdateCustomer: (customerId: Long, name: String, mobile: String, address: String, notes: String, onSuccess: () -> Unit) -> Unit
) {
    val strings = LocalStrings.current
    var search by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf<CustomerSummary?>(null) }
    var editingCustomer by remember { mutableStateOf<CustomerSummary?>(null) }

    val filtered = remember(customerSummaries, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) customerSummaries
        else customerSummaries.filter {
            it.customer.name.lowercase().contains(q) || it.customer.mobile.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text(strings.search) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = strings.search) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("customers_search_input")
        )

        if (filtered.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.People,
                title = strings.noDataTitle,
                subtitle = strings.noOrdersYet
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.customer.id }) { summary ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedCustomer = summary },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(summary.customer.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${summary.customer.mobile} • ${summary.orderCount} ${strings.ordersCountLabel} (${formatKg(summary.totalQuantityKg, strings.unitKg)})",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (summary.outstandingDue > 0) {
                                    OutlinedButton(onClick = { onCollectPayment(summary.customer.id) }) {
                                        Text(strings.collectPayment, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${strings.totalBilled}: ${formatBdt(summary.totalBilled)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily)
                                )
                                Text(
                                    "${strings.totalPaid}: ${formatBdt(summary.totalPaid)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    color = SemanticSuccess
                                )
                                Text(
                                    "${strings.remainingDue}: ${formatBdt(summary.outstandingDue)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (summary.outstandingDue > 0) SemanticDanger else SemanticSuccess
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedCustomer != null) {
        val current = customerSummaries.firstOrNull { it.customer.id == selectedCustomer!!.customer.id } ?: selectedCustomer!!
        val custOrders = orders.filter { it.order.customerId == current.customer.id }
        val custPayments = payments.filter { it.customerId == current.customer.id }

        AlertDialog(
            onDismissRequest = { selectedCustomer = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(current.customer.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            current.customer.mobile,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { editingCustomer = current }) {
                        Icon(Icons.Rounded.Edit, contentDescription = strings.editCustomer)
                    }
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${strings.totalBilled}: ${formatBdt(current.totalBilled)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily))
                                Text("${strings.totalPaid}: ${formatBdt(current.totalPaid)}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), color = SemanticSuccess)
                                Text("${strings.remainingDue}: ${formatBdt(current.outstandingDue)}", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = SemanticWarning)
                            }
                        }
                    }

                    item {
                        Text("${strings.purchaseHistory} (${custOrders.size})", style = MaterialTheme.typography.titleSmall)
                    }
                    items(custOrders, key = { "cust_ord_${it.order.id}" }) { owi ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${owi.order.orderCode} (${formatDate(owi.order.orderDateMillis)})", style = MaterialTheme.typography.bodySmall)
                            Text(formatBdt(owi.order.totalAmount), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily))
                        }
                    }

                    item {
                        Spacer(Modifier.height(4.dp))
                        Text("${strings.paymentHistory} (${custPayments.size})", style = MaterialTheme.typography.titleSmall)
                    }
                    items(custPayments, key = { "cust_pay_${it.id}" }) { pay ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${pay.method} (${formatDate(pay.paymentDateMillis)})", style = MaterialTheme.typography.bodySmall)
                            Text(formatBdt(pay.amount), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily), color = SemanticSuccess)
                        }
                    }
                }
            },
            confirmButton = {
                if (current.outstandingDue > 0) {
                    Button(onClick = {
                        val id = current.customer.id
                        selectedCustomer = null
                        onCollectPayment(id)
                    }) {
                        Text(strings.collectPayment)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedCustomer = null }) { Text(strings.close) }
            }
        )
    }

    if (editingCustomer != null) {
        val c = editingCustomer!!.customer
        var name by remember { mutableStateOf(c.name) }
        var mobile by remember { mutableStateOf(c.mobile) }
        var address by remember { mutableStateOf(c.address) }
        var notes by remember { mutableStateOf(c.notes) }

        AlertDialog(
            onDismissRequest = { editingCustomer = null },
            title = { Text(strings.editCustomer) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.customerName) }, singleLine = true)
                    OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text(strings.mobileNumber) }, singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(strings.customerAddress) }, singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(strings.notes) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateCustomer(c.id, name, mobile, address, notes) {
                        editingCustomer = null
                    }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { editingCustomer = null }) { Text(strings.cancel) }
            }
        )
    }
}
