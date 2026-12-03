package com.example.ui.state

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MyBusinessApp
import com.example.data.db.CustomerSummary
import com.example.data.db.OrderWithItems
import com.example.data.db.PaymentEntity
import com.example.data.db.PaymentMethod
import com.example.data.db.ProductEntity
import com.example.data.db.StockAdjustmentEntity
import com.example.data.export.ExportManager
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppSettings
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.ThemeMode
import com.example.data.repository.BusinessError
import com.example.data.repository.BusinessRepository
import com.example.data.repository.OperationResult
import com.example.data.repository.OrderLineDraft
import com.example.notifications.BusinessNotificationHelper
import com.example.ui.i18n.stringsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class MainTab(val route: String) {
    HOME("home"),
    ITEMS("items"),
    PAYMENT("payment"),
    DASHBOARD("dashboard"),
    SETTINGS("settings")
}

sealed class UiEvent {
    data class Message(val text: String, val isError: Boolean = false) : UiEvent()
    data class ShareFile(val file: File, val mimeType: String, val title: String) : UiEvent()
}

data class BusinessUiState(
    val settings: AppSettings = AppSettings(),
    val activeProducts: List<ProductEntity> = emptyList(),
    val allProducts: List<ProductEntity> = emptyList(),
    val orders: List<OrderWithItems> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val customerSummaries: List<CustomerSummary> = emptyList(),
    val stockAdjustments: List<StockAdjustmentEntity> = emptyList(),
    val isLocked: Boolean = false
) {
    val totalSales: Double get() = orders.sumOf { it.order.totalAmount }
    val totalOrdersCount: Int get() = orders.size
    val totalPaymentsAmount: Double get() = payments.sumOf { it.amount }
    val totalOutstandingDues: Double get() = customerSummaries.sumOf { it.outstandingDue }
    val lowStockProducts: List<ProductEntity>
        get() = activeProducts.filter { it.stockKg <= it.lowStockThresholdKg }
}

class BusinessViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MyBusinessApp
    private val repository: BusinessRepository = app.repository
    private val settingsRepo: SettingsRepository = app.settingsRepository

    private val _isUnlockedThisSession = MutableStateFlow(false)
    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    // Navigation & sub-tab triggers so Home/Customer screens can deep-link cleanly
    private val _selectedItemsSubTab = MutableStateFlow(0) // 0=Add Order, 1=Order Details, 2=Products & Stock
    val selectedItemsSubTab: StateFlow<Int> = _selectedItemsSubTab.asStateFlow()

    private val _editingOrder = MutableStateFlow<OrderWithItems?>(null)
    val editingOrder: StateFlow<OrderWithItems?> = _editingOrder.asStateFlow()

    private val _selectedPaymentSubTab = MutableStateFlow(0) // 0=Add Payment, 1=History, 2=Customers
    val selectedPaymentSubTab: StateFlow<Int> = _selectedPaymentSubTab.asStateFlow()

    private val _prefilledPaymentCustomerId = MutableStateFlow<Long?>(null)
    val prefilledPaymentCustomerId: StateFlow<Long?> = _prefilledPaymentCustomerId.asStateFlow()

    private val _editingPayment = MutableStateFlow<PaymentEntity?>(null)
    val editingPayment: StateFlow<PaymentEntity?> = _editingPayment.asStateFlow()

    val uiState: StateFlow<BusinessUiState> = combine(
        settingsRepo.settingsFlow,
        repository.activeProductsFlow,
        repository.allProductsFlow,
        repository.ordersWithItemsFlow,
        repository.paymentsFlow,
        repository.customerSummariesFlow,
        repository.stockAdjustmentsFlow,
        _isUnlockedThisSession
    ) { values ->
        val settings = values[0] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val activeProducts = values[1] as List<ProductEntity>
        @Suppress("UNCHECKED_CAST")
        val allProducts = values[2] as List<ProductEntity>
        @Suppress("UNCHECKED_CAST")
        val orders = values[3] as List<OrderWithItems>
        @Suppress("UNCHECKED_CAST")
        val payments = values[4] as List<PaymentEntity>
        @Suppress("UNCHECKED_CAST")
        val customerSummaries = values[5] as List<CustomerSummary>
        @Suppress("UNCHECKED_CAST")
        val adjustments = values[6] as List<StockAdjustmentEntity>
        val unlocked = values[7] as Boolean

        BusinessUiState(
            settings = settings,
            activeProducts = activeProducts,
            allProducts = allProducts,
            orders = orders,
            payments = payments,
            customerSummaries = customerSummaries,
            stockAdjustments = adjustments,
            isLocked = settings.pinEnabled && !unlocked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BusinessUiState()
    )

    fun setItemsSubTab(index: Int) {
        _selectedItemsSubTab.value = index.coerceIn(0, 2)
    }

    fun setPaymentSubTab(index: Int) {
        _selectedPaymentSubTab.value = index.coerceIn(0, 2)
    }

    fun startEditOrder(order: OrderWithItems) {
        _editingOrder.value = order
        _selectedItemsSubTab.value = 0
    }

    fun clearEditingOrder() {
        _editingOrder.value = null
    }

    fun startCollectPaymentForCustomer(customerId: Long) {
        _editingPayment.value = null
        _prefilledPaymentCustomerId.value = customerId
        _selectedPaymentSubTab.value = 0
    }

    fun clearPrefilledPaymentCustomer() {
        _prefilledPaymentCustomerId.value = null
    }

    fun startEditPayment(payment: PaymentEntity) {
        _editingPayment.value = payment
        _prefilledPaymentCustomerId.value = payment.customerId
        _selectedPaymentSubTab.value = 0
    }

    fun clearEditingPayment() {
        _editingPayment.value = null
    }

    fun verifyAndUnlock(pin: String): Boolean {
        val ok = SettingsRepository.verifyPin(pin, uiState.value.settings.pinHash)
        if (ok) {
            _isUnlockedThisSession.value = true
        }
        return ok
    }

    private suspend fun emitMessage(text: String, isError: Boolean = false) {
        _events.emit(UiEvent.Message(text, isError))
    }

    fun saveOrder(
        editingOrderId: Long?,
        customerName: String,
        customerMobile: String,
        orderDateMillis: Long,
        notes: String,
        lines: List<OrderLineDraft>,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            when (val res = repository.saveOrder(editingOrderId, customerName, customerMobile, orderDateMillis, notes, lines)) {
                is OperationResult.Success -> {
                    _editingOrder.value = null
                    emitMessage(strings.orderSavedMsg)
                    checkAndNotifyLowStock()
                    onSuccess()
                }
                is OperationResult.Error -> {
                    emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
                }
            }
        }
    }

    fun deleteOrder(orderId: Long) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            when (val res = repository.deleteOrder(orderId)) {
                is OperationResult.Success -> emitMessage(strings.orderDeletedMsg)
                is OperationResult.Error -> emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
            }
        }
    }

    fun saveProduct(
        editingProductId: Long?,
        name: String,
        category: String,
        defaultPricePerKg: Double,
        stockKg: Double,
        lowStockThresholdKg: Double,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            when (val res = repository.saveProduct(
                editingProductId, name, category, defaultPricePerKg, stockKg, lowStockThresholdKg
            )) {
                is OperationResult.Success -> {
                    emitMessage(strings.productSavedMsg)
                    onSuccess()
                }
                is OperationResult.Error -> {
                    emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
                }
            }
        }
    }

    fun deleteProduct(productId: Long) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            when (val res = repository.deleteProduct(productId)) {
                is OperationResult.Success -> emitMessage(strings.productDeletedMsg)
                is OperationResult.Error -> emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
            }
        }
    }

    fun adjustStock(productId: Long, deltaKg: Double, isRestock: Boolean, notes: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            when (val res = repository.adjustStock(productId, deltaKg, isRestock, notes)) {
                is OperationResult.Success -> {
                    emitMessage(strings.stockAdjustedMsg)
                    checkAndNotifyLowStock()
                    onSuccess()
                }
                is OperationResult.Error -> {
                    emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
                }
            }
        }
    }

    fun savePayment(
        editingPaymentId: Long?,
        customerName: String,
        customerMobile: String,
        amount: Double,
        paymentDateMillis: Long,
        method: PaymentMethod,
        transactionId: String,
        notes: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            when (val res = repository.savePayment(
                editingPaymentId = editingPaymentId,
                customerName = customerName,
                customerMobile = customerMobile,
                amount = amount,
                paymentDateMillis = paymentDateMillis,
                method = method,
                transactionId = transactionId,
                notes = notes
            )) {
                is OperationResult.Success -> {
                    _editingPayment.value = null
                    _prefilledPaymentCustomerId.value = null
                    emitMessage(strings.paymentSavedMsg)
                    onSuccess()
                }
                is OperationResult.Error -> {
                    emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
                }
            }
        }
    }

    fun deletePayment(paymentId: Long) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            when (val res = repository.deletePayment(paymentId)) {
                is OperationResult.Success -> emitMessage(strings.paymentDeletedMsg)
                is OperationResult.Error -> emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
            }
        }
    }

    fun updateCustomer(customerId: Long, name: String, mobile: String, address: String, notes: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            when (val res = repository.updateCustomerDetails(customerId, name, mobile, address, notes)) {
                is OperationResult.Success -> {
                    emitMessage(strings.save)
                    onSuccess()
                }
                is OperationResult.Error -> emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepo.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun saveBusinessProfile(name: String, phone: String, address: String) {
        viewModelScope.launch {
            settingsRepo.updateBusinessProfile(name, phone, address)
            emitMessage(stringsFor(uiState.value.settings.language).profileSavedMsg)
        }
    }

    fun setPin(pin: String) {
        viewModelScope.launch {
            settingsRepo.setPin(pin)
            _isUnlockedThisSession.value = true
            emitMessage(stringsFor(uiState.value.settings.language).pinSavedMsg)
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            settingsRepo.disablePin()
            _isUnlockedThisSession.value = true
        }
    }

    fun setLowStockAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setLowStockAlertsEnabled(enabled) }
    }

    fun setDailyReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDailyReminderEnabled(enabled) }
    }

    fun clearBusinessRecords(keepProducts: Boolean) {
        viewModelScope.launch {
            repository.clearBusinessRecords(keepProducts)
            emitMessage(stringsFor(uiState.value.settings.language).dataClearedMsg)
        }
    }

    fun exportJsonBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            try {
                val json = withContext(Dispatchers.IO) {
                    repository.exportToJson(uiState.value.settings)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Cannot open output stream")
                }
                emitMessage(strings.backupExportedMsg)
            } catch (e: Exception) {
                emitMessage(strings.errorMessage(BusinessError.UNKNOWN_ERROR, e.message.orEmpty()), isError = true)
            }
        }
    }

    fun restoreJsonBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            try {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot read file")
                }
                when (val res = withContext(Dispatchers.IO) {
                    repository.importFromJson(json) { name, phone, address ->
                        settingsRepo.restoreProfileSettings(name, phone, address)
                    }
                }) {
                    is OperationResult.Success -> {
                        val s = res.data
                        emitMessage("${strings.backupRestoredMsg}: ${s.ordersCount} orders, ${s.paymentsCount} payments")
                    }
                    is OperationResult.Error -> {
                        emitMessage(strings.errorMessage(res.errorCode, res.detail), isError = true)
                    }
                }
            } catch (e: Exception) {
                emitMessage(strings.errorMessage(BusinessError.INVALID_BACKUP_FORMAT, e.message.orEmpty()), isError = true)
            }
        }
    }

    fun exportOrdersCsv(context: Context, uri: Uri) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            try {
                val orders = uiState.value.orders
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ExportManager.writeOrdersCsv(out, orders)
                    } ?: throw IllegalStateException("Cannot open output stream")
                }
                emitMessage(strings.csvExportedMsg)
            } catch (e: Exception) {
                emitMessage(strings.errorMessage(BusinessError.UNKNOWN_ERROR, e.message.orEmpty()), isError = true)
            }
        }
    }

    fun exportPaymentsCsv(context: Context, uri: Uri) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            try {
                val payments = uiState.value.payments
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ExportManager.writePaymentsCsv(out, payments)
                    } ?: throw IllegalStateException("Cannot open output stream")
                }
                emitMessage(strings.csvExportedMsg)
            } catch (e: Exception) {
                emitMessage(strings.errorMessage(BusinessError.UNKNOWN_ERROR, e.message.orEmpty()), isError = true)
            }
        }
    }

    fun exportFullBusinessPdf(context: Context, uri: Uri) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            try {
                val state = uiState.value
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ExportManager.writeBusinessReportPdf(
                            out,
                            state.settings,
                            state.orders,
                            state.payments,
                            state.customerSummaries
                        )
                    } ?: throw IllegalStateException("Cannot open output stream")
                }
                emitMessage(strings.pdfExportedMsg)
            } catch (e: Exception) {
                emitMessage(strings.errorMessage(BusinessError.UNKNOWN_ERROR, e.message.orEmpty()), isError = true)
            }
        }
    }

    fun shareOrderInvoicePdf(context: Context, order: OrderWithItems) {
        viewModelScope.launch {
            val strings = stringsFor(uiState.value.settings.language)
            try {
                val settings = uiState.value.settings
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val f = File(dir, "${order.order.orderCode}.pdf")
                    f.outputStream().use { out ->
                        ExportManager.writeOrderInvoicePdf(out, settings, order)
                    }
                    f
                }
                _events.emit(UiEvent.ShareFile(file, "application/pdf", order.order.orderCode))
            } catch (e: Exception) {
                emitMessage(strings.errorMessage(BusinessError.UNKNOWN_ERROR, e.message.orEmpty()), isError = true)
            }
        }
    }

    private suspend fun checkAndNotifyLowStock() {
        val settings = settingsRepo.settingsFlow.first()
        if (!settings.lowStockAlertsEnabled) return
        val products = repository.activeProductsFlow.first()
        val low = products.filter { it.stockKg <= it.lowStockThresholdKg }
        if (low.isNotEmpty()) {
            val strings = stringsFor(settings.language)
            val names = low.take(3).joinToString(", ") { it.name }
            BusinessNotificationHelper.sendLowStockAlert(
                app,
                "${low.size} ${strings.lowStockAlertBanner}",
                names
            )
        }
    }
}
