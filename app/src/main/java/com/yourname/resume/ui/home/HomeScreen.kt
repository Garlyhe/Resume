package com.yourname.resume.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.yourname.resume.data.model.ContentKind
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity
import com.yourname.resume.playback.PlayerUiState
import com.yourname.resume.ui.components.DotsMenuButton
import com.yourname.resume.ui.components.ThinProgressBar
import com.yourname.resume.ui.components.clickableNoRipple
import com.yourname.resume.ui.components.formatDuration
import kotlin.math.roundToInt
import com.yourname.resume.ui.theme.Layout
import com.yourname.resume.ui.theme.Palette
import com.yourname.resume.ui.theme.WindowSize
import com.yourname.resume.ui.theme.rememberWindowSize

/*
 * Card Flow（卡片流）
 *
 * 首页的语法只有四条：
 *
 * 1. 每一项都是「一张卡」——圆角 22dp、Surface 底色、1px 微描边，
 *    左边一个 44dp 的圆角缩略图块（按类型换底色），右边标题 + 类型角标 + 时长；
 * 2. 缩略图块是身份标识，不是装饰：音频/视频/PDF/Word 各有自己的底色与图标，
 *    所以列表里**不需要大号幽灵序号**——那串几乎和底色同黑的数字既看不清，
 *    又占掉标题的横向空间；
 * 3. 续播是一张横向大卡，深色渐变底 + 极轻青柠描边 + 外发光，是整个页面
 *    唯一的"发光"物件；
 * 4. 圆角 22~32dp、间距 9~13dp，密度高，一屏能放下更多内容。
 *
 * 序号不单列一列：它落在标题区那一行「MP3 · 48:20」前面的类型角标上，
 * 以及阅读器/播放器里的 CHAPTER 编号。
 */

private val Mono = FontFamily.Monospace

/** 卡片的统一圆角，列表卡 22dp / 续播大卡 26dp / 缩略图 14dp */
private val CardRadius = 22.dp
private val HeroRadius = 26.dp
private val ThumbRadius = 14.dp

@Composable
fun HomeScreen(
    state: HomeUiState,
    player: PlayerUiState,
    onImportFolder: () -> Unit,
    onRescan: () -> Unit,
    onSortChange: (SortMode) -> Unit,
    onPlayItem: (MediaItemEntity, Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDocument: (MediaItemEntity) -> Unit,
    onRemoveFolder: () -> Unit,
) {
    val windowSize = rememberWindowSize()

    // 底部给 mini player 留出的空间：有正在播的内容时它才会出现
    val bottomInset = if (player.currentItem != null) 112.dp else 40.dp

    Box(Modifier.fillMaxSize().background(Palette.Canvas)) {
        when {
            !state.hasFolders -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .padding(top = 18.dp),
            ) {
                HomeHeader(
                    windowSize = windowSize,
                    folderName = null,
                    itemCount = 0,
                    summary = "",
                    showActions = false,
                    onRescan = onRescan,
                    onImportFolder = onImportFolder,
                    onRemoveFolder = onRemoveFolder,
                )
                Spacer(Modifier.height(40.dp))
                EmptyState(onImportFolder = onImportFolder, gutter = Layout.gutter(windowSize))
            }

            windowSize == WindowSize.Expanded -> ExpandedHome(
                state = state,
                player = player,
                onSortChange = onSortChange,
                onPlayItem = onPlayItem,
                onOpenPlayer = onOpenPlayer,
                onOpenDocument = onOpenDocument,
                onRescan = onRescan,
                onImportFolder = onImportFolder,
                onRemoveFolder = onRemoveFolder,
                bottomInset = bottomInset,
            )

            else -> CompactHome(
                state = state,
                player = player,
                windowSize = windowSize,
                onSortChange = onSortChange,
                onPlayItem = onPlayItem,
                onOpenPlayer = onOpenPlayer,
                onOpenDocument = onOpenDocument,
                onRescan = onRescan,
                onImportFolder = onImportFolder,
                onRemoveFolder = onRemoveFolder,
                bottomInset = bottomInset,
            )
        }

        // 扫描失败/授权失效的提示条
        AnimatedVisibility(
            visible = state.scanMessage != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = Layout.gutter(windowSize),
                        vertical = 12.dp,
                    )
                    .padding(bottom = if (player.currentItem != null) 116.dp else 20.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Palette.SurfaceHigh)
                    .border(
                        1.dp,
                        Palette.Danger.copy(alpha = 0.28f),
                        RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            ) {
                Text(
                    text = state.scanMessage.orEmpty(),
                    fontFamily = Mono,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    color = Palette.Danger,
                )
            }
        }
    }
}

/* ───────────────────── 手机：单栏卡片流 ───────────────────── */

