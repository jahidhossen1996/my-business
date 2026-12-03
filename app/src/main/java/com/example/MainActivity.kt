package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.db.OrderWithItems
import com.example.ui.components.PinLockOverlay
import com.example.ui.i18n.LocalStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ItemsScreen
import com.example.ui.screens.PaymentScreen
import com.example.ui.screens.SellDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.state.BusinessViewModel
import com.example.ui.state.MainTab
import com.example.ui.state.UiEvent
import com.example.ui.theme.MyBusinessTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyBusinessAppRoot()
        }
    }
}

private data class NavItemSpec(
    val tab: MainTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyBusinessAppRoot(
    viewModel: BusinessViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val itemsSubTab by viewModel.selectedItemsSubTab.collectAsStateWithLifecycle()
    val editingOrder by viewModel.editingOrder.collectAsStateWithLifecycle()
    val paymentSubTab by viewModel.selectedPaymentSubTab.collectAsStateWithLifecycle()
    val prefilledPaymentCustId by viewModel.prefilledPaymentCustomerId.collectAsStateWithLifecycle()
    val editingPayment by viewModel.editingPayment.collectAsStateWithLifecycle()

    val strings = stringsFor(state.settings.language)
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var inspectedOrder by remember { mutableStateOf<OrderWithItems?>(null) }

    val dateStamp = remember { SimpleDateFormat("yyyyMMdd_HHmm", Locale.US) }

    // SAF Launchers for Backup / Restore / CSV / PDF
    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportJsonBackup(context, it) } }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.restoreJsonBackup(context, it) } }

    val exportOrdersCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let { viewModel.exportOrdersCsv(context, it) } }

    val exportPaymentsCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let { viewModel.exportPaymentsCsv(context, it) } }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let { viewModel.exportFullBusinessPdf(context, it) } }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Message -> {
                    snackbarHostState.showSnackbar(event.text)
                }
                is UiEvent.ShareFile -> {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        event.file
                    )
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, event.title)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, event.title))
                }
            }
        }
    }

    BackHandler(enabled = currentTab != MainTab.HOME && !state.isLocked) {
        currentTab = MainTab.HOME
    }

    MyBusinessTheme(
        themeMode = state.settings.themeMode,
        language = state.settings.language
    ) {
        CompositionLocalProvider(LocalStrings provides strings) {
            if (state.isLocked) {
                PinLockOverlay(
                    businessName = state.settings.businessName,
                    onVerifyPin = viewModel::verifyAndUnlock
                )
            } else {
                val navItems = listOf(
                    NavItemSpec(MainTab.HOME, strings.navHome, Icons.Filled.Home, Icons.Outlined.Home),
                    NavItemSpec(MainTab.ITEMS, strings.navItems, Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
                    NavItemSpec(MainTab.PAYMENT, strings.navPayment, Icons.Filled.Payments, Icons.Outlined.Payments),
                    NavItemSpec(MainTab.DASHBOARD, strings.navDashboard, Icons.Filled.BarChart, Icons.Outlined.BarChart),
                    NavItemSpec(MainTab.SETTINGS, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings)
                )

                val topBarTitle = when (currentTab) {
                    MainTab.HOME -> strings.appTitle
                    MainTab.ITEMS -> strings.navItems
                    MainTab.PAYMENT -> strings.navPayment
                    MainTab.DASHBOARD -> strings.navDashboard
                    MainTab.SETTINGS -> strings.navSettings
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 680.dp

                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = {
                            SnackbarHost(hostState = snackbarHostState) { data ->
                                Snackbar(snackbarData = data)
                            }
                        },
                        topBar = {
                            CenterAlignedTopAppBar(
                                title = {
                                    Text(
                                        text = topBarTitle,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    titleContentColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar {
                                    navItems.forEach { item ->
                                        val selected = currentTab == item.tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { currentTab = item.tab },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = item.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag("nav_${item.tab.route}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail) {
                                NavigationRail {
                                    navItems.forEach { item ->
                                        val selected = currentTab == item.tab
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { currentTab = item.tab },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = item.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag("rail_${item.tab.route}")
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.fillMaxSize()) {
                                Crossfade(
                                    targetState = currentTab,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "main_tab_crossfade"
                                ) { tab ->
                                    when (tab) {
                                        MainTab.HOME -> HomeScreen(
                                            state = state,
                                            onNewOrder = {
                                                viewModel.clearEditingOrder()
                                                viewModel.setItemsSubTab(0)
                                                currentTab = MainTab.ITEMS
                                            },
                                            onAddPayment = {
                                                viewModel.clearEditingPayment()
                                                viewModel.setPaymentSubTab(0)
                                                currentTab = MainTab.PAYMENT
                                            },
                                            onOpenCustomers = {
                                                viewModel.setPaymentSubTab(2)
                                                currentTab = MainTab.PAYMENT
                                            },
                                            onOpenInventory = {
                                                viewModel.setItemsSubTab(2)
                                                currentTab = MainTab.ITEMS
                                            },
                                            onOpenOrders = {
                                                viewModel.setItemsSubTab(1)
                                                currentTab = MainTab.ITEMS
                                            },
                                            onOpenPaymentHistory = {
                                                viewModel.setPaymentSubTab(1)
                                                currentTab = MainTab.PAYMENT
                                            },
                                            onSelectOrder = { order ->
                                                inspectedOrder = order
                                                viewModel.setItemsSubTab(1)
                                                currentTab = MainTab.ITEMS
                                            }
                                        )

                                        MainTab.ITEMS -> ItemsScreen(
                                            state = state,
                                            selectedSubTab = itemsSubTab,
                                            editingOrder = editingOrder,
                                            onSelectSubTab = viewModel::setItemsSubTab,
                                            onClearEditingOrder = viewModel::clearEditingOrder,
                                            onSaveOrder = viewModel::saveOrder,
                                            onEditOrder = { order ->
                                                viewModel.startEditOrder(order)
                                            },
                                            onDeleteOrder = viewModel::deleteOrder,
                                            onShareOrderPdf = { order ->
                                                viewModel.shareOrderInvoicePdf(context, order)
                                            },
                                            onSaveProduct = viewModel::saveProduct,
                                            onDeleteProduct = viewModel::deleteProduct,
                                            onAdjustStock = viewModel::adjustStock,
                                            inspectedOrder = inspectedOrder,
                                            onInspectOrder = { inspectedOrder = it }
                                        )

                                        MainTab.PAYMENT -> PaymentScreen(
                                            state = state,
                                            selectedSubTab = paymentSubTab,
                                            prefilledCustomerId = prefilledPaymentCustId,
                                            editingPayment = editingPayment,
                                            onSelectSubTab = viewModel::setPaymentSubTab,
                                            onClearPrefilledCustomer = viewModel::clearPrefilledPaymentCustomer,
                                            onClearEditingPayment = viewModel::clearEditingPayment,
                                            onSavePayment = viewModel::savePayment,
                                            onEditPayment = viewModel::startEditPayment,
                                            onDeletePayment = viewModel::deletePayment,
                                            onCollectPaymentForCustomer = { custId ->
                                                viewModel.startCollectPaymentForCustomer(custId)
                                            },
                                            onUpdateCustomer = viewModel::updateCustomer
                                        )

                                        MainTab.DASHBOARD -> SellDashboardScreen(
                                            state = state,
                                            onExportPdfReport = {
                                                exportPdfLauncher.launch("MyBusiness_Report_${dateStamp.format(Date())}.pdf")
                                            }
                                        )

                                        MainTab.SETTINGS -> SettingsScreen(
                                            state = state,
                                            onLanguageChange = viewModel::setLanguage,
                                            onThemeChange = viewModel::setThemeMode,
                                            onSaveProfile = viewModel::saveBusinessProfile,
                                            onSetPin = viewModel::setPin,
                                            onDisablePin = viewModel::disablePin,
                                            onLowStockAlertsChange = viewModel::setLowStockAlertsEnabled,
                                            onDailyReminderChange = viewModel::setDailyReminderEnabled,
                                            onExportJsonBackup = {
                                                exportJsonLauncher.launch("MyBusiness_Backup_${dateStamp.format(Date())}.json")
                                            },
                                            onImportJsonBackup = {
                                                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                            },
                                            onExportOrdersCsv = {
                                                exportOrdersCsvLauncher.launch("MyBusiness_Orders_${dateStamp.format(Date())}.csv")
                                            },
                                            onExportPaymentsCsv = {
                                                exportPaymentsCsvLauncher.launch("MyBusiness_Payments_${dateStamp.format(Date())}.csv")
                                            },
                                            onExportFullPdf = {
                                                exportPdfLauncher.launch("MyBusiness_Report_${dateStamp.format(Date())}.pdf")
                                            },
                                            onClearBusinessData = viewModel::clearBusinessRecords
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
