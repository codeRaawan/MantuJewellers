package com.mantujewellers.billing.sync

import com.mantujewellers.billing.calculations.IndianFormatters
import com.mantujewellers.billing.database.*
import com.mantujewellers.billing.network.ApiResult
import com.mantujewellers.billing.network.SupabaseApiClient
import com.mantujewellers.billing.security.CredentialStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime

data class BillUpdateEvent(
    val billId: String,
    val billNumber: String,
    val customerName: String,
    val action: String,
    val title: String,
    val body: String
)

class SyncProcessor(
    private val db: MantuDbGateway,
    private val api: SupabaseApiClient,
    private val credentialStore: CredentialStore,
    private val onBillUpdated: (BillUpdateEvent) -> Unit = {}
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private val syncDao: SyncQueueStore get() = db.syncQueueDao()
    private val billDao: BillStore get() = db.billDao()
    private val licenseDao: LicenseAndDeviceStore get() = db.licenseAndDeviceDao()

    suspend fun processQueue(): Boolean = mutex.withLock {
        if (!credentialStore.isSupabaseConfigured() || credentialStore.getSession() == null) {
            return false
        }

        // 1. Server-side license & revocation check
        val localLicense = licenseDao.getLicense()
        if (localLicense != null) {
            when (val licResp = api.verifyLicense(localLicense.hardwareId)) {
                is ApiResult.Success -> {
                    val now = System.currentTimeMillis()
                    licenseDao.upsertLicense(
                        localLicense.copy(
                            status = if (licResp.data) "ACTIVE" else "REVOKED",
                            lastServerVerifiedEpochMs = now
                        )
                    )
                }
                is ApiResult.Error -> {
                    if (licResp.code == 403) {
                        licenseDao.upsertLicense(localLicense.copy(status = "REVOKED"))
                    }
                }
            }
        }

        // 2. Push local pending items to Supabase in strict FK dependency order
        val priorityOrder = mapOf(
            "CUSTOMER" to 0,
            "RATE" to 1,
            "BILL" to 2,
            "CLEAR_BILL_CHILDREN" to 3,
            "BILL_ITEM" to 4,
            "EXCHANGE" to 5,
            "PAYMENT" to 6,
            "AUDIT" to 7
        )
        val pending = syncDao.getPendingItems().sortedWith(
            compareBy<SyncQueueEntity>({ priorityOrder[it.entityType] ?: 99 }, { it.createdAtEpochMs })
        )
        var anyFailure = false
        for (item in pending) {
            if (item.entityType == "CLEAR_BILL_CHILDREN") {
                val r1 = api.deleteWhere("bill_items", "bill_id", item.entityId)
                val r2 = api.deleteWhere("exchanges", "bill_id", item.entityId)
                val now = System.currentTimeMillis()
                if (r1 is ApiResult.Success && r2 is ApiResult.Success) {
                    syncDao.updateStatus(item.id, "DONE", item.retryCount, null, now)
                } else {
                    anyFailure = true
                    val err = (r1 as? ApiResult.Error)?.message ?: (r2 as? ApiResult.Error)?.message
                    syncDao.updateStatus(item.id, "FAILED", item.retryCount + 1, err, now)
                }
                continue
            }
            val table = when (item.entityType) {
                "BILL" -> "bills"
                "BILL_ITEM" -> "bill_items"
                "EXCHANGE" -> "exchanges"
                "PAYMENT" -> "payments"
                "CUSTOMER" -> "customers"
                "RATE" -> "daily_rates"
                "AUDIT" -> "audit_logs"
                else -> continue
            }
            val resp = api.upsertRest(table, item.payloadJson)
            val now = System.currentTimeMillis()
            if (resp is ApiResult.Success) {
                syncDao.updateStatus(item.id, "DONE", item.retryCount, null, now)
                if (item.entityType == "BILL") {
                    billDao.updateSyncStatus(item.entityId, "SYNCED", now)
                }
            } else if (resp is ApiResult.Error) {
                anyFailure = true
                syncDao.updateStatus(item.id, "FAILED", item.retryCount + 1, resp.message, now)
                if (item.entityType == "BILL") {
                    billDao.updateSyncStatus(item.entityId, "FAILED", now)
                }
            }
        }
        syncDao.pruneDone()

        // 3. Pull remote records from Supabase -> Local DB
        val pullOk = pullFromServer()
        return !anyFailure && pullOk
    }

    private suspend fun pullFromServer(): Boolean {
        val pendingBillIds = syncDao.getPendingItems()
            .filter { it.entityType == "BILL" }
            .map { it.entityId }
            .toSet()

        val customersArr = fetchArray("customers", "select=*&limit=2000")
        val ratesArr = fetchArray("daily_rates", "select=*&order=rate_date.desc,created_at.desc&limit=200")
        val billsArr = fetchArray("bills", "select=*&order=created_at.desc&limit=2000")
        val itemsArr = fetchArray("bill_items", "select=*&limit=5000")
        val exchangesArr = fetchArray("exchanges", "select=*&limit=2000")
        val paymentsArr = fetchArray("payments", "select=*&limit=5000")
        val auditsArr = fetchArray("audit_logs", "select=*&order=created_at.desc&limit=500")

        if (billsArr == null && ratesArr == null && customersArr == null) {
            return false
        }

        val existingBills = billDao.getAllBillsSnapshot().associateBy { it.id }
        val pendingNotifications = mutableListOf<BillUpdateEvent>()
        val nowMs = System.currentTimeMillis()

        db.runInTransaction {
            if (customersArr != null) {
                val customers = customersArr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = o.str("id") ?: return@mapNotNull null
                    CustomerEntity(
                        id = id,
                        name = o.str("name") ?: "",
                        mobile = o.str("mobile"),
                        address = o.str("address"),
                        createdAtEpochMs = o.isoToEpochMs("created_at"),
                        updatedAtEpochMs = o.isoToEpochMs("updated_at")
                    )
                }
                if (customers.isNotEmpty()) db.customerDao().upsertAll(customers)
            }

            if (ratesArr != null) {
                val rates = ratesArr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = o.str("id") ?: return@mapNotNull null
                    DailyRateEntity(
                        id = id,
                        rateDate = o.str("rate_date") ?: return@mapNotNull null,
                        gold24kPaise = o.lng("gold_24k_paise"),
                        gold22kPaise = o.lng("gold_22k_paise"),
                        gold18kPaise = o.lng("gold_18k_paise"),
                        gold14kPaise = o.lng("gold_14k_paise"),
                        silver999Paise = o.lng("silver_999_paise"),
                        silver925Paise = o.lng("silver_925_paise"),
                        silver80Paise = o.lng("silver_80_paise"),
                        updatedBy = o.str("updated_by") ?: "SYNC",
                        deviceCode = o.str("device_code") ?: "MJ-M",
                        createdAtEpochMs = o.isoToEpochMs("created_at")
                    )
                }
                if (rates.isNotEmpty()) db.dailyRateDao().upsertAll(rates)
            }

            if (billsArr != null) {
                for (el in billsArr) {
                    val o = el as? JsonObject ?: continue
                    val id = o.str("id") ?: continue
                    if (id in pendingBillIds) continue
                    val bill = BillEntity(
                        id = id,
                        billNumber = o.str("bill_number") ?: continue,
                        deviceSeries = o.str("device_series") ?: "MJ-M",
                        financialYear = o.str("financial_year") ?: "",
                        sequenceNumber = o.int("sequence_number"),
                        billDate = o.str("bill_date") ?: "",
                        customerId = o.str("customer_id"),
                        customerName = o.str("customer_name") ?: "",
                        customerMobile = o.str("customer_mobile"),
                        customerAddress = o.str("customer_address"),
                        gstEnabled = o.bool("gst_enabled", true),
                        subtotalPaise = o.lng("subtotal_paise"),
                        discountType = o.str("discount_type") ?: "NONE",
                        discountInputScaled = o.lng("discount_input_paise"),
                        discountAmountPaise = o.lng("discount_amount_paise"),
                        metalTaxablePaise = o.lng("metal_taxable_paise"),
                        makingTaxablePaise = o.lng("making_taxable_paise"),
                        stoneTaxablePaise = o.lng("stone_taxable_paise"),
                        metalCgstPaise = o.lng("metal_cgst_paise"),
                        metalSgstPaise = o.lng("metal_sgst_paise"),
                        makingCgstPaise = o.lng("making_cgst_paise"),
                        makingSgstPaise = o.lng("making_sgst_paise"),
                        stoneGstRateBps = o.int("stone_gst_rate_bps", 300),
                        stoneCgstPaise = o.lng("stone_cgst_paise"),
                        stoneSgstPaise = o.lng("stone_sgst_paise"),
                        totalGstPaise = o.lng("total_gst_paise"),
                        exchangeValuePaise = o.lng("exchange_value_paise"),
                        roundOffPaise = o.lng("round_off_paise"),
                        grandTotalPaise = o.lng("grand_total_paise"),
                        paidAmountPaise = o.lng("paid_amount_paise"),
                        outstandingAmountPaise = o.lng("outstanding_amount_paise"),
                        status = o.str("status") ?: "ACTIVE",
                        cancelReason = o.str("cancel_reason"),
                        deviceCode = o.str("device_code") ?: "MJ-M",
                        createdBy = o.str("created_by") ?: "SYNC",
                        syncStatus = "SYNCED",
                        createdAtEpochMs = o.isoToEpochMs("created_at"),
                        updatedAtEpochMs = o.isoToEpochMs("updated_at")
                    )
                    billDao.insertBill(bill)
                    if (itemsArr != null) billDao.deleteItemsForBill(id)
                    if (exchangesArr != null) billDao.deleteExchangesForBill(id)

                    val prev = existingBills[id]
                    if (prev == null) {
                        val isRecent = (nowMs - bill.createdAtEpochMs) <= 10 * 60 * 1000L
                        if (existingBills.isNotEmpty() || isRecent) {
                            pendingNotifications += BillUpdateEvent(
                                billId = bill.id,
                                billNumber = bill.billNumber,
                                customerName = bill.customerName,
                                action = "CREATED",
                                title = "Naya Bill: ${bill.billNumber}",
                                body = "${bill.customerName} — ${IndianFormatters.formatPaiseDecimal(bill.grandTotalPaise)} (${bill.deviceCode})"
                            )
                        }
                    } else if (prev.status != "CANCELLED" && bill.status == "CANCELLED") {
                        pendingNotifications += BillUpdateEvent(
                            billId = bill.id,
                            billNumber = bill.billNumber,
                            customerName = bill.customerName,
                            action = "CANCELLED",
                            title = "Bill Cancelled: ${bill.billNumber}",
                            body = "${bill.customerName} · ${bill.cancelReason ?: "Cancelled"}"
                        )
                    } else if (prev.paidAmountPaise != bill.paidAmountPaise) {
                        pendingNotifications += BillUpdateEvent(
                            billId = bill.id,
                            billNumber = bill.billNumber,
                            customerName = bill.customerName,
                            action = "PAYMENT",
                            title = "Payment Update: ${bill.billNumber}",
                            body = "${bill.customerName} — Paid: ${IndianFormatters.formatPaiseDecimal(bill.paidAmountPaise)}, Due: ${IndianFormatters.formatPaiseDecimal(bill.outstandingAmountPaise)}"
                        )
                    } else if (
                        prev.grandTotalPaise != bill.grandTotalPaise ||
                        prev.customerName != bill.customerName ||
                        prev.gstEnabled != bill.gstEnabled ||
                        bill.updatedAtEpochMs > prev.updatedAtEpochMs + 1000L
                    ) {
                        pendingNotifications += BillUpdateEvent(
                            billId = bill.id,
                            billNumber = bill.billNumber,
                            customerName = bill.customerName,
                            action = "EDITED",
                            title = "Bill Edited: ${bill.billNumber}",
                            body = "${bill.customerName} — ${IndianFormatters.formatPaiseDecimal(bill.grandTotalPaise)}"
                        )
                    }
                }
            }

            if (itemsArr != null) {
                val items = itemsArr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = o.str("id") ?: return@mapNotNull null
                    val billId = o.str("bill_id") ?: return@mapNotNull null
                    if (billId in pendingBillIds) return@mapNotNull null
                    BillItemEntity(
                        id = id,
                        billId = billId,
                        itemOrder = o.int("item_order"),
                        itemName = o.str("item_name") ?: "",
                        metal = o.str("metal") ?: "GOLD",
                        purity = o.str("purity") ?: "22K",
                        grossWeightMg = o.gramsToMg("gross_weight_grams"),
                        lessWeightMg = o.gramsToMg("less_weight_grams"),
                        netWeightMg = o.gramsToMg("net_weight_grams"),
                        ratePerGramPaise = o.lng("rate_per_gram_paise"),
                        metalValuePaise = o.lng("metal_value_paise"),
                        makingType = o.str("making_type") ?: "PERCENTAGE",
                        makingInputScaled = o.lng("making_input_scaled"),
                        makingAmountPaise = o.lng("making_amount_paise"),
                        stoneChargePaise = o.lng("stone_charge_paise"),
                        huid = o.str("huid"),
                        itemAmountPaise = o.lng("item_amount_paise")
                    )
                }
                if (items.isNotEmpty()) {
                    items.map { it.billId }.distinct().forEach { billDao.deleteItemsForBill(it) }
                    billDao.insertItems(items)
                }
            }

            if (exchangesArr != null) {
                val exchanges = exchangesArr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = o.str("id") ?: return@mapNotNull null
                    val billId = o.str("bill_id") ?: return@mapNotNull null
                    if (billId in pendingBillIds) return@mapNotNull null
                    ExchangeEntity(
                        id = id,
                        billId = billId,
                        metal = o.str("metal") ?: "GOLD",
                        purity = o.str("purity") ?: "22K",
                        weightMg = o.gramsToMg("weight_grams"),
                        ratePerGramPaise = o.lng("rate_per_gram_paise"),
                        deductionBps = o.int("deduction_bps"),
                        exchangeValuePaise = o.lng("exchange_value_paise")
                    )
                }
                if (exchanges.isNotEmpty()) {
                    exchanges.map { it.billId }.distinct().forEach { billDao.deleteExchangesForBill(it) }
                    billDao.insertExchanges(exchanges)
                }
            }

            if (paymentsArr != null) {
                val payments = paymentsArr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = o.str("id") ?: return@mapNotNull null
                    val billId = o.str("bill_id") ?: return@mapNotNull null
                    if (billId in pendingBillIds) return@mapNotNull null
                    PaymentEntity(
                        id = id,
                        billId = billId,
                        paymentDate = o.str("payment_date") ?: "",
                        amountPaise = o.lng("amount_paise"),
                        paymentMode = o.str("payment_mode") ?: "CASH",
                        note = o.str("note"),
                        receivedBy = o.str("received_by") ?: "SYNC",
                        deviceCode = o.str("device_code") ?: "MJ-M",
                        createdAtEpochMs = o.isoToEpochMs("created_at")
                    )
                }
                if (payments.isNotEmpty()) billDao.insertPayments(payments)
            }

            if (auditsArr != null) {
                val logs = auditsArr.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = o.str("id") ?: return@mapNotNull null
                    AuditLogEntity(
                        id = id,
                        entityType = o.str("entity_type") ?: "",
                        entityId = o.str("entity_id") ?: "",
                        action = o.str("action") ?: "",
                        fieldName = o.str("field_name"),
                        oldValue = o.str("old_value"),
                        newValue = o.str("new_value"),
                        reason = o.str("reason"),
                        userId = o.str("user_id") ?: "SYNC",
                        deviceCode = o.str("device_code") ?: "MJ-M",
                        createdAtEpochMs = o.isoToEpochMs("created_at")
                    )
                }
                if (logs.isNotEmpty()) db.auditLogDao().insertAll(logs)
            }
        }
        pendingNotifications.forEach { event ->
            runCatching { onBillUpdated(event) }
        }
        return true
    }

    private suspend fun fetchArray(table: String, query: String): JsonArray? {
        return when (val resp = api.fetchRest(table, query)) {
            is ApiResult.Success -> runCatching { json.parseToJsonElement(resp.data) as? JsonArray }.getOrNull()
            is ApiResult.Error -> null
        }
    }

    private fun JsonObject.str(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return el.jsonPrimitive.contentOrNull
    }

    private fun JsonObject.lng(key: String, default: Long = 0L): Long {
        val el = this[key] ?: return default
        if (el is JsonNull) return default
        return el.jsonPrimitive.longOrNull ?: el.jsonPrimitive.content.toLongOrNull() ?: default
    }

    private fun JsonObject.int(key: String, default: Int = 0): Int {
        val el = this[key] ?: return default
        if (el is JsonNull) return default
        return el.jsonPrimitive.intOrNull ?: el.jsonPrimitive.content.toIntOrNull() ?: default
    }

    private fun JsonObject.bool(key: String, default: Boolean = false): Boolean {
        val el = this[key] ?: return default
        if (el is JsonNull) return default
        return el.jsonPrimitive.booleanOrNull ?: default
    }

    private fun JsonObject.gramsToMg(key: String): Long {
        val raw = str(key) ?: return 0L
        return runCatching { BigDecimal(raw).movePointRight(3).toLong() }.getOrDefault(0L)
    }

    private fun JsonObject.isoToEpochMs(key: String): Long {
        val raw = str(key) ?: return System.currentTimeMillis()
        return runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
            .recoverCatching { Instant.parse(raw).toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
    }
}
