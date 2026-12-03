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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.db.ProductEntity
import com.example.data.db.StockAdjustmentEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatBdt
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatKg
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

@Composable
fun ProductsInventoryTab(
    products: List<ProductEntity>,
    stockAdjustments: List<StockAdjustmentEntity>,
    onSaveProduct: (editingId: Long?, name: String, category: String, price: Double, stock: Double, threshold: Double, onSuccess: () -> Unit) -> Unit,
    onDeleteProduct: (Long) -> Unit,
    onAdjustStock: (productId: Long, deltaKg: Double, isRestock: Boolean, notes: String, onSuccess: () -> Unit) -> Unit
) {
    val strings = LocalStrings.current
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showHistory by remember { mutableStateOf(false) }

    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showProductDialog by remember { mutableStateOf(false) }
    var adjustingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var pendingDeleteProduct by remember { mutableStateOf<ProductEntity?>(null) }

    val categories = remember(products) {
        products.map { it.category }.distinct().sorted()
    }

    val filteredProducts = remember(products, search, selectedCategory) {
        val q = search.trim().lowercase()
        products.filter { p ->
            (selectedCategory == null || p.category == selectedCategory) &&
                (q.isEmpty() || p.name.lowercase().contains(q) || p.category.lowercase().contains(q))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 900.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(strings.search) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = strings.search) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { showHistory = !showHistory },
                modifier = Modifier
                    .height(54.dp)
                    .testTag("toggle_stock_history_button")
            ) {
                Icon(Icons.Rounded.History, contentDescription = strings.adjustmentHistory, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (showHistory) strings.inventory else strings.adjustmentHistory)
            }
            Button(
                onClick = {
                    editingProduct = null
                    showProductDialog = true
                },
                modifier = Modifier
                    .height(54.dp)
                    .testTag("add_product_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = strings.addProduct, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.addProduct)
            }
        }

        if (!showHistory) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("${strings.all} (${products.size})") }
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }

            if (filteredProducts.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.Inventory2,
                    title = strings.noDataTitle,
                    subtitle = strings.noDataSubtitle
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredProducts, key = { it.id }) { prod ->
                        val isOut = prod.stockKg <= 0.0
                        val isLow = prod.stockKg > 0.0 && prod.stockKg <= prod.lowStockThresholdKg
                        val badgeColor = when {
                            isOut -> SemanticDanger
                            isLow -> SemanticWarning
                            else -> SemanticSuccess
                        }
                        val badgeLabel = when {
                            isOut -> strings.outOfStockBadge
                            isLow -> strings.lowStockBadge
                            else -> strings.inStockBadge
                        }

                        Card(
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
                                        Text(
                                            text = prod.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${prod.category} • ${formatBdt(prod.defaultPricePerKg)}/${prod.unit}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = badgeColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${strings.availableStockLabel}: ${formatKg(prod.stockKg, prod.unit)}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = badgeColor
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        OutlinedButton(
                                            onClick = { adjustingProduct = prod },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.adjustStock, style = MaterialTheme.typography.labelMedium)
                                        }
                                        IconButton(onClick = {
                                            editingProduct = prod
                                            showProductDialog = true
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = strings.edit)
                                        }
                                        IconButton(onClick = { pendingDeleteProduct = prod }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (stockAdjustments.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.History,
                    title = strings.noDataTitle,
                    subtitle = strings.noDataSubtitle
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(stockAdjustments, key = { it.id }) { adj ->
                        val positive = adj.deltaKg >= 0
                        Card(
                            shape = MaterialTheme.shapes.small,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(adj.productNameSnapshot, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${adj.reason} • ${formatDateTime(adj.timestampMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (adj.notes.isNotBlank()) {
                                        Text(adj.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${if (positive) "+" else ""}${formatKg(adj.deltaKg)}",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (positive) SemanticSuccess else SemanticDanger
                                    )
                                    Text(
                                        text = "→ ${formatKg(adj.resultingStockKg)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProductDialog) {
        ProductEditorDialog(
            existing = editingProduct,
            existingCategories = categories.ifEmpty { listOf("Dates") },
            onDismiss = { showProductDialog = false },
            onSave = { name, cat, price, stock, threshold ->
                onSaveProduct(editingProduct?.id, name, cat, price, stock, threshold) {
                    showProductDialog = false
                }
            }
        )
    }

    if (adjustingProduct != null) {
        StockAdjustDialog(
            product = adjustingProduct!!,
            onDismiss = { adjustingProduct = null },
            onAdjust = { delta, isRestock, notes ->
                onAdjustStock(adjustingProduct!!.id, delta, isRestock, notes) {
                    adjustingProduct = null
                }
            }
        )
    }

    if (pendingDeleteProduct != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteProduct = null },
            title = { Text(pendingDeleteProduct!!.name) },
            text = { Text(strings.deleteProductConfirm) },
            confirmButton = {
                TextButton(onClick = {
                    val id = pendingDeleteProduct!!.id
                    pendingDeleteProduct = null
                    onDeleteProduct(id)
                }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProduct = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductEditorDialog(
    existing: ProductEntity?,
    existingCategories: List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, category: String, price: Double, stock: Double, threshold: Double) -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: existingCategories.firstOrNull() ?: "Dates") }
    var customCategoryMode by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var priceText by remember { mutableStateOf(existing?.defaultPricePerKg?.takeIf { it > 0 }?.toString() ?: "") }
    var stockText by remember { mutableStateOf(existing?.stockKg?.toString() ?: "0") }
    var thresholdText by remember { mutableStateOf(existing?.lowStockThresholdKg?.toString() ?: "10") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing != null) strings.editProduct else strings.addProduct) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.productName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (customCategoryMode) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(strings.category) },
                        singleLine = true,
                        trailingIcon = {
                            TextButton(onClick = { customCategoryMode = false }) { Text("List") }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ExposedDropdownMenuBox(
                        expanded = categoryExpanded,
                        onExpandedChange = { categoryExpanded = !categoryExpanded }
                    ) {
                        OutlinedTextField(
                            value = category,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.category) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false }
                        ) {
                            existingCategories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat) },
                                    onClick = {
                                        category = cat
                                        categoryExpanded = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(strings.addNewCategory, color = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    category = ""
                                    customCategoryMode = true
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text(strings.defaultPricePerKg) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = stockText,
                    onValueChange = { stockText = it },
                    label = { Text(strings.currentStockKg) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it },
                    label = { Text(strings.lowStockThresholdKg) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    name,
                    category,
                    priceText.toDoubleOrNull() ?: 0.0,
                    stockText.toDoubleOrNull() ?: 0.0,
                    thresholdText.toDoubleOrNull() ?: 10.0
                )
            }) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun StockAdjustDialog(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onAdjust: (deltaKg: Double, isRestock: Boolean, notes: String) -> Unit
) {
    val strings = LocalStrings.current
    var isRestock by remember { mutableStateOf(true) }
    var amountText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.adjustStock}: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${strings.availableStockLabel}: ${formatKg(product.stockKg, product.unit)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isRestock,
                        onClick = { isRestock = true },
                        label = { Text(strings.restockAdd) }
                    )
                    FilterChip(
                        selected = !isRestock,
                        onClick = { isRestock = false },
                        label = { Text(strings.deductStock) }
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(strings.quantityKg) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.notes) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onAdjust(amountText.toDoubleOrNull() ?: -1.0, isRestock, notes)
            }) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