@Composable
private fun CompactHome(
    state: HomeUiState,
    player: PlayerUiState,
    windowSize: WindowSize,
    onSortChange: (SortMode) -> Unit,
    onPlayItem: (MediaItemEntity, Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDocument: (MediaItemEntity) -> Unit,
    onRescan: () -> Unit,
    onImportFolder: () -> Unit,
    onRemoveFolder: () -> Unit,
    bottomInset: Dp,
) {
    val listState = rememberLazyListState()
    val gutter = Layout.gutter(windowSize)
    var confirmRemove by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            // enableEdgeToEdge 之后画布一直铺到状态栏底下，必须自己让位，
            // 否则「接着听」会被状态栏压住。
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = bottomInset),
        ) {
            item {
                // 状态栏已让位，这里只补 8dp；卡片流要的是紧凑
                Spacer(Modifier.height(8.dp))
                HomeHeader(
                    windowSize = windowSize,
                    folderName = state.folder?.displayName,
                    itemCount = state.items.size,
                    summary = summaryLine(state),
                    showActions = true,
                    onRescan = onRescan,
                    onImportFolder = onImportFolder,
                    onRemoveFolder = { confirmRemove = true },
                )
            }

            // 续播 / 续读二选一：正在播音视频就优先给音视频，否则给最近读过的文档
            val resume = resumeTarget(state, player)
            if (resume != null) {
                item {
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = gutter)
                    ) {
                        when (resume) {
                            is ResumeTarget.Media -> ContinueCard(
                                player = player,
                                onClick = onOpenPlayer,
                            )

                            is ResumeTarget.Document -> ContinueReadingCard(
                                item = resume.item,
                                progress = state.progress[resume.item.uri],
                                onClick = { onOpenDocument(resume.item) },
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(16.dp))
                Box {
                    SectionRow(
                        title = "全部内容",
                        meta = "按文件名排序",
                        modifier = Modifier.padding(horizontal = gutter),
                        sortMode = state.sortMode,
                        onSortClick = { showSortMenu = true },
                    )
                    SortMenu(
                        expanded = showSortMenu,
                        selected = state.sortMode,
                        onDismiss = { showSortMenu = false },
                        onSelect = {
                            onSortChange(it)
                            showSortMenu = false
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            itemsIndexed(
                items = state.items,
                key = { _, item -> item.id },
            ) { index, item ->
                TrackCard(
                    index = index,
                    item = item,
                    progress = state.progress[item.uri],
                    isCurrent = player.currentItem?.uri == item.uri,
                    isPlaying = player.currentItem?.uri == item.uri && player.isPlaying,
                    progressFraction = if (player.currentItem?.uri == item.uri) {
                        player.progressFraction
                    } else {
                        null
                    },
                    onClick = {
                        if (item.contentKind.readOnly) {
                            onOpenDocument(item)
                        } else {
                            val queueIndex = state.queueIndexByUri[item.uri] ?: 0
                            onPlayItem(item, queueIndex)
                        }
                    },
                    modifier = Modifier.padding(horizontal = gutter),
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }

        // 悬浮"播放全部"：只对音视频有意义，纯文档目录不出现
        if (state.playableItems.isNotEmpty()) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = gutter,
                        bottom = if (player.currentItem != null) 124.dp else 28.dp,
                    )
            ) {
                PlayAllButton(
                    onClick = {
                        state.playableItems.firstOrNull()?.let { onPlayItem(it, 0) }
                    },
                )
            }
        }
    }

    RemoveFolderDialog(
        visible = confirmRemove,
        folderName = state.folder?.displayName.orEmpty(),
        onConfirm = {
            confirmRemove = false
            onRemoveFolder()
        },
        onDismiss = { confirmRemove = false },
    )
}

/* ───────────────────── 平板：左栏摘要 + 右栏卡片流 ───────────────────── */

@Composable
private fun ExpandedHome(
    state: HomeUiState,
    player: PlayerUiState,
    onSortChange: (SortMode) -> Unit,
    onPlayItem: (MediaItemEntity, Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenDocument: (MediaItemEntity) -> Unit,
    onRescan: () -> Unit,
    onImportFolder: () -> Unit,
    onRemoveFolder: () -> Unit,
    bottomInset: Dp,
) {
    var confirmRemove by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val gutter = Layout.gutter(WindowSize.Expanded)

    Row(Modifier.fillMaxSize()) {
        // 左栏：标题 + 续播卡 + 排序，不随目录滚动
        Column(
            Modifier
                .width(Layout.RailWidth)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(start = gutter, end = 28.dp, top = 12.dp)
                .padding(bottom = 40.dp),
        ) {
            HomeHeader(
                windowSize = WindowSize.Expanded,
                folderName = state.folder?.displayName,
                itemCount = state.items.size,
                summary = summaryLine(state),
                showActions = true,
                onRescan = onRescan,
                onImportFolder = onImportFolder,
                onRemoveFolder = { confirmRemove = true },
                gutter = 0.dp,
            )

            Spacer(Modifier.height(18.dp))

            val resume = resumeTarget(state, player)
            if (resume != null) {
                when (resume) {
                    is ResumeTarget.Media -> ContinueCard(
                        player = player,
                        onClick = onOpenPlayer,
                    )

                    is ResumeTarget.Document -> ContinueReadingCard(
                        item = resume.item,
                        progress = state.progress[resume.item.uri],
                        onClick = { onOpenDocument(resume.item) },
                    )
                }
                Spacer(Modifier.height(24.dp))
            }

            Text(
                "排序",
                fontFamily = Mono,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.22.em,
                color = Palette.TextTertiary,
            )
            Spacer(Modifier.height(10.dp))
            SortChips(selected = state.sortMode, onSelect = onSortChange)
        }

        // 右栏：卡片流
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .statusBarsPadding()
                .padding(end = gutter, top = 12.dp),
        ) {
            Box {
                SectionRow(
                    title = "全部内容",
                    meta = "按文件名排序",
                    modifier = Modifier.padding(horizontal = 0.dp),
                    sortMode = state.sortMode,
                    onSortClick = { showSortMenu = true },
                )
                SortMenu(
                    expanded = showSortMenu,
                    selected = state.sortMode,
                    onDismiss = { showSortMenu = false },
                    onSelect = {
                        onSortChange(it)
                        showSortMenu = false
                    },
                )
            }
            Spacer(Modifier.height(10.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomInset),
            ) {
                itemsIndexed(
                    items = state.items,
                    key = { _, item -> item.id },
                ) { index, item ->
                    TrackCard(
                        index = index,
                        item = item,
                        progress = state.progress[item.uri],
                        isCurrent = player.currentItem?.uri == item.uri,
                        isPlaying = player.currentItem?.uri == item.uri && player.isPlaying,
                        progressFraction = if (player.currentItem?.uri == item.uri) {
                            player.progressFraction
                        } else {
                            null
                        },
                        onClick = {
                            if (item.contentKind.readOnly) {
                                onOpenDocument(item)
                            } else {
                                onPlayItem(item, state.queueIndexByUri[item.uri] ?: 0)
                            }
                        },
                    )
                }
            }
        }
    }

    RemoveFolderDialog(
        visible = confirmRemove,
        folderName = state.folder?.displayName.orEmpty(),
        onConfirm = {
            confirmRemove = false
            onRemoveFolder()
        },
        onDismiss = { confirmRemove = false },
    )
}

/* ───────────────────── 续播目标选择 ───────────────────── */

private sealed interface ResumeTarget {
    data object Media : ResumeTarget
    data class Document(val item: MediaItemEntity) : ResumeTarget
}

private fun resumeTarget(state: HomeUiState, player: PlayerUiState): ResumeTarget? {
    if (player.currentItem != null && !player.currentItem.contentKind.readOnly) {
        return ResumeTarget.Media
    }
    val recentDoc = state.items
        .filter { it.contentKind.readOnly }
        .mapNotNull { item -> state.progress[item.uri]?.let { item to it } }
        .maxByOrNull { it.second.updatedAt }
    if (recentDoc != null) return ResumeTarget.Document(recentDoc.first)
    if (player.currentItem != null) return ResumeTarget.Media
    return null
}

/** 概览行：「12 音频 · 3 PDF」 */
private fun summaryLine(state: HomeUiState): String {
    if (!state.hasFolders) return "还没有导入文件夹"
    if (state.items.isEmpty()) return "这个文件夹里没有可识别的文件"
    return ContentKind.entries
        .mapNotNull { kind ->
            val n = state.kindCounts[kind] ?: 0
            if (n > 0) "$n ${ContentKind.labelOf(kind)}" else null
        }
        .joinToString(" · ")
}

/* ───────────────────── 顶部标题 ───────────────────── */

@Composable
private fun HomeHeader(
    windowSize: WindowSize,
    folderName: String?,
    itemCount: Int,
    summary: String,
    showActions: Boolean,
    onRescan: () -> Unit,
    onImportFolder: () -> Unit,
    onRemoveFolder: () -> Unit,
    gutter: Dp = Layout.gutter(windowSize),
) {
    var menuOpen by remember { mutableStateOf(false) }

    // 首屏标题是 22sp 的「接着听」，不走 52–72sp 巨字的路子。
    // 缩进比正文多 4dp，和下面的卡片在视觉上对齐成一条左边界。
    val titleSize = when (windowSize) {
        WindowSize.Compact -> 22.sp
        WindowSize.Medium -> 24.sp
        WindowSize.Expanded -> 24.sp
    }

    Row(
        Modifier
            .fillMaxWidth()
            .widthIn(max = Layout.MaxContentWidth)
            .padding(horizontal = gutter),
        // 顶部对齐：设置按钮要和「接着听」同一高度，而不是和
        // 「标题 + 概览行」这一整块的垂直中线对齐（那样会明显偏低）。
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = buildAnnotatedString {
                    append("接着")
                    withStyle(SpanStyle(color = Palette.Ember)) { append("听") }
                },
                fontSize = titleSize,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.03f).em,
                color = Palette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = if (itemCount > 0) summary else (folderName ?: "还没有导入文件夹"),
                fontFamily = Mono,
                fontSize = 9.sp,
                letterSpacing = 0.1.em,
                color = Palette.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (showActions) {
            Spacer(Modifier.width(12.dp))
            // 右上角只留三点。图标与播放页、阅读器共用同一个组件；
            // 「换文件夹」不占顶栏位置 —— 这个动作在下面的下拉菜单里，
            // 顶栏那一格留给三点即可。
            Box {
                DotsMenuButton(
                    label = "设置",
                    onClick = { menuOpen = true },
                )
                SettingsMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    onRescan = onRescan,
                    onImportFolder = onImportFolder,
                    onRemoveFolder = onRemoveFolder,
                )
            }
        }
    }
}

