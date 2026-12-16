package com.tourisain.onenotes.ui.reference

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tourisain.onenotes.ui.i18n.LocalStrings

/**
 * 资料卡片的最小列宽。
 *
 * 手机竖屏（≈360dp）放不下两列 → 一列；平板 / 横屏放得下就自动多列。
 */
private val REFERENCE_GRID_MIN_WIDTH = 320.dp

/**
 * 资料中心的页面外壳：返回栏 + 标题 + 内容插槽。
 *
 * 内容由 [ReferenceCenterContent] 填进去。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferenceCenterScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val strings = LocalStrings.current
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                title = { Text(strings.paintReferenceCenter) },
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
                .padding(padding),
        ) {
            content()
        }
    }
}

/**
 * 一条资料在页面上的状态。
 *
 * 页面自己不碰网络也不碰存储 —— 状态由调用方给，动作也由调用方接。
 */
sealed interface ReferenceItemState {
    /** 还没下载。 */
    data object NotDownloaded : ReferenceItemState

    /** 正在下载；[progress] 为 null 表示不知道总量（进度条走不确定态）。 */
    data class Downloading(val progress: Float?) : ReferenceItemState

    /**
     * 已下载；[secondaryPath] 为 null 表示这份资料没有第二个文件。
     *
     * @param importError 上次导入失败的原因（null = 没失败过）。导入失败不影响「已下载」这件事，
     *   所以它挂在已下载状态上，用户还能再点一次重试。
     */
    data class Downloaded(
        val primaryPath: String,
        val secondaryPath: String?,
        val importError: ReferenceImportFailure? = null,
    ) : ReferenceItemState

    /** 下载失败，可以重试。 */
    data class Failed(val reason: ReferenceDownloadFailure) : ReferenceItemState
}

/**
 * 资料中心的内容区。
 *
 * 顶部是**语种栏目**：英语真题一栏，多语种学习资料每个语种一栏；
 * 下面只显示当前栏目的内容。
 *
 * @param items 英语真题目录。
 * @param docs 多语种资料目录。
 * @param states 每条的状态（key 是条目的 id）。
 * @param onDownload 点「下载 / 重试」时回调。
 * @param onImport 点「导入为笔记」时回调。
 */
@Composable
internal fun ReferenceCenterContent(
    items: List<ReferenceExamItem> = ReferenceCatalog.items,
    docs: List<ReferenceDocItem> = ReferenceCatalog.docItems,
    states: Map<String, ReferenceItemState> = emptyMap(),
    onDownload: (ReferenceEntry) -> Unit,
    onImport: (ReferenceEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val grouped = items.groupBy { it.level }
    // 栏目：英语真题（null）+ 目录里出现过的每个语种。
    val languages = docs.map { it.language }.distinct()
    var selected by remember { mutableStateOf<ReferenceLanguage?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        ReferenceLanguageTabs(
            languages = languages,
            selected = selected,
            onSelect = { selected = it },
        )
        LazyVerticalGrid(
            // 手机竖屏一列；平板 / 横屏自动多列（用不满的宽屏才浪费）。
            columns = GridCells.Adaptive(REFERENCE_GRID_MIN_WIDTH),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (selected == null) {
                item(key = "notice", span = { GridItemSpan(maxLineSpan) }) {
                    ReferenceNoticeCard(
                        onOpenSource = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(ReferenceCatalog.REPO_URL)),
                                )
                            }
                        },
                    )
                }
                for ((level, levelItems) in grouped) {
                    item(key = "level-${level.code}", span = { GridItemSpan(maxLineSpan) }) {
                        ReferenceSectionHeader(text = referenceLevelLabel(strings, level))
                    }
                    for ((session, sessionItems) in levelItems.groupBy { it.session }) {
                        item(key = "session-${level.code}-$session", span = { GridItemSpan(maxLineSpan) }) {
                            ReferenceSectionHeader(text = session, subtitle = true)
                        }
                        items(sessionItems, key = { it.id }) { entry ->
                            ReferenceEntryCard(
                                title = "${referenceLevelLabel(strings, entry.level)} · ${entry.session}",
                                subtitle = referenceSetLabel(strings, entry),
                                note = if (entry.answerFileName == null) strings.referenceNoAnswer else null,
                                sourcePath = entry.sourcePath,
                                state = states[entry.id] ?: ReferenceItemState.NotDownloaded,
                                onDownload = { onDownload(entry) },
                                onImport = { onImport(entry) },
                            )
                        }
                    }
                }
            } else {
                item(key = "notice_docs", span = { GridItemSpan(maxLineSpan) }) {
                    ReferenceNoticeText(text = strings.referenceLanguageNotice)
                }
                items(docs.filter { it.language == selected }, key = { it.id }) { doc ->
                    ReferenceEntryCard(
                        title = doc.title,
                        subtitle = doc.sourceUrl,
                        note = null,
                        sourcePath = doc.sourcePath,
                        state = states[doc.id] ?: ReferenceItemState.NotDownloaded,
                        onDownload = { onDownload(doc) },
                        onImport = { onImport(doc) },
                    )
                }
            }
        }
    }
}

