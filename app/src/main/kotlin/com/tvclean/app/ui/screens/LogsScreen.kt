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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tvclean.app.ui.TvCleanViewModel
import com.tvclean.app.ui.components.TvCleanCard
import com.tvclean.app.ui.theme.TvCleanColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(viewModel: TvCleanViewModel, onBack: () -> Unit) {
    val logs by viewModel.operationLogs.collectAsState()
    val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("OPERATION LOGS", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, TvCleanColors.BorderHairline)) {
                Text("Back", color = TvCleanColors.TextPrimary)
            }
        }

        if (logs.isEmpty()) {
            TvCleanCard {
                Text("No operations recorded yet.", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            logs.forEach { log ->
                TvCleanCard {
                    Text(log.summary, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${log.category} · ${if (log.succeeded) "OK" else "FAILED"} · ${formatter.format(Date(log.timestampEpochMs))}",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (log.succeeded) TvCleanColors.ElectricBlue else TvCleanColors.DangerRed
                    )
                    Text(log.adbCommand, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    log.undoCommandHint?.let {
                        Text("Undo: $it", style = MaterialTheme.typography.bodySmall, color = TvCleanColors.TextSecondary)
                    }
                }
            }
        }
    }
}
