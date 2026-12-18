package com.tvclean.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.tvclean.core.adb.PackageRisk

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomisationScreen(viewModel: TvCleanViewModel, onBack: () -> Unit) {
    val display by viewModel.displayStatus.collectAsState()
    val packages by viewModel.packages.collectAsState()
    val feedback by viewModel.feedback.collectAsState()

    var selectedPreset by remember { mutableStateOf("apple_tv") }
    var selectedTimeMode by remember { mutableStateOf("auto") }
    var selectedWeather by remember { mutableStateOf("clear") }

    LaunchedEffect(Unit) {
        viewModel.refreshDisplayLauncher()
        if (packages.isEmpty()) viewModel.refreshPackages()
    }

    val hasTvCleanLauncher = packages.any { it.packageName == "com.tvclean.launcher" && !it.isDisabled }
    val launchableApps = packages.filter { !it.isDisabled && it.risk != PackageRisk.SYSTEM_CRITICAL }.take(8)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("TV Customisation", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, TvCleanColors.BorderHairline)) {
                Text("Back", color = TvCleanColors.TextPrimary)
            }
        }

        feedback?.let { (msg, err) ->
            StatusNoticeBanner(if (err) "Notice" else "Updated", msg, isError = err)
        }

        TvCleanCard {
            Text("TV Home UI Presets & Dynamic Wallpaper", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pick a clean TV Home UI preset and configure time-of-day (sunny morning, dark nighttime) and rain wallpaper.",
                style = MaterialTheme.typography.bodyMedium
            )
            Text("UI Preset", style = MaterialTheme.typography.labelMedium, color = TvCleanColors.TextSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "apple_tv" to "Apple TV",
                    "minimal_dock" to "Minimal Dock",
                    "one_ui_tv" to "One UI TV",
                    "grid_pro" to "Grid Pro"
                ).forEach { (id, label) ->
                    val active = selectedPreset == id
                    OutlinedButton(
                        onClick = { selectedPreset = id },
                        border = BorderStroke(1.dp, if (active) TvCleanColors.ElectricBlue else TvCleanColors.BorderHairline)
                    ) {
                        Text(label, color = if (active) TvCleanColors.ElectricBlue else TvCleanColors.TextPrimary)
                    }
                }
            }

            Text("Time-of-Day Wallpaper", style = MaterialTheme.typography.labelMedium, color = TvCleanColors.TextSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "auto" to "Auto Clock",
                    "morning" to "Morning (Sunny)",
                    "evening" to "Sunset",
                    "night" to "Night (Dark)"
                ).forEach { (id, label) ->
                    val active = selectedTimeMode == id
                    OutlinedButton(
                        onClick = { selectedTimeMode = id },
                        border = BorderStroke(1.dp, if (active) TvCleanColors.ElectricBlue else TvCleanColors.BorderHairline)
                    ) {
                        Text(label, color = if (active) TvCleanColors.ElectricBlue else TvCleanColors.TextPrimary)
                    }
                }
            }

            Text("Weather Overlay", style = MaterialTheme.typography.labelMedium, color = TvCleanColors.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("clear" to "Clear Sky", "rain" to "Raining").forEach { (id, label) ->
                    val active = selectedWeather == id
                    OutlinedButton(
                        onClick = { selectedWeather = id },
                        border = BorderStroke(1.dp, if (active) TvCleanColors.ElectricBlue else TvCleanColors.BorderHairline)
                    ) {
                        Text(label, color = if (active) TvCleanColors.ElectricBlue else TvCleanColors.TextPrimary)
                    }
                }
            }

            if (hasTvCleanLauncher) {
                Button(
                    onClick = {
                        val cmd = CommandValidator.applyTvCleanTheme(selectedPreset, selectedTimeMode, selectedWeather)
                            .getOrElse { return@Button }
                        viewModel.requestConfirmation(
                            PendingCommandConfirmation(
                                title = "Apply Home UI & Dynamic Wallpaper",
                                category = "CUSTOMISATION",
                                summary = "Applied $selectedPreset ($selectedTimeMode, $selectedWeather)",
                                command = cmd
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue)
                ) {
                    Text("Apply Preset & Wallpaper to TV")
                }
            }
        }

        if (launchableApps.isNotEmpty()) {
            TvCleanCard {
                Text("Open Apps in New TV UI", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    launchableApps.forEach { pkg ->
                        OutlinedButton(
                            onClick = {
                                val cmd = CommandValidator.launchTvApp(pkg.packageName).getOrElse { return@OutlinedButton }
                                viewModel.requestConfirmation(
                                    PendingCommandConfirmation(
                                        title = "Open ${pkg.displayName} on TV",
                                        category = "CUSTOMISATION",
                                        summary = "Opened ${pkg.displayName}",
                                        command = cmd
                                    )
                                )
                            },
                            border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                        ) {
                            Text(pkg.displayName, color = TvCleanColors.TextPrimary)
                        }
                    }
                }
            }
        }

        TvCleanCard {
            Text("Current Launcher & Display State", style = MaterialTheme.typography.titleMedium)
            Text(
                "Active Home Launcher: ${display?.defaultLauncherComponent ?: "Loading..."}\n" +
                    "Display Density: ${display?.densityOutput ?: "—"}\n" +
                    "Font Scale: ${display?.fontScale ?: 1.0f}x\n" +
                    "Window / Transition Scale: ${display?.windowAnimationScale ?: 1.0f}x",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium
            )
            Text(
                if (hasTvCleanLauncher) "TVClean Launcher detected on TV." else "TVClean Launcher APK is not yet installed on this TV. Build and sideload :tvclean-launcher first.",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium,
                color = if (hasTvCleanLauncher) TvCleanColors.SuccessGreen else TvCleanColors.CautionAmber
            )
            Text("Interface Font Scale", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.85f, 1.0f, 1.15f, 1.3f).forEach { scale ->
                    OutlinedButton(
                        onClick = {
                            val cmd = CommandValidator.setFontScale(scale).getOrElse { return@OutlinedButton }
                            viewModel.requestConfirmation(
                                PendingCommandConfirmation(
                                    title = "Set Font Scale (${scale}x)",
                                    category = "CUSTOMISATION",
                                    summary = "Set font scale to ${scale}x",
                                    command = cmd,
                                    onCompleted = { viewModel.refreshDisplayLauncher() }
                                )
                            )
                        },
                        border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                    ) {
                        Text("${scale}x", color = TvCleanColors.TextPrimary)
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasTvCleanLauncher) {
                    Button(
                        onClick = {
                            val cmd = CommandValidator.setTvCleanAsHomeLauncher()
                            viewModel.requestConfirmation(
                                PendingCommandConfirmation(
                                    title = "Switch Home Screen to TVClean Launcher",
                                    category = "CUSTOMISATION",
                                    summary = "Set com.tvclean.launcher as default HOME activity",
                                    command = cmd,
                                    onCompleted = { viewModel.refreshDisplayLauncher() }
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue)
                    ) {
                        Text("Use TVClean Home UI")
                    }
                }
                Button(
                    onClick = {
                        val cmd = CommandValidator.launchTvSettings()
                        viewModel.requestConfirmation(
                            PendingCommandConfirmation(
                                title = "Open TV Display & Apps Settings",
                                category = "CUSTOMISATION",
                                summary = "Opened Android TV Settings",
                                command = cmd
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (hasTvCleanLauncher) TvCleanColors.ElevatedSurface else TvCleanColors.ElectricBlue
                    )
                ) {
                    Text("Open TV Settings")
                }
                OutlinedButton(
                    onClick = {
                        val cmd = CommandValidator.setAnimationScales(1.0f).getOrElse { return@OutlinedButton }
                        viewModel.requestConfirmation(
                            PendingCommandConfirmation(
                                title = "Restore Default Display Transitions",
                                category = "CUSTOMISATION",
                                summary = "Restored default 1.0x UI transitions",
                                command = cmd,
                                onCompleted = { viewModel.refreshDisplayLauncher() }
                            )
                        )
                    },
                    border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                ) {
                    Text("Restore Original Settings", color = TvCleanColors.TextPrimary)
                }
            }
        }
    }
}
