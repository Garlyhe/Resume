package com.yourname.resume.ui.reader

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.yourname.resume.data.model.ContentKind
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity
import com.yourname.resume.data.reader.DocumentText
import com.yourname.resume.data.reader.SpeechSplitter
import com.yourname.resume.ui.components.ChevronBack
import com.yourname.resume.ui.components.DotsMenuButton
import com.yourname.resume.ui.components.ChevronFacing
import com.yourname.resume.ui.components.clickableNoRipple
import com.yourname.resume.ui.theme.Palette
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged

/*
 * 阅读器 · Editorial（杂志感）
 *
 * 它不是"深色底上排好字"，而是一页**杂志内页**：
 *
 * - 右上角一枚 104px 巨字页码水印，透明度只有 .045 —— 它几乎只是一层纹理，
 *   但正是它让每一页都像印刷品的版心角标；
 * - 青柠暗色的 `CHAPTER 03` kicker（mono、.26em 字距）；
 * - 巨字衬线标题，强调词带 2px 青柠下划线；
 * - 1px 细线把标题和正文切开；
 * - 首字下沉：31px 无衬线加粗、青柠色 —— float:left 的观感；
 * - 短段落升级成 pull quote：上下细线夹住的斜体引言；
 * - 说明条：左侧 1px 青柠竖线；
 * - 底部目录块：当前章节的序号 / 标题 / 页码整行变青柠；
 * - 最底部 28dp 渐隐 + 1.5px 进度条 + 「上一页 · 12 / 42 页 · 下一页」。
 *
 * ── 关于「记住看到哪一页」 ──────────────────────────────────────────
 * 页码的真实难点不在进度链路，而在**分页本身**：正文是一个 LazyColumn，
 * 一屏只显示 1–2 个段落，如果拿 `firstVisibleItemIndex` 当页码 ——
 * 那个值一屏只走 0→1，于是每次落盘都写 0，下次自然从第 1 页开始。
 *
 * 所以正文虽然连续滚动，页码仍用 TextMeasurer 做**真的分页**：先按当前版面
 * 宽度测量每一块的高度，再按可用高度贪心装箱，把整篇文字切成固定高度的页。
 * 页码 = 页序号，翻页 = 换页，落盘的值天然可靠。
 *
 * 还有一个坑必须堵：进度是从 Room 的 Flow 里来的，首帧可能还没 emit。
 * 若此时拿 0 当初始页并立刻 onProgress(0)，就会把上次的页码冲掉。
 * 所以 restore 有一个**闸门**（restoredPage == null 时不渲染内容、不上报进度），
 * 只有等到了进度（或确认确实没有进度）才开闸。
 */

/** 版心左右留白（设计稿 .a-doc 的 padding: 0 22px）。 */
private val PageGutter = 24.dp

/** 装箱时给每页留的安全余量，抵消测量与真实排版的亚像素差异。 */
private val PackSlack = 6.dp

/** 阅读器的轻量偏好存储（只放 ack 标志这类一次性布尔，不值得开 Room 表）。 */
private const val READER_PREFS = "resume_reader"

/** 「找不到语音引擎」提示条是否已被用户点掉。 */
private const val SPEECH_HINT_ACK_KEY = "speech_unavailable_acked"

/**
 * 横屏正文的行宽上限。
 *
 * 2400×1080 的机器横过来后版心宽到 ~2300px，12.5sp 的字一行能塞 60 多个汉字，
 * 视线回到行首时容易串行。中文正文的舒适行宽在 30–40 字，640.dp 大约是这个量级；
 * 竖屏本来就只有 400 出头，加了这个上限也不会有任何变化，所以无条件加上。
 */
private val ReadingColumnMax = 640.dp

/**
 * PDF 页面可翻页的水平拖动阈值。
 *
 * 太小会和纵向滚动/点击抢手势，太大又显得翻不动；60.dp 接近一次果断甩动的位移。
 */
private val PageSwipeThreshold = 60.dp

/* 字体阶梯：设计稿的 CSS px 是按 330pt 宽的机身，真机更宽，等比放大一档。 */
private val TitleSize = 22.sp
private val ParaSize = 12.5.sp
private val ParaLine = 24.4.sp
private val PullSize = 14.sp
private val PullLine = 23.8.sp
private val NoteSize = 10.sp
private val NoteLine = 17.sp
private val KickerSize = 9.sp
private val PageNumberSize = 96.sp

private val Serif = FontFamily.Serif
private val Mono = FontFamily.Monospace

private val Hair = Color.White.copy(alpha = 0.10f)

private val ParaStyle = TextStyle(
    fontFamily = Serif,
    fontSize = ParaSize,
    lineHeight = ParaLine,
    letterSpacing = 0.002.em,
    color = Palette.TextPrimary.copy(alpha = 0.72f),
    textAlign = TextAlign.Justify,
)

private val PullStyle = TextStyle(
    fontFamily = Serif,
    fontSize = PullSize,
    lineHeight = PullLine,
    letterSpacing = 0.01.em,
    fontStyle = FontStyle.Italic,
    color = Palette.TextPrimary.copy(alpha = 0.92f),
    textAlign = TextAlign.Justify,
)

private val NoteStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = NoteSize,
    lineHeight = NoteLine,
    color = Palette.TextTertiary,
)

private val TitleStyle = TextStyle(
    fontFamily = Serif,
    fontSize = TitleSize,
    lineHeight = 29.7.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.01f).em,
    color = Palette.TextPrimary,
)

/* ───────────────────── 入口 ───────────────────── */

@Composable
fun DocumentScreen(
    item: MediaItemEntity,
    onBack: () -> Unit,
    onOpenWithSystem: (MediaItemEntity) -> Unit,
    onShare: (MediaItemEntity) -> Unit = {},
    progress: ProgressEntity? = null,
    /**
     * 进度上报。第三个参数 `anchorRatio` 是「已读内容占全文的
     * 比例 0..1」，与页数无关 —— 旋屏 / 改字号后页数会变，页号会指到别处，
     * 比例不会。默认值让只关心页码的调用点无需改动。
     */
    onProgress: (page: Int, pageCount: Int, anchorRatio: Float) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val kind = item.contentKind
    val context = LocalContext.current

    /*
     * 「朗读不可用」提示条的 ack 持久化。
     *
     * 设备没有语音引擎是长期事实，不是每次打开都值得通知一次的事件。
     * 用户点过「知道了」之后就只在顶栏朗读按钮上保留入口，不再占首屏。
     * 用 SharedPreferences 而不是 Room：一条布尔值，为它开表迁移不划算。
     */
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(
            READER_PREFS, android.content.Context.MODE_PRIVATE
        )
    }
    var speechHintAcked by remember(prefs) {
        mutableStateOf(prefs.getBoolean(SPEECH_HINT_ACK_KEY, false))
    }

    /*
     * restore 闸门。
     *
     * progress 来自 Room 的 Flow，首帧可能是 null；若此时把 0 当初始页
     * 并立刻 onProgress(0, n)，就会覆盖掉上次存的页码 —— 这是
     * 「每次打开都回到第一页」的第二个成因（第一个是拿 LazyColumn 的
     * firstVisibleItemIndex 当页码）。
     *
     * 所以：拿到 progress 才开闸；确实没有进度（0.3 秒后仍为 null）才用 0。
     *
     * 闸门开两个值 —— 页码（给 PDF，物理页天然稳定）和
     * 内容锚点比例（给会重排的 Word/纯文本）。比例有值且不为 0 时优先用它，
     * 因为页号会随屏幕方向 / 字号变化，比例不会。
     */
    var restoredPage by remember(item.uri) { mutableStateOf<Int?>(null) }
    var restoredRatio by remember(item.uri) { mutableStateOf<Float?>(null) }
    LaunchedEffect(item.uri, progress) {
        if (restoredPage != null) return@LaunchedEffect
        val p = progress
        if (p != null) {
            restoredPage = p.positionMs.toInt().coerceAtLeast(0)
            restoredRatio = p.anchorRatio.coerceIn(0f, 1f)
        } else {
            delay(300)
            if (restoredPage == null) {
                restoredPage = 0
                restoredRatio = 0f
            }
        }
    }

    /*
     * 朗读（路线 A：系统 TTS）。
     *
     * 只有文字类文档能朗读 —— PDF 走 PdfRenderer 逐页位图，我们没有它的文本层，
     * 硬接下去只会读出一串空白，所以 PDF 直接不显示朗读按钮。
     *
     * 引擎在界面离开时 shutdown：TextToSpeech 持有 Context，不关就会一直说话。
     */
    val speech = remember(item.uri) {
        if (kind == ContentKind.PDF) null else ReaderSpeech(context)
    }
    DisposableEffect(speech) {
        onDispose { speech?.shutdown() }
    }

    /*
     * 页码状态的"提升"。
     *
     * 当前页活在 PagedReader 的列表滚动状态里、PDF 活在 PdfReader 的
     * pageIndex 里，各管各的。但「输入跳页」的对话框画在最外层（顶栏菜单里
     * 弹出来），它既要知道总页数、又要能命令下面翻页，所以这里存一份
     * 只读快照 + 一个单向的"跳页意图"。
     *
     * 单向是关键：意图用 Int?，子组件消费完回调 onJumpHandled 清空。
     * 若做成双向可写状态，子组件自己翻页也会回写它，然后又被当成新意图
     * 再翻一次，翻页会抖。
     */
    var pageInfo by remember(item.uri) { mutableStateOf(0 to 0) }
    var jumpOpen by remember(item.uri) { mutableStateOf(false) }
    var jumpTarget by remember(item.uri) { mutableStateOf<Int?>(null) }

    /*
     * 朗读起点：当前屏幕顶端那一块里的第一个可朗读句。
     *
     * 顶栏的朗读按钮不能硬编码 speech.toggle(0)：那会永远从全文第一句开始 ——
     * 用户翻到第三页点朗读，听到的还是第一页。
     * 阅读体每次滚动都会把新的起点报上来，顶栏按钮用这个值。
     */
    var speechAnchor by remember(item.uri) { mutableIntStateOf(0) }

    /*
     * 用户滚动了，且当前没在朗读 → 作废"上次读到哪一句"。
     * 否则停下来之后滚到别的章节，再点朗读还是会回到之前停下的那句，
     * 用户看到的就是"朗读不跟随页面"。
     */
    LaunchedEffect(speech, speechAnchor) {
        val sp = speech ?: return@LaunchedEffect
        if (!sp.speaking) sp.clearResume()
    }

    val reportPage: (Int, Int, Float) -> Unit = { page, pageCount, ratio ->
        pageInfo = page to pageCount
        onProgress(page, pageCount, ratio)
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Palette.Canvas),
    ) {
        Column(Modifier.fillMaxSize()) {
            ReaderTopBar(
                item = item,
                onBack = onBack,
                onOpenWithSystem = { onOpenWithSystem(item) },
                onShare = { onShare(item) },
                onJumpToPage = { jumpOpen = true },
                showOpenWith = kind != ContentKind.PDF,
                speech = speech,
                speechStart = speechAnchor,
            )
            JumpToPageDialog(
                visible = jumpOpen,
                pageCount = pageInfo.second,
                currentPage = pageInfo.first,
                onJump = { jumpTarget = it },
                onDismiss = { jumpOpen = false },
            )
            // 朗读不可用时的说明条：message 必须有渲染位，否则用户点朗读
            // 看不出任何反应。
            //
            // 但它不能「每次都弹」：这台设备没有语音引擎是个长期事实，用户
            // 点掉一次之后每次进阅读器又被同一条黄条占掉首屏，属于噪声。所以
            // 把「知道了」落盘成 ack 标志，之后只留顶栏的朗读按钮作为入口。
            //
            // 只对「设备不具备朗读能力」这一类提示生效：ReaderSpeech 里
            // 「朗读中断了，再点一次可以接着读」是操作反馈而不是设备缺陷，
            // 每次都得出现，不能被 ack 一起吞掉。
            val hintText = speech?.message
            val hintIsCapability = speech?.status == ReaderSpeech.Status.Unavailable
            val showHint = hintText != null && !(hintIsCapability && speechHintAcked)
            AnimatedVisibility(
                visible = showHint,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
            ) {
                ReaderHint(
                    text = hintText.orEmpty(),
                    onDismiss = {
                        if (hintIsCapability) {
                            speechHintAcked = true
                            prefs.edit().putBoolean(SPEECH_HINT_ACK_KEY, true).apply()
                        }
                        speech?.dismissMessage()
                    },
                )
            }
            when (kind) {
                ContentKind.PDF -> PdfReader(
                    item = item,
                    restoredPage = restoredPage,
                    onPageChanged = reportPage,
                    jumpTarget = jumpTarget,
                    onJumpHandled = { jumpTarget = null },
                )
                else -> TextReader(
                    item = item,
                    restoredPage = restoredPage,
                    restoredRatio = restoredRatio ?: 0f,
                    onPageChanged = reportPage,
                    onSpeechAnchor = { speechAnchor = it },
                    speech = speech,
                    jumpTarget = jumpTarget,
                    onJumpHandled = { jumpTarget = null },
                )
            }
        }
    }
}