/** 顶部语种栏目：英语真题 + 每个语种一栏。语种用自称（Français / 한국어 …）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReferenceLanguageTabs(
    languages: List<ReferenceLanguage>,
    selected: ReferenceLanguage?,
    onSelect: (ReferenceLanguage?) -> Unit,
) {
    val strings = LocalStrings.current
    PrimaryScrollableTabRow(
        selectedTabIndex = if (selected == null) 0 else languages.indexOf(selected) + 1,
        edgePadding = 8.dp,
    ) {
        Tab(
            selected = selected == null,
            onClick = { onSelect(null) },
            text = { Text(text = strings.english, maxLines = 1) },
        )
        languages.forEach { language ->
            Tab(
                selected = selected == language,
                onClick = { onSelect(language) },
                text = { Text(text = language.nativeName, maxLines = 1) },
            )
        }
    }
}

/** 版权与来源说明。 */
@Composable
private fun ReferenceNoticeCard(onOpenSource: () -> Unit) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = strings.referenceRightsNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = strings.referenceTextLayerNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpenSource) {
                Text(strings.referenceOpenSource)
            }
        }
    }
}

/** 一句说明（没有按钮的那种）。 */
@Composable
private fun ReferenceNoticeText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

/** 分组标题。 */
@Composable
private fun ReferenceSectionHeader(text: String, subtitle: Boolean = false) {
    Text(
        text = text,
        style = if (subtitle) {
            MaterialTheme.typography.titleSmall
        } else {
            MaterialTheme.typography.titleMedium
        },
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

/** 一条资料。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReferenceEntryCard(
    title: String,
    subtitle: String,
    note: String?,
    sourcePath: String,
    state: ReferenceItemState,
    onDownload: () -> Unit,
    onImport: () -> Unit,
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (note != null) {
                // 这份考次没有文字层答案：得让用户知道导入时只有正文。
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = sourcePath,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            ReferenceStatusRow(state)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Button(
                    onClick = onDownload,
                    enabled = state !is ReferenceItemState.Downloading,
                ) {
                    Text(
                        text = if (state is ReferenceItemState.Failed) {
                            strings.referenceRetry
                        } else {
                            strings.referenceDownload
                        },
                    )
                }
                OutlinedButton(
                    onClick = onImport,
                    enabled = state is ReferenceItemState.Downloaded,
                ) {
                    Text(strings.referenceImportAsNote)
                }
            }
        }
    }
}

/** 状态行：未下载 / 下载中（带进度）/ 已下载 / 失败。 */
@Composable
private fun ReferenceStatusRow(state: ReferenceItemState) {
    val strings = LocalStrings.current
    when (state) {
        is ReferenceItemState.NotDownloaded -> Text(
            text = strings.referenceStatusNotDownloaded,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        is ReferenceItemState.Downloading -> {
            val progress = state.progress
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Text(
                text = strings.referenceStatusDownloading,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        is ReferenceItemState.Downloaded -> {
            Text(
                text = strings.referenceStatusDownloaded,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // 导入失败要说出来：闷声不响的话，用户只会觉得「按钮没用」。
            state.importError?.let { error ->
                Text(
                    text = referenceImportFailureMessage(strings, error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        is ReferenceItemState.Failed -> Text(
            text = "${strings.referenceStatusFailed}: " +
                referenceFailureMessage(strings, state.reason),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** 资料中心还没做完时的占位。 */
@Composable
internal fun ReferenceCenterPlaceholder(modifier: Modifier = Modifier) {
    val strings = LocalStrings.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = strings.paintCenterComingSoon,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
