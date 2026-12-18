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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
fun RemoveAdsScreen(viewModel: TvCleanViewModel, onBack: () -> Unit) {
    val status by viewModel.adStatus.collectAsState()
    val feedback by viewModel.feedback.collectAsState()
    var customDns by remember { mutableStateOf("dns.adguard-dns.com") }

    LaunchedEffect(Unit) { viewModel.refreshAdStatus() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Remove Ads", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, TvCleanColors.BorderHairline)) {
                Text("Back", color = TvCleanColors.TextPrimary)
            }
        }

        feedback?.let { (msg, err) ->
            StatusNoticeBanner(if (err) "Error" else "Updated", msg, isError = err)
        }

        TvCleanCard {
            Text("What Can & Cannot Be Blocked", style = MaterialTheme.typography.titleMedium)
            Text(
                "Supported: Network-level ad and tracker domains via Android Private DNS (DNS-over-TLS), plus system personalised ad-tracking limits.\n\n" +
                    "Limitations: YouTube video ads, in-stream ads served from the same CDN as streaming video, and OEM home-screen promos hard-pinned by the manufacturer cannot be removed via standard ADB commands.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        TvCleanCard {
            Text("Current TV Filtering Status", style = MaterialTheme.typography.titleMedium)
            Text(
                "Private DNS Mode: ${status?.privateDnsMode ?: "Loading..."}\n" +
                    "Private DNS Host: ${status?.privateDnsSpecifier?.ifBlank { "None" } ?: "—"}\n" +
                    "Limit Ad Tracking: ${if (status?.limitAdTracking == true) "Enabled" else "Default"}",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium
            )
        }

        TvCleanCard {
            Text("Private DNS Filtering (DNS-over-TLS)", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "AdGuard" to "dns.adguard-dns.com",
                    "Quad9" to "dns.quad9.net",
                    "Cloudflare" to "security.cloudflare-dns.com"
                ).forEach { (label, host) ->
                    OutlinedButton(
                        onClick = { customDns = host },
                        border = BorderStroke(
                            1.dp,
                            if (customDns == host) TvCleanColors.ElectricBlue else TvCleanColors.BorderHairline
                        )
                    ) {
                        Text(label, color = TvCleanColors.TextPrimary)
                    }
                }
            }
            OutlinedTextField(
                value = customDns,
                onValueChange = { customDns = it },
                label = { Text("Private DNS Hostname") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val cmd = CommandValidator.setPrivateDns("hostname", customDns).getOrElse { return@Button }
                        viewModel.requestConfirmation(
                            PendingCommandConfirmation(
                                title = "Apply Private DNS",
                                category = "REMOVE_ADS",
                                summary = "Set Private DNS to $customDns",
                                command = cmd,
                                onCompleted = { viewModel.refreshAdStatus() }
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue)
                ) {
                    Text("Apply DNS")
                }
                OutlinedButton(
                    onClick = {
                        val cmd = CommandValidator.setPrivateDns("opportunistic", null).getOrElse { return@OutlinedButton }
                        viewModel.requestConfirmation(
                            PendingCommandConfirmation(
                                title = "Restore Default DNS",
                                category = "REMOVE_ADS",
                                summary = "Restored Private DNS to automatic",
                                command = cmd,
                                onCompleted = { viewModel.refreshAdStatus() }
                            )
                        )
                    },
                    border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                ) {
                    Text("Restore Default", color = TvCleanColors.TextPrimary)
                }
            }
        }

        TvCleanCard {
            Text("System Ad Tracking Preference", style = MaterialTheme.typography.titleMedium)
            val enableLimit = status?.limitAdTracking != true
            Button(
                onClick = {
                    val cmd = CommandValidator.setLimitAdTracking(enableLimit)
                    viewModel.requestConfirmation(
                        PendingCommandConfirmation(
                            title = if (enableLimit) "Limit Ad Tracking" else "Restore Ad Tracking",
                            category = "REMOVE_ADS",
                            summary = if (enableLimit) "Enabled limit_ad_tracking" else "Disabled limit_ad_tracking",
                            command = cmd,
                            onCompleted = { viewModel.refreshAdStatus() }
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElevatedSurface)
            ) {
                Text(if (enableLimit) "Enable Limit Ad Tracking" else "Restore Default Tracking")
            }
        }

        TvCleanCard {
            Text("Revert All Ad Changes", style = MaterialTheme.typography.titleMedium)
            Text(
                "Restore both Private DNS (opportunistic automatic DNS) and personalised ad-tracking back to your television's original default configuration.",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(
                onClick = {
                    val cmd = CommandValidator.revertAllAdSettings()
                    viewModel.requestConfirmation(
                        PendingCommandConfirmation(
                            title = "Revert All Ad & DNS Settings",
                            category = "REMOVE_ADS",
                            summary = "Reverted Private DNS & ad tracking to TV defaults",
                            command = cmd,
                            onCompleted = { viewModel.refreshAdStatus() }
                        )
                    )
                },
                border = BorderStroke(1.dp, TvCleanColors.ElectricBlue)
            ) {
                Text("Revert All Ad & DNS Settings", color = TvCleanColors.ElectricBlue)
            }
        }
    }
}
