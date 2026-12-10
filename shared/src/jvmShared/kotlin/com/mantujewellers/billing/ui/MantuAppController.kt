package com.mantujewellers.billing.ui

import com.mantujewellers.billing.backup.BackupManager
import com.mantujewellers.billing.calculations.BillCalculationInput
import com.mantujewellers.billing.calculations.PaymentMode
import com.mantujewellers.billing.core.PlatformBridge
import com.mantujewellers.billing.data.MantuRepository
import com.mantujewellers.billing.database.*
import com.mantujewellers.billing.network.ApiResult
import com.mantujewellers.billing.network.SupabaseApiClient
import com.mantujewellers.billing.printing.InvoiceHtmlRenderer
import com.mantujewellers.billing.printing.InvoiceRenderData
import com.mantujewellers.billing.printing.PaperSize
import com.mantujewellers.billing.printing.PaymentReceiptHtmlRenderer
import com.mantujewellers.billing.printing.PaymentReceiptRenderData
import com.mantujewellers.billing.reports.ReportDateFilter
import com.mantujewellers.billing.reports.ReportEngine
import com.mantujewellers.billing.reports.ReportSummary
import com.mantujewellers.billing.security.AuthSession
import com.mantujewellers.billing.security.CredentialStore
import com.mantujewellers.billing.security.LicenseAccessState
import com.mantujewellers.billing.security.LicensePolicy
import com.mantujewellers.billing.sync.SyncCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class DashboardMetrics(
    val todaySalePaise: Long = 0L,
    val totalBillsToday: Int = 0,
    val gstBillsToday: Int = 0,
    val nonGstBillsToday: Int = 0,
    val cashCollectionTodayPaise: Long = 0L,
    val upiCollectionTodayPaise: Long = 0L,
    val totalOutstandingPaise: Long = 0L,
    val todayGstPaise: Long = 0L
)

