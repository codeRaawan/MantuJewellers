package com.mantujewellers.billing.backup

import com.mantujewellers.billing.calculations.IndianFormatters
import com.mantujewellers.billing.database.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@Serializable
data class BackupPayload(
    val version: Int = 1,
    val createdAtEpochMs: Long,
    val billCount: Int,
    val totalGrandPaise: Long,
    val customers: List<BackupCustomer>,
    val dailyRates: List<BackupDailyRate>,
    val bills: List<BackupBill>,
    val billItems: List<BackupBillItem>,
    val exchanges: List<BackupExchange>,
    val payments: List<BackupPayment>,
    val auditLogs: List<BackupAuditLog>
)

@Serializable
data class BackupEnvelope(
    val checksumSha256: String,
    val payload: BackupPayload
)

@Serializable data class BackupCustomer(val id: String, val name: String, val mobile: String?, val address: String?, val createdAtEpochMs: Long, val updatedAtEpochMs: Long)
@Serializable data class BackupDailyRate(val id: String, val rateDate: String, val gold24kPaise: Long, val gold22kPaise: Long, val gold18kPaise: Long, val gold14kPaise: Long, val silver999Paise: Long, val silver925Paise: Long, val silver80Paise: Long, val updatedBy: String, val deviceCode: String, val createdAtEpochMs: Long)
@Serializable data class BackupBill(val id: String, val billNumber: String, val deviceSeries: String, val financialYear: String, val sequenceNumber: Int, val billDate: String, val customerId: String?, val customerName: String, val customerMobile: String?, val customerAddress: String?, val gstEnabled: Boolean, val subtotalPaise: Long, val discountType: String, val discountInputScaled: Long, val discountAmountPaise: Long, val metalTaxablePaise: Long, val makingTaxablePaise: Long, val stoneTaxablePaise: Long, val metalCgstPaise: Long, val metalSgstPaise: Long, val makingCgstPaise: Long, val makingSgstPaise: Long, val stoneGstRateBps: Int, val stoneCgstPaise: Long, val stoneSgstPaise: Long, val totalGstPaise: Long, val exchangeValuePaise: Long, val roundOffPaise: Long, val grandTotalPaise: Long, val paidAmountPaise: Long, val outstandingAmountPaise: Long, val status: String, val cancelReason: String?, val deviceCode: String, val createdBy: String, val syncStatus: String, val createdAtEpochMs: Long, val updatedAtEpochMs: Long)
@Serializable data class BackupBillItem(val id: String, val billId: String, val itemOrder: Int, val itemName: String, val metal: String, val purity: String, val grossWeightMg: Long, val lessWeightMg: Long, val netWeightMg: Long, val ratePerGramPaise: Long, val metalValuePaise: Long, val makingType: String, val makingInputScaled: Long, val makingAmountPaise: Long, val stoneChargePaise: Long, val huid: String?, val itemAmountPaise: Long)
@Serializable data class BackupExchange(val id: String, val billId: String, val metal: String, val purity: String, val weightMg: Long, val ratePerGramPaise: Long, val deductionBps: Int, val exchangeValuePaise: Long)
@Serializable data class BackupPayment(val id: String, val billId: String, val paymentDate: String, val amountPaise: Long, val paymentMode: String, val note: String?, val receivedBy: String, val deviceCode: String, val createdAtEpochMs: Long)
@Serializable data class BackupAuditLog(val id: String, val entityType: String, val entityId: String, val action: String, val fieldName: String?, val oldValue: String?, val newValue: String?, val reason: String?, val userId: String, val deviceCode: String, val createdAtEpochMs: Long)

object BackupManager {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun createJsonBackup(db: MantuDbGateway, outFile: File): BackupEnvelope {
        val bills = db.billDao().getAllBillsSnapshot()
        val items = db.billDao().getAllItemsSnapshot()
        val exchanges = db.billDao().getAllExchangesSnapshot()
        val payments = db.billDao().getAllPaymentsSnapshot()
        val customers = db.customerDao().getAllSnapshot()
        val rates = db.dailyRateDao().getAllSnapshot()
        val audits = db.auditLogDao().getAllSnapshot()