/* ───────────────────── 顶栏 ───────────────────── */

@Composable
private fun ReaderTopBar(
    item: MediaItemEntity,
    onBack: () -> Unit,
    onOpenWithSystem: () -> Unit,
    onShare: () -> Unit,
    onJumpToPage: () -> Unit,
    showOpenWith: Boolean,
    speech: ReaderSpeech?,
    speechStart: Int,
) {
    var menuOpen by remember { mutableStateOf(false) }

    /*
     * 横屏顶栏压到 26.dp。
     *
     * 横屏屏高只有约 411dp，状态栏 24 + 顶栏 44 + 页脚 100 一共吃掉 144dp，
     * 纸面只剩 59% 屏高 —— 屏幕明明很宽，PDF 却被挤成中间一小块。
     * 顶栏里最高的元素是 26dp 的返回/菜单圆钮，26dp 刚好贴住它，省出的 18dp
     * 全部让给正文。竖屏高度宽裕，44dp 不动。
     */
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(if (landscape) 26.dp else 44.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(Palette.SurfaceHigh)
                .clickableNoRipple(onClick = onBack)
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.Center,
        ) {
            // 1.4px 圆头描边 chevron，与播放页统一。
            ChevronBack(
                modifier = Modifier.size(16.dp, 12.dp),
                tint = Palette.TextPrimary,
            )
        }

        Spacer(Modifier.weight(1f))

        // 文件名：等宽小字居中。它回答"这是哪一份"，不是标题。
        Text(
            text = item.displayName,
            fontFamily = Mono,
            fontSize = 8.5.sp,
            letterSpacing = 0.1.em,
            color = Palette.TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 176.dp),
        )

        Spacer(Modifier.weight(1f))

        // 朗读开关（路线 A：系统 TTS）。PDF 没有文本层，不显示。
        if (speech != null) {
            val ready = speech.status == ReaderSpeech.Status.Ready
            val enabled = ready && speech.unitCount > 0
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(
                        if (speech.speaking) Palette.Ember.copy(alpha = 0.16f)
                        else Color.Transparent
                    )
                    .clickableNoRipple(onClick = { speech.toggle(speechStart) })
                    .semantics {
                        contentDescription = when {
                            speech.speaking -> "停止朗读"
                            !enabled -> "朗读（当前文档暂不可读）"
                            else -> "朗读"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (speech.speaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = when {
                        !enabled -> Palette.TextPrimary.copy(alpha = 0.20f)
                        speech.speaking -> Palette.Ember
                        else -> Palette.TextSecondary
                    },
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
        }

        // 三点菜单：分享 / 输入跳页 / 交给系统应用打开。
        // 「分享」「用系统应用打开」不散在顶栏上，「只读」标签也不占位置 ——
        // 顶栏只留「返回 + 朗读 + 一个出口」。
        Box {
            DotsMenuButton(
                label = "更多",
                onClick = { menuOpen = true },
            )
            ReaderMenu(
                expanded = menuOpen,
                onDismiss = { menuOpen = false },
                onShare = onShare,
                onJumpToPage = onJumpToPage,
                onOpenWithSystem = onOpenWithSystem,
                showOpenWith = showOpenWith,
            )
        }
    }
}

/**
 * 阅读器的三点菜单。
 *
 * 「输入跳页」不是给菜单项本身用的 —— 它只是把对话框打开，
 * 真正读页码的输入框在 [JumpToPageDialog] 里（DropdownMenu 里放输入框
 * 会和它的弹出/消失动画打架，也不方便弹键盘）。
 */
@Composable
private fun ReaderMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onJumpToPage: () -> Unit,
    onOpenWithSystem: () -> Unit,
    showOpenWith: Boolean,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = Palette.SurfaceHigh,
        shape = RoundedCornerShape(16.dp),
    ) {
        ReaderMenuItem("分享", Icons.Rounded.Share, Palette.TextPrimary) {
            onDismiss()
            onShare()
        }
        ReaderMenuItem("跳页", Icons.Rounded.Numbers, Palette.TextPrimary) {
            onDismiss()
            onJumpToPage()
        }
        if (showOpenWith) {
            ReaderMenuItem("用其他应用打开", Icons.AutoMirrored.Rounded.OpenInNew, Palette.TextSecondary) {
                onDismiss()
                onOpenWithSystem()
            }
        }
    }
}

@Composable
private fun ReaderMenuItem(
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
            Icon(icon, contentDescription = null, tint = tint.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
        },
    )
}

/**
 * 输入页码跳转。
 *
 * 不做「跳转到第几页」的自由输入：用户只记得页码，不会记得页内位置，
 * 所以只需要一个整数和一个范围提示。超出范围就夹到边界，
 * 不弹错误 —— 这类输入没有"错"的概念，只有"最接近的那一页"。
 */
@Composable
private fun JumpToPageDialog(
    visible: Boolean,
    pageCount: Int,
    currentPage: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return
    var text by remember(pageCount, currentPage) { mutableStateOf((currentPage + 1).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.SurfaceHigh,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                "跳到第几页",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Palette.TextPrimary,
            )
        },
        text = {
            Column {
                Text(
                    "这份文档共 $pageCount 页。",
                    fontSize = 12.sp,
                    color = Palette.TextSecondary,
                )
                Spacer(Modifier.height(12.dp))
                BasicTextField(
                    value = text,
                    onValueChange = { input ->
                        // 只收数字，且最多 4 位 —— 免得弹出无穷长的数字串。
                        text = input.filter { it.isDigit() }.take(4)
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = Mono,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Palette.TextPrimary,
                        textAlign = TextAlign.Center,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            val n = text.toIntOrNull() ?: return@KeyboardActions
                            onJump((n - 1).coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
                            onDismiss()
                        }
                    ),
                    cursorBrush = SolidColor(Palette.Ember),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Palette.Canvas)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = text.toIntOrNull() ?: (currentPage + 1)
                onJump((n - 1).coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
                onDismiss()
            }) {
                Text("跳转", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Palette.Tangerine)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", fontSize = 13.sp, color = Palette.TextSecondary)
            }
        },
    )
}

