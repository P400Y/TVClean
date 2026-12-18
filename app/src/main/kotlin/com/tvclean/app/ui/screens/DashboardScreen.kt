package com.tvclean.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tvclean.app.ui.TvCleanViewModel
import com.tvclean.app.ui.components.TvCleanCard
import com.tvclean.app.ui.theme.TvCleanColors
import com.tvclean.core.adb.CommandValidator

data class DashboardModuleItem(
    val route: String,
    val title: String,
    val subtitle: String
)

@Composable
fun DashboardScreen(
    viewModel: TvCleanViewModel,
    onNavigate: (String) -> Unit,
    onDisconnected: () -> Unit
) {
    val tv by viewModel.connectedTv.collectAsState()
    val currentTv = tv
    if (currentTv == null) {
        onDisconnected()
        return
    }

    val usedGb = currentTv.storageUsedKb / (1024f * 1024f)
    val totalGb = (currentTv.storageTotalKb / (1024f * 1024f)).coerceAtLeast(0.1f)
    val storageRatio = (usedGb / totalGb).coerceIn(0f, 1f)

    val modules = listOf(
        DashboardModuleItem("remove_ads", "Remove Ads", "Private DNS filtering, ad-tracking limits, and one-tap revert"),
        DashboardModuleItem("clean_storage", "Clean Storage", "Inspect /data usage, large apps, and safe cache trimming"),
        DashboardModuleItem("bloatware", "Remove Bloatware", "Keep List protection, critical app lock, and app restore"),
        DashboardModuleItem("performance", "Performance", "Live RAM, uptime, running processes, and animation scales"),
        DashboardModuleItem("customisation", "TV Customisation", "Launcher inspection, display density, and TVClean Launcher"),
        DashboardModuleItem("privacy", "Privacy", "Inspect and revoke runtime permissions per installed app"),
        DashboardModuleItem("logs", "Operation Logs", "Local Room audit trail of every ADB command and recovery hint")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // One UI 9 spacious top viewing area before thumb-zone action cards
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("TVClean", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "${currentTv.manufacturer} ${currentTv.modelName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TvCleanColors.ElectricBlue
                )
            }
            OutlinedButton(
                onClick = {
                    viewModel.disconnect()
                    onDisconnected()
                },
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, TvCleanColors.BorderHairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TvCleanColors.TextPrimary)
            ) {
                Text("Disconnect")
            }
        }

        TvCleanCard {
            Text("Connected Television", style = MaterialTheme.typography.titleMedium)
            Text(
                "${currentTv.host}:${currentTv.port} · Android ${currentTv.androidVersion} (API ${currentTv.sdkInt}) · ${currentTv.deviceCode}",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium
            )
            if (currentTv.storageTotalKb > 0) {
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Internal Storage (/data)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        String.format("%.1f GB / %.1f GB", usedGb, totalGb),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                        color = TvCleanColors.TextPrimary
                    )
                }
                LinearProgressIndicator(
                    progress = { storageRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = TvCleanColors.ElectricBlue,
                    trackColor = TvCleanColors.ElevatedSurface
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val cmd = CommandValidator.launchTvSettings()
                        viewModel.requestConfirmation(
                            com.tvclean.app.ui.PendingCommandConfirmation(
                                title = "Open TV Settings",
                                category = "QUICK_ACTION",
                                summary = "Opened Android TV Settings on television",
                                command = cmd
                            )
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                ) {
                    Text("Open TV Settings", color = TvCleanColors.TextPrimary)
                }
                OutlinedButton(
                    onClick = { viewModel.refreshPerformance() },
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                ) {
                    Text("Refresh Info", color = TvCleanColors.ElectricBlue)
                }
            }
        }

        // One UI 9 grouped squircle menu container with clean hairline dividers
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = TvCleanColors.BlackSurface,
            border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
        ) {
            Column {
                modules.forEachIndexed { index, item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNavigate(item.route) }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, color = TvCleanColors.TextPrimary)
                        Text(item.subtitle, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (index < modules.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            thickness = 1.dp,
                            color = TvCleanColors.BorderHairline
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