        val payload = BackupPayload(
            createdAtEpochMs = System.currentTimeMillis(),
            billCount = bills.size,
            totalGrandPaise = bills.filter { it.status == "ACTIVE" }.sumOf { it.grandTotalPaise },
            customers = customers.map { BackupCustomer(it.id, it.name, it.mobile, it.address, it.createdAtEpochMs, it.updatedAtEpochMs) },
            dailyRates = rates.map { BackupDailyRate(it.id, it.rateDate, it.gold24kPaise, it.gold22kPaise, it.gold18kPaise, it.gold14kPaise, it.silver999Paise, it.silver925Paise, it.silver80Paise, it.updatedBy, it.deviceCode, it.createdAtEpochMs) },
            bills = bills.map { BackupBill(it.id, it.billNumber, it.deviceSeries, it.financialYear, it.sequenceNumber, it.billDate, it.customerId, it.customerName, it.customerMobile, it.customerAddress, it.gstEnabled, it.subtotalPaise, it.discountType, it.discountInputScaled, it.discountAmountPaise, it.metalTaxablePaise, it.makingTaxablePaise, it.stoneTaxablePaise, it.metalCgstPaise, it.metalSgstPaise, it.makingCgstPaise, it.makingSgstPaise, it.stoneGstRateBps, it.stoneCgstPaise, it.stoneSgstPaise, it.totalGstPaise, it.exchangeValuePaise, it.roundOffPaise, it.grandTotalPaise, it.paidAmountPaise, it.outstandingAmountPaise, it.status, it.cancelReason, it.deviceCode, it.createdBy, it.syncStatus, it.createdAtEpochMs, it.updatedAtEpochMs) },
            billItems = items.map { BackupBillItem(it.id, it.billId, it.itemOrder, it.itemName, it.metal, it.purity, it.grossWeightMg, it.lessWeightMg, it.netWeightMg, it.ratePerGramPaise, it.metalValuePaise, it.makingType, it.makingInputScaled, it.makingAmountPaise, it.stoneChargePaise, it.huid, it.itemAmountPaise) },
            exchanges = exchanges.map { BackupExchange(it.id, it.billId, it.metal, it.purity, it.weightMg, it.ratePerGramPaise, it.deductionBps, it.exchangeValuePaise) },
            payments = payments.map { BackupPayment(it.id, it.billId, it.paymentDate, it.amountPaise, it.paymentMode, it.note, it.receivedBy, it.deviceCode, it.createdAtEpochMs) },
            auditLogs = audits.map { BackupAuditLog(it.id, it.entityType, it.entityId, it.action, it.fieldName, it.oldValue, it.newValue, it.reason, it.userId, it.deviceCode, it.createdAtEpochMs) }
        )

        val payloadJson = json.encodeToString(payload)
        val envelope = BackupEnvelope(checksumSha256 = sha256(payloadJson), payload = payload)
        outFile.parentFile?.mkdirs()
        outFile.writeText(json.encodeToString(envelope), Charsets.UTF_8)
        return envelope
    }

