package com.mantujewellers.billing.security

import com.mantujewellers.billing.database.LicenseEntity

enum class LicenseAccessState {
    UNACTIVATED,
    ACTIVE,
    GRACE_EXPIRED_LOCKED,
    REVOKED
}

object LicensePolicy {
    private const val MS_PER_DAY = 24L * 60L * 60L * 1000L

    fun evaluate(license: LicenseEntity?, nowEpochMs: Long = System.currentTimeMillis()): LicenseAccessState {
        if (license == null || license.status == "UNACTIVATED") {
            return LicenseAccessState.UNACTIVATED
        }
        if (license.status == "REVOKED") {
            return LicenseAccessState.REVOKED
        }
        if (license.status == "EXPIRED") {
            return LicenseAccessState.GRACE_EXPIRED_LOCKED
        }
        val graceMs = license.graceDays.coerceAtLeast(1) * MS_PER_DAY
        if (license.lastServerVerifiedEpochMs > 0L && (nowEpochMs - license.lastServerVerifiedEpochMs) > graceMs) {
            return LicenseAccessState.GRACE_EXPIRED_LOCKED
        }
        return LicenseAccessState.ACTIVE
    }

    fun remainingGraceDays(license: LicenseEntity?, nowEpochMs: Long = System.currentTimeMillis()): Int {
        if (license == null || license.lastServerVerifiedEpochMs <= 0L) return 0
        val elapsedDays = ((nowEpochMs - license.lastServerVerifiedEpochMs) / MS_PER_DAY).toInt()
        return (license.graceDays - elapsedDays).coerceAtLeast(0)
    }
}
