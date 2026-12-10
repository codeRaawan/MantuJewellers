package com.mantujewellers.billing.sync

import android.content.Context
import androidx.work.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncWorkerEntryPoint {
    fun syncProcessor(): SyncProcessor
}

class MantuSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ep = EntryPointAccessors.fromApplication(applicationContext, SyncWorkerEntryPoint::class.java)
        val ok = ep.syncProcessor().processQueue()
        return if (ok) Result.success() else Result.retry()
    }
}

@Singleton
class AndroidSyncCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val syncProcessor: SyncProcessor
) : SyncCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var foregroundPollJob: Job? = null

    override fun enqueueImmediateSync() {
        scope.launch {
            runCatching { syncProcessor.processQueue() }
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<MantuSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "mantu_immediate_sync",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    override fun schedulePeriodicSync() {
        if (foregroundPollJob?.isActive != true) {
            foregroundPollJob = scope.launch {
                while (isActive) {
                    delay(20_000L)
                    runCatching { syncProcessor.processQueue() }
                }
            }
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<MantuSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "mantu_periodic_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