@Composable
private fun SettingsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onRescan: () -> Unit,
    onImportFolder: () -> Unit,
    onRemoveFolder: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = Palette.SurfaceHigh,
        shape = RoundedCornerShape(16.dp),
    ) {
        SettingsMenuItem("重新扫描", Icons.Rounded.Refresh, Palette.TextPrimary) {
            onDismiss()
            onRescan()
        }
        SettingsMenuItem("换文件夹", Icons.Rounded.Add, Palette.TextPrimary) {
            onDismiss()
            onImportFolder()
        }
        SettingsMenuItem("移除文件夹", Icons.Rounded.Delete, Palette.Danger) {
            onDismiss()
            onRemoveFolder()
        }
    }
}

@Composable
private fun SettingsMenuItem(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
            )
        },
        onClick = onClick,
        leadingIcon = {
            Icon(
                icon,
                contentDescription = null,
                tint = tint.copy(alpha = 0.8f),
                modifier = Modifier.size(16.dp),
            )
        },
    )
}

/* ───────────────────── 分区标题 ───────────────────── */

@Composable
private fun SectionRow(
    title: String,
    meta: String,
    modifier: Modifier = Modifier,
    /*
     * 右上角是排序入口，不是一行死的「按文件名排序」文字。
     * 排序若只能去管理弹窗里换，而平板宽屏下那个入口在左边栏，
     * 视线和手指都不在那儿，所以入口放在这一行：
     * 传入 onSortClick 时整行可点，右侧带一个当前模式标签 + 小箭头。
     */
    sortMode: SortMode? = null,
    onSortClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.01f).em,
            color = Palette.TextPrimary,
        )
        Spacer(Modifier.weight(1f))
        if (sortMode != null && onSortClick != null) {
            val interaction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickableNoRipple(interactionSource = interaction, onClick = onSortClick)
                    .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = sortMode.label,
                    fontFamily = Mono,
                    fontSize = 9.sp,
                    letterSpacing = 0.08.em,
                    color = Palette.TextSecondary,
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
                // 朝下的小三角，暗示可展开
                Canvas(Modifier.size(7.dp)) {
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        moveTo(0f, h * 0.28f)
                        lineTo(w, h * 0.28f)
                        lineTo(w / 2f, h * 0.86f)
                        close()
                    }
                    drawPath(path, color = Palette.TextTertiary)
                }
            }
        } else {
            Text(
                text = meta,
                fontFamily = Mono,
                fontSize = 9.sp,
                letterSpacing = 0.08.em,
                color = Palette.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* ───────────────────── 管理（弹窗内使用） ───────────────────── */

@Composable
private fun RemoveFolderDialog(
    visible: Boolean,
    folderName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.SurfaceHigh,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                "移除文件夹？",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Palette.TextPrimary,
            )
        },
        text = {
            Text(
                "「$folderName」会从书单里移除，手机里的原始文件不会被删除。",
                fontSize = 13.sp,
                lineHeight = 21.sp,
                color = Palette.TextSecondary,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("移除", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Palette.Danger)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", fontSize = 13.sp, color = Palette.TextSecondary)
            }
        },
    )
}

