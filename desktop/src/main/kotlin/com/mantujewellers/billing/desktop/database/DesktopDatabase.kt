package com.mantujewellers.billing.desktop.database

import androidx.room.*
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.mantujewellers.billing.database.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import java.io.File

@Dao
interface DesktopShopSettingsDao : ShopSettingsStore {
    @Query("SELECT * FROM shop_settings WHERE id = 'DEFAULT_SHOP'")
    override fun observeSettings(): Flow<ShopSettingsEntity?>

    @Query("SELECT * FROM shop_settings WHERE id = 'DEFAULT_SHOP'")
    override suspend fun getSettings(): ShopSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun upsert(settings: ShopSettingsEntity)
}

@Dao
interface DesktopLicenseAndDeviceDao : LicenseAndDeviceStore {
    @Query("SELECT * FROM licenses WHERE id = 'LOCAL_LICENSE'")
    override fun observeLicense(): Flow<LicenseEntity?>

    @Query("SELECT * FROM licenses WHERE id = 'LOCAL_LICENSE'")
    override suspend fun getLicense(): LicenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun upsertLicense(license: LicenseEntity)

    @Query("SELECT * FROM devices ORDER BY activatedAtEpochMs ASC")
    override fun observeDevices(): Flow<List<DeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun upsertDevices(devices: List<DeviceEntity>)

    @Query("DELETE FROM devices")
    override suspend fun clearDevices()
}

@Dao
interface DesktopCustomerDao : CustomerStore {
    @Query("SELECT * FROM customers ORDER BY name ASC")
    override fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE name LIKE '%' || :query || '%' OR mobile LIKE '%' || :query || '%' ORDER BY name ASC LIMIT 25")
    override suspend fun search(query: String): List<CustomerEntity>

    @Query("SELECT * FROM customers")
    override suspend fun getAllSnapshot(): List<CustomerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun upsert(customer: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun upsertAll(customers: List<CustomerEntity>)
}

@Dao
interface DesktopDailyRateDao : DailyRateStore {
    @Query("SELECT * FROM daily_rates ORDER BY rateDate DESC, createdAtEpochMs DESC LIMIT 1")
    override fun observeLatestRate(): Flow<DailyRateEntity?>

    @Query("SELECT * FROM daily_rates ORDER BY rateDate DESC, createdAtEpochMs DESC LIMIT 1")
    override suspend fun getLatestRate(): DailyRateEntity?

    @Query("SELECT * FROM daily_rates ORDER BY rateDate DESC, createdAtEpochMs DESC LIMIT 30")
    override fun observeHistory(): Flow<List<DailyRateEntity>>

    @Query("SELECT * FROM daily_rates")
    override suspend fun getAllSnapshot(): List<DailyRateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insert(rate: DailyRateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun upsertAll(rates: List<DailyRateEntity>)
}

@Dao
interface DesktopBillDao : BillStore {
    @Transaction
    @Query("SELECT * FROM bills ORDER BY createdAtEpochMs DESC")
    override fun observeAllBillsWithDetails(): Flow<List<BillWithDetails>>

    @Transaction
    @Query("SELECT * FROM bills WHERE id = :billId")
    override fun observeBillWithDetails(billId: String): Flow<BillWithDetails?>

    @Transaction
    @Query("SELECT * FROM bills WHERE id = :billId")
    override suspend fun getBillWithDetails(billId: String): BillWithDetails?

    @Query("SELECT MAX(sequenceNumber) FROM bills WHERE deviceSeries = :series AND financialYear = :fy")
    override suspend fun getMaxSequenceForSeries(series: String, fy: String): Int?

    @Query("SELECT * FROM bills WHERE status = 'ACTIVE' AND billDate BETWEEN :fromDate AND :toDate ORDER BY createdAtEpochMs DESC")
    override suspend fun getActiveBillsBetween(fromDate: String, toDate: String): List<BillEntity>

    @Query("SELECT * FROM bills")
    override suspend fun getAllBillsSnapshot(): List<BillEntity>

    @Query("SELECT * FROM bill_items")
    override suspend fun getAllItemsSnapshot(): List<BillItemEntity>

    @Query("SELECT * FROM exchanges")
    override suspend fun getAllExchangesSnapshot(): List<ExchangeEntity>

