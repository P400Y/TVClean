package com.tvclean.app.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tvclean.app.ui.PendingCommandConfirmation
import com.tvclean.app.ui.TvCleanViewModel
import com.tvclean.app.ui.components.StatusNoticeBanner
import com.tvclean.app.ui.components.TvCleanCard
import com.tvclean.app.ui.theme.TvCleanColors
import com.tvclean.core.adb.CommandValidator
import com.tvclean.core.adb.PackageOrigin
import com.tvclean.core.adb.PackageRisk

private enum class BloatwareFilterTab(val label: String) {
    ALL("All"),
    SAFE("Safe"),
    KEEP("Keep List"),
    RESTORE("Restore"),
    CAUTION("Caution"),
    CRITICAL("Critical")
}

@Composable
fun BloatwareScreen(viewModel: TvCleanViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tvclean_keep_prefs", Context.MODE_PRIVATE) }

    val packages by viewModel.packages.collectAsState()
    val feedback by viewModel.feedback.collectAsState()
    var activeTab by remember { mutableStateOf(BloatwareFilterTab.ALL) }
    var search by remember { mutableStateOf("") }
    var manualRestorePkg by remember { mutableStateOf("") }
    var localNotice by remember { mutableStateOf<String?>(null) }
    var keptPackages by remember {
        mutableStateOf(prefs.getStringSet("kept_packages", emptySet())?.toSet() ?: emptySet())
    }

    fun updateKept(next: Set<String>) {
        keptPackages = next
        prefs.edit().putStringSet("kept_packages", next).apply()
    }

    LaunchedEffect(Unit) { viewModel.refreshPackages() }

    val disabledPackages = packages.filter { it.isDisabled }

    val filtered = packages.filter { pkg ->
        val matchesTab = when (activeTab) {
            BloatwareFilterTab.ALL -> true
            BloatwareFilterTab.SAFE -> pkg.risk == PackageRisk.SAFE_TO_REVIEW
            BloatwareFilterTab.KEEP -> pkg.packageName in keptPackages
            BloatwareFilterTab.RESTORE -> pkg.isDisabled
            BloatwareFilterTab.CAUTION -> pkg.risk == PackageRisk.CAUTION
            BloatwareFilterTab.CRITICAL -> pkg.risk == PackageRisk.SYSTEM_CRITICAL
        }
        val matchesSearch = search.isBlank() ||
            pkg.packageName.contains(search, ignoreCase = true) ||
            pkg.displayName.contains(search, ignoreCase = true)
        matchesTab && matchesSearch
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Remove Bloatware", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, TvCleanColors.BorderHairline)) {
                Text("Back", color = TvCleanColors.TextPrimary)
            }
        }

        feedback?.let { (msg, err) ->
            StatusNoticeBanner(if (err) "Package Error" else "Package Updated", msg, isError = err)
        }
        localNotice?.let { notice ->
            StatusNoticeBanner("Validation", notice, isError = true)
        }

        TvCleanCard {
            Text("Step 1: Choose Apps You Want to Keep", style = MaterialTheme.typography.titleMedium)
            Text(
                "Mark any apps you use with Keep before removing anything. Kept apps are locked so they cannot be accidentally disabled or uninstalled. Essential TV OS, remote, Wi-Fi, Bluetooth, HDMI/CEC, and DRM components are permanently locked as System Critical.",
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val userPkgs = packages.filter { it.origin == PackageOrigin.THIRD_PARTY }.map { it.packageName }
                        updateKept(keptPackages + userPkgs)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue)
                ) {
                    Text("Keep All Downloaded Apps (${keptPackages.size} Kept)")
                }
                if (keptPackages.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { updateKept(emptySet()) },
                        border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                    ) {
                        Text("Clear Keep List", color = TvCleanColors.TextPrimary)
                    }
                }
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search package or app name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BloatwareFilterTab.entries.forEach { tab ->
                val countSuffix = when (tab) {
                    BloatwareFilterTab.KEEP -> " (${keptPackages.size})"
                    BloatwareFilterTab.RESTORE -> " (${disabledPackages.size})"
                    else -> ""
                }
                OutlinedButton(
                    onClick = { activeTab = tab },
                    border = BorderStroke(
                        1.dp,
                        if (activeTab == tab) TvCleanColors.ElectricBlue else TvCleanColors.BorderHairline
                    )
                ) {
                    Text(
                        "${tab.label}$countSuffix",
                        color = if (activeTab == tab) TvCleanColors.ElectricBlue else TvCleanColors.TextSecondary
                    )
                }
            }
        }

        if (activeTab == BloatwareFilterTab.RESTORE) {
            TvCleanCard {
                Text("Restore or Reinstall an App", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Enter an Android package name (for example com.netflix.ninja or an uninstalled OEM app) to restore a system package for user 0, re-enable it, or open it in the TV Play Store.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = manualRestorePkg,
                    onValueChange = {
                        manualRestorePkg = it
                        localNotice = null
                    },
                    label = { Text("Package Name (e.g. com.netflix.ninja)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val cmd = CommandValidator.restoreExistingPackage(manualRestorePkg).getOrElse {
                                localNotice = it.message ?: "Invalid Android package name."
                                return@Button
                            }
                            viewModel.requestConfirmation(
                                PendingCommandConfirmation(
                                    title = "Restore System App",
                                    category = "BLOATWARE",
                                    summary = "Restored ${manualRestorePkg.trim()} for user 0",
                                    command = cmd,
                                    onCompleted = { viewModel.refreshPackages() }
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue)
                    ) {
                        Text("Restore System App")
                    }
                    OutlinedButton(
                        onClick = {
                            val cmd = CommandValidator.openPlayStoreForPackage(manualRestorePkg).getOrElse {
                                localNotice = it.message ?: "Invalid Android package name."
                                return@OutlinedButton
                            }
                            viewModel.requestConfirmation(
                                PendingCommandConfirmation(
                                    title = "Open on TV Play Store",
                                    category = "BLOATWARE",
                                    summary = "Opened Play Store for ${manualRestorePkg.trim()}",
                                    command = cmd
                                )
                            )
                        },
                        border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                    ) {
                        Text("Open Play Store", color = TvCleanColors.TextPrimary)
                    }
                }
            }
        }

        filtered.take(80).forEach { pkg ->
            val isKept = pkg.packageName in keptPackages
            TvCleanCard {
                Text(pkg.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${pkg.packageName} · ${pkg.origin.name} · ${pkg.risk.name}" +
                        (if (pkg.isDisabled) " · DISABLED" else "") +
                        (if (isKept) " · KEPT" else ""),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelMedium
                )
                Text(pkg.advisory, style = MaterialTheme.typography.bodyMedium)

                if (pkg.risk != PackageRisk.SYSTEM_CRITICAL) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val next = if (isKept) keptPackages - pkg.packageName else keptPackages + pkg.packageName
                                updateKept(next)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isKept) TvCleanColors.ElectricBlue else TvCleanColors.BorderHairline
                            )
                        ) {
                            Text(
                                if (isKept) "Kept (Protected)" else "Keep App",
                                color = if (isKept) TvCleanColors.ElectricBlue else TvCleanColors.TextPrimary
                            )
                        }

                        if (pkg.isDisabled) {
                            Button(
                                onClick = {
                                    val cmd = CommandValidator.enablePackage(pkg.packageName).getOrElse { return@Button }
                                    viewModel.requestConfirmation(
                                        PendingCommandConfirmation(
                                            title = "Restore ${pkg.displayName}",
                                            category = "BLOATWARE",
                                            summary = "Re-enabled ${pkg.packageName}",
                                            command = cmd,
                                            onCompleted = { viewModel.refreshPackages() }
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue)
                            ) {
                                Text("Enable")
                            }
                        } else if (!isKept) {
                            OutlinedButton(
                                onClick = {
                                    val cmd = CommandValidator.disablePackage(pkg.packageName).getOrElse { return@OutlinedButton }
                                    viewModel.requestConfirmation(
                                        PendingCommandConfirmation(
                                            title = "Disable ${pkg.displayName}",
                                            category = "BLOATWARE",
                                            summary = "Disabled ${pkg.packageName}",
                                            command = cmd,
                                            onCompleted = { viewModel.refreshPackages() }
                                        )
                                    )
                                },
                                border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                            ) {
                                Text("Disable", color = TvCleanColors.TextPrimary)
                            }
                            OutlinedButton(
                                onClick = {
                                    val cmd = CommandValidator.uninstallForCurrentUser(pkg.packageName).getOrElse { return@OutlinedButton }
                                    viewModel.requestConfirmation(
                                        PendingCommandConfirmation(
                                            title = "Uninstall for User 0",
                                            category = "BLOATWARE",
                                            summary = "Uninstalled ${pkg.packageName} for user 0",
                                            command = cmd,
                                            isDestructive = true,
                                            onCompleted = { viewModel.refreshPackages() }
                                        )
                                    )
                                },
                                border = BorderStroke(1.dp, TvCleanColors.DangerRed.copy(alpha = 0.5f))
                            ) {
                                Text("Uninstall (User 0)", color = TvCleanColors.DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }
}