/**
 * 阅读器里的一条说明（朗读不可用 / 引擎缺少中文语音包）。
 *
 * 语气跟界面的其余部分一致：一句话说清「为什么不能」和「怎么办」，
 * 不做红底警告条 —— 这不是错误，只是这台设备没有那个能力。
 */
@Composable
private fun ReaderHint(text: String, onDismiss: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = 2.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Palette.Warning.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(3.dp)
                .clip(CircleShape)
                .background(Palette.Warning),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            fontFamily = Mono,
            fontSize = 9.sp,
            lineHeight = 14.sp,
            color = Palette.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "知道了",
            fontFamily = Mono,
            fontSize = 9.sp,
            color = Palette.Tangerine,
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .clickableNoRipple(onClick = onDismiss)
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

/* ───────────────────── 文字阅读器 ───────────────────── */

@Composable
private fun ColumnScope.TextReader(
    item: MediaItemEntity,
    restoredPage: Int?,
    restoredRatio: Float,
    onPageChanged: (page: Int, pageCount: Int, anchorRatio: Float) -> Unit,
    onSpeechAnchor: (Int) -> Unit,
    speech: ReaderSpeech?,
    jumpTarget: Int?,
    onJumpHandled: () -> Unit,
) {
    val context = LocalContext.current
    var result by remember(item.uri) { mutableStateOf<DocumentText.Result?>(null) }

    LaunchedEffect(item.uri) {
        result = null
        result = DocumentText.read(context, android.net.Uri.parse(item.uri), item.displayName)
    }

    when (val current = result) {
        null -> ReaderSkeleton()

        is DocumentText.Result.Unsupported -> ReaderStatePage {
            ReaderMessage(
                kicker = "READER",
                title = "这种格式读不了",
                body = current.reason + "\n\n用顶栏右上角的出口，交给系统里能打开它的应用。",
            )
        }

        is DocumentText.Result.Failure -> ReaderStatePage {
            ReaderMessage(
                kicker = "READER",
                title = "打开失败",
                body = current.message,
            )
        }

        is DocumentText.Result.Text -> {
            val doc = remember(current, item.displayName) {
                buildReaderDoc(current.text, item.displayName)
            }
            // 朗读单元在 doc 上算一次：切句比排版便宜，但没必要每次重组都重算。
            val units = remember(doc) { speechUnits(doc) }
            LaunchedEffect(speech, units) {
                speech?.load(units.map { it.text })
            }
            if (doc.blocks.isEmpty() || restoredPage == null) {
                ReaderSkeleton()
            } else {
                PagedReader(
                    doc = doc,
                    restoredPage = restoredPage,
                    restoredRatio = restoredRatio,
                    onPageChanged = onPageChanged,
                    onSpeechAnchor = onSpeechAnchor,
                    footerLeft = item.displayName,
                    speech = speech,
                    units = units,
                    jumpTarget = jumpTarget,
                    onJumpHandled = onJumpHandled,
                )
            }
        }
    }
}

/**
 * 连续滚动阅读体（正文要能上下滑，不要一页一页翻）。
 *
 * 正文用 LazyColumn 竖向连续排列：一个版块一个 item，手指上下滑就是正常
 * 的长文档阅读，不再有页边界。不要改成按版面高度切页的 HorizontalPager ——
 * 分页靠「测量高度 + 贪心装箱」，一旦估算和真实排版有出入，页内就
 * 既读不全也拖不动，读起来正是「只能一页一页跳，滑不动」。
 *
 * 但「第几页」这套语义必须留着 —— 断点续播、页脚页码、输入跳页、朗读定位
 * 全都以页为单位，数据库里存的也是页号。所以仍然先跑一遍 [paginate] 拿到
 * block → page 的映射，再反过来用「屏幕顶端第一个版块」换算页码。
 * 滚动与页码因此解耦：版面只量一次，滚动随便滑。
 */
@Composable
private fun ColumnScope.PagedReader(
    doc: ReaderDoc,
    restoredPage: Int,
    restoredRatio: Float,
    onPageChanged: (page: Int, pageCount: Int, anchorRatio: Float) -> Unit,
    onSpeechAnchor: (unit: Int) -> Unit,
    footerLeft: String,
    speech: ReaderSpeech?,
    units: List<SpeechUnit>,
    jumpTarget: Int?,
    onJumpHandled: () -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 128)

    var totalPages by remember { mutableIntStateOf(1) }
    var currentPage by remember { mutableIntStateOf(restoredPage) }

    /*
     * 页脚「上一页 / 下一页」要把列表滚过去，但 listState 活在 BoxWithConstraints
     * 里面（它需要真实宽度来分页）。这里放一个回调槽：里面装配好之后写进来，
     * 页脚点了就调它。纯单向，不会引起重组循环。
     */
    var jumpToPage by remember { mutableStateOf<((Int) -> Unit)?>(null) }

    /*
     * TTS 自己滚动时置位。
     *
     * 没有这个标记的话会形成死循环：朗读推进 → 自动滚到该句所在块 →
     * 滚动回调看到「用户滑到了新位置」→ 把朗读重置到那儿 → 又推进 → …
     * 每念一句就重来一次，永远读不完第一段。
     */
    var autoScroll by remember { mutableStateOf(false) }

    BoxWithConstraints(
        Modifier
            .weight(1f)
            .fillMaxWidth()
    ) {
        /*
         * 正文列有 640.dp 的宽度上限，分页测量的宽度必须跟着一起收窄。
         * 否则 paginate 按整屏宽算出来的块高比真实排版矮，页号映射和屏幕上
         * 实际看到的版面会错位 —— 页码跳转、朗读定位都依赖这个映射。
         * 竖屏 maxWidth 只有 400 出头，coerceAtMost 对它是恒等变换。
         */
        val columnWidth = maxWidth.coerceAtMost(ReadingColumnMax)
        val widthPx = with(density) { (columnWidth - PageGutter * 2).roundToPx() }.coerceAtLeast(1)
        val heightPx = with(density) { (maxHeight - PackSlack).roundToPx() }.coerceAtLeast(1)

        // 纯排版用途：只为拿到 block → page 映射，不再用来切换页面。
        val pagination = remember(doc, widthPx, heightPx) {
            paginate(
                doc = doc,
                measurer = measurer,
                widthPx = widthPx,
                heightPx = heightPx,
                density = density,
            )
        }
        totalPages = pagination.pages.size.coerceAtLeast(1)

        /*
         * 初始落点。
         *
         * 优先用比例锚点：它和页数无关，所以上次竖屏读到 62%、这次横屏打开
         * 还是 62% 那段正文。比例缺失（没存过 / 从没读过）才退回页号，
         * 页号再没有就从第 0 块开始。
         *
         * 两个值都是 remember 出来的，composition 只算一次 —— 滚动过程中
         * 重组不会把列表拽回起点。
         */
        val offsets = remember(doc) { charOffsets(doc) }
        val startSpot = remember(pagination, restoredRatio, restoredPage, offsets) {
            if (restoredRatio > 0.001f) {
                // 只定位到块：块内偏移没法用字符还原（一块可能有半屏高），
                // 落到块首最多偏一屏之内的半屏，比按估算像素算出的偏大半屏稳得多。
                blockAtRatio(doc, offsets, restoredRatio) to 0
            } else {
                firstBlockOfPage(pagination, restoredPage) to 0
            }
        }
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = startSpot.first
                .coerceIn(0, (doc.blocks.size - 1).coerceAtLeast(0)),
            initialFirstVisibleItemScrollOffset = startSpot.second.coerceAtLeast(0),
        )

        // 页脚翻页：滚到目标页的第一个版块。和输入跳页走同一条路。
        // scrollToItem 是 suspend，所以这里要起一个作用域来调它。
        val footerScope = rememberCoroutineScope()
        DisposableEffect(listState, pagination) {
            jumpToPage = { target ->
                footerScope.launch {
                    autoScroll = true
                    listState.scrollToItem(
                        firstBlockOfPage(pagination, target)
                            .coerceIn(0, (doc.blocks.size - 1).coerceAtLeast(0))
                    )
                    autoScroll = false
                }
            }
            onDispose { jumpToPage = null }
        }

        /*
         * 滚动 → 页码 + 朗读锚点。
         *
         * 朗读锚点是「当前屏幕顶端第一个可朗读句」，用户按朗读键时从这里开始，
         * 而不是永远从第 1 页。
         */
        LaunchedEffect(listState, pagination, units) {
            /*
             * 同时读 index 和 offset：只读 index 的话，在同一块内往下滚
             * （跨过一页的分界）不会触发，页码就一直停在旧的。
             */
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .collect { (idx, offset) ->
                    val page = pageAtScroll(pagination, idx, offset)
                        ?: pageOfBlock(pagination, idx)
                        ?: currentPage
                    currentPage = page
                    // 页码 + 内容锚点一起报：页面显示要页码，落库要比例。
                    onPageChanged(page, totalPages, ratioAtBlock(doc, offsets, idx))

                    val anchor = units.indexOfFirst { it.blockIndex >= idx }
                    if (anchor >= 0) onSpeechAnchor(anchor)

                    /*
                     * 朗读中用户自己滑走了 → 从新位置接着读。
                     * 必须排除两种情况：
                     * 1. autoScroll —— 那是朗读自己在滚；
                     * 2. 目标句和当前句还在同一块 —— 同一块内的像素级滚动不该重启朗读。
                     */
                    val sp = speech ?: return@collect
                    if (!sp.speaking || autoScroll) return@collect
                    val cur = sp.current
                    if (cur !in units.indices || anchor !in units.indices) return@collect
                    if (units[cur].blockIndex != units[anchor].blockIndex) sp.startAt(anchor)
                }
        }

        // 输入跳页：直接滚到那一页的第一个版块。
        LaunchedEffect(jumpTarget, pagination) {
            val t = jumpTarget ?: return@LaunchedEffect
            autoScroll = true
            listState.scrollToItem(
                firstBlockOfPage(pagination, t).coerceIn(0, (doc.blocks.size - 1).coerceAtLeast(0))
            )
            autoScroll = false
            onJumpHandled()
        }

        // 朗读推进 → 该句所在块不在屏幕上时才滚过去。
        // 已在屏幕上就不动：读一句整屏抖一下比不跟随更难受。
        val speakingUnit = speech?.current?.takeIf { it in units.indices }
        LaunchedEffect(speakingUnit) {
            val u = speakingUnit ?: return@LaunchedEffect
            val blockIndex = units[u].blockIndex
            val onScreen = listState.layoutInfo.visibleItemsInfo.any { it.index == blockIndex }
            if (!onScreen && blockIndex in doc.blocks.indices) {
                autoScroll = true
                listState.animateScrollToItem(blockIndex)
                autoScroll = false
            }
        }

        Box(Modifier.fillMaxSize()) {
            /*
             * 大页码水印（设计稿 .a-pgnum）。
             *
             * 连续滚动里没有「页」这个视觉边界了，但水印还是要留 —— 它是 A 方案
             * 的纹理记忆点，同时充当"我读到第几页"的即时反馈。钉在视口右上角，
             * 随滚动的页码变化。
             */
            Text(
                text = (currentPage + 1).toString(),
                fontFamily = FontFamily.SansSerif,
                fontSize = PageNumberSize,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.06f).em,
                color = Palette.TextPrimary.copy(alpha = 0.045f),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = PageGutter)
                    .offset(y = (-8).dp),
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    /*
                     * 正文列宽上限 + 居中。
                     *
                     * 横屏 2400px 宽时 12.5sp 的字一行能塞 60 多个汉字，眼睛回行
                     * 会串。收窄到 640.dp 并居中，版心宽度就固定在舒适区间。
                     * 竖屏 maxWidth 只有 400 出头，width() 取到的就是满宽，看起来
                     * 没有差别 —— 所以不需要按方向分叉。
                     *
                     * 上限定成常量 ReadingColumnMax，是因为下面 paginate 的 widthPx
                     * 必须用同一个值算 —— 两处各写一个字面量，改一处忘一处就会
                     * 让测量宽度和真实排版宽度分家，页号映射整体错位。
                     */
                    .widthIn(max = ReadingColumnMax)
                    .fillMaxHeight()
                    .padding(horizontal = PageGutter)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                itemsIndexed(doc.blocks) { i, block ->
                    val hl = speech?.current?.let { units.getOrNull(it) }
                    val blockHl = if (hl != null && hl.blockIndex == i) hl.range else null
                    when (block) {
                        is Block.Heading -> HeadingView(block, blockHl)
                        is Block.Para -> ParaView(block, blockHl)
                        is Block.Pull -> PullView(block, blockHl)
                        is Block.Note -> NoteView(block)
                        is Block.Section -> SectionView(block)
                        is Block.Toc -> {
                            Spacer(Modifier.height(14.dp))
                            TocView(
                                entries = doc.toc,
                                pageOf = pagination.sectionPage,
                                currentPage = currentPage,
                                totalPages = totalPages,
                            )
                        }
                    }
                }
            }

            /*
             * 顶部渐隐：解决「正文被切掉半行」。
             *
             * 朗读提示条是 Column 的普通子项，不是浮层，正文不会真的从它底下
             * 穿过去；用户看到的那半行字是 LazyColumn 视口在任意滚动位置硬裁
             * 出来的。给视口顶边加一道渐隐，被裁的行就"化"进画布，不再像被
             * 切了一刀 —— 与底部渐隐对称，且不改任何 padding，滚到底部不会
             * 多出空白，分页映射也不受影响。
             *
             * 只在「还能往上滚」时显示：停在顶部时首行本就完整，蒙一层渐变
             * 反而会把它压暗。
             *
             * 用 derivedStateOf 包一层：firstVisibleItemScrollOffset 每滚动一帧
             * 都变，直接在 composition 里读会让这个 Box 每帧重组一次；包成
             * 布尔之后，只有「是否已离开顶部」真的翻转才重组。
             */
            val scrolledFromTop by remember {
                derivedStateOf {
                    listState.firstVisibleItemIndex > 0 ||
                        listState.firstVisibleItemScrollOffset > 0
                }
            }
            if (scrolledFromTop) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(24.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Palette.Canvas,
                                1f to Color.Transparent,
                            )
                        )
                )
            }

            // 底部渐隐：正文"化"进页脚，而不是被硬裁一刀
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Palette.Canvas,
                        )
                    )
            )
        }
    }

    ReaderFooter(
        page = currentPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
        pageCount = totalPages,
        fraction = (currentPage + 1f) / totalPages.coerceAtLeast(1),
        onPrev = { jumpToPage?.invoke((currentPage - 1).coerceAtLeast(0)) },
        onNext = { jumpToPage?.invoke((currentPage + 1).coerceAtMost(totalPages - 1)) },
        footerLeft = footerLeft,
    )
}