/* ───────────────────── 续播大卡（首页唯一的发光物件） ───────────────────── */

@Composable
private fun ContinueCard(
    player: PlayerUiState,
    onClick: () -> Unit,
) {
    val item = player.currentItem ?: return
    val animatedFraction by animateFloatAsState(
        targetValue = player.progressFraction,
        animationSpec = tween(300),
        label = "continueProgress",
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(if (pressed) 90 else 220),
        label = "heroScale",
    )

    // 148deg 深色渐变 + 极轻 Ember 描边 + 外发光，这是首页的视觉重心
    val heroShape = RoundedCornerShape(HeroRadius)
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayerScale(scale)
            .shadow(
                elevation = 18.dp,
                shape = heroShape,
                ambientColor = Palette.Ember.copy(alpha = 0.22f),
                spotColor = Palette.Ember.copy(alpha = 0.28f),
            )
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1E1E28),
                        Color(0xFF131318),
                        Color(0xFF101015),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(700f, 700f),
                )
            )
            .border(1.dp, Palette.Ember.copy(alpha = 0.20f), heroShape)
            .clickableNoRipple(interactionSource = interaction, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeroThumb(kind = item.contentKind, isPlaying = player.isPlaying)

        Spacer(Modifier.width(13.dp))

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (player.isPlaying) "正在播放" else "继续播放",
                    fontFamily = Mono,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.18.em,
                    color = Palette.Ember,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "· ${ContentKind.labelOf(item.contentKind)}",
                    fontFamily = Mono,
                    fontSize = 8.sp,
                    letterSpacing = 0.1.em,
                    color = Palette.TextTertiary,
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = item.displayName,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.01f).em,
                lineHeight = 18.sp,
                color = Palette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(10.dp))

            ThinProgressBar(
                fraction = animatedFraction,
                modifier = Modifier.fillMaxWidth(),
                trackColor = Color.White.copy(alpha = 0.10f),
                progressColor = Palette.Ember,
                height = 3.dp,
            )

            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDuration(player.positionMs),
                    fontFamily = Mono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.04.em,
                    color = Color.White.copy(alpha = 0.72f),
                )
                Text(
                    text = " / " + formatDuration(player.durationMs),
                    fontFamily = Mono,
                    fontSize = 9.sp,
                    letterSpacing = 0.04.em,
                    color = Palette.TextTertiary,
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Palette.Ember),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (player.isPlaying) Icons.Rounded.Pause
                        else Icons.Rounded.PlayArrow,
                        contentDescription = if (player.isPlaying) "正在播放" else "继续播放",
                        tint = Palette.Canvas,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

