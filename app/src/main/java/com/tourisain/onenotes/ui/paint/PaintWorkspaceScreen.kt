package com.tourisain.onenotes.ui.paint

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tourisain.onenotes.domain.model.PaintDocument
import com.tourisain.onenotes.ui.components.OneNotesAlertDialog
import com.tourisain.onenotes.ui.i18n.LocalStrings
import com.tourisain.onenotes.ui.notes.NoteLibrarySection
import com.tourisain.onenotes.ui.notes.NoteLibraryViewModel
import com.tourisain.onenotes.ui.notes.NotebookCreateDialog
import com.tourisain.onenotes.ui.notes.NotebookDeleteDialog
import com.tourisain.onenotes.ui.notes.NotebookRenameDialog
import java.text.DateFormat
import java.util.Date

/** 宽屏两栏时，左边画作列表栏的固定宽度。 */
private val PAINT_LIST_PANE_WIDTH = 300.dp

/**
 * 顶部那一块（三个中心入口 + 笔记库）占整页高度的比例：2/5。
 *
 * 用 weight 而不是写死 dp：平板与手机共用一套比例，横竖屏切换时也一致。
 */
private const val PAINT_HOME_HEADER_WEIGHT = 2f
private const val PAINT_HOME_LIST_WEIGHT = 3f

/** 三个中心入口与笔记库之间的留白。 */
private val PAINT_HOME_HEADER_GAP = 16.dp

/**
 * 绘画世界的首页（应用首页）。
 *
 * 从上到下：三个中心入口（素材 / 资料 / 收藏）→ 空一段 → 笔记本区域一直到页面底部。
 * 顶栏已经删掉：抽屉按钮浮在整页左下角，新建画布与照片转墨迹在右下角的菜单里。
 *
 * 窄屏（手机竖屏）只有列表，点画作照旧跳画布页；
 * 宽屏（平板 / 横屏）左栏是画作列表、右栏直接是选中画作的画布，可以边看边画。
 */
@Composable
fun PaintWorkspaceScreen(
    viewModel: PaintWorkspaceViewModel,
    libraryViewModel: NoteLibraryViewModel,
    onOpenDrawer: () -> Unit,
    onOpenCanvas: (String) -> Unit,
    onOpenNotebook: (String) -> Unit,
    onOpenUnfiled: () -> Unit,
    onOpenMaterialCenter: () -> Unit,
    onOpenReferenceCenter: () -> Unit,
    onOpenFavorites: () -> Unit,
    canvasPane: @Composable (paintId: String, onCanvasBack: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 宽屏右栏选中的是哪幅画；窄屏用不到（窄屏还是跳画布页）。
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // 平板（≥600dp）或横屏：两栏；其余走窄屏单栏。
            val wideLayout = maxWidth >= 600.dp || maxWidth > maxHeight
            // 横屏时左下角那个抽屉按钮会压住列表，直接不画。
            val isLandscape = maxWidth > maxHeight
            if (wideLayout) {
                // 右栏有画布时，系统返回键先回到列表（清掉选中），别直接退出绘画世界。
                BackHandler(enabled = selectedId != null) { selectedId = null }
                Row(modifier = Modifier.fillMaxSize()) {
                    PaintWorkspaceListPane(
                        viewModel = viewModel,
                        libraryViewModel = libraryViewModel,
                        selectedId = selectedId,
                        onOpenCanvas = onOpenCanvas,
                        onOpenNotebook = onOpenNotebook,
                        onOpenUnfiled = onOpenUnfiled,
                        onOpenMaterialCenter = onOpenMaterialCenter,
                        onOpenReferenceCenter = onOpenReferenceCenter,
                        onOpenFavorites = onOpenFavorites,
                        onOpenDrawer = onOpenDrawer,
                        showDrawerButton = !isLandscape,
                        modifier = Modifier
                            .width(PAINT_LIST_PANE_WIDTH)
                            .fillMaxHeight()
                            .padding(padding),
                    )
                    VerticalDivider()
                    // 右栏：选中画作的画布；没选中画作时是空态提示。
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        val paintId = selectedId
                        if (paintId == null) {
                            PaintCanvasPlaceholder()
                        } else {
                            canvasPane(paintId) { selectedId = null }
                        }
                    }
                }
            } else {
                PaintWorkspaceListPane(
                    viewModel = viewModel,
                    libraryViewModel = libraryViewModel,
                    selectedId = null,
                    onOpenCanvas = onOpenCanvas,
                    onOpenNotebook = onOpenNotebook,
                    onOpenUnfiled = onOpenUnfiled,
                    onOpenMaterialCenter = onOpenMaterialCenter,
                    onOpenReferenceCenter = onOpenReferenceCenter,
                    onOpenFavorites = onOpenFavorites,
                    onOpenDrawer = onOpenDrawer,
                    showDrawerButton = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                )
            }
        }
    }
}