/**
 * 第 [page] 页的第一个正文版块在 `doc.blocks` 里的下标。
 *
 * 目录（[Block.Toc]）单独成页时整页没有一个 index >= 0 的 item，
 * 这时往前找到最近一页的开头 —— 滚到那里视觉效果等价，且绝不会越界。
 */
/**
 * 某个版块落在第几页。
 *
 * 目录块在 [paginate] 里的 index 被写死成 -1（它不对应 doc.blocks 的正文位置），
 * 所以 blockPage 里查不到它 —— 直接 `?: currentPage` 的话，滚到目录时页码
 * 就停在上一个值不动了。
 * 往前退到最近的、有页码的版块，取它的页号。
 */
private fun pageOfBlock(pagination: Pagination, blockIndex: Int): Int? {
    var i = blockIndex
    while (i >= 0) {
        pagination.blockPage[i]?.let { return it }
        i--
    }
    return null
}

/**
 * 当前阅读到第几页。
 *
 * 连续滚动没有「第几页」这个客观事实，只能给一个诚实的换算：
 * 阅读进度百分比 × 总页数。滚到顶是第 1 页，滚到底正好是最后一页，
 * 中间按比例推进 —— 这也是读者对「看到第几页」的直觉。
 *
 * 若拿「视口顶端那一块属于第几页」当页码，一篇两页的文档滚到底时，
 * 视口顶端那块仍然属于第 1 页，页脚就一直显示第 1 页。
 * 所以页码只认上面这个换算，不看块归属。
 */
private fun pageAtScroll(pagination: Pagination, blockIndex: Int, scrollOffset: Int): Int? {
    val top = pagination.blockTop[blockIndex] ?: return null
    val contentPx = pagination.contentHeight.coerceAtLeast(1)
    val scrollable = (contentPx - pagination.viewportHeight).coerceAtLeast(1)
    val scrolled = (top + scrollOffset).coerceIn(0, scrollable)
    val total = pagination.pages.size.coerceAtLeast(1)
    if (total <= 1) return 0
    return ((scrolled.toLong() * (total - 1)) / scrollable).toInt()
        .coerceIn(0, total - 1)
}

/**
 * 每块正文的字符数前缀和，用来把「滚到第几块」换算成「读到第几个字」。
 *
 * 为什么不用像素算比例：`Pagination.contentHeight` 是 `measureBlockHeight()`
 * 的估算累加，而 LazyColumn 的真实滚动偏移来自真实布局 —— 两者天然有偏差，
 * 中间还夹着 contentPadding 和块间距。用估算像素算出的比例拿去恢复，会稳定
 * 偏出大半屏。
 *
 * 字符数是文档自身的属性：与屏幕方向、字号、页数全都无关，横竖屏换算零误差。
 * 进度锚点因此一律走字符位置，像素只在文档内部做视觉定位。
 */
private fun charOffsets(doc: ReaderDoc): IntArray {
    val out = IntArray(doc.blocks.size + 1)
    var acc = 0
    doc.blocks.forEachIndexed { i, block ->
        out[i] = acc
        acc += when (block) {
            is Block.Heading -> block.title.length + block.eyebrow.length
            is Block.Para -> block.text.length
            is Block.Pull -> block.text.length
            is Block.Note -> block.text.length
            is Block.Section -> block.text.length + block.number.length
            is Block.Toc -> 0
        }
    }
    out[doc.blocks.size] = acc
    return out
}

/**
 * 当前顶部块 → 已读字符比例 0..1。
 *
 * 块内偏移按「该块占屏幕高度」的比例折算成字符数，所以同一块内部滚动也能
 * 平滑推进，而不是跳格子。
 */
