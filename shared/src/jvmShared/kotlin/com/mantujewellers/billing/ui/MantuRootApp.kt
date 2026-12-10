package com.mantujewellers.billing.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mantujewellers.billing.security.LicenseAccessState
import com.mantujewellers.billing.ui.screens.*
import com.mantujewellers.billing.ui.theme.*

enum class MainTab(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Default.Dashboard),
    NAYA_BILL("Naya Bill", Icons.Default.AddCircle),
    BILLS("Bills", Icons.Default.ReceiptLong),
    REPORT("Report", Icons.Default.Assessment),
    SETTINGS("Settings", Icons.Default.Settings)
}

@Composable
fun MantuRootApp(
    controller: MantuAppController,
    useLeftSidebar: Boolean = false,
    pendingOpenBillId: String? = null,
    onConsumePendingOpenBillId: () -> Unit = {},
    registerBackHandler: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> }
) {
    var showSplash by remember { mutableStateOf(true) }
    var currentTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var selectedBillId by remember { mutableStateOf<String?>(null) }
    var editingBillId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingOpenBillId) {
        if (!pendingOpenBillId.isNullOrBlank()) {
            showSplash = false
            editingBillId = null
            selectedBillId = pendingOpenBillId
            onConsumePendingOpenBillId()
        }
    }

    val session by controller.session.collectAsState()
    val authLoading by controller.authLoading.collectAsState()
    val authError by controller.authError.collectAsState()
    val activationError by controller.activationError.collectAsState()
    val statusMessage by controller.statusMessage.collectAsState()
    val shopSettings by controller.shopSettings.collectAsState()
    val license by controller.license.collectAsState()
    val licenseState by controller.licenseState.collectAsState()
    val latestRate by controller.latestRate.collectAsState()
    val allBills by controller.allBills.collectAsState()
    val pendingSyncCount by controller.pendingSyncCount.collectAsState()
    val metrics by controller.dashboardMetrics.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            controller.clearStatusMessage()
        }
    }

    if (showSplash) {
        NamasteSplashScreen(onFinished = { showSplash = false })
        return
    }

    if (session == null) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                LoginScreen(
                    isLoading = authLoading,
                    errorMessage = authError,
                    initialUrl = controller.getSupabaseUrl(),
                    initialAnonKey = controller.getSupabaseAnonKey(),
                    onSaveServerConfig = controller::saveSupabaseConfig,
                    onLogin = controller::login
                )
            }
        }
        return
    }

    if (licenseState == LicenseAccessState.UNACTIVATED) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                DeviceActivationScreen(
                    isLoading = authLoading,
                    errorMessage = activationError,
                    onActivate = controller::activateDevice,
                    onLogout = controller::logout
                )
            }
        }
        return
    }

    registerBackHandler(editingBillId != null) {
        editingBillId = null
    }
    registerBackHandler(editingBillId == null && selectedBillId != null) {
        selectedBillId = null
    }
    registerBackHandler(editingBillId == null && selectedBillId == null && currentTab != MainTab.DASHBOARD) {
        currentTab = MainTab.DASHBOARD
    }

    val billToEdit = editingBillId?.let { id -> allBills.firstOrNull { it.bill.id == id } }
    if (billToEdit != null) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                NayaBillScreen(
                    latestRate = latestRate,
                    licenseState = licenseState,
                    editingBill = billToEdit,
                    onCancelEdit = { editingBillId = null },
                    onSearchCustomers = controller::searchCustomers,
                    onCreateBill = { name, mobile, addr, date, input ->
                        controller.updateBill(billToEdit.bill.id, name, mobile, addr, date, input) { updatedId ->
                            editingBillId = null
                            selectedBillId = updatedId
                        }
                    }
                )
            }
        }
        return
    }

    val openBillDetails = selectedBillId?.let { id -> allBills.firstOrNull { it.bill.id == id } }
    if (openBillDetails != null) {
        Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                BillDetailAndPreviewScreen(
                    details = openBillDetails,
                    renderInvoiceHtml = controller::renderInvoiceHtml,
                    onBack = { selectedBillId = null },
                    onExportPdf = controller::exportAndShareInvoicePdf,
                    onPrintInvoice = controller::printInvoice,
                    onEditBill = { editingBillId = openBillDetails.bill.id },
                    onRecordPayment = controller::recordPayment,
                    onSharePaymentReceipt = controller::exportAndSharePaymentReceiptPdf,
                    onCancelBill = controller::cancelBill
                )
            }
        }
        return
    }

    val contentBody: @Composable (Modifier) -> Unit = { contentModifier ->
        Box(modifier = contentModifier) {
            when (currentTab) {
                MainTab.DASHBOARD -> DashboardScreen(
                    metrics = metrics,
                    latestRate = latestRate,
                    recentBills = allBills,
                    pendingSyncCount = pendingSyncCount,
                    license = license,
                    licenseState = licenseState,
                    onSaveRates = controller::saveDailyRates,
                    onSyncNow = controller::triggerSyncNow,
                    onOpenBill = { selectedBillId = it }
                )
                MainTab.NAYA_BILL -> NayaBillScreen(
                    latestRate = latestRate,
                    licenseState = licenseState,
                    onSearchCustomers = controller::searchCustomers,
                    onCreateBill = { name, mobile, addr, date, input ->
                        controller.createBill(name, mobile, addr, date, input) { createdId ->
                            selectedBillId = createdId
                        }
                    }
                )
                MainTab.BILLS -> BillsListScreen(
                    allBills = allBills,
                    onOpenBill = { selectedBillId = it }
                )
                MainTab.REPORT -> ReportsScreen(
                    computeReport = controller::computeReport,
                    onExportCsv = controller::exportCsvAndShare,
                    onExportExcel = controller::exportExcelAndShare,
                    onCreateArchive = controller::createMonthlyArchive
                )
                MainTab.SETTINGS -> SettingsScreen(
                    settings = shopSettings,
                    license = license,
                    onSaveSettings = controller::updateShopSettings,
                    onCreateBackup = controller::createJsonBackup,
                    onRestoreBackup = controller::restoreJsonBackup,
                    onLogout = controller::logout
                )
            }
        }
    }

    if (useLeftSidebar) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
                containerColor = DarkMaroon,
                contentColor = LightGold,
                modifier = Modifier.fillMaxHeight().width(104.dp),
                header = {
                    Column(
                        modifier = Modifier.padding(top = 14.dp, bottom = 10.dp),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "MANTU",
                            color = LightGold,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "JEWELLERS",
                            color = CreamBackground.copy(alpha = 0.8f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            ) {
                MainTab.entries.forEach { tab ->
                    val isSelected = currentTab == tab
                    val textColor = if (isSelected) LightGold else CreamBackground.copy(alpha = 0.75f)
                    val iconColor = if (isSelected) DarkMaroon else CreamBackground.copy(alpha = 0.75f)

                    NavigationRailItem(
                        selected = isSelected,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = {
                            Text(
                                text = tab.label,
                                color = textColor,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = iconColor,
                            selectedTextColor = textColor,
                            indicatorColor = LightGold,
                            unselectedIconColor = CreamBackground.copy(alpha = 0.75f),
                            unselectedTextColor = textColor
                        )
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { padding ->
                contentBody(Modifier.padding(padding))
            }
        }
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    containerColor = DarkMaroon,
                    contentColor = LightGold
                ) {
                    MainTab.entries.forEach { tab ->
                        val isSelected = currentTab == tab
                        val textColor = if (isSelected) LightGold else CreamBackground.copy(alpha = 0.75f)
                        val iconColor = if (isSelected) DarkMaroon else CreamBackground.copy(alpha = 0.75f)

                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { currentTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = tab.label,
                                    color = textColor,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = iconColor,
                                selectedTextColor = textColor,
                                indicatorColor = LightGold,
                                unselectedIconColor = CreamBackground.copy(alpha = 0.75f),
                                unselectedTextColor = textColor
                            )
                        )
                    }
                }
            }
        ) { padding ->
            contentBody(Modifier.padding(padding))
        }
    }
}
