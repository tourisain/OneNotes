package com.tourisain.onenotes.ui.notes

import androidx.activity.compose.BackHandler
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tourisain.onenotes.domain.model.PaintDocument
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.paint.PaintDocumentCard
import com.tourisain.onenotes.ui.paint.PaintExportFile
import com.tourisain.onenotes.ui.paint.formatPaintingTimestamp
import com.tourisain.onenotes.ui.paint.rememberFilePicker
import com.tourisain.onenotes.ui.paint.rememberPaintPhotoUriPicker
import com.tourisain.onenotes.ui.reference.FileImportFailure
import com.tourisain.onenotes.ui.reference.ImportedImageMode
import com.tourisain.onenotes.ui.theme.PaperPalette
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 画作卡片的最小列宽。
 *
 * 手机竖屏（≈360dp）放不下两列 → 一列；平板 / 横屏放得下就自动多列。
 */
private val NOTE_GRID_MIN_WIDTH = 320.dp

/**
 * 笔记库内页：这个库自己的画作（笔记）。
 *
 * 从首页的笔记库点进来。库里可以新建画作、打开画作；长按画作出操作菜单
 * （收藏 / 重命名 / 多选 / 删除）。收藏中心复用本页（伪库 id [FAVORITES_LIST_ID]），
 * 列表换成收藏的画作、不给「新建」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotebookDetailScreen(
    notebookId: String,
    viewModel: NotebookDetailViewModel,
    onBack: () -> Unit,
    onOpenCanvas: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val isFavorites = notebookId == FAVORITES_LIST_ID
    val documents by remember(notebookId) { viewModel.documents(notebookId) }
        .collectAsStateWithLifecycle()
    val notebook by remember(notebookId) { viewModel.notebook(notebookId) }
        .collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // 导出时没挑过背景色的画跟着主题纸面色走（跟画布页用的是同一份）。
    val themePaperColor = PaperPalette.paperSurface(isSystemInDarkTheme()).toArgb()
    // 多选：长按画作卡片出菜单，菜单里进。
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    // 长按出来的操作菜单锚在哪张卡上；空 = 没有菜单。
    var menuDocumentId by remember { mutableStateOf<String?>(null) }
    // 正在改名的画。
    var renameTargetId by remember { mutableStateOf<String?>(null) }
    // 右下角「新建」的菜单。
    var showCreateMenu by remember { mutableStateOf(false) }
    // 导入文件成笔记：PDF / 图片 / 文本都算，图片与 PDF 页面进图片层，文本进文字层。
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    // 导入失败只有一句提示：Snackbar 塞在菜单项上会被裁掉，用户根本看不见报错。
    val onImportFailed: (FileImportFailure) -> Unit = { reason ->
        Toast.makeText(
            context,
            when (reason) {
                FileImportFailure.Unreadable -> strings.importFileFailed
                FileImportFailure.Empty -> strings.importFileNoText
                FileImportFailure.SaveFailed -> strings.importFileFailed
            },
            Toast.LENGTH_LONG,
        ).show()
    }
    // 导入照片：素描图（过一遍铅笔滤镜）或原图，两条都进这个库并当场打开。
    fun importPhoto(uri: Uri, mode: ImportedImageMode) {
        viewModel.importFile(
            notebookId = notebookId,
            uri = uri,
            mode = mode,
            onCreated = { id -> onOpenCanvas(id) },
            onFailed = onImportFailed,
        )
    }
    val pickSketch = rememberPaintPhotoUriPicker { uri -> importPhoto(uri, ImportedImageMode.Sketch) }
    val pickOriginal = rememberPaintPhotoUriPicker { uri -> importPhoto(uri, ImportedImageMode.Original) }
    val pickFile = rememberFilePicker { uri ->
        viewModel.importFile(
            notebookId = notebookId,
            uri = uri,
            mode = ImportedImageMode.Original,
            onCreated = { id -> onOpenCanvas(id) },
            onFailed = onImportFailed,
        )
    }

    // 多选时返回键先退出多选，别直接把用户带出这个库。
    BackHandler(enabled = selectedIds.isNotEmpty()) { selectedIds = emptySet() }

    // 导出：写进 cacheDir/exports，再交给系统分享（FileProvider 的 exports 路径已配好）。
    val shareExports: (List<PaintExportFile>) -> Unit = { files ->
        scope.launch {
            val uris = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                files.map { file ->
                    val target = File(dir, file.name)
                    target.writeBytes(file.bytes)
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        target,
                    )
                }
            }
            val stream = arrayListOf<Uri>().apply { addAll(uris) }
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/png"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, stream)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, strings.paintExportPng))
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                title = {
                    Text(
                        // 空库 id = 未归类（那些还没进任何笔记本的画）；收藏中心是伪库 id。
                        text = notebook?.name?.takeIf { it.isNotBlank() }
                            ?: if (isFavorites) strings.paintFavoriteCenter else strings.notebookUnfiled,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = strings.back)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 顶栏与系统栏的内边距都要让开 —— 不然右下角的按钮会被导航栏压住。
                .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        ) {
            // 多选操作条：只在多选时占一行（占自己的位置，别压住列表）。
            if (selectedIds.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.itemsCount.format(selectedIds.size),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        // 改名只对单选有意义。
                        if (selectedIds.size == 1) {
                            IconButton(onClick = { renameTargetId = selectedIds.first() }) {
                                Icon(Icons.Outlined.Edit, contentDescription = strings.renameNote)
                            }
                        }
                        // 批量导出：选中的画各导出一张 PNG。
                        IconButton(onClick = {
                            val ids = selectedIds.toList()
                            viewModel.exportDocuments(ids, themePaperColor) { files ->
                                if (files.isEmpty()) {
                                    scope.launch { snackbarHostState.showSnackbar(strings.paintExportEmpty) }
                                } else {
                                    shareExports(files)
                                }
                            }
                        }) {
                            Icon(Icons.Outlined.Share, contentDescription = strings.paintBatchExport)
                        }
                        IconButton(onClick = {
                            selectedIds.forEach { viewModel.deleteDocument(it) }
                            selectedIds = emptySet()
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = strings.paintDeleteSelected)
                        }
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Outlined.Close, contentDescription = strings.cancel)
                        }
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                if (documents.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = if (isFavorites) strings.paintFavoritesEmpty else strings.paintEmptyList,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        // 手机竖屏一列；平板 / 横屏自动多列（用不满的宽屏才浪费）。
                        columns = GridCells.Adaptive(NOTE_GRID_MIN_WIDTH),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 16.dp,
                            end = 16.dp,
                            // 底部留出悬浮按钮的位置。
                            bottom = 88.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(documents, key = { it.id }) { document ->
                            Box {
                                PaintDocumentCard(
                                    document = document,
                                    selected = document.id in selectedIds,
                                    favorite = document.id in favoriteIds,
                                    onOpen = {
                                        // 没在多选：点一下打开画作。
                                        if (selectedIds.isEmpty()) {
                                            onOpenCanvas(document.id)
                                        } else {
                                            selectedIds = selectedIds + document.id
                                        }
                                    },
                                    onLongPress = { menuDocumentId = document.id },
                                )
                                NoteCardMenu(
                                    expanded = menuDocumentId == document.id,
                                    favorite = document.id in favoriteIds,
                                    onDismiss = { menuDocumentId = null },
                                    onToggleFavorite = {
                                        menuDocumentId = null
                                        viewModel.toggleFavorite(document.id)
                                    },
                                    onRename = {
                                        menuDocumentId = null
                                        renameTargetId = document.id
                                    },
                                    onMultiSelect = {
                                        menuDocumentId = null
                                        selectedIds = selectedIds + document.id
                                    },
                                    onDelete = {
                                        menuDocumentId = null
                                        viewModel.deleteDocument(document.id)
                                    },
                                )
                            }
                        }
                    }
                }
                // 右下角：在这个库里新建一幅画 / 从照片转墨迹（都归这个库）。收藏中心没有「新建」。
                if (!isFavorites) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp),
                    ) {
                        FloatingActionButton(onClick = { showCreateMenu = true }) {
                            Icon(Icons.Outlined.Add, contentDescription = strings.paintNewCanvas)
                        }
                        DropdownMenu(
                            expanded = showCreateMenu,
                            onDismissRequest = { showCreateMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.paintNewCanvas) },
                                onClick = {
                                    showCreateMenu = false
                                    viewModel.createDocument(notebookId, strings.paintDefaultTitle) { id ->
                                        onOpenCanvas(id)
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(strings.importPhotoSketch) },
                                onClick = {
                                    showCreateMenu = false
                                    pickSketch()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(strings.importPhotoOriginal) },
                                onClick = {
                                    showCreateMenu = false
                                    pickOriginal()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(strings.importFileAsNote) },
                                onClick = {
                                    showCreateMenu = false
                                    pickFile()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // 改名对话框。
    renameTargetId?.let { id ->
        PaintDocumentRenameDialog(
            currentTitle = documents.firstOrNull { it.id == id }?.title.orEmpty(),
            onConfirm = { title ->
                viewModel.renameDocument(id, title)
                renameTargetId = null
                selectedIds = emptySet()
            },
            onDismiss = { renameTargetId = null },
        )
    }

    // 导入文件的过程提示（渲染多页 PDF 要一会儿）。
    if (isImporting) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text(strings.importFileWorking) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = strings.importFileWorking,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = { },
        )
    }
}

/** 长按画作卡片弹出的操作菜单：收藏 / 重命名 / 多选 / 删除。 */
@Composable
private fun NoteCardMenu(
    expanded: Boolean,
    favorite: Boolean,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onMultiSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val strings = LocalStrings.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        DropdownMenuItem(
            text = { Text(if (favorite) strings.removeFavorite else strings.addFavorite) },
            onClick = onToggleFavorite,
        )
        DropdownMenuItem(
            text = { Text(strings.renameNote) },
            onClick = onRename,
        )
        DropdownMenuItem(
            text = { Text(strings.paintMultiSelect) },
            onClick = onMultiSelect,
        )
        DropdownMenuItem(
            text = { Text(strings.paintDeleteDocument) },
            onClick = onDelete,
        )
    }
}