private fun ratioAtBlock(doc: ReaderDoc, offsets: IntArray, blockIndex: Int): Float {
    val total = offsets.lastOrNull() ?: 0
    if (total <= 0) return 0f
    val i = blockIndex.coerceIn(0, doc.blocks.size - 1)
    return (offsets[i].toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

/** 字符比例 → 应停在哪个块。恢复时用，与 [ratioAtBlock] 严格互逆。 */
private fun blockAtRatio(doc: ReaderDoc, offsets: IntArray, ratio: Float): Int {
    val total = offsets.lastOrNull() ?: 0
    if (total <= 0) return 0
    /*
     * 必须 roundToInt 而不是 toInt：ratio 是 i/total 算出来的浮点数，
     * 反乘回去常常是 1199.9999 而不是 1200 —— 直接截断就落到**上一个**块，
     * 表现为横竖屏往返后偏一整个段落。四舍五入把这点尾差吃掉。
     */
    val target = (ratio.coerceIn(0f, 1f) * total).roundToInt()
    var lo = 0
    var hi = doc.blocks.size - 1
    var ans = 0
    while (lo <= hi) {
        val mid = (lo + hi) / 2
        if (offsets[mid] <= target) {
            ans = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return ans.coerceIn(0, (doc.blocks.size - 1).coerceAtLeast(0))
}

/** 比例 → 页号。字符比例乘总页数即是，用于「只有比例时显示第几页」。 */
private fun pageAtCharRatio(pagination: Pagination, ratio: Float): Int {
    val total = pagination.pages.size.coerceAtLeast(1)
    if (total <= 1) return 0
    return (ratio.coerceIn(0f, 1f) * (total - 1)).roundToInt().coerceIn(0, total - 1)
}

private fun firstBlockOfPage(pagination: Pagination, page: Int): Int {
    var p = page.coerceIn(0, (pagination.pages.size - 1).coerceAtLeast(0))
    while (p >= 0) {
        val idx = pagination.pages[p].items.firstOrNull { it.index >= 0 }?.index
        if (idx != null) return idx
        p--
    }
    return 0
}


/* ───────────────────── 各类版块 ───────────────────── */

@Composable
private fun HeadingView(block: Block.Heading, highlight: IntRange? = null) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = block.eyebrow,
            fontFamily = Mono,
            fontSize = KickerSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.26.em,
            color = Palette.Tangerine,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (highlight == null) styledTitle(block.title) else styledTitle(block.title),
            style = TitleStyle,
            // 标题从不顶到版心边缘：设计稿 max-width:78%
            modifier = Modifier.fillMaxWidth(0.9f),
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Hair)
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ParaView(block: Block.Para, highlight: IntRange? = null) {
    Text(
        text = styledPara(block.text, block.dropCap, highlight),
        style = ParaStyle,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
    )
}

/** 引言块：上下 1px 细线夹住一句斜体大字。设计稿 .a-doc .pull。 */
@Composable
private fun PullView(block: Block.Pull, highlight: IntRange? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Hair)
        )
        Text(
            text = styledPull(block.text, highlight),
            style = PullStyle,
            modifier = Modifier.padding(vertical = 11.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Hair)
        )
        Spacer(Modifier.height(11.dp))
    }
}

/**
 * 章节小标题：目录序号 + 一行等宽小字，上留白多、下留白少 ——
 * 它在正文里的作用是"呼吸"，不是"标题"。
 */
@Composable
private fun SectionView(block: Block.Section) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = block.number,
            fontFamily = Mono,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.18.em,
            color = Palette.Ember.copy(alpha = 0.85f),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = block.text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.16.em,
            color = Palette.TextPrimary.copy(alpha = 0.62f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 说明条：左侧 1px 青柠竖线。设计稿 .a-doc .note。 */
@Composable
private fun NoteView(block: Block.Note) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 8.dp)
    ) {
        Box(
            Modifier
                .width(1.dp)
                .height(with(LocalDensity.current) { (NoteLine.value * block.lines).dp })
                .background(Palette.Ember.copy(alpha = 0.35f))
        )
        Spacer(Modifier.width(9.dp))
        Text(text = block.text, style = NoteStyle)
    }
}

