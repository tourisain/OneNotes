package com.tourisain.onenotes.ui.notes

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings

/**
 * 画作改名对话框。
 *
 * 首页与笔记库内页共用一个（改名的入口跟着画出现在哪里就在哪里）。
 */
@Composable
fun PaintDocumentRenameDialog(
    currentTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember(currentTitle) { mutableStateOf(currentTitle) }
    OneNotesAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.renameNote) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(strings.paintTitleLabel) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
