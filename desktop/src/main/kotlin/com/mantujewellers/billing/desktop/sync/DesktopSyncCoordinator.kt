package com.mantujewellers.billing.desktop.sync

import com.mantujewellers.billing.sync.SyncCoordinator
import com.mantujewellers.billing.sync.SyncProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DesktopSyncCoordinator(
    private val syncProcessor: SyncProcessor
) : SyncCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var periodicJob: Job? = null

    override fun enqueueImmediateSync() {
        scope.launch {
            runCatching { syncProcessor.processQueue() }
        }
    }

    override fun schedulePeriodicSync() {
        if (periodicJob?.isActive == true) return
        periodicJob = scope.launch {
            while (isActive) {
                delay(20_000L)
                runCatching { syncProcessor.processQueue() }
            }
        }
    }
}