/** 目录块：序号 / 标题 / 页码，当前章节整行变青柠。设计稿 .a-toc。 */
@Composable
private fun TocView(
    entries: List<ReaderDoc.TocEntry>,
    pageOf: Map<Int, Int>,
    currentPage: Int,
    totalPages: Int,
) {
    if (entries.isEmpty()) return
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Hair)
        )
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "目录",
                fontFamily = Mono,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.26.em,
                color = Palette.TextTertiary,
            )
            Spacer(Modifier.weight(1f))
            Text(
                // 目录角标 = 当前页 / 总页数，和页脚的口径一致
                text = "${currentPage + 1} / $totalPages",
                fontFamily = Mono,
                fontSize = 7.sp,
                letterSpacing = 0.16.em,
                color = Palette.TextPrimary.copy(alpha = 0.22f),
            )
        }
        Spacer(Modifier.height(7.dp))
        entries.forEachIndexed { i, entry ->
            val startPage = pageOf[entry.blockIndex] ?: 0
            // 当前章节 = 页码落在 [本章起始页, 下一章起始页) 之间
            val nextStart = entries.getOrNull(i + 1)?.let { pageOf[it.blockIndex] }
            val on = currentPage >= startPage && (nextStart == null || currentPage < nextStart)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(19.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.number,
                    fontFamily = Mono,
                    fontSize = 8.sp,
                    color = if (on) Palette.Ember else Palette.TextPrimary.copy(alpha = 0.26f),
                    modifier = Modifier.width(14.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = entry.title,
                    fontSize = 9.5.sp,
                    color = if (on) Palette.TextPrimary else Palette.TextPrimary.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "P." + (startPage + 1).toString().padStart(2, '0'),
                    fontFamily = Mono,
                    fontSize = 7.5.sp,
                    color = if (on) Palette.Ember.copy(alpha = 0.7f)
                    else Palette.TextPrimary.copy(alpha = 0.22f),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/* ───────────────────── 页脚 ───────────────────── */

/**
 * 页脚：1.5px 进度条 + 三格导航。
 * 设计稿 .a-rfoot：左「< 上一页」、中「12 / 42 页」、右「下一页 >」。
 */
@Composable
private fun ReaderFooter(
    page: Int,
    pageCount: Int,
    fraction: Float,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    footerLeft: String,
) {
    /*
     * 横屏把页脚的垂直留白收紧。
     *
     * 页脚在竖屏下是「进度条 + 上一页/下一页 + 文件名」三行，上下留白
     * 6+12+6+14 = 38dp，加上行高一共吃掉约 100dp。横屏屏高只有 411dp 时
     * 这个比例太重了。横屏压到 2+6+2+4 = 14dp，省出的 24dp 全部让给纸面。
     *
     * 文案和元素一个都不能省 —— 测试断言依赖这些文字，而且横屏更需要「上一页 /
     * 下一页」这两个点击目标。
     */
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = PageGutter,
                end = PageGutter,
                top = if (landscape) 2.dp else 6.dp,
                bottom = if (landscape) 4.dp else 14.dp,
            )
    ) {
        // 进度条：整屏最细的一条线
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(Palette.Ember)
            )
        }

        Spacer(Modifier.height(if (landscape) 4.dp else 12.dp))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FooterNavButton(
                label = "上一页",
                facing = ChevronFacing.Left,
                enabled = page > 0,
                description = "上一页",
                onClick = onPrev,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = (page + 1).toString(),
                    fontFamily = Mono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.12.em,
                    color = Palette.TextPrimary,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "/ $pageCount 页",
                    fontFamily = Mono,
                    fontSize = 11.sp,
                    letterSpacing = 0.12.em,
                    color = Palette.TextTertiary,
                )
            }

            FooterNavButton(
                label = "下一页",
                facing = ChevronFacing.Right,
                enabled = page < pageCount - 1,
                description = "下一页",
                onClick = onNext,
            )
        }

        Spacer(Modifier.height(if (landscape) 2.dp else 6.dp))

        Text(
            text = footerLeft + " · 第 " + (page + 1) + " 页",
            fontFamily = Mono,
            fontSize = 7.5.sp,
            letterSpacing = 0.1.em,
            color = Palette.TextTertiary.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FooterNavButton(
    label: String,
    facing: ChevronFacing,
    enabled: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    val tint = if (enabled) Palette.TextSecondary else Palette.TextTertiary.copy(alpha = 0.45f)
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickableNoRipple(onClick = onClick, enabled = enabled)
            .semantics { contentDescription = description }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (facing == ChevronFacing.Left) {
            ChevronBack(
                modifier = Modifier.size(11.dp, 9.dp),
                tint = tint,
                facing = ChevronFacing.Left,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            fontSize = 10.5.sp,
            letterSpacing = 0.06.em,
            color = tint,
            maxLines = 1,
        )
        if (facing == ChevronFacing.Right) {
            Spacer(Modifier.width(6.dp))
            ChevronBack(
                modifier = Modifier.size(11.dp, 9.dp),
                tint = tint,
                facing = ChevronFacing.Right,
            )
        }
    }
}

/* ───────────────────── PDF 阅读器 ───────────────────── */

@Composable
private fun ColumnScope.PdfReader(
    item: MediaItemEntity,
    restoredPage: Int?,
    /**
     * PDF 是逐页位图，物理页号天然稳定（不随屏幕方向 / 字号变化），所以恢复
     * 一律用 [restoredPage]，不用比例锚点。这里仍按统一的三参签名上报，
     * 比例取 `page / (pageCount - 1)` —— 和 [pageAtCharRatio] 的反算口径一致，
     * 万一哪天真要靠比例还原也能对得上。
     */
    onPageChanged: (page: Int, pageCount: Int, anchorRatio: Float) -> Unit,
    jumpTarget: Int?,
    onJumpHandled: () -> Unit,
) {
    val context = LocalContext.current
    var renderer by remember(item.uri) { mutableStateOf<android.graphics.pdf.PdfRenderer?>(null) }
    var pageCount by remember(item.uri) { mutableIntStateOf(0) }
    var failure by remember(item.uri) { mutableStateOf<String?>(null) }
    var pageIndex by remember(item.uri) { mutableIntStateOf(restoredPage ?: 0) }
    var pageBitmap by remember(item.uri) { mutableStateOf<android.graphics.Bitmap?>(null) }

    /*
     * PdfRenderer 需要 seekable 的 FileDescriptor。
     * SAF 给的 uri 是管道，不能直接 seek —— 必须先落到 cache 目录一份临时文件。
     */
    LaunchedEffect(item.uri) {
        failure = null
        try {
            val uri = android.net.Uri.parse(item.uri)
            val dir = java.io.File(context.cacheDir, "pdf")
            if (!dir.exists()) dir.mkdirs()
            val target = java.io.File(dir, "current.pdf")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            } ?: run {
                failure = "无法读取这个文件"
                return@LaunchedEffect
            }
            val pfd = android.os.ParcelFileDescriptor.open(
                target, android.os.ParcelFileDescriptor.MODE_READ_ONLY
            )
            val r = android.graphics.pdf.PdfRenderer(pfd)
            renderer = r
            pageCount = r.pageCount
        } catch (e: Exception) {
            failure = e.message ?: "PDF 打不开"
        }
    }

    // 恢复上次页码：只在闸门开了且页数已知时做一次
    LaunchedEffect(restoredPage, pageCount) {
        val r = restoredPage
        if (r != null && pageCount > 0) pageIndex = r.coerceIn(0, pageCount - 1)
    }

    // 输入跳页。
    LaunchedEffect(jumpTarget, pageCount) {
        val t = jumpTarget ?: return@LaunchedEffect
        if (pageCount > 0) pageIndex = t.coerceIn(0, pageCount - 1)
        onJumpHandled()
    }

    /*
     * 页码上报。
     *
     * 必须等 restoredPage 就绪（DocumentScreen 的闸门）才允许写回：
     * 否则首帧 pageIndex 还是 0，就会把上次存的页码冲成 0 —— 「每次打开
     * 都回到第一页」的成因之一。
     */
    LaunchedEffect(pageCount, pageIndex, restoredPage) {
        if (pageCount > 0 && restoredPage != null) {
            /*
             * 比例口径与 [pageAtCharRatio] 对齐：page = round(ratio * (total - 1))，
             * 所以 ratio = page / (total - 1)。单页文档分母为 0，直接给 0。
             * 闸门（restoredPage != null）保证不会拿首帧的 0 覆盖上次的进度。
             */
            val ratio = if (pageCount > 1) {
                pageIndex.coerceIn(0, pageCount - 1).toFloat() / (pageCount - 1)
            } else 0f
            onPageChanged(pageIndex.coerceIn(0, pageCount - 1), pageCount, ratio)
        }
    }

    /*
     * key 里必须带上 pageCount：renderer 与 pageCount 是在同一个协程里先后
     * 赋值的，中间可能夹一次重组合 —— 那次看到的 pageCount 还是 0，effect
     * 提前 return 后若 pageCount 不是 key 就再也不会重跑，画面就停在第一页。
     */
    LaunchedEffect(renderer, pageIndex, pageCount) {
        val r = renderer ?: return@LaunchedEffect
        if (pageCount == 0) return@LaunchedEffect
        val page = r.openPage(pageIndex.coerceIn(0, pageCount - 1))
        try {
            val widthPx = 1400
            val heightPx = (widthPx * page.height.toFloat() / page.width).toInt()
            val bitmap = android.graphics.Bitmap.createBitmap(
                widthPx, heightPx, android.graphics.Bitmap.Config.ARGB_8888
            )
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            pageBitmap = bitmap
        } catch (e: Exception) {
            failure = e.message ?: "这一页渲染失败"
        } finally {
            page.close()
        }
    }

    /*
     * 渲染器的生命周期。
     *
     * onDispose 里绝不能写 `renderer?.close()` —— 那是读 state 的"当前值"。
     * Compose 的顺序是「旧 effect 的 onDispose 先跑、新 effect 后建」，而
     * state 在新旧之间并没有中间态：当 renderer 从 null 变成新实例时，旧
     * effect 的 onDispose 已经把 state 看成新实例，于是刚建好的 PdfRenderer
     * 被自己关掉、再被置回 null。之后每次翻页，渲染 effect 拿到 null 直接
     * return —— 页码照涨，画面永远停在第一页那张旧位图上。
     *
     * 正确做法：effect 自己捕获它那一份实例，dispose 时只关自己那份。
     */
    androidx.compose.runtime.DisposableEffect(renderer) {
        val owned = renderer
        onDispose {
            try {
                owned?.close()
            } catch (_: Exception) {
                // 已经关过一次了，忽略
            }
            if (renderer === owned) renderer = null
        }
    }

    val fraction = if (pageCount > 0) (pageIndex + 1).toFloat() / pageCount else 0f

    /*
     * 翻页手势的阈值必须换算成像素：detectHorizontalDragGestures 给的
     * dragAmount 是 px，拿 dp 直接比会因为屏幕密度差出 2.5 倍。
     */
    val swipeThresholdPx = with(LocalDensity.current) { PageSwipeThreshold.toPx() }

    when {
        failure != null -> ReaderStatePage {
            ReaderMessage(
                kicker = "READER",
                title = "PDF 打不开",
                body = failure ?: "",
            )
        }

        pageCount == 0 || restoredPage == null -> ReaderSkeleton()

        else -> BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        /*
                         * 横滑翻页。
                         *
                         * PDF 只靠页脚那两个按钮翻页的话，横屏时页面几乎占满
                         * 高度，手指搭在纸面上，本能是往左划一下 —— 划不动就像
                         * 卡死了。所以加一条横向拖动翻页，和点按钮是两条并列的入口。
                         *
                         * 用 detectHorizontalDragGestures 而不是 detectDragGestures：
                         * 它只认横向分量，纵向留给系统（返回手势、以后可能加的
                         * 缩放），不会互相抢。
                         *
                         * 累计位移放 pointerInput 块内的局部变量，并以
                         * pageIndex / pageCount 作 key：每次翻页都会重建这个手势
                         * 会话，上一页残留的半截位移不会被带进下一页。
                         *
                         * 必须排在 padding 之前：修饰符按顺序生效，放在 padding
                         * 之后手势区就只剩纸面本身，两侧 PageGutter 那圈留白划
                         * 不动 —— 而横屏留白正是手指最自然落下的地方。
                         */
                        .pointerInput(pageIndex, pageCount) {
                            var accumulated = 0f
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (kotlin.math.abs(accumulated) > swipeThresholdPx) {
                                        // 左划（位移为负）→ 下一页，右划 → 上一页
                                        val target =
                                            if (accumulated < 0) pageIndex + 1 else pageIndex - 1
                                        pageIndex = target.coerceIn(
                                            0, (pageCount - 1).coerceAtLeast(0)
                                        )
                                    }
                                    accumulated = 0f
                                },
                                onDragCancel = { accumulated = 0f },
                            ) { _, dragAmount ->
                                accumulated += dragAmount
                            }
                        }
                        .padding(horizontal = PageGutter)
                ) {
                    val bmp = pageBitmap
                    if (bmp != null) {
                        val image = remember(bmp) { bmp.asImageBitmap() }
                        // 按可用区域做等比 fit —— 一页就是一页，不滚动、不裁切。
                        // 白纸浮在深色画布上：A 方案里唯一的浅色面，视觉上像一张实物纸。
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val ratio = bmp.width.toFloat() / bmp.height.toFloat()
                            val byWidth = maxWidth
                            val heightIfWidth = byWidth / ratio
                            /*
                             * 两个方向各算一次「按这个方向撑满要多大」，取撑得下的那个。
                             *
                             * 横屏（如 2400×1080）时 byWidth/ratio 远大于 maxHeight，
                             * 于是走高优先：高度吃满，宽度 = 高度 × ratio。竖屏则是
                             * 宽优先。这不是靠 orientation 判断硬分叉，而是同一个
                             * 「取较小缩放」的规则自然得出的 —— 判断屏幕方向反而会在
                             * 折叠屏、分屏这种非典型尺寸上判错。
                             *
                             * 宽度再 clamp 一次 maxWidth：高优先分支在页面本身是横向
                             * （ratio > 1，比如扫歪的扫描件）时会算出超宽的宽度，
                             * 不 clamp 就直接被父容器裁掉一截。
                             */
                            val cardModifier = if (heightIfWidth <= maxHeight) {
                                Modifier
                                    .width(byWidth)
                                    .height(heightIfWidth)
                            } else {
                                Modifier
                                    .height(maxHeight)
                                    .width((maxHeight * ratio).coerceAtMost(maxWidth))
                            }
                            Image(
                                bitmap = image,
                                contentDescription = "第 ${pageIndex + 1} 页",
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .then(cardModifier)
                                    .clip(RoundedCornerShape(2.dp))
                                    /*
                                     * PDF 页是纯白位图，在 #08080B 的画布上
                                     * 夜里刺眼。压到 88% 不透明度，白纸变成略带灰的
                                     * 纸色，正文对比度几乎不损失 —— 比叠一层半透明
                                     * 黑块少一层图层，也不影响下面的圆角裁切。
                                     */
                                    .graphicsLayer { alpha = 0.88f },
                            )
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Palette.Tangerine,
                                strokeWidth = 1.4.dp,
                            )
                        }
                    }

                    Text(
                        text = (pageIndex + 1).toString(),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = PageNumberSize,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.07f).em,
                        color = Palette.TextPrimary.copy(alpha = 0.045f),
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 6.dp),
                    )
                }

                ReaderFooter(
                    page = pageIndex,
                    pageCount = pageCount,
                    fraction = fraction,
                    onPrev = { if (pageIndex > 0) pageIndex-- },
                    onNext = { if (pageIndex < pageCount - 1) pageIndex++ },
                    footerLeft = item.displayName,
                )
            }
        }
    }
}

/* ───────────────────── 状态页 ───────────────────── */

@Composable
private fun ColumnScope.ReaderSkeleton() {
    ReaderStatePage { ReaderLoading() }
}