/** 续播大卡左侧 76dp 缩略图：径向青柠光斑 + 深色渐变 + 均衡器/播放图标。 */
@Composable
private fun HeroThumb(kind: ContentKind, isPlaying: Boolean) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier
            .size(76.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF2A2A36), Color(0xFF15151C)),
                    start = Offset(0f, 0f),
                    end = Offset(300f, 300f),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 右上角青柠径向光斑（缩略图的标志）
        Canvas(Modifier.matchParentSize()) {
            val r = size.minDimension * 0.72f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Palette.Ember,
                        Palette.Ember.copy(alpha = 0f),
                    ),
                    center = Offset(size.width * 0.70f, size.height * 0.26f),
                    radius = r,
                ),
                radius = r,
                center = Offset(size.width * 0.70f, size.height * 0.26f),
            )
        }

        if (kind == ContentKind.AUDIO || kind == ContentKind.VIDEO) {
            // 均衡器五根柱：高度比 8:15:20:11:17，深色压在青柠光斑上
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                listOf(8, 15, 20, 11, 17).forEach { h ->
                    Box(
                        Modifier
                            .width(2.5.dp)
                            .height(h.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Palette.Canvas),
                    )
                }
            }
        } else {
            Icon(
                imageVector = kindIcon(kind),
                contentDescription = null,
                tint = Palette.Canvas,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** 文档续读卡：同一张横向大卡，图标是书。 */
@Composable
private fun ContinueReadingCard(
    item: MediaItemEntity,
    progress: ProgressEntity?,
    onClick: () -> Unit,
) {
    val total = progress?.durationMs?.toInt() ?: 0
    /*
     * 页码用内容锚点反算。
     *
     * 不能用 positionMs 直接定页 —— 那是「上次排版下的页号」。旋屏或改字号后
     * 页数会变，同一个页号指向的正文就不是原处了，卡片上的「第 5 页」会
     * 和真正打开后的位置对不上，所以要按内容锚点反算。anchorRatio 与页数无关，
     * 乘回新的总页数才是当前排版下该显示的页码。
     *
     * 口径必须与 DocumentScreen.pageAtRatio() 一致：
     * round(ratio * (total - 1)) + 1（那边是 0 基，这边显示 1 基）。
     */
    val page = if (total > 0) {
        val zeroBased = (progress?.anchorRatio ?: 0f).coerceIn(0f, 1f) * (total - 1)
        (zeroBased.roundToInt() + 1).coerceIn(1, total)
    } else {
        0
    }
    val fraction = if (total > 0) page.toFloat() / total else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(420),
        label = "readingProgress",
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(if (pressed) 90 else 220),
        label = "readingScale",
    )

    val heroShape = RoundedCornerShape(HeroRadius)
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayerScale(scale)
            .shadow(
                elevation = 18.dp,
                shape = heroShape,
                ambientColor = Palette.Ember.copy(alpha = 0.22f),
                spotColor = Palette.Ember.copy(alpha = 0.28f),
            )
            .clip(heroShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1E1E28),
                        Color(0xFF131318),
                        Color(0xFF101015),
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(700f, 700f),
                )
            )
            .border(1.dp, Palette.Ember.copy(alpha = 0.20f), heroShape)
            .clickableNoRipple(interactionSource = interaction, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeroThumb(kind = item.contentKind, isPlaying = false)

        Spacer(Modifier.width(13.dp))

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (page > 0) "继续阅读" else "开始阅读",
                    fontFamily = Mono,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.18.em,
                    color = Palette.Ember,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "· ${ContentKind.labelOf(item.contentKind)}",
                    fontFamily = Mono,
                    fontSize = 8.sp,
                    letterSpacing = 0.1.em,
                    color = Palette.TextTertiary,
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = item.displayName,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.01f).em,
                lineHeight = 18.sp,
                color = Palette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(10.dp))

            ThinProgressBar(
                fraction = animatedFraction,
                modifier = Modifier.fillMaxWidth(),
                trackColor = Color.White.copy(alpha = 0.10f),
                progressColor = Palette.Ember,
                height = 3.dp,
            )

            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (total > 0) "第 $page 页" else "还没开始读",
                    fontFamily = Mono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.04.em,
                    color = Color.White.copy(alpha = 0.72f),
                )
                if (total > 0) {
                    Text(
                        text = " / 共 $total 页",
                        fontFamily = Mono,
                        fontSize = 9.sp,
                        letterSpacing = 0.04.em,
                        color = Palette.TextTertiary,
                    )
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Palette.Ember),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = "继续阅读",
                        tint = Palette.Canvas,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

