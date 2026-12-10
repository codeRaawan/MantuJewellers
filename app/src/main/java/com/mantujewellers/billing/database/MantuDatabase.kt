package com.mantujewellers.billing.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.withTransaction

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
abstract class MantuDatabase : RoomDatabase(), MantuDbGateway {
    abstract override fun shopSettingsDao(): ShopSettingsDao
    abstract override fun licenseAndDeviceDao(): LicenseAndDeviceDao
    abstract override fun customerDao(): CustomerDao
    abstract override fun dailyRateDao(): DailyRateDao
    abstract override fun billDao(): BillDao
    abstract override fun auditLogDao(): AuditLogDao
    abstract override fun archiveDao(): ArchiveDao
    abstract override fun syncQueueDao(): SyncQueueDao

    override suspend fun <R> runInTransaction(block: suspend () -> R): R =
        withTransaction { block() }
}