@Composable
private fun ColumnScope.ReaderStatePage(content: @Composable () -> Unit) {
    Box(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = 12.dp)
    ) {
        content()
    }
}

/** 排版中：还没落墨的骨架，而不是深色底上一个转圈。 */
@Composable
private fun ReaderLoading() {
    Column(Modifier.fillMaxSize()) {
        Text(
            text = "READER",
            fontFamily = Mono,
            fontSize = KickerSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.26.em,
            color = Palette.Tangerine,
        )
        Spacer(Modifier.height(14.dp))
        SkeletonBar(fraction = 0.58f, height = 13.dp)
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Hair)
        )
        Spacer(Modifier.height(14.dp))
        repeat(5) { index ->
            SkeletonBar(
                fraction = when (index) { 0 -> 0.94f; 1 -> 0.88f; 2 -> 0.91f; 3 -> 0.72f; else -> 0.83f },
                height = 6.dp,
            )
            Spacer(Modifier.height(if (index == 3) 16.dp else 9.dp))
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                color = Palette.Tangerine,
                strokeWidth = 1.4.dp,
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = "正在排版",
                fontFamily = Mono,
                fontSize = 7.5.sp,
                letterSpacing = 0.14.em,
                color = Palette.TextTertiary,
            )
        }
    }
}

@Composable
private fun SkeletonBar(fraction: Float, height: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .fillMaxWidth(fraction)
            .height(height)
            .clip(RoundedCornerShape(2.dp))
            .background(Color.White.copy(alpha = 0.05f))
    )
}

/** 错误 / 空态：一页印着说明的版心。 */
@Composable
private fun ReaderMessage(kicker: String, title: String, body: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = kicker,
            fontFamily = Mono,
            fontSize = KickerSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.26.em,
            color = Palette.Tangerine,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = TitleStyle,
            modifier = Modifier.fillMaxWidth(0.94f),
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Hair)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = body,
            style = ParaStyle,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/* ───────────────────── 内容建模 ───────────────────── */

/**
 * 阅读器文档：已经被拆成"版块"，还没分页。
 *
 * 拆成版块而不是一整段字符串，是因为 A 方案里引言、说明条、目录的排版
 * 与正文完全不同 —— 它们不是样式差异，是结构差异。
 */
private data class ReaderDoc(
    val blocks: List<Block>,
    val toc: List<TocEntry>,
) {
    data class TocEntry(val number: String, val title: String, val blockIndex: Int)
}

/**
 * 版块只保留**原始文本**，样式在渲染时才套。
 *
 * 不要直接存 `AnnotatedString`：看起来省事，但和「朗读高亮」冲突：
 * 首字下沉会把正文改写成「首字 + 空格 + 其余」，长度比原文多 1，
 * 于是任何按原文下标算出来的区间都会错位一格。存原文、渲染时套样式，
 * 下标就永远和 [SpeechSplitter] 切出来的一致。
 */
private sealed interface Block {
    data class Heading(val eyebrow: String, val title: String) : Block
    data class Para(val text: String, val dropCap: Boolean = false) : Block
    data class Pull(val text: String) : Block
    data class Note(val text: String, val lines: Float) : Block
    data class Section(val number: String, val text: String) : Block
    data class Toc(val unused: Int = 0) : Block
}

/** 页里的一块，附带它在 `doc.blocks` 里的下标 —— 朗读高亮靠它定位。 */
private data class PageItem(
    val index: Int,
    val block: Block,
    /** 排版时量出来的高度（px）。[pageAtScroll] 要拿它把页码换算成像素。 */
    val topHeight: Int = 0,
)

private data class PageBlocks(val items: List<PageItem>)

private data class Pagination(
    val pages: List<PageBlocks>,
    /** 目录里每个章节块落在第几页（0 基）。 */
    val sectionPage: Map<Int, Int>,
    /** 每个正文块落在第几页（0 基）。朗读时翻页要用。 */
    val blockPage: Map<Int, Int>,
    /**
     * 每个正文块在「整篇文章」里的纵向起点（px）。
     *
     * 连续滚动下 `firstVisibleItemIndex` 本身不能当页码：屏幕高度是 2400px，
     * 一篇两页的文档滚到底时，视口顶端那一块仍然属于第 1 页 —— 于是页脚
     * 一直显示「第 1 页」。要拿到真实阅读位置，得把「已经滚过多少
     * 像素」算出来：块起点 - LazyListState.firstVisibleItemScrollOffset。
     */
    val blockTop: Map<Int, Int>,
    /** 全部正文的排版总高度（px），[pageAtScroll] 换算进度要用。 */
    val contentHeight: Int = 1,
    /** 一屏能放的高度（px）。 */
    val viewportHeight: Int = 1,
)

/**
 * 一个可朗读单元：某一块里的一段话。
 *
 * [blockIndex] 指回 `doc.blocks`，[range] 是**该块原文里的下标区间**，
 * 两者合起来就能定位要高亮的那几个字。
 */
private data class SpeechUnit(
    val blockIndex: Int,
    val range: IntRange,
    val text: String,
)

/**
 * 把纯文本整理成阅读器版块。
 *
 * 规则都来自排版常识，没有硬编码正文：
 * 1. 第一段如果是短句且不以句号结尾，当标题；否则用文件名；
 * 2. 独立成行且极短（≤ 14 字、不带标点）的段落是章节小标题，
 *    它们进入目录（Word 里用户的加粗小标题就是这个形态）；
 * 3. 60 字以内的正文段落升级成 pull quote；
 * 4. 以「」或冒号结尾的短行当说明条。
 */
private fun buildReaderDoc(text: String, displayName: String): ReaderDoc {
    // 段落分隔：DocumentText 把每个 </w:p> 换成**一个** \n，所以这里按单换行切；
    // 只按 \n{2,} 切的话整篇 Word 会塌成一块，分页就无从谈起。
    val paragraphs = text.split('\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    if (paragraphs.isEmpty()) return ReaderDoc(emptyList(), emptyList())

    val heading = pickHeading(paragraphs, displayName)
    val bodyStart = if (heading.inline) 1 else 0

    val blocks = ArrayList<Block>(paragraphs.size + 2)
    val toc = ArrayList<ReaderDoc.TocEntry>()

    blocks += Block.Heading(
        eyebrow = "CHAPTER " + chapterLabel(displayName, 1),
        title = heading.text,
    )

    var sectionNo = 0
    paragraphs.forEachIndexed { index, raw ->
        if (heading.inline && index == 0) return@forEachIndexed
        val body = raw.trim()
        if (body.isEmpty()) return@forEachIndexed

        if (isSectionHeading(body)) {
            sectionNo += 1
            toc += ReaderDoc.TocEntry(
                number = sectionNo.toString().padStart(2, '0'),
                title = body,
                blockIndex = blocks.size,
            )
            blocks += Block.Section(sectionNo.toString().padStart(2, '0'), body)
            return@forEachIndexed
        }

        blocks += when {
            isPullQuote(body) -> Block.Pull(body)
            isNoteLine(body) -> Block.Note(body, noteLines(body))
            else -> Block.Para(body, dropCap = index == bodyStart)
        }
    }

    if (toc.isNotEmpty()) blocks += Block.Toc()

    return ReaderDoc(blocks, toc)
}

/**
 * 把文档切成可朗读的单元：每个单元是一块正文里的一句话。
 *
 * 只读「有正文的块」—— 标题（Heading）和章节小标题（Section）也读，
 * 因为听书时没有章节标题会失去结构感；目录（Toc）不读，那是导航不是内容。
 *
 * 之所以要把 `blockIndex` 一并带着：高亮时要回到该块的原文上算区间，
 * 而不同块里出现同样的句子（比如"谢谢。"）是完全可能的。
 */
private fun speechUnits(doc: ReaderDoc): List<SpeechUnit> {
    val out = ArrayList<SpeechUnit>(doc.blocks.size * 3)
    doc.blocks.forEachIndexed { index, block ->
        val text = when (block) {
            is Block.Heading -> block.title
            is Block.Para -> block.text
            is Block.Pull -> block.text
            is Block.Section -> block.text
            is Block.Note -> block.text
            is Block.Toc -> null
        } ?: return@forEachIndexed

        SpeechSplitter.ranges(text).forEach { range ->
            val s = SpeechSplitter.slice(text, range)
            if (s.isNotEmpty()) out += SpeechUnit(index, range, s)
        }
    }
    return out
}

/**
 * 标题里的强调词加青柠下划线 —— 设计稿 `<u style="border-bottom:2px solid #C8FF3D">`。
 *
 * 挑法：取标题里第一个非虚词片段。中文标题往往 4–12 字，
 * 这里取前 2 个字最有把握；若标题以数字/英文开头则跳过前缀取后半段。
 */
private fun styledTitle(title: String): AnnotatedString = buildAnnotatedString {
    if (title.length <= 2) {
        withStyle(SpanStyle(color = Palette.Ember)) { append(title) }
        return@buildAnnotatedString
    }
    val prefixCut = if (title.firstOrNull()?.isDigit() == true) {
        title.indexOfFirst { !it.isDigit() && !it.isWhitespace() }.coerceAtLeast(0)
    } else 0
    val start = prefixCut.coerceIn(0, (title.length - 2).coerceAtLeast(0))
    val end = (start + 2).coerceAtMost(title.length)
    if (start > 0) append(title.substring(0, start))
    withStyle(
        SpanStyle(
            color = Palette.Ember,
            textDecoration = TextDecoration.Underline,
        )
    ) { append(title.substring(start, end)) }
    if (end < title.length) append(title.substring(end))
}

/**
 * 正文段落：首字下沉 + 引号短语微高亮。
 *
 * [highlight] 是相对于 `text` **原文**的下标区间（朗读进行到的那一句），
 * 会叠一层青柠底色。
 *
 * 下标换算要注意：首字下沉会在原文第 0 个字后面插一个空格，
 * 所以原文下标 i（i ≥ 1）在生成的串里是 i+1。这里不用记偏移量，
 * 而是把整段按「首字 / 空格 / 正文」三段拼，每段内部再按相对位置切，
 * 换算关系就在局部一目了然。
 */
private fun styledPara(
    text: String,
    dropCap: Boolean,
    highlight: IntRange? = null,
): AnnotatedString = buildAnnotatedString {
    val base = SpanStyle(color = Palette.TextPrimary.copy(alpha = 0.9f))
    val mark = SpanStyle(color = Palette.Canvas, background = Palette.Ember)

    /** 把原文 [from, until) 这一段按普通/高亮两色追加进去。 */
    fun emit(from: Int, until: Int) {
        if (from >= until) return
        if (highlight == null) {
            withStyle(base) { append(text.substring(from, until)) }
            return
        }
        val a = highlight.first.coerceIn(from, until)
        val b = (highlight.last + 1).coerceIn(a, until)
        if (a > from) withStyle(base) { append(text.substring(from, a)) }
        if (b > a) withStyle(mark) { append(text.substring(a, b)) }
        if (until > b) withStyle(base) { append(text.substring(b, until)) }
    }

    if (dropCap && text.isNotEmpty()) {
        // 首字：31px 无衬线加粗、青柠色。用 inline SpanStyle 抬高首行行盒，
        // 之后的行自然回到左边界 —— 这是 Compose 里最接近 float:left 的做法。
        val capStyle = SpanStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 31.sp,
            letterSpacing = (-0.04f).em,
            color = Palette.Ember,
        )
        if (highlight != null && highlight.first <= 0) {
            withStyle(capStyle.plus(mark)) { append(text.substring(0, 1)) }
        } else {
            withStyle(capStyle) { append(text.substring(0, 1)) }
        }
        append(" ")
        emit(1, text.length)
    } else {
        emit(0, text.length)
    }
}