/* ───────────────────── 排序 chip ───────────────────── */

@Composable
private fun SortChips(
    selected: SortMode,
    onSelect: (SortMode) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        SortMode.entries.forEach { mode ->
            val on = mode == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) Palette.Ember else Color.Transparent)
                    .border(
                        1.dp,
                        if (on) Palette.Ember else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(20.dp),
                    )
                    .clickableNoRipple(onClick = { onSelect(mode) })
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                Text(
                    text = mode.label,
                    fontSize = 11.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 0.04.em,
                    color = if (on) Palette.Canvas else Palette.TextTertiary,
                )
            }
        }
    }
}

/* ───────────────────── 排序下拉 ───────────────────── */

/**
 * 分区标题右侧的排序下拉。
 *
 * 为什么要独立成一个 Composable 而不是内联在 SectionRow 里：
 * DropdownMenu 需要一个锚点父容器才能正确定位，SectionRow 本身是 Row，
 * 直接塞进去会跟着 Row 的约束跑偏。调用点用 Box 包住「标题行 + 菜单」，
 * 菜单就贴在标题行下方弹出。
 */
@Composable
private fun SortMenu(
    expanded: Boolean,
    selected: SortMode,
    onDismiss: () -> Unit,
    onSelect: (SortMode) -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = Palette.SurfaceHigh,
        shape = RoundedCornerShape(14.dp),
    ) {
        Text(
            text = "排序方式",
            fontFamily = Mono,
            fontSize = 9.sp,
            letterSpacing = 0.22.em,
            color = Palette.TextTertiary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        SortMode.entries.forEach { mode ->
            val on = mode == selected
            DropdownMenuItem(
                text = {
                    Text(
                        text = mode.label,
                        fontSize = 13.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        color = if (on) Palette.Ember else Palette.TextPrimary,
                    )
                },
                trailingIcon = {
                    if (on) {
                        Text(
                            text = "✓",
                            fontSize = 12.sp,
                            color = Palette.Ember,
                        )
                    }
                },
                onClick = { onSelect(mode) },
            )
        }
    }
}

/* ───────────────────── 列表卡片（首页的核心单元） ───────────────────── */

