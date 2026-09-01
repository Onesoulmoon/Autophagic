package com.necrosed.autophagic.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.necrosed.autophagic.MainActivity
import com.necrosed.autophagic.data.db.AutophagicDatabase
import com.necrosed.autophagic.data.model.ScanPhase
import com.necrosed.autophagic.data.repository.BiomassRepository
import java.util.concurrent.TimeUnit

// ═══════════════════════════════════════════════════════════════
// METABOLIC CYCLE WORKER
//
// Runs the background observation cycle once per day.
// Scans MediaStore, classifies biomass, detects duplicates.
// NEVER deletes anything.
//
// Posts an "imbalance detected" notification when reclaimable
// mass exceeds 10% of total storage.
//
// The user opens AUTOPHAGIC to metabolize.
// The organism only observes autonomously.
// ═══════════════════════════════════════════════════════════════

class MetabolicCycleWorker(
    ctx: Context,
    params: WorkerParameters
) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val db   = AutophagicDatabase.getInstance(applicationContext)
        val repo = BiomassRepository(db.biomassDao(), applicationContext)

        // Check if a cycle is already running
        val running = db.biomassDao().getRunningCycle()
        if (running != null) return Result.success()

        // Start cycle record
        val cycleId = repo.startCycle()

        return try {
            val biomass = repo.runFullScan(cycleId) { progress ->
                // Update foreground notification with progress
                if (progress.phase != ScanPhase.COMPLETE) {
                    setForeground(
                        ForegroundInfo(
                            NOTIFICATION_ID,
                            buildProgressNotification(progress.message)
                        )
                    )
                }
            }

            repo.completeCycle(cycleId, biomass)

            // Record ledger entry
            val prevBiomass = repo.getCurrentBiomass()
            repo.recordLedgerEntry(
                cycleId          = cycleId,
                accumulatedBytes = biomass.totalBytes - (prevBiomass?.totalBytes ?: 0L),
                redundantBytes   = biomass.redundantBytes + biomass.wasteBytes,
                reclaimedBytes   = 0L,  // User hasn't recycled yet
                itemsReclaimed   = 0
            )

            // Notify if imbalance detected
            val isImbalanced = biomass.reclaimableBytes > biomass.totalBytes * 0.10f
            if (isImbalanced) postImbalanceNotification(biomass.reclaimableBytes)

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun buildProgressNotification(message: String) =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("AUTOPHAGIC // METABOLIC CYCLE")
            .setContentText(message)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun postImbalanceNotification(reclaimableBytes: Long) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Metabolic Cycle",
                    NotificationManager.IMPORTANCE_LOW)
            )
        }

        val intent = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("AUTOPHAGIC // METABOLIC IMBALANCE DETECTED")
            .setContentText("${formatBytes(reclaimableBytes)} of reclaimable mass identified.")
            .setContentIntent(intent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        nm.notify(IMBALANCE_NOTIFICATION_ID, notification)
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1_048_576L     -> "${bytes / 1024} KB"
        bytes < 1_073_741_824L -> "${bytes / 1_048_576} MB"
        else                   -> "${"%.1f".format(bytes / 1_073_741_824.0)} GB"
    }

    companion object {
        private const val WORK_NAME              = "autophagic_metabolic_cycle"
        private const val CHANNEL_ID             = "autophagic_cycle"
        private const val NOTIFICATION_ID        = 42
        private const val IMBALANCE_NOTIFICATION_ID = 43

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresCharging(false)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<MetabolicCycleWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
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
