package com.mantujewellers.billing.core

import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mantujewellers.billing.data.MantuRepository
import com.mantujewellers.billing.database.*
import com.mantujewellers.billing.network.SupabaseApiClient
import com.mantujewellers.billing.notifications.BillNotificationHelper
import com.mantujewellers.billing.pdf.InvoicePdfAndPrintHelper
import com.mantujewellers.billing.printing.PaperSize
import com.mantujewellers.billing.security.CredentialStore
import com.mantujewellers.billing.security.SecureCredentialStore
import com.mantujewellers.billing.sync.AndroidSyncCoordinator
import com.mantujewellers.billing.sync.SyncCoordinator
import com.mantujewellers.billing.sync.SyncProcessor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MantuDatabase {
        lateinit var db: MantuDatabase
        db = Room.databaseBuilder(
            context,
            MantuDatabase::class.java,
            "mantu_jewellers_billing.db"
        )
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                    super.onCreate(sqliteDb)
                    CoroutineScope(Dispatchers.IO).launch {
                        db.shopSettingsDao().upsert(ShopSettingsEntity())
                    }
                }
            })
            .build()
        return db
    }

    @Provides @Singleton fun provideDbGateway(db: MantuDatabase): MantuDbGateway = db
    @Provides fun provideShopSettingsDao(db: MantuDatabase): ShopSettingsDao = db.shopSettingsDao()
    @Provides fun provideLicenseAndDeviceDao(db: MantuDatabase): LicenseAndDeviceDao = db.licenseAndDeviceDao()
    @Provides fun provideCustomerDao(db: MantuDatabase): CustomerDao = db.customerDao()
    @Provides fun provideDailyRateDao(db: MantuDatabase): DailyRateDao = db.dailyRateDao()
    @Provides fun provideBillDao(db: MantuDatabase): BillDao = db.billDao()
    @Provides fun provideAuditLogDao(db: MantuDatabase): AuditLogDao = db.auditLogDao()
    @Provides fun provideArchiveDao(db: MantuDatabase): ArchiveDao = db.archiveDao()
    @Provides fun provideSyncQueueDao(db: MantuDatabase): SyncQueueDao = db.syncQueueDao()

    @Provides @Singleton fun provideCredentialStore(impl: SecureCredentialStore): CredentialStore = impl

    @Provides @Singleton fun provideSupabaseApiClient(credentialStore: CredentialStore): SupabaseApiClient =
        SupabaseApiClient(credentialStore)

    @Provides @Singleton fun provideSyncProcessor(
        @ApplicationContext context: Context,
        db: MantuDbGateway,
        api: SupabaseApiClient,
        credentialStore: CredentialStore
    ): SyncProcessor = SyncProcessor(
        db = db,
        api = api,
        credentialStore = credentialStore,
        onBillUpdated = { event ->
            BillNotificationHelper.showBillUpdateNotification(context, event)
        }
    )

    @Provides @Singleton fun provideSyncCoordinator(impl: AndroidSyncCoordinator): SyncCoordinator = impl

    @Provides @Singleton fun provideMantuRepository(
        db: MantuDbGateway,
        credentialStore: CredentialStore,
        syncCoordinator: SyncCoordinator
    ): MantuRepository = MantuRepository(db, credentialStore, syncCoordinator)

    @Provides @Singleton fun providePlatformBridge(@ApplicationContext context: Context): PlatformBridge =
        object : PlatformBridge {
            override val filesDir: File get() = context.filesDir
            override val deviceName: String get() = "${Build.MANUFACTURER} ${Build.MODEL}"

            override suspend fun loadAssetText(assetName: String): String =
                context.assets.open(assetName).bufferedReader().use { it.readText() }

            override suspend fun exportHtmlToPdf(html: String, paperSize: PaperSize, outFile: File): File =
                InvoicePdfAndPrintHelper.exportHtmlToPdf(
                    context = context,
                    activity = AndroidWebViewHolder.currentActivity?.get(),
                    html = html,
                    paperSize = paperSize,
                    outputFile = outFile
                )

            override suspend fun savePdfToPublicDownloads(sourcePdf: File, fileName: String): String =
                InvoicePdfAndPrintHelper.savePdfToDownloads(context, sourcePdf, fileName)

            override fun shareOrOpenFile(file: File, title: String) {
                val activity = AndroidWebViewHolder.currentActivity?.get()
                when (file.extension.lowercase()) {
                    "csv" -> InvoicePdfAndPrintHelper.shareCsvFile(context, activity, file, title)
                    "xlsx" -> InvoicePdfAndPrintHelper.shareExcelFile(context, activity, file, title)
                    else -> InvoicePdfAndPrintHelper.sharePdfFile(context, activity, file, title)
                }
            }

            override fun printInvoice(html: String, jobName: String, paperSize: PaperSize) {
                val wv = AndroidWebViewHolder.currentWebView?.get() ?: return
                val activity = AndroidWebViewHolder.currentActivity?.get() ?: return
                InvoicePdfAndPrintHelper.printViaAndroidPrintManager(activity, wv, jobName, paperSize)
            }
        }
}
