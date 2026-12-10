package com.mantujewellers.billing.data

import com.mantujewellers.billing.billing.BillNumberGenerator
import com.mantujewellers.billing.calculations.*
import com.mantujewellers.billing.core.ShopIdentity
import com.mantujewellers.billing.database.*
import com.mantujewellers.billing.printing.InvoiceRenderData
import com.mantujewellers.billing.printing.PaperSize
import com.mantujewellers.billing.security.CredentialStore
import com.mantujewellers.billing.sync.SyncCoordinator
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

class MantuRepository(
    private val db: MantuDbGateway,
    private val credentialStore: CredentialStore,
    private val syncCoordinator: SyncCoordinator
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeShopSettings(): Flow<ShopSettingsEntity?> = db.shopSettingsDao().observeSettings()
    fun observeLicense(): Flow<LicenseEntity?> = db.licenseAndDeviceDao().observeLicense()
    fun observeDevices(): Flow<List<DeviceEntity>> = db.licenseAndDeviceDao().observeDevices()
    fun observeLatestRate(): Flow<DailyRateEntity?> = db.dailyRateDao().observeLatestRate()
    fun observeRateHistory(): Flow<List<DailyRateEntity>> = db.dailyRateDao().observeHistory()
    fun observeAllBills(): Flow<List<BillWithDetails>> = db.billDao().observeAllBillsWithDetails()
    fun observeBill(billId: String): Flow<BillWithDetails?> = db.billDao().observeBillWithDetails(billId)
    fun observePendingSyncCount(): Flow<Int> = db.billDao().observePendingSyncCount()
    fun observeAuditLogs(): Flow<List<AuditLogEntity>> = db.auditLogDao().observeRecent()
    fun observeArchives(): Flow<List<ArchiveEntity>> = db.archiveDao().observeAll()

    suspend fun searchCustomers(query: String): List<CustomerEntity> {
        val q = query.trim()
        val fromCustomersTable = db.customerDao().search(q)
        val fromBills = db.billDao().getAllBillsSnapshot()
            .asSequence()
            .filter { b ->
                q.isEmpty() ||
                    b.customerName.contains(q, ignoreCase = true) ||
                    (b.customerMobile?.contains(q, ignoreCase = true) == true)
            }
            .map { b ->
                CustomerEntity(
                    id = b.customerId ?: b.id,
                    name = b.customerName,
                    mobile = b.customerMobile,
                    address = b.customerAddress,
                    createdAtEpochMs = b.createdAtEpochMs,
                    updatedAtEpochMs = b.updatedAtEpochMs
                )
            }
            .toList()

        // Deduplicate by normalized name + mobile so all past customers from Phone & Desktop appear
        val combined = (fromCustomersTable + fromBills)
            .filter { it.name.isNotBlank() }
            .distinctBy { "${it.name.trim().lowercase()}|${it.mobile?.trim().orEmpty()}" }
            .sortedBy { it.name.lowercase() }
        return combined.take(200)
    }

    suspend fun currentDeviceCode(): String {
        return db.licenseAndDeviceDao().getLicense()?.deviceCode ?: "MJ-M"
    }

    suspend fun currentUserId(): String {
        return credentialStore.getSession()?.userId ?: "LOCAL_STAFF"
    }

    suspend fun updateShopSettings(
        shopMobile: String?,
        showMobileOnInvoice: Boolean,
        paperSize: PaperSize
    ) {
        val current = db.shopSettingsDao().getSettings() ?: ShopSettingsEntity()
        val updated = current.copy(
            shopName = ShopIdentity.SHOP_NAME,
            shopAddress = ShopIdentity.SHOP_ADDRESS,
            gstin = ShopIdentity.GSTIN,
            shopMobile = shopMobile?.trim()?.takeIf { it.isNotEmpty() },
            showMobileOnInvoice = showMobileOnInvoice,
            defaultPaperSize = paperSize.name,
            updatedAtEpochMs = System.currentTimeMillis()
        )
        db.shopSettingsDao().upsert(updated)
    }

    suspend fun saveDailyRates(gold24kPaise: Long, silver999Paise: Long) {
        require(gold24kPaise > 0L) { "Gold 24K rate 0 se zyada hona chahiye" }
        require(silver999Paise > 0L) { "Silver 999 rate 0 se zyada hona chahiye" }
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toString()
        val deviceCode = currentDeviceCode()
        val userId = currentUserId()
        val rate = DailyRateEntity(
            id = UUID.randomUUID().toString(),
            rateDate = today,
            gold24kPaise = gold24kPaise,
            gold22kPaise = BillingCalculator.calculateGoldPurityRate(gold24kPaise, 22),
            gold18kPaise = BillingCalculator.calculateGoldPurityRate(gold24kPaise, 18),
            gold14kPaise = BillingCalculator.calculateGoldPurityRate(gold24kPaise, 14),
            silver999Paise = silver999Paise,
            silver925Paise = BillingCalculator.calculateSilverPurityRate(silver999Paise, BigDecimal("0.925")),
            silver80Paise = BillingCalculator.calculateSilverPurityRate(silver999Paise, BigDecimal("0.80")),
            updatedBy = userId,
            deviceCode = deviceCode,
            createdAtEpochMs = now
        )
        db.dailyRateDao().insert(rate)
        db.auditLogDao().insert(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                entityType = "DAILY_RATE",
                entityId = rate.id,
                action = "CREATED",
                fieldName = "gold24k/silver999",
                oldValue = null,
                newValue = "24K=$gold24kPaise, 999=$silver999Paise",
                reason = "Daily rate update",
                userId = userId,
                deviceCode = deviceCode,
                createdAtEpochMs = now
            )
        )
        enqueueSync("RATE", rate.id, "UPSERT", buildJsonArray {
            add(buildJsonObject {
                put("id", rate.id)
                put("rate_date", rate.rateDate)
                put("gold_24k_paise", rate.gold24kPaise)
                put("gold_22k_paise", rate.gold22kPaise)
                put("gold_18k_paise", rate.gold18kPaise)
                put("gold_14k_paise", rate.gold14kPaise)
                put("silver_999_paise", rate.silver999Paise)
                put("silver_925_paise", rate.silver925Paise)
                put("silver_80_paise", rate.silver80Paise)
                put("device_code", rate.deviceCode)
            })
        }.toString())
        syncCoordinator.enqueueImmediateSync()
    }

    suspend fun createAndSaveBill(
        customerName: String,
        customerMobile: String?,
        customerAddress: String?,
        billDate: LocalDate,
        calcInput: BillCalculationInput
    ): BillWithDetails {
        require(customerName.isNotBlank()) { "Grahak ka naam zaroori hai" }
        require(!billDate.isAfter(LocalDate.now())) { "Aane wali date ka bill nahi ban sakta" }
        val cleanMobile = customerMobile?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanMobile != null) {
            require(cleanMobile.matches(Regex("^\\d{10}$"))) { "Mobile number 10 digit ka hona chahiye" }
        }

        val calc = BillingCalculator.calculateBill(calcInput)
        val now = System.currentTimeMillis()
        val deviceSeries = currentDeviceCode()
        val userId = currentUserId()
        val fy = BillNumberGenerator.financialYearFor(billDate)
        val nextSeq = (db.billDao().getMaxSequenceForSeries(deviceSeries, fy) ?: 0) + 1
        val billNumber = BillNumberGenerator.formatBillNumber(deviceSeries, nextSeq)
        val billId = UUID.randomUUID().toString()

        val customerId = UUID.randomUUID().toString()
        val customer = CustomerEntity(
            id = customerId,
            name = customerName.trim(),
            mobile = cleanMobile,
            address = customerAddress?.trim()?.takeIf { it.isNotEmpty() },
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        db.customerDao().upsert(customer)

        val bill = BillEntity(
            id = billId,
            billNumber = billNumber,
            deviceSeries = deviceSeries,
            financialYear = fy,
            sequenceNumber = nextSeq,
            billDate = billDate.toString(),
            customerId = customerId,
            customerName = customer.name,
            customerMobile = customer.mobile,
            customerAddress = customer.address,
            gstEnabled = calc.gstEnabled,
            subtotalPaise = calc.subtotalPaise,
            discountType = calcInput.discountType.name,
            discountInputScaled = calcInput.discountValue.multiply(BigDecimal("100")).toLong(),
            discountAmountPaise = calc.discountAmountPaise,
            metalTaxablePaise = calc.metalTaxablePaise,
            makingTaxablePaise = calc.makingTaxablePaise,
            stoneTaxablePaise = calc.stoneTaxablePaise,
            metalCgstPaise = calc.metalCgstPaise,
            metalSgstPaise = calc.metalSgstPaise,
            makingCgstPaise = calc.makingCgstPaise,
            makingSgstPaise = calc.makingSgstPaise,
            stoneGstRateBps = calc.stoneGstRatePercent.multiply(BigDecimal("100")).toInt(),
            stoneCgstPaise = calc.stoneCgstPaise,
            stoneSgstPaise = calc.stoneSgstPaise,
            totalGstPaise = calc.totalGstPaise,
            exchangeValuePaise = calc.exchangeValuePaise,
            roundOffPaise = calc.roundOffPaise,
            grandTotalPaise = calc.grandTotalPaise,
            paidAmountPaise = calc.totalPaidPaise,
            outstandingAmountPaise = calc.balanceDuePaise,
            status = "ACTIVE",
            deviceCode = deviceSeries,
            createdBy = userId,
            syncStatus = "PENDING",
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )

        val itemEntities = calc.items.mapIndexed { idx, item ->
            BillItemEntity(
                id = UUID.randomUUID().toString(),
                billId = billId,
                itemOrder = idx + 1,
                itemName = item.itemName,
                metal = item.metal.name,
                purity = item.purity,
                grossWeightMg = item.grossWeightGrams.multiply(BigDecimal("1000")).toLong(),
                lessWeightMg = item.lessWeightGrams.multiply(BigDecimal("1000")).toLong(),
                netWeightMg = item.netWeightGrams.multiply(BigDecimal("1000")).toLong(),
                ratePerGramPaise = item.ratePerGramPaise,
                metalValuePaise = item.metalValuePaise,
                makingType = item.makingType.name,
                makingInputScaled = item.makingInput.multiply(BigDecimal("100")).toLong(),
                makingAmountPaise = item.makingAmountPaise,
                stoneChargePaise = item.stoneChargePaise,
                huid = item.huid,
                itemAmountPaise = item.itemAmountPaise
            )
        }

        val exchangeEntities = calc.exchanges.map { ex ->
            ExchangeEntity(
                id = UUID.randomUUID().toString(),
                billId = billId,
                metal = ex.metal.name,
                purity = ex.purity,
                weightMg = ex.weightGrams.multiply(BigDecimal("1000")).toLong(),
                ratePerGramPaise = ex.ratePerGramPaise,
                deductionBps = ex.deductionPercent.multiply(BigDecimal("100")).toInt(),
                exchangeValuePaise = ex.exchangeValuePaise
            )
        }

        val paymentEntities = calcInput.payments.filter { it.amountPaise > 0L }.map { p ->
            PaymentEntity(
                id = UUID.randomUUID().toString(),
                billId = billId,
                paymentDate = billDate.toString(),
                amountPaise = p.amountPaise,
                paymentMode = p.mode.name,
                note = "Initial bill payment",
                receivedBy = userId,
                deviceCode = deviceSeries,
                createdAtEpochMs = now
            )
        }

        db.billDao().saveCompleteBill(bill, itemEntities, exchangeEntities, paymentEntities)
        db.auditLogDao().insert(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                entityType = "BILL",
                entityId = billId,
                action = "CREATED",
                fieldName = "billNumber",
                oldValue = null,
                newValue = "$billNumber (${IndianFormatters.formatPaiseDecimal(bill.grandTotalPaise)})",
                reason = "Bill generated",
                userId = userId,
                deviceCode = deviceSeries,
                createdAtEpochMs = now
            )
        )

        enqueueSync("CUSTOMER", customerId, "UPSERT", buildJsonArray {
            add(buildJsonObject {
                put("id", customer.id)
                put("name", customer.name)
                put("mobile", customer.mobile)
                put("address", customer.address)
            })
        }.toString())
        enqueueBillSync(bill, itemEntities, exchangeEntities, paymentEntities)
        syncCoordinator.enqueueImmediateSync()
        return BillWithDetails(bill, itemEntities, exchangeEntities, paymentEntities)
    }

    suspend fun updateExistingBill(
        billId: String,
        customerName: String,
        customerMobile: String?,
        customerAddress: String?,
        billDate: LocalDate,
        calcInput: BillCalculationInput
    ): BillWithDetails {
        require(customerName.isNotBlank()) { "Grahak ka naam zaroori hai" }
        require(!billDate.isAfter(LocalDate.now())) { "Aane wali date ka bill nahi ban sakta" }
        val cleanMobile = customerMobile?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanMobile != null) {
            require(cleanMobile.matches(Regex("^\\d{10}$"))) { "Mobile number 10 digit ka hona chahiye" }
        }

        val existing = db.billDao().getBillWithDetails(billId) ?: error("Bill nahi mila")
        val calc = BillingCalculator.calculateBill(calcInput.copy(payments = emptyList()))
        val now = System.currentTimeMillis()
        val userId = currentUserId()
        val paidPaise = existing.payments.sumOf { it.amountPaise }
        val outstandingPaise = (calc.grandTotalPaise - paidPaise).coerceAtLeast(0L)

        val updatedBill = existing.bill.copy(
            billDate = billDate.toString(),
            customerName = customerName.trim(),
            customerMobile = cleanMobile,
            customerAddress = customerAddress?.trim()?.takeIf { it.isNotEmpty() },
            gstEnabled = calc.gstEnabled,
            subtotalPaise = calc.subtotalPaise,
            discountType = calcInput.discountType.name,
            discountInputScaled = calcInput.discountValue.multiply(BigDecimal("100")).toLong(),
            discountAmountPaise = calc.discountAmountPaise,
            metalTaxablePaise = calc.metalTaxablePaise,
            makingTaxablePaise = calc.makingTaxablePaise,
            stoneTaxablePaise = calc.stoneTaxablePaise,
            metalCgstPaise = calc.metalCgstPaise,
            metalSgstPaise = calc.metalSgstPaise,
            makingCgstPaise = calc.makingCgstPaise,
            makingSgstPaise = calc.makingSgstPaise,
            stoneGstRateBps = calc.stoneGstRatePercent.multiply(BigDecimal("100")).toInt(),
            stoneCgstPaise = calc.stoneCgstPaise,
            stoneSgstPaise = calc.stoneSgstPaise,
            totalGstPaise = calc.totalGstPaise,
            exchangeValuePaise = calc.exchangeValuePaise,
            roundOffPaise = calc.roundOffPaise,
            grandTotalPaise = calc.grandTotalPaise,
            paidAmountPaise = paidPaise,
            outstandingAmountPaise = outstandingPaise,
            syncStatus = "PENDING",
            updatedAtEpochMs = now
        )

        val itemEntities = calc.items.mapIndexed { idx, item ->
            BillItemEntity(
                id = UUID.randomUUID().toString(),
                billId = billId,
                itemOrder = idx + 1,
                itemName = item.itemName,
                metal = item.metal.name,
                purity = item.purity,
                grossWeightMg = item.grossWeightGrams.multiply(BigDecimal("1000")).toLong(),
                lessWeightMg = item.lessWeightGrams.multiply(BigDecimal("1000")).toLong(),
                netWeightMg = item.netWeightGrams.multiply(BigDecimal("1000")).toLong(),
                ratePerGramPaise = item.ratePerGramPaise,
                metalValuePaise = item.metalValuePaise,
                makingType = item.makingType.name,
                makingInputScaled = item.makingInput.multiply(BigDecimal("100")).toLong(),
                makingAmountPaise = item.makingAmountPaise,
                stoneChargePaise = item.stoneChargePaise,
                huid = item.huid,
                itemAmountPaise = item.itemAmountPaise
            )
        }

        val exchangeEntities = calc.exchanges.map { ex ->
            ExchangeEntity(
                id = UUID.randomUUID().toString(),
                billId = billId,
                metal = ex.metal.name,
                purity = ex.purity,
                weightMg = ex.weightGrams.multiply(BigDecimal("1000")).toLong(),
                ratePerGramPaise = ex.ratePerGramPaise,
                deductionBps = ex.deductionPercent.multiply(BigDecimal("100")).toInt(),
                exchangeValuePaise = ex.exchangeValuePaise
            )
        }

        db.billDao().saveCompleteBill(updatedBill, itemEntities, exchangeEntities, emptyList())
        db.auditLogDao().insert(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                entityType = "BILL",
                entityId = billId,
                action = "EDIT",
                fieldName = "grand_total_paise",
                oldValue = existing.bill.grandTotalPaise.toString(),
                newValue = updatedBill.grandTotalPaise.toString(),
                reason = "Bill edited",
                userId = userId,
                deviceCode = currentDeviceCode(),
                createdAtEpochMs = now
            )
        )
        enqueueSync("CLEAR_BILL_CHILDREN", billId, "DELETE", "{}")
        enqueueBillSync(updatedBill, itemEntities, exchangeEntities, emptyList())
        syncCoordinator.enqueueImmediateSync()
        return db.billDao().getBillWithDetails(billId)!!
    }

    suspend fun cancelBill(billId: String, reason: String) {
        require(reason.isNotBlank()) { "Bill cancel karne ka kaaran likhna zaroori hai" }
        val details = db.billDao().getBillWithDetails(billId)
            ?: throw IllegalArgumentException("Bill nahi mila")
        require(details.bill.status != "CANCELLED") { "Bill pehle se cancel hai" }

        val now = System.currentTimeMillis()
        val updated = details.bill.copy(
            status = "CANCELLED",
            cancelReason = reason.trim(),
            syncStatus = "PENDING",
            updatedAtEpochMs = now
        )
        db.billDao().updateBill(updated)
        db.auditLogDao().insert(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                entityType = "BILL",
                entityId = billId,
                action = "CANCELLED",
                fieldName = "status",
                oldValue = "ACTIVE",
                newValue = "CANCELLED",
                reason = reason.trim(),
                userId = currentUserId(),
                deviceCode = currentDeviceCode(),
                createdAtEpochMs = now
            )
        )
        enqueueBillSync(updated, details.items, details.exchanges, emptyList())
        syncCoordinator.enqueueImmediateSync()
    }

    suspend fun recordPayment(
        billId: String,
        amountPaise: Long,
        mode: PaymentMode,
        paymentDate: LocalDate,
        note: String?
    ): PaymentEntity {
        require(amountPaise > 0L) { "Payment amount 0 se zyada hona chahiye" }
        require(!paymentDate.isAfter(LocalDate.now())) { "Aane wali date ka payment nahi ho sakta" }
        val details = db.billDao().getBillWithDetails(billId)
            ?: throw IllegalArgumentException("Bill nahi mila")
        val bill = details.bill
        require(bill.status == "ACTIVE") { "Cancelled bill par payment nahi ho sakta" }
        require(amountPaise <= bill.outstandingAmountPaise) {
            "Payment baaki rakam (${IndianFormatters.formatPaiseDecimal(bill.outstandingAmountPaise)}) se zyada nahi ho sakta"
        }

        val now = System.currentTimeMillis()
        val deviceCode = currentDeviceCode()
        val userId = currentUserId()
        val payment = PaymentEntity(
            id = UUID.randomUUID().toString(),
            billId = billId,
            paymentDate = paymentDate.toString(),
            amountPaise = amountPaise,
            paymentMode = mode.name,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            receivedBy = userId,
            deviceCode = deviceCode,
            createdAtEpochMs = now
        )
        val newPaid = bill.paidAmountPaise + amountPaise
        val newOutstanding = bill.grandTotalPaise - newPaid
        val updatedBill = bill.copy(
            paidAmountPaise = newPaid,
            outstandingAmountPaise = newOutstanding,
            syncStatus = "PENDING",
            updatedAtEpochMs = now
        )
        db.billDao().recordPaymentAndUpdateBill(payment, updatedBill)
        db.auditLogDao().insert(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                entityType = "PAYMENT",
                entityId = payment.id,
                action = "RECORDED",
                fieldName = "paidAmountPaise",
                oldValue = bill.paidAmountPaise.toString(),
                newValue = newPaid.toString(),
                reason = note?.trim() ?: "Payment received via ${mode.displayName}",
                userId = userId,
                deviceCode = deviceCode,
                createdAtEpochMs = now
            )
        )
        enqueueBillSync(updatedBill, emptyList(), emptyList(), listOf(payment))
        syncCoordinator.enqueueImmediateSync()
        return payment
    }

    suspend fun toInvoiceRenderData(details: BillWithDetails, overridePaperSize: PaperSize? = null): InvoiceRenderData {
        val b = details.bill
        val settings = db.shopSettingsDao().getSettings()
        val paperSize = overridePaperSize ?: runCatching {
            PaperSize.valueOf(settings?.defaultPaperSize ?: "A4")
        }.getOrDefault(PaperSize.A4)

        val calcItems = details.items.sortedBy { it.itemOrder }.map { item ->
            CalculatedBillItem(
                itemName = item.itemName,
                metal = MetalType.valueOf(item.metal),
                purity = item.purity,
                grossWeightGrams = BigDecimal.valueOf(item.grossWeightMg, 3),
                lessWeightGrams = BigDecimal.valueOf(item.lessWeightMg, 3),
                netWeightGrams = BigDecimal.valueOf(item.netWeightMg, 3),
                ratePerGramPaise = item.ratePerGramPaise,
                metalValuePaise = item.metalValuePaise,
                makingType = MakingType.valueOf(item.makingType),
                makingInput = BigDecimal.valueOf(item.makingInputScaled, 2),
                makingAmountPaise = item.makingAmountPaise,
                stoneChargePaise = item.stoneChargePaise,
                huid = item.huid,
                itemAmountPaise = item.itemAmountPaise
            )
        }
        val calcExchanges = details.exchanges.map { ex ->
            CalculatedExchangeItem(
                metal = MetalType.valueOf(ex.metal),
                purity = ex.purity,
                weightGrams = BigDecimal.valueOf(ex.weightMg, 3),
                ratePerGramPaise = ex.ratePerGramPaise,
                deductionPercent = BigDecimal.valueOf(ex.deductionBps.toLong(), 2),
                exchangeValuePaise = ex.exchangeValuePaise
            )
        }

        val totalGross = calcItems.fold(BigDecimal.ZERO) { acc, i -> acc.add(i.grossWeightGrams) }
        val totalLess = calcItems.fold(BigDecimal.ZERO) { acc, i -> acc.add(i.lessWeightGrams) }
        val totalNet = calcItems.fold(BigDecimal.ZERO) { acc, i -> acc.add(i.netWeightGrams) }

        val calcResult = BillCalculationResult(
            items = calcItems,
            exchanges = calcExchanges,
            totalGrossWeightGrams = totalGross,
            totalLessWeightGrams = totalLess,
            totalNetWeightGrams = totalNet,
            totalMetalValuePaise = calcItems.sumOf { it.metalValuePaise },
            totalMakingValuePaise = calcItems.sumOf { it.makingAmountPaise },
            totalStoneValuePaise = calcItems.sumOf { it.stoneChargePaise },
            subtotalPaise = b.subtotalPaise,
            discountAmountPaise = b.discountAmountPaise,
            metalDiscountPaise = 0L,
            makingDiscountPaise = 0L,
            stoneDiscountPaise = 0L,
            metalTaxablePaise = b.metalTaxablePaise,
            makingTaxablePaise = b.makingTaxablePaise,
            stoneTaxablePaise = b.stoneTaxablePaise,
            gstEnabled = b.gstEnabled,
            metalCgstPaise = b.metalCgstPaise,
            metalSgstPaise = b.metalSgstPaise,
            metalGstPaise = b.metalCgstPaise + b.metalSgstPaise,
            makingCgstPaise = b.makingCgstPaise,
            makingSgstPaise = b.makingSgstPaise,
            makingGstPaise = b.makingCgstPaise + b.makingSgstPaise,
            stoneGstRatePercent = BigDecimal.valueOf(b.stoneGstRateBps.toLong(), 2),
            stoneCgstPaise = b.stoneCgstPaise,
            stoneSgstPaise = b.stoneSgstPaise,
            stoneGstPaise = b.stoneCgstPaise + b.stoneSgstPaise,
            totalGstPaise = b.totalGstPaise,
            exchangeValuePaise = b.exchangeValuePaise,
            grandTotalBeforeRoundOffPaise = b.grandTotalPaise - b.roundOffPaise,
            roundOffPaise = b.roundOffPaise,
            grandTotalPaise = b.grandTotalPaise,
            totalPaidPaise = b.paidAmountPaise,
            balanceDuePaise = b.outstandingAmountPaise,
            amountInWords = AmountInWords.toIndianCurrencyWords(b.grandTotalPaise)
        )

        val groupedPayments = details.payments
            .groupBy { PaymentMode.valueOf(it.paymentMode) }
            .map { (mode, list) -> mode to list.sumOf { it.amountPaise } }

        val dateFormatted = runCatching {
            LocalDate.parse(b.billDate).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
        }.getOrDefault(b.billDate)

        return InvoiceRenderData(
            billNumber = b.billNumber,
            billDateFormatted = dateFormatted,
            customerName = b.customerName,
            customerMobile = b.customerMobile,
            customerAddress = b.customerAddress,
            calculation = calcResult,
            paymentsByMode = groupedPayments,
            shopMobile = settings?.shopMobile,
            showMobileOnInvoice = settings?.showMobileOnInvoice == true,
            paperSize = paperSize,
            billStatus = b.status,
            cancelReason = b.cancelReason
        )
    }

    private suspend fun enqueueBillSync(
        bill: BillEntity,
        items: List<BillItemEntity>,
        exchanges: List<ExchangeEntity>,
        payments: List<PaymentEntity>
    ) {
        val billPayload = buildJsonArray {
            add(buildJsonObject {
                put("id", bill.id)
                put("bill_number", bill.billNumber)
                put("device_series", bill.deviceSeries)
                put("financial_year", bill.financialYear)
                put("sequence_number", bill.sequenceNumber)
                put("bill_date", bill.billDate)
                put("customer_name", bill.customerName)
                put("customer_mobile", bill.customerMobile)
                put("customer_address", bill.customerAddress)
                put("gst_enabled", bill.gstEnabled)
                put("subtotal_paise", bill.subtotalPaise)
                put("discount_type", bill.discountType)
                put("discount_amount_paise", bill.discountAmountPaise)
                put("metal_taxable_paise", bill.metalTaxablePaise)
                put("making_taxable_paise", bill.makingTaxablePaise)
                put("stone_taxable_paise", bill.stoneTaxablePaise)
                put("metal_cgst_paise", bill.metalCgstPaise)
                put("metal_sgst_paise", bill.metalSgstPaise)
                put("making_cgst_paise", bill.makingCgstPaise)
                put("making_sgst_paise", bill.makingSgstPaise)
                put("stone_gst_rate_bps", bill.stoneGstRateBps)
                put("stone_cgst_paise", bill.stoneCgstPaise)
                put("stone_sgst_paise", bill.stoneSgstPaise)
                put("total_gst_paise", bill.totalGstPaise)
                put("exchange_value_paise", bill.exchangeValuePaise)
                put("round_off_paise", bill.roundOffPaise)
                put("grand_total_paise", bill.grandTotalPaise)
                put("paid_amount_paise", bill.paidAmountPaise)
                put("outstanding_amount_paise", bill.outstandingAmountPaise)
                put("status", bill.status)
                put("cancel_reason", bill.cancelReason)
                put("device_code", bill.deviceCode)
            })
        }.toString()
        enqueueSync("BILL", bill.id, "UPSERT", billPayload)

        if (items.isNotEmpty()) {
            val itemsPayload = buildJsonArray {
                items.forEach { item ->
                    add(buildJsonObject {
                        put("id", item.id)
                        put("bill_id", item.billId)
                        put("item_order", item.itemOrder)
                        put("item_name", item.itemName)
                        put("metal", item.metal)
                        put("purity", item.purity)
                        put("gross_weight_grams", BigDecimal.valueOf(item.grossWeightMg, 3).toPlainString())
                        put("less_weight_grams", BigDecimal.valueOf(item.lessWeightMg, 3).toPlainString())
                        put("net_weight_grams", BigDecimal.valueOf(item.netWeightMg, 3).toPlainString())
                        put("rate_per_gram_paise", item.ratePerGramPaise)
                        put("metal_value_paise", item.metalValuePaise)
                        put("making_type", item.makingType)
                        put("making_input_scaled", item.makingInputScaled)
                        put("making_amount_paise", item.makingAmountPaise)
                        put("stone_charge_paise", item.stoneChargePaise)
                        put("huid", item.huid)
                        put("item_amount_paise", item.itemAmountPaise)
                    })
                }
            }.toString()
            enqueueSync("BILL_ITEM", bill.id, "UPSERT", itemsPayload)
        }

        if (exchanges.isNotEmpty()) {
            val exPayload = buildJsonArray {
                exchanges.forEach { ex ->
                    add(buildJsonObject {
                        put("id", ex.id)
                        put("bill_id", ex.billId)
                        put("metal", ex.metal)
                        put("purity", ex.purity)
                        put("weight_grams", BigDecimal.valueOf(ex.weightMg, 3).toPlainString())
                        put("rate_per_gram_paise", ex.ratePerGramPaise)
                        put("deduction_bps", ex.deductionBps)
                        put("exchange_value_paise", ex.exchangeValuePaise)
                    })
                }
            }.toString()
            enqueueSync("EXCHANGE", bill.id, "UPSERT", exPayload)
        }

        if (payments.isNotEmpty()) {
            val payPayload = buildJsonArray {
                payments.forEach { p ->
                    add(buildJsonObject {
                        put("id", p.id)
                        put("bill_id", p.billId)
                        put("payment_date", p.paymentDate)
                        put("amount_paise", p.amountPaise)
                        put("payment_mode", p.paymentMode)
                        put("note", p.note)
                        put("device_code", p.deviceCode)
                    })
                }
            }.toString()
            enqueueSync("PAYMENT", bill.id, "UPSERT", payPayload)
        }
    }

    private suspend fun enqueueSync(entityType: String, entityId: String, operation: String, payloadJson: String) {
        val now = System.currentTimeMillis()
        db.syncQueueDao().enqueue(
            SyncQueueEntity(
                id = UUID.randomUUID().toString(),
                entityType = entityType,
                entityId = entityId,
                operation = operation,
                payloadJson = payloadJson,
                status = "PENDING",
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
    }
}
