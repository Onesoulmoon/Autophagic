package com.necrosed.autophagic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.necrosed.autophagic.ui.components.*
import com.necrosed.autophagic.ui.screens.*
import com.necrosed.autophagic.ui.theme.*

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — NAVIGATION SCAFFOLD
//
// Four tabs:
//   ORGANISM  — home: metabolic state + biomass overview
//   ECOLOGY   — mass breakdown + per-class file browser
//   REDUNDANT — duplicate group browser
//   CYCLE     — metabolize action + cycle trigger
// ═══════════════════════════════════════════════════════════════

enum class AutoTab(val label: String, val symbol: String) {
    ORGANISM  ("ORGANISM",  "◉"),
    ECOLOGY   ("ECOLOGY",   "≋"),
    REDUNDANT ("REDUNDANT", "◎"),
    CYCLE     ("CYCLE",     "⟳"),
}

@Composable
fun MainScreen(viewModel: MainViewModel) {
    val isLoading   by viewModel.isLoading.collectAsStateWithLifecycle()
    val stagedBatch by viewModel.stagedBatch.collectAsStateWithLifecycle()
    var activeTab   by remember { mutableStateOf(AutoTab.ORGANISM) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AutoVoid)
    ) {
        if (isLoading) {
            BioLoading(Modifier.fillMaxSize())
        } else {
            Column(Modifier.fillMaxSize()) {

                // Top bar — minimal, hide on ORGANISM (has own wordmark)
                if (activeTab != AutoTab.ORGANISM) {
                    AutoTopBar(viewModel = viewModel)
                }

                // Content
                Box(modifier = Modifier.weight(1f)) {
                    when (activeTab) {
                        AutoTab.ORGANISM  -> OrganismScreen(viewModel)
                        AutoTab.ECOLOGY   -> EcologyScreen(viewModel)
                        AutoTab.REDUNDANT -> RedundantScreen(viewModel)
                        AutoTab.CYCLE     -> CycleScreen(viewModel)
                    }
                }

                // Bottom nav
                AutoBottomNav(
                    activeTab   = activeTab,
                    stagedCount = stagedBatch?.count ?: 0,
                    onTabSelect = { activeTab = it }
                )
            }
        }
    }
}

// ─── TOP BAR ────────────────────────────────────────────────────

@Composable
private fun AutoTopBar(viewModel: MainViewModel) {
    val biomass by viewModel.biomass.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AutoVoid)
            .drawBehind {
                drawLine(AutoLine, Offset(0f, size.height),
                    Offset(size.width, size.height), 0.5.dp.toPx())
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("AUTOPHAGIC",
                style = AutoLabel.copy(color = AutoGreenHi, letterSpacing = 3.sp, fontSize = 11.sp))

            biomass?.let { b ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TopCount(formatBytes(b.totalBytes),      AutoGreen,     "MASS")
                    TopCount(formatBytes(b.redundantBytes),  AutoRedundant, "RED")
                    if (b.wasteBytes > 0)
                        TopCount(formatBytes(b.wasteBytes), AutoCritical,  "WST")
                }
            }
        }
        BioDivider(color = AutoLine.copy(alpha = 0.5f))
    }
}

@Composable
private fun TopCount(value: String, color: androidx.compose.ui.graphics.Color, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = AutoData.copy(color = color, fontSize = 10.sp))
        Text(label, style = AutoMicro.copy(color = AutoGhost, fontSize = 7.sp))
    }
}

// ─── BOTTOM NAV ─────────────────────────────────────────────────

@Composable
private fun AutoBottomNav(
    activeTab: AutoTab,
    stagedCount: Int,
    onTabSelect: (AutoTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AutoVoid)
    ) {
        BioDivider(color = AutoLineMid)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            AutoTab.entries.forEach { tab ->
                AutoNavItem(
                    tab         = tab,
                    isActive    = tab == activeTab,
                    badge       = if (tab == AutoTab.CYCLE && stagedCount > 0) stagedCount else null,
                    onClick     = { onTabSelect(tab) }
                )
            }
        }
    }
}

@Composable
private fun AutoNavItem(
    tab: AutoTab,
    isActive: Boolean,
    badge: Int?,
    onClick: () -> Unit
) {
    val color = if (isActive) AutoGreen else AutoGrayDim

    Box {
        Column(
            modifier = Modifier
                .clickable { onClick() }
                .drawBehind {
                    if (isActive) drawLine(AutoGreen,
                        Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(tab.symbol, style = AutoData.copy(color = color, fontSize = 14.sp))
            Text(tab.label,  style = AutoNav.copy(color = color))
        }

        // Badge dot — staged items in CYCLE
        if (badge != null && badge > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 8.dp)
                    .size(6.dp)
                    .background(
                        AutoCritical,
                        shape = androidx.compose.foundation.shape.CircleShape
                    )
            )
        }
    }
}