@Composable
private fun TrackCard(
    index: Int,
    item: MediaItemEntity,
    progress: ProgressEntity?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    progressFraction: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = item.contentKind

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cardBg by animateColorAsState(
        targetValue = when {
            isCurrent -> Color(0xFF16171D)
            pressed -> Palette.SurfaceHigh
            else -> Palette.Surface
        },
        animationSpec = tween(160),
        label = "cardBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isCurrent) {
            Palette.Ember.copy(alpha = 0.34f)
        } else {
            Color.White.copy(alpha = 0.055f)
        },
        animationSpec = tween(160),
        label = "cardBorder",
    )

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.988f else 1f,
        animationSpec = tween(if (pressed) 90 else 200),
        label = "cardScale",
    )

    val shape = RoundedCornerShape(CardRadius)
    Row(
        modifier
            .fillMaxWidth()
            .padding(bottom = 9.dp)
            .graphicsLayerScale(scale)
            .clip(shape)
            .background(cardBg)
            .border(1.dp, borderColor, shape)
            .clickableNoRipple(interactionSource = interaction, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThumbBlock(kind = kind)

        Spacer(Modifier.width(11.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = item.displayName,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.005f).em,
                color = if (isCurrent) Palette.Ember else Palette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                KindTag(kind)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = metaLine(item, progress),
                    fontSize = 10.sp,
                    letterSpacing = 0.02.em,
                    color = Palette.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(10.dp))

        /*
         * 右侧：每一行都是「圆环 + 百分比」。
         *
         * 只有正在播放的那一行有环、其余行写「已听 6:12 / 12 / 42 页 / 未开始」
         * 这种文字不行：同一个列表里两种表达方式，一眼扫下去看不出谁听到哪儿了。
         * 所以统一成环：环的语义和播放页大 UI 完全一致 —— 一圈 = 全部时长。
         *
         * 数据来源分三种：
         * - 正在播放这一项 → 实时 player.progressFraction（跟大 UI 是同一个数）
         * - 其他有进度的项   → progress.positionMs / progress.durationMs
         * - 已完成           → 恒为 1f，就是满环 100%
         *
         * 完全没有进度（没 progress 行、也不是正在播）的行**不画环**（详见下方
         * hasProgress 处的说明）—— 空环 + "0%" 会占着和已读行一样大的右侧视觉位置，
         * 却一个信息位都不提供。
         */
        val fraction = when {
            isCurrent && progressFraction != null -> progressFraction
            progress?.completed == true -> 1f
            /*
             * 文档用内容锚点，音频用时间比。
             *
             * 文档的 positionMs 是「0 基页号」、durationMs 是「总页数」，直接
             * 相除等于第 1 页算 0%、第 12 页算 100% —— 一头一尾都错一档。
             * anchorRatio 是 0..1 的真实已读比例，口径正确，也不随排版变化。
             */
            progress != null && progress.durationMs > 0L ->
                if (item.contentKind.readOnly) {
                    progress.anchorRatio.coerceIn(0f, 1f)
                } else {
                    (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
                }
            else -> 0f
        }
        val percent = (fraction * 100f).roundToInt().coerceIn(0, 100)
        /*
         * 完全没有进度 = 既没有 progress 记录、也不是正在播的那一项。
         * 这种行也不画灰空环 + "0%"，那种画法用掉和已读行一样大的右侧
         * 视觉面积却零信息 —— 而列表里大部分文件恰恰是这种"还没开始"的行。
         *
         * 处理办法：不画环也不画 0%，但**保留 26dp 的右侧槽位**，槽里放一个
         * 极淡的类型图标（20% 透明度，比副标题还轻一档）。为什么不干脆留白：
         * 这一块宽度决定了左边标题列（weight 1f）能伸到哪，直接留白会让
         * 「有进度」和「没进度」两行的标题在**不同的 x 位置**截断，一屏扫下去
         * 参差不齐；用一个和环等宽的图标占位，行与行的文字长度就仍然对齐。
         *
         * 判据里除了 progress 为空，也要排除「有记录但比例仍然为 0」的行：
         * 打开过一次原文却一页没翻、或者一个时长还没读到的音频，都会落成
         * 空环 + 0%，那和"没进度"在视觉上是同一件事，没必要区别对待。
         */
        val hasProgress = isCurrent || (progress != null && fraction > 0f)
        Column(horizontalAlignment = Alignment.End) {
            if (hasProgress) {
                ProgressRing(
                    fraction = fraction,
                    active = true,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$percent%",
                    fontFamily = Mono,
                    fontSize = 9.sp,
                    fontWeight = if (percent > 0) FontWeight.Bold else FontWeight.Normal,
                    letterSpacing = 0.02.em,
                    color = when {
                        isCurrent -> Palette.Ember
                        progress?.completed == true -> Palette.Success
                        percent > 0 -> Palette.TextSecondary
                        else -> Palette.TextTertiary
                    },
                    maxLines = 1,
                )
            } else {
                Box(
                    Modifier.size(26.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = kindIcon(kind),
                        contentDescription = null,
                        tint = kindTint(kind).copy(alpha = 0.20f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/** 44dp 圆角缩略图块：按类型换底色，里面放该类型自己的图标。 */
@Composable
private fun ThumbBlock(kind: ContentKind) {
    val (from, to) = when (kind) {
        ContentKind.AUDIO -> Color(0xFF2B2B38) to Color(0xFF16161E)
        ContentKind.VIDEO -> Color(0xFF1E2B31) to Color(0xFF121820)
        ContentKind.PDF -> Color(0xFF2A2035) to Color(0xFF171320)
        ContentKind.WORD -> Color(0xFF2E2A20) to Color(0xFF1A1712)
    }
    val tint = kindTint(kind)

    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(ThumbRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(from, to),
                    start = Offset(0f, 0f),
                    end = Offset(160f, 160f),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = kindIcon(kind),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

/** 类型角标：小圆角色块 + mono 小字，颜色按类型分配。 */
@Composable
private fun KindTag(kind: ContentKind) {
    val tint = kindTint(kind)
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(tint.copy(alpha = 0.10f))
            .padding(horizontal = 5.dp, vertical = 3.dp),
    ) {
        Text(
            text = ContentKind.labelOf(kind),
            fontFamily = Mono,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.1.em,
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * 26dp 环形进度（列表每行右侧）。
 *
 * [active] == false 时是"未开始"的空环：只画底圈，不画亮弧，颜色也降一档灰 ——
 * 这样满列表扫下去，读过的行有亮环、没读过的行安静地待在背景里。
 * 满环（fraction >= 1f）时环色变 Success 绿，和播放页大 UI 的"已完成"语义对齐。
 */
@Composable
private fun ProgressRing(fraction: Float, active: Boolean) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(320),
        label = "ringFraction",
    )
    val done = animated >= 0.999f && active
    val arcColor = when {
        !active -> Palette.TextTertiary.copy(alpha = 0.5f)
        done -> Palette.Success
        else -> Palette.Ember
    }
    Canvas(Modifier.size(26.dp)) {
        val stroke = 2.6.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = Color.White.copy(alpha = if (active) 0.10f else 0.06f),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke),
        )
        if (animated > 0f) {
            drawArc(
                color = arcColor,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/* ───────────────────── 文本派生 ───────────────────── */

private fun kindIcon(kind: ContentKind): ImageVector = when (kind) {
    ContentKind.AUDIO -> Icons.Rounded.MusicNote
    ContentKind.VIDEO -> Icons.Rounded.Videocam
    ContentKind.PDF -> Icons.Rounded.PictureAsPdf
    ContentKind.WORD -> Icons.Rounded.Description
}

private fun kindTint(kind: ContentKind): Color = when (kind) {
    ContentKind.AUDIO -> Palette.Success
    ContentKind.VIDEO -> Palette.Aqua
    ContentKind.PDF -> Palette.Violet
    ContentKind.WORD -> Palette.Warning
}

/**
 * 人类可读的文件体积。1 KB 以下不给小数（"860 B"），10 MB 以下给一位（"3.4 MB"）。
 *
 * 为什么需要它：扫描阶段的 durationMs 恒为 0（要等播放器 READY 才知道时长），
 * 所以「还没播过的卡片」永远拿不到时长，副标题只剩 "WAV" 三个字母 —— 一屏
 * 十几张卡全都长一样，用户没法区分 5 秒短音频和 2 小时播客。体积是扫描时
 * 就已经采集到的、唯一能立刻区分这些行的信息，所以拿它兜底。
 *
 * 不用 android.text.format.Formatter.formatFileSize：它跟随系统 Locale，
 * 同一份文件在中文 ROM 上会变成「1.2兆字节」，把这一行的宽度撑得忽长忽短，
 * 和等宽字体的排版打架。这里固定 Locale.US 输出 "1.2 MB"，宽度可预测。
 */
private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    return when {
        bytes < 1024 -> "$bytes B"
        kb < 1024 -> if (kb < 10) String.format(java.util.Locale.US, "%.1f KB", kb) else "${kb.toLong()} KB"
        else -> {
            val mb = kb / 1024.0
            if (mb < 10) String.format(java.util.Locale.US, "%.1f MB", mb) else "${mb.toLong()} MB"
        }
    }
}

/** 卡片副标题：「MP3 · 48:20」 / 「PDF · 共 42 页」 / 未播过的音视频「WAV · 1.2 MB」 */
private fun metaLine(item: MediaItemEntity, progress: ProgressEntity?): String {
    val ext = item.displayName.substringAfterLast('.', "").uppercase().ifBlank { "FILE" }
    if (item.contentKind.readOnly) {
        val total = progress?.durationMs?.toInt() ?: 0
        return if (total > 0) "$ext · 共 $total 页" else ext
    }
    val ms = if (item.durationMs > 0) item.durationMs else progress?.durationMs ?: 0L
    if (ms > 0) return "$ext · ${formatDuration(ms)}"
    // 没时长也没有存活进度 → 退化为体积。文档分支不走这里，它的页数信息更有意义。
    val size = formatSize(item.sizeBytes)
    return if (size.isNotEmpty()) "$ext · $size" else ext
}

/* ───────────────────── 空状态 ───────────────────── */

@Composable
private fun EmptyState(
    onImportFolder: () -> Unit,
    gutter: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .padding(horizontal = gutter)
            .widthIn(max = Layout.MaxContentWidth),
    ) {
        // 一张示意卡，告诉用户"导入之后这里会长成什么样"
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CardRadius))
                .background(Palette.Surface)
                .border(1.dp, Color.White.copy(alpha = 0.055f), RoundedCornerShape(CardRadius))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(ThumbRadius))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF2B2B38), Color(0xFF16161E)),
                            start = Offset(0f, 0f),
                            end = Offset(160f, 160f),
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Palette.TextTertiary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "把一整个文件夹交给它",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.02f).em,
                    color = Palette.TextPrimary,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "音频 · 视频 · Word · PDF 混在一起排",
                    fontSize = 10.sp,
                    color = Palette.TextTertiary,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "选中一个本地文件夹，它会按文件名里的自然序号排好队。" +
                "每次退出、断网、被杀进程，回来都从上次那一刻继续。",
            fontSize = 13.sp,
            lineHeight = 22.sp,
            color = Palette.TextSecondary,
        )

        Spacer(Modifier.height(24.dp))

        SolidButton("选择文件夹", onClick = onImportFolder)

        Spacer(Modifier.height(24.dp))

        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.035f))
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            EmptyHint("只读", "Word / PDF 不改原文件", Modifier.weight(1f))
            EmptyHint("续播", "退出后原位继续", Modifier.weight(1f))
            EmptyHint("排序", "01、02、03 自然序", Modifier.weight(1f))
        }
    }
}

