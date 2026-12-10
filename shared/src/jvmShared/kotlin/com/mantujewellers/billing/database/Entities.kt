package com.mantujewellers.billing.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mantujewellers.billing.core.ShopIdentity

@Entity(tableName = "shop_settings")
data class ShopSettingsEntity(
    @PrimaryKey val id: String = "DEFAULT_SHOP",
    val shopName: String = ShopIdentity.SHOP_NAME,
    val shopAddress: String = ShopIdentity.SHOP_ADDRESS,
    val gstin: String = ShopIdentity.GSTIN,
    val shopMobile: String? = null,
    val showMobileOnInvoice: Boolean = false,
    val defaultPaperSize: String = "A4", // A4, A5, THERMAL_80MM
    val exchangeGstMode: String = "AFTER_EXCHANGE_PROVISIONAL",
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val fullName: String,
    val role: String, // OWNER, STAFF
    val email: String?,
    val isActive: Boolean = true
)

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val id: String,
    val deviceCode: String, // MJ-M, MJ-O, MJ-L
    val hardwareId: String,
    val deviceName: String,
    val isActive: Boolean = true,
    val activatedAtEpochMs: Long,
    val lastVerifiedAtEpochMs: Long,
    val revokedAtEpochMs: Long? = null
)

@Entity(tableName = "licenses")
data class LicenseEntity(
    @PrimaryKey val id: String = "LOCAL_LICENSE",
    val deviceCode: String, // MJ-M or MJ-O
    val hardwareId: String,
    val status: String, // ACTIVE, REVOKED, EXPIRED, UNACTIVATED
    val lastServerVerifiedEpochMs: Long = 0L,
    val graceDays: Int = 7
)

@Entity(
    tableName = "customers",
    indices = [Index("name"), Index("mobile")]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mobile: String?,
    val address: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "daily_rates",
    indices = [Index(value = ["rateDate", "createdAtEpochMs"])]
)
data class DailyRateEntity(
    @PrimaryKey val id: String,
    val rateDate: String, // YYYY-MM-DD
    val gold24kPaise: Long,
    val gold22kPaise: Long,
    val gold18kPaise: Long,
    val gold14kPaise: Long,
    val silver999Paise: Long,
    val silver925Paise: Long,
    val silver80Paise: Long,
    val updatedBy: String,
    val deviceCode: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "bills",
    indices = [
        Index(value = ["billNumber", "financialYear"], unique = true),
        Index("billDate"),
        Index("customerName"),
        Index("status"),
        Index("syncStatus")
    ]
)
data class BillEntity(
    @PrimaryKey val id: String,
    val billNumber: String,
    val deviceSeries: String, // MJ-M, MJ-O, MJ-L
    val financialYear: String, // e.g. 2026-27
    val sequenceNumber: Int,
    val billDate: String, // YYYY-MM-DD
    val customerId: String?,
    val customerName: String,
    val customerMobile: String?,
    val customerAddress: String?,
    val gstEnabled: Boolean,
    val subtotalPaise: Long,
    val discountType: String, // NONE, FIXED, PERCENTAGE
    val discountInputScaled: Long, // paise for FIXED, bps for PERCENTAGE
    val discountAmountPaise: Long,
    val metalTaxablePaise: Long,
    val makingTaxablePaise: Long,
    val stoneTaxablePaise: Long,
    val metalCgstPaise: Long,
    val metalSgstPaise: Long,
    val makingCgstPaise: Long,
    val makingSgstPaise: Long,
    val stoneGstRateBps: Int,
    val stoneCgstPaise: Long,
    val stoneSgstPaise: Long,
    val totalGstPaise: Long,
    val exchangeValuePaise: Long,
    val roundOffPaise: Long,
    val grandTotalPaise: Long,
    val paidAmountPaise: Long,
    val outstandingAmountPaise: Long,
    val status: String, // ACTIVE, CANCELLED
    val cancelReason: String? = null,
    val deviceCode: String,
    val createdBy: String,
    val syncStatus: String = "PENDING", // SYNCED, PENDING, FAILED
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "bill_items",
    foreignKeys = [
        ForeignKey(
            entity = BillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("billId")]
)
data class BillItemEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val itemOrder: Int,
    val itemName: String,
    val metal: String, // GOLD, SILVER
    val purity: String,
    val grossWeightMg: Long,
    val lessWeightMg: Long,
    val netWeightMg: Long,
    val ratePerGramPaise: Long,
    val metalValuePaise: Long,
    val makingType: String, // PERCENTAGE, PER_GRAM, FLAT
    val makingInputScaled: Long,
    val makingAmountPaise: Long,
    val stoneChargePaise: Long,
    val huid: String?,
    val itemAmountPaise: Long
)

@Entity(
    tableName = "exchanges",
    foreignKeys = [
        ForeignKey(
            entity = BillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("billId")]
)
data class ExchangeEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val metal: String,
    val purity: String,
    val weightMg: Long,
    val ratePerGramPaise: Long,
    val deductionBps: Int,
    val exchangeValuePaise: Long
)

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = BillEntity::class,
            parentColumns = ["id"],
            childColumns = ["billId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("billId"), Index("paymentDate")]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val billId: String,
    val paymentDate: String, // YYYY-MM-DD
    val amountPaise: Long,
    val paymentMode: String, // CASH, UPI, CARD, BANK
    val note: String?,
    val receivedBy: String,
    val deviceCode: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["entityType", "entityId"])]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val action: String,
    val fieldName: String?,
    val oldValue: String?,
    val newValue: String?,
    val reason: String?,
    val userId: String,
    val deviceCode: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "archives")
data class ArchiveEntity(
    @PrimaryKey val id: String,
    val archiveMonth: String, // YYYY-MM
    val filePath: String,
    val billCount: Int,
    val totalGrandPaise: Long,
    val checksumSha256: String,
    val deviceCode: String,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "sync_queue",
    indices = [Index("status"), Index("createdAtEpochMs")]
)
data class SyncQueueEntity(
    @PrimaryKey val id: String,
    val entityType: String, // BILL, PAYMENT, RATE, CUSTOMER, AUDIT
    val entityId: String,
    val operation: String, // UPSERT, CANCEL
    val payloadJson: String,
    val status: String = "PENDING", // PENDING, IN_PROGRESS, FAILED, DONE
    val retryCount: Int = 0,
    val lastError: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
