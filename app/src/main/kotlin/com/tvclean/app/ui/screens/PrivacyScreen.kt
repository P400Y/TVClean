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
import com.tvclean.core.adb.PackageOrigin

@Composable
fun PrivacyScreen(viewModel: TvCleanViewModel, onBack: () -> Unit) {
    val packages by viewModel.packages.collectAsState()
    val inspection by viewModel.permissionInspection.collectAsState()
    val feedback by viewModel.feedback.collectAsState()

    LaunchedEffect(Unit) {
        if (packages.isEmpty()) viewModel.refreshPackages()
    }

    val inspectable = packages.filter { it.origin != PackageOrigin.SYSTEM_CORE }.take(30)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("PRIVACY", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, TvCleanColors.BorderHairline)) {
                Text("Back", color = TvCleanColors.TextPrimary)
            }
        }

        feedback?.let { (msg, err) ->
            StatusNoticeBanner(if (err) "Permission Notice" else "Permission Updated", msg, isError = err)
        }

        inspection?.let { (pkgName, lines) ->
            TvCleanCard {
                Text("Permissions for $pkgName", style = MaterialTheme.typography.titleMedium)
                if (lines.isEmpty()) {
                    Text("No runtime permissions reported.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    lines.forEach { line ->
                        val permName = line.substringBefore(":").trim()
                        val granted = line.contains("granted=true")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "$permName (${if (granted) "GRANTED" else "DENIED"})",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (granted && permName.startsWith("android.permission.")) {
                                OutlinedButton(
                                    onClick = {
                                        val cmd = CommandValidator.revokeRuntimePermission(pkgName, permName)
                                            .getOrElse { return@OutlinedButton }
                                        viewModel.requestConfirmation(
                                            PendingCommandConfirmation(
                                                title = "Revoke Permission",
                                                category = "PRIVACY",
                                                summary = "Revoked $permName from $pkgName",
                                                command = cmd,
                                                onCompleted = { viewModel.inspectPermissions(pkgName) }
                                            )
                                        )
                                    },
                                    border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                                ) {
                                    Text("Revoke", color = TvCleanColors.DangerRed)
                                }
                            }
                        }
                    }
                }
            }
        }

        TvCleanCard {
            Text("Inspect App Runtime Permissions", style = MaterialTheme.typography.titleMedium)
            inspectable.forEach { pkg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(pkg.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(pkg.packageName, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = { viewModel.inspectPermissions(pkg.packageName) },
                        colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElevatedSurface)
                    ) {
                        Text("Inspect")
                    }
                }
            }
        }
    }
}
