package com.necrosed.autophagic.worker

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.necrosed.autophagic.MainActivity
import com.necrosed.autophagic.data.db.AutophagicDatabase
import com.necrosed.autophagic.data.model.ScanPhase
import com.necrosed.autophagic.data.repository.BiomassRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

// ═══════════════════════════════════════════════════════════════
// METABOLIC CYCLE WORKER — daily background observation
// Scans MediaStore, classifies, detects duplicates. NEVER deletes.
//
// Fixed vs. previous version:
//  • A failed/cancelled run left its cycle row RUNNING forever and
//    every later run returned immediately ("already running").
//    Cycles are now aborted on failure/cancel, and stale ones expire.
//  • Expedited runNow() crashed on Android 11 and below because
//    getForegroundInfo() was not implemented.
//  • Ledger "accumulated" was always 0 (it compared the new scan with
//    itself). It now compares with the total before this scan.
//  • Foreground notification updates are throttled.
// ═══════════════════════════════════════════════════════════════

class MetabolicCycleWorker(
    ctx: Context,
    params: WorkerParameters
) : CoroutineWorker(ctx, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo("PREPARING...")

    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val db   = AutophagicDatabase.getInstance(applicationContext)
        val repo = BiomassRepository(db, applicationContext)

        repo.abortStaleCycles()
        if (repo.hasRunningCycle()) return Result.success()   // a scan is genuinely in progress

        val cycleId = repo.startCycle()
        var lastNotify = 0L

        return try {
            val before = repo.totalSizeNow()
            val biomass = repo.runFullScan(cycleId) { progress ->
                val now = System.currentTimeMillis()
                if (progress.phase != ScanPhase.COMPLETE && now - lastNotify > 1500) {
                    lastNotify = now
                    try { setForeground(foregroundInfo(progress.message)) } catch (_: Exception) {}
                }
            }

            repo.completeCycle(cycleId, biomass)
            repo.recordLedgerEntry(
                cycleId          = cycleId,
                accumulatedBytes = biomass.totalBytes - before,
                redundantBytes   = biomass.redundantBytes + biomass.wasteBytes,
                reclaimedBytes   = 0L,
                itemsReclaimed   = 0
            )

            val imbalanced = biomass.totalBytes > 0 && biomass.reclaimableBytes > biomass.totalBytes * 0.10f
            if (imbalanced && canNotify()) postImbalanceNotification(biomass.reclaimableBytes)
            Result.success()
        } catch (e: CancellationException) {
            withContext(NonCancellable) { repo.abortCycle(cycleId) }
            throw e
        } catch (e: Exception) {
            repo.abortCycle(cycleId)
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }

    private fun canNotify() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Metabolic Cycle", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun foregroundInfo(message: String): ForegroundInfo {
        ensureChannel()
        val n: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("AUTOPHAGIC // ANALYSING")
            .setContentText(message)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ForegroundInfo(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else
            ForegroundInfo(NOTIFICATION_ID, n)
    }

    @SuppressLint("MissingPermission")
    private fun postImbalanceNotification(reclaimableBytes: Long) {
        ensureChannel()
        val intent = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("AUTOPHAGIC // REVIEW SUGGESTED")
            .setContentText("${formatBytes(reclaimableBytes)} of duplicates and temporary files found. Nothing is deleted without your confirmation.")
            .setContentIntent(intent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(IMBALANCE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {}
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1_048_576L     -> "${bytes / 1024} KB"
        bytes < 1_073_741_824L -> "${bytes / 1_048_576} MB"
        else                   -> "${"%.1f".format(bytes / 1_073_741_824.0)} GB"
    }

    companion object {
        private const val WORK_NAME                 = "autophagic_metabolic_cycle"
        private const val CHANNEL_ID                = "autophagic_cycle"
        private const val NOTIFICATION_ID           = 42
        private const val IMBALANCE_NOTIFICATION_ID = 43

        fun schedule(context: Context) {
            try { scheduleInternal(context) } catch (e: Throwable) {
                com.necrosed.autophagic.CrashReporter.logNonFatal(context, "MetabolicCycleWorker.schedule", e)
            }
        }

        private fun scheduleInternal(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresDeviceIdle(true)
                .build()
            val request = PeriodicWorkRequestBuilder<MetabolicCycleWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                // NOTE: no setBackoffCriteria() here. WorkManager throws
                // "Cannot set backoff criteria on an idle mode job" when it is combined with
                // setRequiresDeviceIdle(true), and that crashed the app on launch.
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<MetabolicCycleWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
