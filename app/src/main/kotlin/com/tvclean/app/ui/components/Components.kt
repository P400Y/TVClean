package com.tvclean.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.tvclean.app.ui.theme.TvCleanColors
import com.tvclean.core.adb.CommandValidator

/**
 * One UI 9 rounded squircle surface container (26.dp continuous corners).
 */
@Composable
fun TvCleanCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = TvCleanColors.BlackSurface,
        border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun ConfirmAdbActionDialog(
    title: String,
    command: CommandValidator.ValidatedCommand,
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = TvCleanColors.BlackSurface,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(command.explanation, style = MaterialTheme.typography.bodyMedium)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TvCleanColors.ElevatedSurface, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "ADB Command",
                        style = MaterialTheme.typography.labelMedium,
                        color = TvCleanColors.ElectricBlue
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = command.command,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = TvCleanColors.TextPrimary
                    )
                }
                command.reversibleNote?.let { note ->
                    Text(
                        text = "Reversibility: $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = TvCleanColors.TextSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) TvCleanColors.DangerRed else TvCleanColors.ElectricBlue
                )
            ) {
                Text("Execute")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, TvCleanColors.BorderHairline)
            ) {
                Text("Cancel", color = TvCleanColors.TextPrimary)
            }
        }
    )
}

@Composable
fun StatusNoticeBanner(
    title: String,
    message: String,
    isError: Boolean = false
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (isError) TvCleanColors.DangerRed.copy(alpha = 0.12f) else TvCleanColors.ElectricBlue.copy(alpha = 0.12f),
        border = BorderStroke(
            1.dp,
            if (isError) TvCleanColors.DangerRed.copy(alpha = 0.4f) else TvCleanColors.ElectricBlue.copy(alpha = 0.4f)
        )
    ) {
        Row(modifier = Modifier.padding(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isError) TvCleanColors.DangerRed else TvCleanColors.ElectricBlue
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TvCleanColors.TextPrimary
                )
            }
        }
    }
}