/**
 * 首页左半边（宽屏时是左栏，窄屏时是整页）：三个中心入口 + 笔记本区域。
 */
@Composable
private fun PaintWorkspaceListPane(
    viewModel: PaintWorkspaceViewModel,
    libraryViewModel: NoteLibraryViewModel,
    selectedId: String?,
    onOpenCanvas: (String) -> Unit,
    onOpenNotebook: (String) -> Unit,
    onOpenUnfiled: () -> Unit,
    onOpenMaterialCenter: () -> Unit,
    onOpenReferenceCenter: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenDrawer: () -> Unit,
    showDrawerButton: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val notebooks by libraryViewModel.notebooks.collectAsStateWithLifecycle()
    val selectedNotebookId by libraryViewModel.selectedNotebookId.collectAsStateWithLifecycle()
    // 笔记库的三个对话框：新建 / 改名 / 删除。
    var showCreateNotebook by remember { mutableStateOf(false) }
    var renameNotebookId by remember { mutableStateOf<String?>(null) }
    var deleteNotebookId by remember { mutableStateOf<String?>(null) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 顶部：三个中心入口。
            PaintHomeCenters(
                onMaterial = onOpenMaterialCenter,
                onReference = onOpenReferenceCenter,
                onFavorite = onOpenFavorites,
            )
            Spacer(Modifier.height(PAINT_HOME_HEADER_GAP))
            // 笔记本区域：从「笔记本」标题下面一直到页面底部。
            NoteLibrarySection(
                notebooks = notebooks,
                selectedId = selectedNotebookId,
                // 点一个库 = 进这个库的内页。
                onOpen = onOpenNotebook,
                // 未归类的画作也进它自己一处。
                onOpenUnfiled = onOpenUnfiled,                onCreate = { showCreateNotebook = true },
                onRename = { id -> renameNotebookId = id },
                onDelete = { id -> deleteNotebookId = id },
                // 库多的时候自己滚。
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            )
        }
        // 左下角：抽屉按钮，浮在内容上面（横屏时藏起来 —— 那儿被左栏占满了）。
        if (showDrawerButton) {
            FloatingActionButton(
                onClick = onOpenDrawer,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Icon(Icons.Outlined.Menu, contentDescription = strings.menu)
            }
        }
    }


    // 笔记库的三个对话框。
    if (showCreateNotebook) {
        NotebookCreateDialog(
            onConfirm = { name ->
                libraryViewModel.createNotebook(name)
                showCreateNotebook = false
            },
            onDismiss = { showCreateNotebook = false },
        )
    }
    renameNotebookId?.let { id ->
        NotebookRenameDialog(
            currentName = notebooks.firstOrNull { it.id == id }?.name.orEmpty(),
            onConfirm = { name ->
                libraryViewModel.renameNotebookById(id, name)
                renameNotebookId = null
            },
            onDismiss = { renameNotebookId = null },
        )
    }
    deleteNotebookId?.let { id ->
        NotebookDeleteDialog(
            onConfirm = {
                libraryViewModel.deleteNotebook(id)
                deleteNotebookId = null
            },
            onDismiss = { deleteNotebookId = null },
        )
    }
}

/**
 * 顶部的三个中心入口：素材中心 / 资料中心 / 收藏中心。
 *
 * 外观跟侧边栏的条目一致（图标 + 文字，整行一样长）—— 两处是同一套入口。
 */
@Composable
private fun PaintHomeCenters(
    onMaterial: () -> Unit,
    onReference: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PaintHomeCenterRow(Icons.Outlined.Palette, strings.paintMaterialCenter, onMaterial)
        PaintHomeCenterRow(Icons.Outlined.Folder, strings.paintReferenceCenter, onReference)
        PaintHomeCenterRow(Icons.Outlined.Star, strings.paintFavoriteCenter, onFavorite)
    }
}

/**
 * 中心入口行：图标 + 文字。
 *
 * 尺寸跟侧边栏条目对齐：同样的 56dp 行高、图标 24dp、文字 bodyLarge、左右 16dp 起留白。
 */
@Composable
private fun PaintHomeCenterRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}



/** 宽屏右栏还没选中画作时的空态提示。 */
@Composable
private fun PaintCanvasPlaceholder(modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = strings.paintSelectPaintingHint,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 画作卡片：点一下打开，长按打开操作菜单（收藏 / 重命名 / 多选 / 删除）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PaintDocumentCard(
    document: PaintDocument,
    selected: Boolean,
    favorite: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = document.title.ifBlank { strings.paintDefaultTitle },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatPaintingTimestamp(document.updatedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = strings.paintStrokeCount.format(document.strokeCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (favorite) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Outlined.Star,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 卡片次级信息里的时间：本地化的日期 + 时刻。 */
internal fun formatPaintingTimestamp(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