@Composable
private fun EmptyHint(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = title,
            fontFamily = Mono,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.12.em,
            color = Palette.TextTertiary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = body,
            fontSize = 9.sp,
            lineHeight = 13.sp,
            color = Palette.TextSecondary,
        )
    }
}

@Composable
private fun SolidButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 800f),
        label = "solidScale",
    )

    Box(
        modifier
            .graphicsLayerScale(scale)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) EmberPressed else Palette.Ember)
            .clickableNoRipple(interactionSource = interaction, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            fontFamily = Mono,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.1.em,
            color = Palette.Canvas,
        )
    }
}

/** 按下时的 Ember：直接给压暗的常量，避免在 Composable 里做颜色运算。 */
private val EmberPressed = Color(0xFFB2E636)

/* ───────────────────── 悬浮播放全部 ───────────────────── */

@Composable
private fun PlayAllButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 780f),
        label = "playAllScale",
    )

    Box(
        Modifier
            .size(54.dp)
            .graphicsLayerScale(scale)
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = Palette.Ember.copy(alpha = 0.5f),
                spotColor = Palette.Ember.copy(alpha = 0.6f),
            )
            .clip(CircleShape)
            .background(Palette.Ember)
            .clickableNoRipple(interactionSource = interaction, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = "播放全部",
            tint = Palette.Canvas,
            modifier = Modifier.size(26.dp),
        )
    }
}

private fun Modifier.graphicsLayerScale(scale: Float): Modifier =
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
