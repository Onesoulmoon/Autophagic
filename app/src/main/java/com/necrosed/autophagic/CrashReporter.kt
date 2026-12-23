package com.necrosed.autophagic

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ═══════════════════════════════════════════════════════════════
// CRASH REPORTER
//
// Writes the stack trace of any uncaught exception to a file in the
// app's private storage BEFORE the process dies. The next launch
// shows it on screen (copy / share), so a crash can be diagnosed
// without adb or Android Studio.
// Local only. Nothing is sent anywhere.
// ═══════════════════════════════════════════════════════════════

object CrashReporter {
    private const val FILE = "last_crash.txt"
    private const val MAX_BYTES = 60_000

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try { write(app, "FATAL", thread.name, error) } catch (_: Throwable) {}
            previous?.uncaughtException(thread, error)
        }
    }

    /** Errors that were caught so the app could keep running. */
    fun logNonFatal(context: Context, where: String, error: Throwable) {
        try { write(context.applicationContext, "NON-FATAL", where, error) } catch (_: Throwable) {}
    }

    fun read(context: Context): String? = try {
        File(context.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    } catch (_: Throwable) { null }

    fun clear(context: Context) { try { File(context.filesDir, FILE).delete() } catch (_: Throwable) {} }

    private fun write(context: Context, kind: String, where: String, error: Throwable) {
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val entry = buildString {
            appendLine("=== $kind  $stamp  thread/source: $where")
            appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}  Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})  abi: ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine(sw.toString().take(12_000))
        }
        val f = File(context.filesDir, FILE)
        // newest first, bounded
        val old = if (f.exists()) f.readText() else ""
        f.writeText((entry + "\n" + old).take(MAX_BYTES))
    }
}
