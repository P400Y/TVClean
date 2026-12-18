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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tvclean.app.ui.TvCleanViewModel
import com.tvclean.app.ui.components.StatusNoticeBanner
import com.tvclean.app.ui.components.TvCleanCard
import com.tvclean.app.ui.theme.TvCleanColors

@Composable
fun ConnectScreen(
    viewModel: TvCleanViewModel,
    onConnected: () -> Unit
) {
    val discovered by viewModel.discoveredServices.collectAsState()
    val savedTvs by viewModel.savedTvs.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val feedback by viewModel.feedback.collectAsState()

    var host by remember { mutableStateOf("") }
    var pairingPort by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }
    var connectPort by remember { mutableStateOf("5555") }
    var showInstructions by remember { mutableStateOf(true) }

    var tutorialStep by remember { mutableIntStateOf(0) }
    val tutorialSteps = remember {
        listOf(
            "Step 1 of 4 · Unlock Developer Options" to (
                "1. Open Settings -> System -> About on your Android TV / Google TV.\n" +
                    "2. Scroll to 'Android TV OS build' and press OK / Select 7 times.\n" +
                    "3. Stop when 'You are now a developer!' appears."
                ),
            "Step 2 of 4 · Enable USB Debugging" to (
                "1. Press Back once and open System -> Developer options.\n" +
                    "2. Scroll down to Debugging and switch 'USB debugging' ON.\n" +
                    "3. Accept the confirmation dialog with your TV remote."
                ),
            "Step 3 of 4 · Enable Wireless Debugging" to (
                "1. Right below USB debugging, turn 'Wireless debugging' ON.\n" +
                    "2. Keep your phone and TV on the same Wi-Fi network.\n" +
                    "3. Check 'Always allow on this network' and select Allow."
                ),
            "Step 4 of 4 · Read IP, Code & Port" to (
                "1. Click into the Wireless debugging menu to view your IP & Connection Port.\n" +
                    "2. Select 'Pair device with pairing code' for the Pairing Port and 6-digit code.\n" +
                    "3. Enter them below to pair and connect."
                )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Text("TVClean", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Connect to your Android TV or Google TV using Wireless Debugging (ADB).",
            style = MaterialTheme.typography.bodyMedium
        )

        feedback?.let { (msg, isError) ->
            StatusNoticeBanner(
                title = if (isError) "Connection Notice" else "Connected",
                message = msg,
                isError = isError
            )
        }

        TvCleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("TV Setup Tutorial", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (showInstructions) "Hide" else "Show Tutorial",
                    color = TvCleanColors.ElectricBlue,
                    modifier = Modifier.clickable { showInstructions = !showInstructions }
                )
            }
            if (showInstructions) {
                val (stepTitle, stepBody) = tutorialSteps[tutorialStep]
                Text(stepTitle, style = MaterialTheme.typography.labelMedium, color = TvCleanColors.ElectricBlue)
                Text(stepBody, style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (tutorialStep > 0) tutorialStep -= 1 },
                        enabled = tutorialStep > 0,
                        border = BorderStroke(1.dp, TvCleanColors.BorderHairline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Previous")
                    }
                    Button(
                        onClick = {
                            if (tutorialStep < tutorialSteps.lastIndex) tutorialStep += 1
                            else showInstructions = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (tutorialStep < tutorialSteps.lastIndex) "Next Step" else "Done")
                    }
                }
            }
        }

        if (discovered.isNotEmpty()) {
            TvCleanCard {
                Text("Discovered on Local Wi-Fi", style = MaterialTheme.typography.titleMedium)
                discovered.forEach { svc ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                host = svc.host
                                if (svc.isPairingService) pairingPort = svc.port.toString()
                                else connectPort = svc.port.toString()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = TvCleanColors.ElevatedSurface,
                        border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(svc.serviceName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${svc.host}:${svc.port} · ${if (svc.isPairingService) "Pairing" else "ADB Connect"}",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Text("Use", color = TvCleanColors.ElectricBlue)
                        }
                    }
                }
            }
        }

        TvCleanCard {
            Text("2. Pair & Connect", style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("TV IP Address (e.g. 192.168.1.45)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = pairingPort,
                    onValueChange = { pairingPort = it.filter(Char::isDigit) },
                    label = { Text("Pairing Port (optional if paired)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = pairingCode,
                    onValueChange = { pairingCode = it.filter(Char::isDigit).take(6) },
                    label = { Text("6-Digit Code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = connectPort,
                onValueChange = { connectPort = it.filter(Char::isDigit) },
                label = { Text("ADB Connection Port (shown on Wireless debugging screen)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                "Security note: Your 6-digit pairing code is used only in memory for SPAKE2 pairing and is never saved.",
                style = MaterialTheme.typography.bodySmall,
                color = TvCleanColors.TextSecondary
            )

            Button(
                onClick = {
                    val pPort = pairingPort.toIntOrNull()
                    val cPort = connectPort.toIntOrNull() ?: 5555
                    viewModel.pairAndConnect(
                        host = host,
                        pairingPort = pPort,
                        pairingCode = pairingCode,
                        connectPort = cPort,
                        onConnected = {
                            pairingCode = ""
                            onConnected()
                        }
                    )
                },
                enabled = !isBusy && host.isNotBlank() && connectPort.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TvCleanColors.ElectricBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = TvCleanColors.TextPrimary)
                } else {
                    Text(if (pairingCode.length == 6) "Pair & Connect TV" else "Connect to TV")
                }
            }
        }

        if (savedTvs.isNotEmpty()) {
            TvCleanCard {
                Text("Previously Connected TVs", style = MaterialTheme.typography.titleMedium)
                savedTvs.forEach { tv ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${tv.manufacturer} ${tv.modelName}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${tv.host}:${tv.lastConnectPort} · Android ${tv.androidVersion}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                host = tv.host
                                connectPort = tv.lastConnectPort.toString()
                            },
                            border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
                        ) {
                            Text("Fill", color = TvCleanColors.ElectricBlue)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
