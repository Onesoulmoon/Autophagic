package com.necrosed.autophagic

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.necrosed.autophagic.ui.MainScreen
import com.necrosed.autophagic.ui.MainViewModel
import com.necrosed.autophagic.ui.StorageViewModel
import com.necrosed.autophagic.ui.components.AppActions
import com.necrosed.autophagic.ui.screens.CrashScreen
import com.necrosed.autophagic.ui.theme.AutophagicTheme
import com.necrosed.autophagic.worker.MetabolicCycleWorker

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — MAIN ACTIVITY
//
// Requests the appropriate MediaStore permissions on first launch.
// Android 13+ uses granular READ_MEDIA_* permissions.
// Android 12 and below uses READ_EXTERNAL_STORAGE.
//
// The metabolic cycle worker is scheduled on every launch — the
// WorkManager policy (KEEP) ensures it doesn't duplicate.
//
// GOOGLE FONTS NOTE (same as suite):
// IBM Plex Mono + Spectral via Google Fonts provider.
// Resources → Add Google Font → select any → OK → delete font
// → keep the generated font_certs.xml.
// Falls back to system fonts without it.
// ═══════════════════════════════════════════════════════════════

class MainActivity : ComponentActivity(), AppActions {

    private val viewModel: MainViewModel by viewModels()
    private val storageViewModel: StorageViewModel by viewModels()

    // ─── PERMISSION LAUNCHER ────────────────────────────────────

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        storageViewModel.refreshAccess()
        // Permissions granted or denied — the app proceeds either way.
        // Denied permissions mean those MediaStore collections won't be scanned.
        // The organism works with whatever it can access.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        if (CrashReporter.read(this) == null) requestMediaPermissions()
        try {
            MetabolicCycleWorker.schedule(this)
        } catch (_: Throwable) {
            // WorkManager schedule error safety catch
        }

        setContent {
            AutophagicTheme {
                var crash by remember { mutableStateOf(CrashReporter.read(this@MainActivity)) }
                val report = crash
                if (report != null) {
                    // A previous run crashed: show why, before anything that could crash again starts.
                    CrashScreen(
                        report = report,
                        onShare = { shareText("AUTOPHAGIC crash report", report) },
                        onContinue = { CrashReporter.clear(this@MainActivity); crash = null }
                    )
                } else {
                    MainScreen(viewModel = viewModel, storageVm = storageViewModel, actions = this@MainActivity)
                }
            }
        }
    }

    // ─── AppActions ─────────────────────────────────────────────

    /** Opens the system page where the user grants "All files access". Never granted silently. */
    override fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            try { startActivity(appIntent) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        } else {
            permissionLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
        }
    }

    override fun requestUsageAccess() {
        try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName"))) }
        catch (_: Exception) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
    }

    /** The system's own App info page: clear cache / storage or uninstall happen there, by the user. */
    override fun openAppSettings(pkg: String) {
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))) } catch (_: Exception) {}
    }

    override fun shareText(title: String, text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(i, title))
    }

    private fun requestMediaPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ — granular media permissions
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            // Android 12 and below
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val notGranted = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (notGranted.isNotEmpty()) {
            permissionLauncher.launch(notGranted.toTypedArray())
        }
    }
}
