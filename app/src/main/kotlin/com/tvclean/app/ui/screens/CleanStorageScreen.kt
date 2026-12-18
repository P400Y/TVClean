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
fun CleanStorageScreen(viewModel: TvCleanViewModel, onBack: () -> Unit) {
    val tv by viewModel.connectedTv.collectAsState()
    val diskStats by viewModel.diskStats.collectAsState()
    val feedback by viewModel.feedback.collectAsState()

    LaunchedEffect(Unit) { viewModel.refreshDiskStats() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("CLEAN STORAGE", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, TvCleanColors.BorderHairline)) {
                Text("Back", color = TvCleanColors.TextPrimary)
            }
        }

        feedback?.let { (msg, err) ->
            StatusNoticeBanner(if (err) "Error" else "Storage Updated", msg, isError = err)
        }

        TvCleanCard {
            Text("Safe Cache Policy", style = MaterialTheme.typography.titleMedium)
            Text(
                "TVClean never executes 'pm clear' for storage cleanup because 'pm clear' erases app logins and user data. " +
                    "Standard ADB can trim system-reclaimable caches using 'pm trim-caches' and identify large apps via diskstats where supported.",
                style = MaterialTheme.typography.bodyMedium
            )
            tv?.let {
                Text(
                    String.format(
                        "Partition /data: %.2f GB used of %.2f GB",
                        it.storageUsedKb / (1024f * 1024f),
                        it.storageTotalKb / (1024f * 1024f)
                    ),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelMedium,
                    color = TvCleanColors.TextPrimary
                )
            }
            Button(
                onClick = {
                    val cmd = CommandValidator.trimCachesSafe()
                    viewModel.requestConfirmation(
                        PendingCommandConfirmation(
                            title = "Trim Temporary Caches",
                            category = "STORAGE",
                            summary = "Trimmed temporary caches safely via pm trim-caches",
                            command = cmd,
                            onCompleted = { viewModel.refreshDiskStats() }
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue)
            ) {
                Text("Run Safe Cache Trim")
            }
        }

        TvCleanCard {
            Text("Largest Installed Applications", style = MaterialTheme.typography.titleMedium)
            if (diskStats.isEmpty()) {
                Text(
                    "Detailed per-package sizes were not exposed by dumpsys diskstats on this TV firmware. You can still review installed packages in Remove Bloatware.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                diskStats.take(25).forEach { entry ->
                    val totalMb = (entry.appSizeBytes + entry.dataSizeBytes + entry.cacheSizeBytes) / (1024f * 1024f)
                    val cacheMb = entry.cacheSizeBytes / (1024f * 1024f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            entry.packageName,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            String.format("%.1f MB (cache %.1f MB)", totalMb, cacheMb),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            color = TvCleanColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}
