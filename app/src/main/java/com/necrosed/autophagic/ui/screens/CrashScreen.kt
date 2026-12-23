package com.necrosed.autophagic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.necrosed.autophagic.ui.components.BioButton
import com.necrosed.autophagic.ui.theme.*

@Composable
fun CrashScreen(report: String, onShare: () -> Unit, onContinue: () -> Unit) {
    Column(Modifier.fillMaxSize().background(AutoVoid).statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Text("AUTOPHAGIC // LAST CRASH", style = AutoLabel.copy(color = AutoCritHi, letterSpacing = 2.sp))
        Text("The app stopped unexpectedly last time. Share this report so the cause can be fixed. It stays on this device until you share it.",
            style = AutoMicro.copy(color = AutoGray), modifier = Modifier.padding(vertical = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BioButton("SHARE REPORT", onShare)
            BioButton("CONTINUE", onContinue, color = AutoGray)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            report,
            style = AutoData.copy(color = AutoIvory, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
            modifier = Modifier.weight(1f).fillMaxWidth().background(AutoSurface).padding(8.dp).verticalScroll(rememberScrollState())
        )
    }
}
