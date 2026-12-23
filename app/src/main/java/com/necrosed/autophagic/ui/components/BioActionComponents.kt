package com.necrosed.autophagic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.necrosed.autophagic.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

// ─── ACTION BUTTON ──────────────────────────────────────────────

@Composable
fun BioButton(
    label: String, onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = AutoGreen,
    enabled: Boolean = true
) {
    val c = if (enabled) color else AutoGrayDim
    Box(
        modifier = modifier
            .border(Dp(0.5f), c.copy(alpha = 0.7f))
            .background(c.copy(alpha = 0.06f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("[ $label ]", style = AutoLabel.copy(color = c, letterSpacing = 2.sp))
    }
}

// ─── EMPTY STATE ────────────────────────────────────────────────

@Composable
fun BioEmptyState(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "◌", style = AutoWordmark.copy(color = AutoGhost, fontSize = 28.sp),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        Text(title, style = AutoLabel.copy(color = AutoGrayDim), textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = AutoMicro.copy(color = AutoGhost), textAlign = TextAlign.Center)
    }
}

// ─── LOADING ────────────────────────────────────────────────────

@Composable
fun BioLoading(modifier: Modifier = Modifier) {
    var prog by remember { mutableIntStateOf(0) }
    val msgs = listOf(
        "INITIALIZING ORGANISM...", "INGESTING BIOMASS...",
        "CLASSIFYING MASS...", "COMPUTING HASHES...", "READY."
    )
    var msgIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (prog < 100) {
            delay(25)
            prog = (prog + 3).coerceAtMost(100)
            msgIdx = ((prog / 100f) * (msgs.size - 1)).toInt()
        }
    }
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("AUTOPHAGIC", style = AutoWordmark)
        Text(
            "DIGITAL METABOLISM ENGINE",
            style = AutoLabel.copy(color = AutoGrayDim, letterSpacing = 4.sp)
        )
        Spacer(Modifier.height(28.dp))
        BioDivider()
        Spacer(Modifier.height(16.dp))
        Text(msgs.getOrElse(msgIdx) { "" }, style = AutoMicro.copy(color = AutoGreenDim))
        Spacer(Modifier.height(8.dp))
        val filled = (prog / 10).coerceIn(0, 10)
        Text(
            "█".repeat(filled) + "░".repeat(10 - filled) + "  $prog%",
            style = AutoData.copy(color = AutoGreen, fontSize = 12.sp)
        )
    }
}

// ─── HELPERS ────────────────────────────────────────────────────

fun formatBytes(bytes: Long): String = when {
    bytes < 1024L          -> "$bytes B"
    bytes < 1_048_576L     -> "${bytes / 1024} KB"
    bytes < 1_073_741_824L -> "${bytes / 1_048_576} MB"
    else                   -> "${"%.1f".format(bytes / 1_073_741_824.0)} GB"
}

private val dtFmt = SimpleDateFormat("dd·MMM·yyyy", Locale.getDefault())
fun formatDate(ms: Long): String = dtFmt.format(Date(ms)).uppercase()
fun formatRelative(ms: Long): String {
    val days = (System.currentTimeMillis() - ms) / 86_400_000L
    return when {
        days < 1   -> "TODAY"
        days < 7   -> "${days}D AGO"
        days < 30  -> "${days / 7}W AGO"
        days < 365 -> "${days / 30}MO AGO"
        else       -> "${days / 365}Y AGO"
    }
}
