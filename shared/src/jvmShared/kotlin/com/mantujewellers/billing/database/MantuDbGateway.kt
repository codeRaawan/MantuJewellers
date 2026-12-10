package com.mantujewellers.billing.database

import androidx.room.Embedded
import androidx.room.Relation
import kotlinx.coroutines.flow.Flow

data class BillWithDetails(
    @Embedded val bill: BillEntity,
    @Relation(parentColumn = "id", entityColumn = "billId")
    val items: List<BillItemEntity>,
    @Relation(parentColumn = "id", entityColumn = "billId")
    val exchanges: List<ExchangeEntity>,
    @Relation(parentColumn = "id", entityColumn = "billId")
    val payments: List<PaymentEntity>
)

interface ShopSettingsStore {
    fun observeSettings(): Flow<ShopSettingsEntity?>
    suspend fun getSettings(): ShopSettingsEntity?
    suspend fun upsert(settings: ShopSettingsEntity)
}

interface LicenseAndDeviceStore {
    fun observeLicense(): Flow<LicenseEntity?>
    suspend fun getLicense(): LicenseEntity?
    suspend fun upsertLicense(license: LicenseEntity)
    fun observeDevices(): Flow<List<DeviceEntity>>
    suspend fun upsertDevices(devices: List<DeviceEntity>)
    suspend fun clearDevices()
}

interface CustomerStore {
    fun observeAll(): Flow<List<CustomerEntity>>
    suspend fun search(query: String): List<CustomerEntity>
    suspend fun getAllSnapshot(): List<CustomerEntity>
    suspend fun upsert(customer: CustomerEntity)
    suspend fun upsertAll(customers: List<CustomerEntity>)
}

interface DailyRateStore {
    fun observeLatestRate(): Flow<DailyRateEntity?>
    suspend fun getLatestRate(): DailyRateEntity?
    fun observeHistory(): Flow<List<DailyRateEntity>>
    suspend fun getAllSnapshot(): List<DailyRateEntity>
    suspend fun insert(rate: DailyRateEntity)
    suspend fun upsertAll(rates: List<DailyRateEntity>)
}

interface BillStore {
    fun observeAllBillsWithDetails(): Flow<List<BillWithDetails>>
    fun observeBillWithDetails(billId: String): Flow<BillWithDetails?>
    suspend fun getBillWithDetails(billId: String): BillWithDetails?
    suspend fun getMaxSequenceForSeries(series: String, fy: String): Int?
    suspend fun getActiveBillsBetween(fromDate: String, toDate: String): List<BillEntity>
    suspend fun getAllBillsSnapshot(): List<BillEntity>
    suspend fun getAllItemsSnapshot(): List<BillItemEntity>
    suspend fun getAllExchangesSnapshot(): List<ExchangeEntity>
    suspend fun getAllPaymentsSnapshot(): List<PaymentEntity>
    suspend fun getPaymentsBetween(fromDate: String, toDate: String): List<PaymentEntity>
    suspend fun insertBill(bill: BillEntity)
    suspend fun insertItems(items: List<BillItemEntity>)
    suspend fun insertExchanges(exchanges: List<ExchangeEntity>)
    suspend fun insertPayments(payments: List<PaymentEntity>)
    suspend fun deleteItemsForBill(billId: String)
    suspend fun deleteExchangesForBill(billId: String)
    suspend fun updateBill(bill: BillEntity)
    suspend fun updateSyncStatus(billId: String, status: String, updatedAt: Long)
    fun observePendingSyncCount(): Flow<Int>
    suspend fun saveCompleteBill(
        bill: BillEntity,
        items: List<BillItemEntity>,
        exchanges: List<ExchangeEntity>,
        payments: List<PaymentEntity>
    )
    suspend fun recordPaymentAndUpdateBill(payment: PaymentEntity, updatedBill: BillEntity)
    suspend fun clearAllPayments()
    suspend fun clearAllExchanges()
    suspend fun clearAllItems()
    suspend fun clearAllBills()
}

interface AuditLogStore {
    fun observeRecent(): Flow<List<AuditLogEntity>>
    fun observeForEntity(entityId: String): Flow<List<AuditLogEntity>>
    suspend fun getAllSnapshot(): List<AuditLogEntity>
    suspend fun insert(log: AuditLogEntity)
    suspend fun insertAll(logs: List<AuditLogEntity>)
}

interface ArchiveStore {
    fun observeAll(): Flow<List<ArchiveEntity>>
    suspend fun insert(archive: ArchiveEntity)
}

interface SyncQueueStore {
    suspend fun getPendingItems(): List<SyncQueueEntity>
    fun observePendingCount(): Flow<Int>
    suspend fun enqueue(item: SyncQueueEntity)
    suspend fun updateStatus(id: String, status: String, retryCount: Int, lastError: String?, updatedAt: Long)
    suspend fun pruneDone()
}

interface MantuDbGateway {
    fun shopSettingsDao(): ShopSettingsStore
    fun licenseAndDeviceDao(): LicenseAndDeviceStore
    fun customerDao(): CustomerStore
    fun dailyRateDao(): DailyRateStore
    fun billDao(): BillStore
    fun auditLogDao(): AuditLogStore
    fun archiveDao(): ArchiveStore
    fun syncQueueDao(): SyncQueueStore
    suspend fun <R> runInTransaction(block: suspend () -> R): R
}