    /**
     * Validates checksum and bill counts BEFORE modifying any data, then restores transactionally.
     */
    suspend fun restoreFromJson(db: MantuDbGateway, backupJson: String): Result<Int> {
        return try {
            val envelope = json.decodeFromString<BackupEnvelope>(backupJson)
            val recomputed = sha256(json.encodeToString(envelope.payload))
            if (recomputed != envelope.checksumSha256) {
                return Result.failure(IllegalArgumentException("Backup checksum galat hai (corrupt file)"))
            }
            val p = envelope.payload
            if (p.bills.size != p.billCount) {
                return Result.failure(IllegalArgumentException("Backup bill count mismatch"))
            }

            db.runInTransaction {
                val billDao = db.billDao()
                billDao.clearAllPayments()
                billDao.clearAllExchanges()
                billDao.clearAllItems()
                billDao.clearAllBills()

                db.customerDao().upsertAll(p.customers.map {
                    CustomerEntity(it.id, it.name, it.mobile, it.address, it.createdAtEpochMs, it.updatedAtEpochMs)
                })
                db.dailyRateDao().upsertAll(p.dailyRates.map {
                    DailyRateEntity(it.id, it.rateDate, it.gold24kPaise, it.gold22kPaise, it.gold18kPaise, it.gold14kPaise, it.silver999Paise, it.silver925Paise, it.silver80Paise, it.updatedBy, it.deviceCode, it.createdAtEpochMs)
                })
                p.bills.forEach {
                    billDao.insertBill(BillEntity(it.id, it.billNumber, it.deviceSeries, it.financialYear, it.sequenceNumber, it.billDate, it.customerId, it.customerName, it.customerMobile, it.customerAddress, it.gstEnabled, it.subtotalPaise, it.discountType, it.discountInputScaled, it.discountAmountPaise, it.metalTaxablePaise, it.makingTaxablePaise, it.stoneTaxablePaise, it.metalCgstPaise, it.metalSgstPaise, it.makingCgstPaise, it.makingSgstPaise, it.stoneGstRateBps, it.stoneCgstPaise, it.stoneSgstPaise, it.totalGstPaise, it.exchangeValuePaise, it.roundOffPaise, it.grandTotalPaise, it.paidAmountPaise, it.outstandingAmountPaise, it.status, it.cancelReason, it.deviceCode, it.createdBy, it.syncStatus, it.createdAtEpochMs, it.updatedAtEpochMs))
                }
                billDao.insertItems(p.billItems.map {
                    BillItemEntity(it.id, it.billId, it.itemOrder, it.itemName, it.metal, it.purity, it.grossWeightMg, it.lessWeightMg, it.netWeightMg, it.ratePerGramPaise, it.metalValuePaise, it.makingType, it.makingInputScaled, it.makingAmountPaise, it.stoneChargePaise, it.huid, it.itemAmountPaise)
                })
                billDao.insertExchanges(p.exchanges.map {
                    ExchangeEntity(it.id, it.billId, it.metal, it.purity, it.weightMg, it.ratePerGramPaise, it.deductionBps, it.exchangeValuePaise)
                })
                billDao.insertPayments(p.payments.map {
                    PaymentEntity(it.id, it.billId, it.paymentDate, it.amountPaise, it.paymentMode, it.note, it.receivedBy, it.deviceCode, it.createdAtEpochMs)
                })
                db.auditLogDao().insertAll(p.auditLogs.map {
                    AuditLogEntity(it.id, it.entityType, it.entityId, it.action, it.fieldName, it.oldValue, it.newValue, it.reason, it.userId, it.deviceCode, it.createdAtEpochMs)
                })
            }
            Result.success(p.bills.size)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun billsToCsv(bills: List<BillEntity>): String {
        val sb = StringBuilder("BillNumber,Date,Customer,Mobile,GSTEnabled,Subtotal,Discount,TotalGST,Exchange,GrandTotal,Paid,Outstanding,Status,Device\n")
        for (b in bills) {
            sb.append(csvEscape(b.billNumber)).append(',')
                .append(csvEscape(b.billDate)).append(',')
                .append(csvEscape(b.customerName)).append(',')
                .append(csvEscape(b.customerMobile ?: "")).append(',')
                .append(b.gstEnabled).append(',')
                .append(IndianFormatters.formatPaiseDecimal(b.subtotalPaise)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(b.discountAmountPaise)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(b.totalGstPaise)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(b.exchangeValuePaise)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(b.grandTotalPaise)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(b.paidAmountPaise)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(b.outstandingAmountPaise)).append(',')
                .append(b.status).append(',')
                .append(b.deviceCode).append('\n')
        }
        return sb.toString()
    }

    fun billItemsToCsv(items: List<BillItemEntity>): String {
        val sb = StringBuilder("BillId,Order,ItemName,Metal,Purity,GrossWt_g,LessWt_g,NetWt_g,RatePerGram,Making,StoneCharge,HUID,Amount\n")
        for (i in items) {
            sb.append(i.billId).append(',')
                .append(i.itemOrder).append(',')
                .append(csvEscape(i.itemName)).append(',')
                .append(i.metal).append(',')
                .append(csvEscape(i.purity)).append(',')
                .append(IndianFormatters.formatWeightFromMg(i.grossWeightMg)).append(',')
                .append(IndianFormatters.formatWeightFromMg(i.lessWeightMg)).append(',')
                .append(IndianFormatters.formatWeightFromMg(i.netWeightMg)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(i.ratePerGramPaise)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(i.makingAmountPaise)).append(',')
                .append(IndianFormatters.formatPaiseDecimal(i.stoneChargePaise)).append(',')
                .append(csvEscape(i.huid ?: "")).append(',')
                .append(IndianFormatters.formatPaiseDecimal(i.itemAmountPaise)).append('\n')
        }
        return sb.toString()
    }

    fun paymentsToCsv(payments: List<PaymentEntity>): String {
        val sb = StringBuilder("PaymentId,BillId,Date,Mode,Amount,Note,Device\n")
        for (p in payments) {
            sb.append(p.id).append(',')
                .append(p.billId).append(',')
                .append(p.paymentDate).append(',')
                .append(p.paymentMode).append(',')
                .append(IndianFormatters.formatPaiseDecimal(p.amountPaise)).append(',')
                .append(csvEscape(p.note ?: "")).append(',')
                .append(p.deviceCode).append('\n')
        }
        return sb.toString()
    }

    /**
     * Writes a genuine OpenXML .xlsx workbook containing Bills, Bill Items, and Payments sheets.
     */
    fun writeExcelWorkbook(
        bills: List<BillEntity>,
        items: List<BillItemEntity>,
        payments: List<PaymentEntity>,
        outFile: File
    ) {
        outFile.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            fun putEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            putEntry("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
            putEntry("_rels/.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            putEntry("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/></Relationships>""")
            putEntry("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Bills" sheetId="1" r:id="rId1"/><sheet name="BillItems" sheetId="2" r:id="rId2"/><sheet name="Payments" sheetId="3" r:id="rId3"/></sheets></workbook>""")

            val billRows = listOf(listOf("Bill No", "Date", "Customer", "GST", "Grand Total", "Paid", "Outstanding", "Status")) +
                bills.map { listOf(it.billNumber, it.billDate, it.customerName, if (it.gstEnabled) "YES" else "NO", IndianFormatters.formatPaiseDecimal(it.grandTotalPaise), IndianFormatters.formatPaiseDecimal(it.paidAmountPaise), IndianFormatters.formatPaiseDecimal(it.outstandingAmountPaise), it.status) }
            putEntry("xl/worksheets/sheet1.xml", buildWorksheetXml(billRows))

            val itemRows = listOf(listOf("Bill ID", "Item", "Metal", "Purity", "Net Wt (g)", "Amount")) +
                items.map { listOf(it.billId, it.itemName, it.metal, it.purity, IndianFormatters.formatWeightFromMg(it.netWeightMg), IndianFormatters.formatPaiseDecimal(it.itemAmountPaise)) }
            putEntry("xl/worksheets/sheet2.xml", buildWorksheetXml(itemRows))

            val payRows = listOf(listOf("Bill ID", "Date", "Mode", "Amount", "Note")) +
                payments.map { listOf(it.billId, it.paymentDate, it.paymentMode, IndianFormatters.formatPaiseDecimal(it.amountPaise), it.note ?: "") }
            putEntry("xl/worksheets/sheet3.xml", buildWorksheetXml(payRows))
        }
    }

    suspend fun createMonthlyArchiveZip(
        db: MantuDbGateway,
        archiveMonth: String,
        summaryPdfFile: File?,
        outZipFile: File,
        deviceCode: String
    ): ArchiveEntity {
        val bills = db.billDao().getAllBillsSnapshot().filter { it.billDate.startsWith(archiveMonth) }
        val billIds = bills.map { it.id }.toSet()
        val items = db.billDao().getAllItemsSnapshot().filter { it.billId in billIds }
        val payments = db.billDao().getAllPaymentsSnapshot().filter { it.paymentDate.startsWith(archiveMonth) }

        val tempJson = File(outZipFile.parentFile, "backup_$archiveMonth.json")
        val envelope = createJsonBackup(db, tempJson)

        val tempXlsx = File(outZipFile.parentFile, "MantuJewellers_$archiveMonth.xlsx")
        writeExcelWorkbook(bills, items, payments, tempXlsx)

        outZipFile.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(outZipFile)).use { zos ->
            fun addText(name: String, text: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            fun addFile(name: String, file: File) {
                zos.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            addText("bills.csv", billsToCsv(bills))
            addText("bill_items.csv", billItemsToCsv(items))
            addText("payments.csv", paymentsToCsv(payments))
            addFile("backup.json", tempJson)
            addFile("report_$archiveMonth.xlsx", tempXlsx)
            if (summaryPdfFile != null && summaryPdfFile.exists()) {
                addFile("monthly_summary_$archiveMonth.pdf", summaryPdfFile)
            }
        }
        tempJson.delete()
        tempXlsx.delete()

        val activeBills = bills.filter { it.status == "ACTIVE" }
        val entity = ArchiveEntity(
            id = UUID.randomUUID().toString(),
            archiveMonth = archiveMonth,
            filePath = outZipFile.absolutePath,
            billCount = activeBills.size,
            totalGrandPaise = activeBills.sumOf { it.grandTotalPaise },
            checksumSha256 = envelope.checksumSha256,
            deviceCode = deviceCode,
            createdAtEpochMs = System.currentTimeMillis()
        )
        db.archiveDao().insert(entity)
        return entity
    }

    private fun buildWorksheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder("""<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, cols ->
            sb.append("<row r=\"${rIdx + 1}\">")
            cols.forEach { cell ->
                sb.append("<c t=\"inlineStr\"><is><t>").append(xmlEscape(cell)).append("</t></is></c>")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun xmlEscape(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun csvEscape(s: String): String {
        val escaped = s.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