private fun styledPull(text: String, highlight: IntRange? = null): AnnotatedString =
    buildAnnotatedString {
        if (highlight == null) {
            append(text)
            return@buildAnnotatedString
        }
        val a = highlight.first.coerceIn(0, text.length)
        val b = (highlight.last + 1).coerceIn(a, text.length)
        append(text.substring(0, a))
        if (b > a) {
            withStyle(SpanStyle(color = Palette.Canvas, background = Palette.Ember)) {
                append(text.substring(a, b))
            }
        }
        append(text.substring(b))
    }

/** 说明条的行数：用于给左侧青柠竖线定高。 */
private fun noteLines(text: String): Float =
    ((text.length / 26).coerceAtLeast(1)).toFloat()

/** 章节小标题：极短、不以句号结尾、不像列表项。 */
private fun isSectionHeading(text: String): Boolean {
    if (text.length > 14) return false
    if (text.endsWith("。") || text.endsWith(".") || text.endsWith("，") || text.endsWith("；")) return false
    if (text.startsWith("·") || text.startsWith("-") || text.startsWith("—")) return false
    if (text.any { it.isDigit() } && text.length <= 2) return false
    return true
}

/** 以冒号结尾、或整句是括注的短行，当说明条。 */
private fun isNoteLine(text: String): Boolean {
    if (text.length > 40) return false
    return text.startsWith("注：") || text.startsWith("说明：") || text.startsWith("提示：")
}

/**
 * 短段落走"引言"排版：60 字以内、不是列表项。
 */
private fun isPullQuote(text: String): Boolean {
    if (text.length > 60) return false
    if (text.endsWith("：") || text.endsWith(":")) return false
    if (text.startsWith("·") || text.startsWith("-") || text.startsWith("—")) return false
    if (text.firstOrNull()?.isDigit() == true && !text.startsWith("「")) {
        val head = text.takeWhile { it.isDigit() || it == '.' || it == '、' || it == ')' }
        if (head.isNotEmpty() && head.length <= 4) return false
    }
    return true
}

private data class Heading(val text: String, val inline: Boolean)

private fun pickHeading(paragraphs: List<String>, name: String): Heading {
    val first = paragraphs.firstOrNull()?.trim().orEmpty()
    val looksLikeHeading = first.isNotEmpty() &&
        first.length <= 40 &&
        !first.endsWith("。") &&
        !first.endsWith(".") &&
        !first.endsWith("：")
    if (looksLikeHeading) return Heading(first, inline = true)

    val fallback = name.substringBeforeLast('.').trim().ifEmpty { name.trim() }
    return Heading(fallback, inline = false)
}

/**
 * 章号。
 *
 * 不能用文件名前缀的数字（"00 产品设计原则.docx" → CHAPTER 00），
 * 那个数字是**排序前缀**而不是章号，念出来是"第零章"，很怪。
 * 文档标题块固定是第 01 章；小节序号在目录里另编。
 */
private fun chapterLabel(name: String, fallback: Int): String =
    fallback.toString().padStart(2, '0')

/* ───────────────────── 分页 ───────────────────── */

/**
 * 真分页：按当前版面宽度测量每一块的高度，再按可用高度贪心装箱。
 *
 * 页码必须是页序号，和用户看到的东西一一对应。不能拿 LazyColumn 的
 * firstVisibleItemIndex 当页码：那个索引一屏只走 0→1，页码会恒为 0，
 * 表现出来就是"永远从第一页开始"。
 */
private fun paginate(
    doc: ReaderDoc,
    measurer: androidx.compose.ui.text.TextMeasurer,
    widthPx: Int,
    heightPx: Int,
    density: androidx.compose.ui.unit.Density,
): Pagination {
    val pages = ArrayList<PageBlocks>()
    val current = ArrayList<PageItem>()
    var used = 0

    fun flush() {
        if (current.isNotEmpty()) {
            pages += PageBlocks(current.toList())
            current.clear()
        }
        used = 0
    }

    val tocHeight = if (doc.toc.isNotEmpty()) {
        measureTocHeight(doc.toc.size, density)
    } else 0

    doc.blocks.forEachIndexed { index, block ->
        if (block is Block.Toc) return@forEachIndexed

        val h = measureBlockHeight(block, measurer, widthPx, density)

        if (used + h > heightPx && current.isNotEmpty()) {
            flush()
        }
        current += PageItem(index, block, h)
        used += h
    }

    // 目录：若能塞进最后一页就塞，否则单独开一页（目录独占页脚上方）
    if (doc.toc.isNotEmpty()) {
        val remaining = heightPx - used
        if (current.isEmpty() || remaining < tocHeight + 12) flush()
        current += PageItem(-1, Block.Toc(), tocHeight)
    }

    flush()
    if (pages.isEmpty()) pages += PageBlocks(listOf(PageItem(-1, Block.Toc(), tocHeight)))

    // 每个块落在第几页：目录高亮要用（章节块的下标），朗读翻页也要用（任意块）。
    val blockTop = HashMap<Int, Int>()
    var top = 0
    pages.forEach { page ->
        page.items.forEach { item ->
            if (item.index >= 0) blockTop[item.index] = top
            top += measureBlockHeight(item.block, measurer, widthPx, density)
        }
    }

    val blockPage = HashMap<Int, Int>()
    pages.forEachIndexed { pageIndex, page ->
        page.items.forEach { item ->
            if (item.index >= 0 && item.index !in blockPage) blockPage[item.index] = pageIndex
        }
    }
    val sectionPage = HashMap<Int, Int>()
    doc.toc.forEach { entry ->
        blockPage[entry.blockIndex]?.let { sectionPage[entry.blockIndex] = it }
    }

    val contentHeight = pages.sumOf { pg -> pg.items.sumOf { it.topHeight } }
    return Pagination(pages, sectionPage, blockPage, blockTop, contentHeight, heightPx)
}

private fun measureTocHeight(entryCount: Int, density: androidx.compose.ui.unit.Density): Int =
    with(density) {
        (1 + 9 + 12 + 7 + entryCount * 19 + 4).dp.roundToPx()
    }

private fun measureBlockHeight(
    block: Block,
    measurer: androidx.compose.ui.text.TextMeasurer,
    widthPx: Int,
    density: androidx.compose.ui.unit.Density,
): Int {
    fun textHeight(text: AnnotatedString, style: TextStyle): Int =
        measurer.measure(
            text = text,
            style = style,
            constraints = Constraints(maxWidth = widthPx),
        ).size.height

    return with(density) {
        when (block) {
            is Block.Heading -> {
                val kickerH = (KickerSize.value * 1.2f).dp.roundToPx()
                val titleH = measurer.measure(
                    text = block.title,
                    style = TitleStyle,
                    constraints = Constraints(maxWidth = (widthPx * 0.9f).toInt()),
                ).size.height
                kickerH + 12.dp.roundToPx() + titleH + 14.dp.roundToPx() +
                    1.dp.roundToPx() + 12.dp.roundToPx()
            }
            is Block.Para -> textHeight(AnnotatedString(block.text), ParaStyle) + 10.dp.roundToPx()
            is Block.Pull -> textHeight(AnnotatedString(block.text), PullStyle) +
                (4 + 1 + 11 + 11 + 1 + 11).dp.roundToPx()
            is Block.Note -> textHeight(AnnotatedString(block.text), NoteStyle) +
                (2 + 8).dp.roundToPx()
            is Block.Section -> (16 + 7).dp.roundToPx() + (10.sp.value * 1.4f).dp.roundToPx()
            is Block.Toc -> measureTocHeight(0, density)
        }
    }
}
