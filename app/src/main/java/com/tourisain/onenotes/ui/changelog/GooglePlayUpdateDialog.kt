package com.tourisain.onenotes.ui.changelog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.BuildConfig
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog as AlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings

@Composable
fun GooglePlayUpdateDialog(
    availableVersionCode: Int,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(strings.googlePlayUpdateTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${strings.googlePlayUpdateCurrent}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${strings.googlePlayUpdateAvailable}: $availableVersionCode",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = strings.googlePlayUpdateDescription,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            Button(onClick = onUpdateNow) {
                Text(strings.googlePlayUpdateNow)
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) {
                Text(strings.googlePlayUpdateLater)
            }
        },
    )
}
