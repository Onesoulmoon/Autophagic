package com.necrosed.autophagic.scanner

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ═══════════════════════════════════════════════════════════════
// APP STORAGE
//
// A file scanner can never see inside other apps' private folders, and
// Android 11+ also blocks Android/data and Android/obb. That is where
// most games live. Android itself does know each app's size, so this
// reads StorageStatsManager (needs the user to grant "Usage access").
//
// Read-only: nothing is cleared or removed from here. "MANAGE" opens
// the system's own App info page.
// ═══════════════════════════════════════════════════════════════

data class AppStorage(
    val pkg: String,
    val label: String,
    val appBytes: Long,     // installed code and resources
    val dataBytes: Long,    // private data, INCLUDES the cache
    val cacheBytes: Long,
    val isGame: Boolean,
    val isSystem: Boolean
) {
    val totalBytes: Long get() = appBytes + dataBytes
}

class AppStorageScanner(private val context: Context) {

    fun hasUsageAccess(): Boolean = try {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        else
            @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    /** Launchable apps only (the manifest <queries> entry avoids the QUERY_ALL_PACKAGES permission). */
    suspend fun load(): List<AppStorage> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val stats = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = pm.queryIntentActivities(launcher, 0).map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }

        infos.mapNotNull { info ->
            try {
                val s = stats.queryStatsForPackage(StorageManager.UUID_DEFAULT, info.packageName, Process.myUserHandle())
                @Suppress("DEPRECATION")
                val game = info.category == ApplicationInfo.CATEGORY_GAME || (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                AppStorage(
                    pkg = info.packageName,
                    label = pm.getApplicationLabel(info).toString(),
                    appBytes = s.appBytes, dataBytes = s.dataBytes, cacheBytes = s.cacheBytes,
                    isGame = game,
                    isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                )
            } catch (_: Exception) { null }   // SecurityException, NameNotFound: skip that app
        }.sortedByDescending { it.totalBytes }
    }
}