    @Query("SELECT * FROM payments")
    override suspend fun getAllPaymentsSnapshot(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE paymentDate BETWEEN :fromDate AND :toDate")
    override suspend fun getPaymentsBetween(fromDate: String, toDate: String): List<PaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insertBill(bill: BillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insertItems(items: List<BillItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insertExchanges(exchanges: List<ExchangeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insertPayments(payments: List<PaymentEntity>)

    @Query("DELETE FROM bill_items WHERE billId = :billId")
    override suspend fun deleteItemsForBill(billId: String)

    @Query("DELETE FROM exchanges WHERE billId = :billId")
    override suspend fun deleteExchangesForBill(billId: String)

    @Update
    override suspend fun updateBill(bill: BillEntity)

    @Query("UPDATE bills SET syncStatus = :status, updatedAtEpochMs = :updatedAt WHERE id = :billId")
    override suspend fun updateSyncStatus(billId: String, status: String, updatedAt: Long)

    @Query("SELECT COUNT(*) FROM bills WHERE syncStatus != 'SYNCED'")
    override fun observePendingSyncCount(): Flow<Int>

    @Transaction
    override suspend fun saveCompleteBill(
        bill: BillEntity,
        items: List<BillItemEntity>,
        exchanges: List<ExchangeEntity>,
        payments: List<PaymentEntity>
    ) {
        insertBill(bill)
        deleteItemsForBill(bill.id)
        deleteExchangesForBill(bill.id)
        if (items.isNotEmpty()) insertItems(items)
        if (exchanges.isNotEmpty()) insertExchanges(exchanges)
        if (payments.isNotEmpty()) insertPayments(payments)
    }

    @Transaction
    override suspend fun recordPaymentAndUpdateBill(payment: PaymentEntity, updatedBill: BillEntity) {
        insertPayments(listOf(payment))
        updateBill(updatedBill)
    }

    @Query("DELETE FROM payments")
    override suspend fun clearAllPayments()

    @Query("DELETE FROM exchanges")
    override suspend fun clearAllExchanges()

    @Query("DELETE FROM bill_items")
    override suspend fun clearAllItems()

    @Query("DELETE FROM bills")
    override suspend fun clearAllBills()
}

@Dao
interface DesktopAuditLogDao : AuditLogStore {
    @Query("SELECT * FROM audit_logs ORDER BY createdAtEpochMs DESC LIMIT 200")
    override fun observeRecent(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE entityId = :entityId ORDER BY createdAtEpochMs DESC")
    override fun observeForEntity(entityId: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs")
    override suspend fun getAllSnapshot(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insert(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insertAll(logs: List<AuditLogEntity>)
}

@Dao
interface DesktopArchiveDao : ArchiveStore {
    @Query("SELECT * FROM archives ORDER BY createdAtEpochMs DESC")
    override fun observeAll(): Flow<List<ArchiveEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun insert(archive: ArchiveEntity)
}

@Dao
interface DesktopSyncQueueDao : SyncQueueStore {
    @Query("SELECT * FROM sync_queue WHERE status IN ('PENDING', 'FAILED') ORDER BY createdAtEpochMs ASC")
    override suspend fun getPendingItems(): List<SyncQueueEntity>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status IN ('PENDING', 'FAILED')")
    override fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    override suspend fun enqueue(item: SyncQueueEntity)

    @Query("UPDATE sync_queue SET status = :status, retryCount = :retryCount, lastError = :lastError, updatedAtEpochMs = :updatedAt WHERE id = :id")
    override suspend fun updateStatus(id: String, status: String, retryCount: Int, lastError: String?, updatedAt: Long)

    @Query("DELETE FROM sync_queue WHERE status = 'DONE'")
    override suspend fun pruneDone()
}

@Database(
    entities = [
        ShopSettingsEntity::class,
        ProfileEntity::class,
        DeviceEntity::class,
        LicenseEntity::class,
        CustomerEntity::class,
        DailyRateEntity::class,
        BillEntity::class,
        BillItemEntity::class,
        ExchangeEntity::class,
        PaymentEntity::class,
        AuditLogEntity::class,
        ArchiveEntity::class,
        SyncQueueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DesktopMantuDatabase : RoomDatabase(), MantuDbGateway {
    abstract override fun shopSettingsDao(): DesktopShopSettingsDao
    abstract override fun licenseAndDeviceDao(): DesktopLicenseAndDeviceDao
    abstract override fun customerDao(): DesktopCustomerDao
    abstract override fun dailyRateDao(): DesktopDailyRateDao
    abstract override fun billDao(): DesktopBillDao
    abstract override fun auditLogDao(): DesktopAuditLogDao
    abstract override fun archiveDao(): DesktopArchiveDao
    abstract override fun syncQueueDao(): DesktopSyncQueueDao

    override suspend fun <R> runInTransaction(block: suspend () -> R): R {
        return useWriterConnection { transactor ->
            transactor.immediateTransaction {
                block()
            }
        }
    }

    companion object {
        fun create(dbFile: File): DesktopMantuDatabase {
            dbFile.parentFile?.mkdirs()
            return Room.databaseBuilder<DesktopMantuDatabase>(
                name = dbFile.absolutePath
            )
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        }
    }
}
