package com.tourisain.onenotes.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.domain.model.Notebook
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings

/**
 * 笔记库列表：每个库下面有自己的笔记与画作。
 *
 * 纯展示零件 —— 它只把「点了哪一行 / 点了哪个按钮」抛出去；
 * 新建 / 改名 / 删除的对话框由调用方弹
 * （[NotebookCreateDialog] / [NotebookRenameDialog] / [NotebookDeleteDialog]）。
 *
 * 行数多的时候由调用方决定滚动策略，这里只是一列普通行，不自己滚。
 */
@Composable
fun NoteLibrarySection(
    notebooks: List<Notebook>,
    selectedId: String?,
    onOpen: (String) -> Unit,
    onOpenUnfiled: () -> Unit,
    onCreate: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.notebooks,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCreate) {
                // 图标跟标题一样大（titleLarge = 22sp），这是首页那一块的视觉要求。
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = strings.notebookCreate,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        // 未归类的画作也归它自己一处 —— 放在最上面，点进去看那些没进任何库的画。
        key(UNFILED_ROW_KEY) {
            UnfiledRow(onOpen = onOpenUnfiled)
        }
        if (notebooks.isEmpty()) {
            Text(
                text = strings.notebookEmpty,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        } else {
            notebooks.forEach { notebook ->
                key(notebook.id) {
                    NotebookRow(
                        notebook = notebook,
                        selected = notebook.id == selectedId,
                        onOpen = { onOpen(notebook.id) },
                        onRename = { onRename(notebook.id) },
                        onDelete = { onDelete(notebook.id) },
                    )
                }
            }
        }
    }
}

/**
 * 「未归类」一行：那些还没进任何笔记本的画。
 *
 * 首页不再单独列画作了，这些画从这里进。
 */
@Composable
private fun UnfiledRow(onOpen: () -> Unit) {
    val strings = LocalStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Inbox,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = strings.notebookUnfiled,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp),
        )
    }
}

/** 一行：一个库名 + 右边的「更多」菜单（重命名 / 删除）。 */
@Composable
private fun NotebookRow(
    notebook: Notebook,
    selected: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalStrings.current
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            )
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Folder,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = notebook.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp),
        )
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Outlined.MoreVert, contentDescription = strings.more)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(strings.notebookRename) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text(strings.notebookDelete) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

/** 改名对话框：输入新名字，确认真改。 */
@Composable
fun NotebookRenameDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember(currentName) { mutableStateOf(currentName) }
    OneNotesAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.notebookRename) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(strings.notebookNameLabel) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank() && text.trim() != currentName,
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

/** 新建对话框：给新库起个名字。 */
@Composable
fun NotebookCreateDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    var text by remember { mutableStateOf("") }
    OneNotesAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.notebookCreate) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(strings.notebookNameLabel) },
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

/**
 * 删除确认：库里的笔记与画不会被删，只是退回「未分类」。
 *
 * 所以这里明确告诉用户一句 —— 别让人以为一按就把东西全删了。
 */
@Composable
fun NotebookDeleteDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    OneNotesAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.notebookDelete) },
        text = { Text(strings.notebookDeleteMessage) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(strings.notebookDeleteConfirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

/** 「未归类」那一行的 key（列表里固定在最上面）。 */
private const val UNFILED_ROW_KEY = "unfiled-row"
