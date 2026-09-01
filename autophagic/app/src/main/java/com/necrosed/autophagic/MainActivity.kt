package com.necrosed.autophagic

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.necrosed.autophagic.ui.MainScreen
import com.necrosed.autophagic.ui.MainViewModel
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

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    // ─── PERMISSION LAUNCHER ────────────────────────────────────

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // Permissions granted or denied — the app proceeds either way.
        // Denied permissions mean those MediaStore collections won't be scanned.
        // The organism works with whatever it can access.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        requestMediaPermissions()
        MetabolicCycleWorker.schedule(this)

        setContent {
            AutophagicTheme {
                MainScreen(viewModel = viewModel)
            }
        }
    }

    private fun requestMediaPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ — granular media permissions
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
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