class MantuAppController(
    private val scope: CoroutineScope,
    private val platform: PlatformBridge,
    private val repository: MantuRepository,
    private val db: MantuDbGateway,
    private val apiClient: SupabaseApiClient,
    private val credentialStore: CredentialStore,
    private val syncCoordinator: SyncCoordinator
) {
    private val _session = MutableStateFlow(credentialStore.getSession())
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    init {
        if (_session.value != null && credentialStore.isSupabaseConfigured()) {
            syncCoordinator.schedulePeriodicSync()
            syncCoordinator.enqueueImmediateSync()
        }
    }

    private val _authLoading = MutableStateFlow(false)
    val authLoading: StateFlow<Boolean> = _authLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _activationError = MutableStateFlow<String?>(null)
    val activationError: StateFlow<String?> = _activationError.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val shopSettings: StateFlow<ShopSettingsEntity?> = repository.observeShopSettings()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    val license: StateFlow<LicenseEntity?> = repository.observeLicense()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    val licenseState: StateFlow<LicenseAccessState> = license.map { LicensePolicy.evaluate(it) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), LicenseAccessState.UNACTIVATED)

    val latestRate: StateFlow<DailyRateEntity?> = repository.observeLatestRate()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    val rateHistory: StateFlow<List<DailyRateEntity>> = repository.observeRateHistory()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBills: StateFlow<List<BillWithDetails>> = repository.observeAllBills()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), 0)

    val auditLogs: StateFlow<List<AuditLogEntity>> = repository.observeAuditLogs()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archives: StateFlow<List<ArchiveEntity>> = repository.observeArchives()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardMetrics: StateFlow<DashboardMetrics> = allBills.map { list ->
        val today = LocalDate.now().toString()
        val todayActive = list.filter { it.bill.billDate == today && it.bill.status == "ACTIVE" }
        val activeBillIds = list.filter { it.bill.status == "ACTIVE" }.map { it.bill.id }.toSet()
        val todayPayments = list.flatMap { it.payments }
            .filter { it.paymentDate == today && it.billId in activeBillIds }

        DashboardMetrics(
            todaySalePaise = todayActive.sumOf { it.bill.grandTotalPaise },
            totalBillsToday = todayActive.size,
            gstBillsToday = todayActive.count { it.bill.gstEnabled },
            nonGstBillsToday = todayActive.count { !it.bill.gstEnabled },
            cashCollectionTodayPaise = todayPayments.filter { it.paymentMode == "CASH" }.sumOf { it.amountPaise },
            upiCollectionTodayPaise = todayPayments.filter { it.paymentMode == "UPI" }.sumOf { it.amountPaise },
            totalOutstandingPaise = list.filter { it.bill.status == "ACTIVE" }.sumOf { it.bill.outstandingAmountPaise },
            todayGstPaise = todayActive.sumOf { it.bill.totalGstPaise }
        )
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())

    fun clearStatusMessage() { _statusMessage.value = null }

    fun getSupabaseUrl(): String = credentialStore.getSupabaseUrl()
    fun getSupabaseAnonKey(): String = credentialStore.getSupabaseAnonKey()
    fun saveSupabaseConfig(url: String, anonKey: String) {
        credentialStore.saveSupabaseConfig(url, anonKey)
        _statusMessage.value = "Server settings save ho gayi"
    }

    fun login(email: String, password: String) {
        scope.launch {
            _authLoading.value = true
            _authError.value = null
            when (val res = apiClient.signInWithPassword(email, password)) {
                is ApiResult.Success -> {
                    _session.value = res.data
                    syncCoordinator.schedulePeriodicSync()
                    syncCoordinator.enqueueImmediateSync()
                }
                is ApiResult.Error -> {
                    _authError.value = if (res.message.contains("configure", ignoreCase = true)) {
                        res.message
                    } else {
                        "Login galat hai, dobara check karo."
                    }
                }
            }
            _authLoading.value = false
        }
    }

    fun logout() {
        credentialStore.clearSession()
        _session.value = null
    }

    fun activateDevice(activationKey: String, deviceCode: String) {
        scope.launch {
            _authLoading.value = true
            _activationError.value = null
            val hwId = credentialStore.getHardwareId()
            val devName = platform.deviceName
            when (val res = apiClient.activateDevice(activationKey, deviceCode, hwId, devName)) {
                is ApiResult.Success -> {
                    db.licenseAndDeviceDao().upsertLicense(
                        LicenseEntity(
                            deviceCode = deviceCode,
                            hardwareId = hwId,
                            status = "ACTIVE",
                            lastServerVerifiedEpochMs = System.currentTimeMillis(),
                            graceDays = 7
                        )
                    )
                    syncCoordinator.schedulePeriodicSync()
                    syncCoordinator.enqueueImmediateSync()
                    _statusMessage.value = "Device $deviceCode activate ho gaya!"
                }
                is ApiResult.Error -> {
                    _activationError.value = res.message
                }
            }
            _authLoading.value = false
        }
    }

    fun saveDailyRates(gold24kRupees: Long, silver999Rupees: Long) {
        scope.launch {
            runCatching {
                repository.saveDailyRates(gold24kRupees * 100L, silver999Rupees * 100L)
            }.onSuccess {
                _statusMessage.value = "Aaj ke Gold/Silver rate update ho gaye"
            }.onFailure {
                _statusMessage.value = it.message ?: "Rate save karne mein error"
            }
        }
    }

    suspend fun searchCustomers(query: String): List<CustomerEntity> =
        repository.searchCustomers(query)

    fun createBill(
        customerName: String,
        customerMobile: String?,
        customerAddress: String?,
        billDate: LocalDate,
        calcInput: BillCalculationInput,
        onCreated: (String) -> Unit
    ) {
        scope.launch {
            runCatching {
                repository.createAndSaveBill(customerName, customerMobile, customerAddress, billDate, calcInput)
            }.onSuccess { saved ->
                _statusMessage.value = "Bill ${saved.bill.billNumber} ban gaya!"
                onCreated(saved.bill.id)
            }.onFailure {
                _statusMessage.value = it.message ?: "Bill save nahi ho paya"
            }
        }
    }

    fun updateBill(
        billId: String,
        customerName: String,
        customerMobile: String?,
        customerAddress: String?,
        billDate: LocalDate,
        calcInput: BillCalculationInput,
        onUpdated: (String) -> Unit
    ) {
        scope.launch {
            runCatching {
                repository.updateExistingBill(billId, customerName, customerMobile, customerAddress, billDate, calcInput)
            }.onSuccess { saved ->
                _statusMessage.value = "Bill ${saved.bill.billNumber} update ho gaya!"
                onUpdated(saved.bill.id)
            }.onFailure {
                _statusMessage.value = it.message ?: "Bill update nahi ho paya"
            }
        }
    }

    fun cancelBill(billId: String, reason: String) {
        scope.launch {
            runCatching { repository.cancelBill(billId, reason) }
                .onSuccess { _statusMessage.value = "Bill cancel kar diya gaya" }
                .onFailure { _statusMessage.value = it.message }
        }
    }

    fun recordPayment(
        billId: String,
        amountRupees: Double,
        mode: PaymentMode,
        paymentDate: LocalDate,
        note: String?,
        onDone: (PaymentEntity, BillWithDetails) -> Unit
    ) {
        scope.launch {
            runCatching {
                val paise = (amountRupees * 100.0).toLong()
                val payment = repository.recordPayment(billId, paise, mode, paymentDate, note)
                val updated = db.billDao().getBillWithDetails(billId)!!
                payment to updated
            }.onSuccess { (payment, updated) ->
                _statusMessage.value = "Payment jama ho gaya"
                onDone(payment, updated)
            }.onFailure {
                _statusMessage.value = it.message ?: "Payment save nahi hua"
            }
        }
    }

    suspend fun renderInvoiceHtml(billId: String, overridePaperSize: PaperSize? = null): Pair<String, InvoiceRenderData>? {
        val details = db.billDao().getBillWithDetails(billId) ?: return null
        val renderData = repository.toInvoiceRenderData(details, overridePaperSize)
        val template = withContext(Dispatchers.IO) {
            platform.loadAssetText("bill_template.html")
        }
        return InvoiceHtmlRenderer.render(template, renderData) to renderData
    }

    fun printInvoice(html: String, jobName: String, paperSize: PaperSize) {
        platform.printInvoice(html, jobName, paperSize)
    }

    fun exportAndShareInvoicePdf(billId: String, shareAfterExport: Boolean, overridePaperSize: PaperSize? = null) {
        scope.launch {
            val rendered = renderInvoiceHtml(billId, overridePaperSize) ?: return@launch
            val (html, data) = rendered
            val outFile = File(platform.filesDir, "invoices/${data.billNumber}.pdf")
            runCatching {
                val exported = platform.exportHtmlToPdf(html, data.paperSize, outFile)
                if (shareAfterExport) {
                    platform.shareOrOpenFile(exported, "Invoice ${data.billNumber}")
                    null
                } else {
                    platform.savePdfToPublicDownloads(exported, "${data.billNumber}.pdf")
                }
            }.onSuccess { savedPath ->
                if (savedPath != null) {
                    _statusMessage.value = "PDF phone mein save ho gaya: $savedPath"
                }
            }.onFailure {
                _statusMessage.value = "PDF banane mein error: ${it.message}"
            }
        }
    }

    fun exportAndSharePaymentReceiptPdf(payment: PaymentEntity, details: BillWithDetails) {
        scope.launch {
            val settings = db.shopSettingsDao().getSettings()
            val previouslyPaid = (details.bill.paidAmountPaise - payment.amountPaise).coerceAtLeast(0L)
            val html = PaymentReceiptHtmlRenderer.render(
                PaymentReceiptRenderData(
                    receiptId = payment.id,
                    billNumber = details.bill.billNumber,
                    customerName = details.bill.customerName,
                    paymentDateFormatted = LocalDate.parse(payment.paymentDate)
                        .format(DateTimeFormatter.ofPattern("dd-MM-yyyy")),
                    paymentMode = PaymentMode.valueOf(payment.paymentMode),
                    amountPaidPaise = payment.amountPaise,
                    grandTotalPaise = details.bill.grandTotalPaise,
                    previouslyPaidPaise = previouslyPaid,
                    remainingBalancePaise = details.bill.outstandingAmountPaise,
                    note = payment.note,
                    shopMobile = settings?.shopMobile,
                    showMobileOnInvoice = settings?.showMobileOnInvoice == true
                )
            )
            val outFile = File(platform.filesDir, "invoices/Receipt_${details.bill.billNumber}_${payment.id.take(6)}.pdf")
            runCatching {
                platform.exportHtmlToPdf(html, PaperSize.A5, outFile)
            }.onSuccess { file ->
                platform.shareOrOpenFile(file, "Payment Receipt ${details.bill.billNumber}")
            }.onFailure {
                _statusMessage.value = "Receipt PDF error: ${it.message}"
            }
        }
    }

    fun computeReport(filter: ReportDateFilter, customFrom: String? = null, customTo: String? = null): ReportSummary {
        val (f, t) = if (filter == ReportDateFilter.CUSTOM && customFrom != null && customTo != null) {
            customFrom to customTo
        } else {
            ReportEngine.dateRangeFor(filter)
        }
        val bills = allBills.value.map { it.bill }
        val payments = allBills.value.flatMap { it.payments }
        return ReportEngine.compute(bills, payments, f, t)
    }

    fun exportCsvAndShare(summary: ReportSummary) {
        scope.launch {
            val bills = withContext(Dispatchers.IO) {
                db.billDao().getAllBillsSnapshot().filter { it.billDate in summary.fromDate..summary.toDate }
            }
            val csvFile = File(platform.filesDir, "exports/MantuJewellers_${summary.fromDate}_to_${summary.toDate}.csv")
            csvFile.parentFile?.mkdirs()
            withContext(Dispatchers.IO) {
                csvFile.writeText(BackupManager.billsToCsv(bills), Charsets.UTF_8)
            }
            _statusMessage.value = "CSV export ho gaya: ${csvFile.absolutePath}"
            platform.shareOrOpenFile(csvFile, "CSV Export")
        }
    }

    fun exportExcelAndShare(summary: ReportSummary) {
        scope.launch {
            val file = File(platform.filesDir, "exports/MantuJewellers_${summary.fromDate}_to_${summary.toDate}.xlsx")
            withContext(Dispatchers.IO) {
                val bills = db.billDao().getAllBillsSnapshot().filter { it.billDate in summary.fromDate..summary.toDate }
                val ids = bills.map { it.id }.toSet()
                val items = db.billDao().getAllItemsSnapshot().filter { it.billId in ids }
                val payments = db.billDao().getAllPaymentsSnapshot().filter { it.paymentDate in summary.fromDate..summary.toDate }
                BackupManager.writeExcelWorkbook(bills, items, payments, file)
            }
            _statusMessage.value = "Excel workbook taiyar hai: ${file.absolutePath}"
            platform.shareOrOpenFile(file, "Excel Report")
        }
    }

    fun createMonthlyArchive() {
        scope.launch {
            val month = YearMonth.now().toString()
            val zipFile = File(platform.filesDir, "archives/MantuJewellers_Archive_$month.zip")
            runCatching {
                withContext(Dispatchers.IO) {
                    BackupManager.createMonthlyArchiveZip(
                        db = db,
                        archiveMonth = month,
                        summaryPdfFile = null,
                        outZipFile = zipFile,
                        deviceCode = repository.currentDeviceCode()
                    )
                }
            }.onSuccess { arch ->
                _statusMessage.value = "Monthly archive (${arch.billCount} bills) taiyar: ${zipFile.name}"
            }.onFailure {
                _statusMessage.value = "Archive error: ${it.message}"
            }
        }
    }

    fun createJsonBackup() {
        scope.launch {
            val outFile = File(platform.filesDir, "backups/MantuJewellers_Backup_${LocalDate.now()}.json")
            runCatching {
                withContext(Dispatchers.IO) { BackupManager.createJsonBackup(db, outFile) }
            }.onSuccess { env ->
                _statusMessage.value = "Backup save ho gaya (${env.payload.billCount} bills): ${outFile.absolutePath}"
            }.onFailure {
                _statusMessage.value = "Backup fail hua: ${it.message}"
            }
        }
    }

    fun restoreJsonBackup(jsonContent: String) {
        scope.launch {
            val res = withContext(Dispatchers.IO) { BackupManager.restoreFromJson(db, jsonContent) }
            res.onSuccess { count ->
                _statusMessage.value = "Restore poora hua ($count bills)"
            }.onFailure {
                _statusMessage.value = it.message ?: "Invalid backup file"
            }
        }
    }

    fun updateShopSettings(shopMobile: String?, showMobileOnInvoice: Boolean, paperSize: PaperSize) {
        scope.launch {
            repository.updateShopSettings(shopMobile, showMobileOnInvoice, paperSize)
            _statusMessage.value = "Settings save ho gayi"
        }
    }

    fun triggerSyncNow() {
        if (_session.value == null) {
            _statusMessage.value = "Sync ke liye pehle login karein"
            return
        }
        syncCoordinator.enqueueImmediateSync()
        _statusMessage.value = "Cloud sync shuru kiya gaya"
    }
}
