package com.tvclean.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tvclean.app.ui.PendingCommandConfirmation
import com.tvclean.app.ui.TvCleanViewModel
import com.tvclean.app.ui.components.StatusNoticeBanner
import com.tvclean.app.ui.components.TvCleanCard
import com.tvclean.app.ui.theme.TvCleanColors
import com.tvclean.core.adb.CommandValidator

@Composable
fun PerformanceScreen(viewModel: TvCleanViewModel, onBack: () -> Unit) {
    val tv by viewModel.connectedTv.collectAsState()
    val mem by viewModel.memoryDiagnostics.collectAsState()
    val packages by viewModel.packages.collectAsState()
    val feedback by viewModel.feedback.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshPerformance()
        if (packages.isEmpty()) viewModel.refreshPackages()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("PERFORMANCE", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, TvCleanColors.BorderHairline)) {
                Text("Back", color = TvCleanColors.TextPrimary)
            }
        }

        feedback?.let { (msg, err) ->
            StatusNoticeBanner(if (err) "Error" else "Applied", msg, isError = err)
        }

        TvCleanCard {
            Text("Hardware & Memory Diagnostics", style = MaterialTheme.typography.titleMedium)
            val memData = mem
            if (memData == null) {
                Text("Reading /proc/meminfo and uptime from television...", style = MaterialTheme.typography.bodyMedium)
            } else {
                val hours = memData.uptimeSeconds / 3600
                val mins = (memData.uptimeSeconds % 3600) / 60
                Text(
                    "Available Memory: ${memData.availableKb / 1024} MB / ${memData.totalKb / 1024} MB\n" +
                        "Storage Used: ${(tv?.storageUsedKb ?: 0) / (1024 * 1024)} GB / ${(tv?.storageTotalKb ?: 0) / (1024 * 1024)} GB\n" +
                        "Installed Packages: ${packages.size}\n" +
                        "TV Uptime: ${hours}h ${mins}m",
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Text(
                "Android TV manages RAM dynamically; killing background services only causes them to restart and consume extra CPU. Use safe transition scale tuning or disable unused preloads instead.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        TvCleanCard {
            Text("Supported UI Responsiveness Tuning", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.5f to "Snappy (0.5x)", 0.0f to "Instant (0.0x)", 1.0f to "Default (1.0x)").forEach { (scale, label) ->
                    Button(
                        onClick = {
                            val cmd = CommandValidator.setAnimationScales(scale).getOrElse { return@Button }
                            viewModel.requestConfirmation(
                                PendingCommandConfirmation(
                                    title = "Set Animation Scale ($label)",
                                    category = "PERFORMANCE",
                                    summary = "Set animation scales to ${scale}x",
                                    command = cmd
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (scale == 0.5f) TvCleanColors.ElectricBlue else TvCleanColors.ElevatedSurface
                        )
                    ) {
                        Text(label)
                    }
                }
            }
        }

        TvCleanCard {
            Text("Active Processes (Where Permitted)", style = MaterialTheme.typography.titleMedium)
            val procs = mem?.processSummary.orEmpty()
            if (procs.isEmpty()) {
                Text("No process snapshot available or restricted by TV firmware.", style = MaterialTheme.typography.bodyMedium)
            } else {
                procs.take(15).forEach { line ->
                    Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
