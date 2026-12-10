package com.mantujewellers.billing.sync

interface SyncCoordinator {
    fun schedulePeriodicSync()
    fun enqueueImmediateSync()
}
