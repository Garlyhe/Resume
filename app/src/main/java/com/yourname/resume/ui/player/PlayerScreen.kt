package com.yourname.resume.ui.player

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.East
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.yourname.resume.playback.PlayerUiState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.yourname.resume.ui.components.DotsMenuButton
import com.yourname.resume.ui.components.ChevronBack
import com.yourname.resume.ui.components.ChevronFacing
import com.yourname.resume.ui.components.clickableNoRipple
import com.yourname.resume.ui.components.formatDuration
import com.yourname.resume.ui.components.pressScale
import com.yourname.resume.ui.theme.Layout
import com.yourname.resume.ui.theme.Palette
import kotlin.math.abs

/*
 * 播放页 · Card Flow（卡片流）
 *
 * 和别的页面同一套卡片语言：圆角块、1px 描边、信息压在卡里而不是散在空气中。
 * 不用"巨字 + 细线 + 大留白"的排版，而是给一个明确的焦点物件：
 * 一张 216dp 的青柠光斑封面卡，四周留出可数的间距节奏 ——
 * 20dp 标题、20dp 进度、24dp 三个按钮、7dp 一排状态块。
 *
 * 手势：
 * · 左侧上下滑 → 亮度
 * · 右侧上下滑 → 音量
 * · 横向滑    → 快进快退（松手才 seek）
 * · 双击      → 暂停/继续
 */
@Composable
fun PlayerScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSetVolume: (Float) -> Unit,
    onSetBrightness: (Float) -> Unit,
    onOpenOptions: () -> Unit,
    onToggleFullscreen: () -> Unit,
    videoContent: @Composable () -> Unit,
) {
    var controlsVisible by remember { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }
    var gestureHint by remember { mutableStateOf<GestureHint?>(null) }
    var brightness by remember { mutableFloatStateOf(1f) }

    // 横屏时布局要换一套：封面缩小、底部表情块收起，
    // 否则 216dp 的方形封面加整排控件在高度只有 ~400dp 的横屏里会被裁掉。
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // 平板判定与首页共用同一套阈值（Adaptive.kt）。
    // 用「短边 ≥ 600dp」而不是 orientation：平板横过来以后仍该按平板排版。
    val isTablet = minOf(configuration.screenWidthDp, configuration.screenHeightDp) >= 600

    val displayPositionMs = if (isScrubbing) scrubPosition.toLong() else state.positionMs
    val itemName = state.currentItem?.displayName ?: ""
    // 大标题显示去扩展名的名字，扩展名只在「分享 / 交给系统打开」这类场景露出。
    val itemTitle = displayTitle(itemName)

    BoxWithConstraints(Modifier.fillMaxSize().background(Palette.Canvas)) {

        /*
         * 封面尺寸分级：基准 216dp，平板放大到 300dp，横屏压到 168dp；
         * 最后再按可用高度做一次收敛 —— 矮屏（横屏手机、分屏）上宁可把封面
         * 缩一点，也不能让播放键被切掉。
         *
         * 封面预算不能写死固定预留 —— BoxWithConstraints 的 maxHeight 是**整窗高**，
         * 而下面那个 Column 又加了 statusBarsPadding + navigationBarsPadding
         * （合计 ~72dp），真正能用的比 maxHeight 少这么多。
         *
         * 横屏手机（1080×2400 转 2400×1080）：maxHeight ≈ 411dp，
         * 扣掉系统栏后只有 ~339dp。若写着固定 252dp 预留，只留出 87dp 给封面，
         * 而封面被 coerceAtLeast(96dp) 兜到 96dp —— 于是内容超出 24dp，
         * Compose 的权重只分配"剩余"空间、内容本身压不下去，TransportRow 会被
         * 推出屏幕底边（下界正好落在屏高上）。
         *
         * 所以算法是：
         *   1. 可用高度 = 整窗高 - 系统栏内边距；
         *   2. 把"除封面以外的固定占位"按字号比例算出来（标题/副行/时间三行
         *      文字会随 fontScale 变化，1.3 倍时多出约 24dp）；
         *   3. 剩下的全部给封面，下限 72dp —— 低于这个尺寸封面已经认不出是
         *      什么了，宁可接受一点点裁切。
         */
        val sysBars = WindowInsets.systemBars
        val density = LocalDensity.current
        val insetTopDp = with(density) { sysBars.getTop(this).toDp() }
        val insetBottomDp = with(density) { sysBars.getBottom(this).toDp() }
        val availableHeight = (maxHeight - insetTopDp - insetBottomDp).coerceAtLeast(140.dp)
        val fontScale = density.fontScale

        val baseCover = when {
            isLandscape -> if (isTablet) 208.dp else 168.dp
            isTablet -> 300.dp
            else -> 216.dp
        }
        /* 固定占位（不含封面、不含顶栏）= 各段间距 + 三行文字 + 进度条 + 三键。
         * 拆成「不随字号变的部分」和「随字号变的部分」，字放大时占位同步变大 ——
         * 否则 fontScale 1.3 时三行文字多出近 24dp，又会被挤出屏幕。
         *
         * 竖屏  : 20+8+20+8+24 间距 = 80，进度条 22，三键 70 → 172dp
         * 横屏  : 14+8+14+8+16 间距 = 60，进度条 22，三键 70 → 152dp
         */
        val chromeNoCover = if (isLandscape) 152.dp else 172.dp
        val chromeText = 48.dp * fontScale
        // 顶栏固定 44dp，也在总预算里
        val chrome = 44.dp + chromeNoCover + chromeText + 12.dp

        /*
         * 封面吃掉多余的竖向空间。
         *
         * 若封面在手机竖屏写死 216dp，2400px 的机器上算下来整块内容只占
         * 约 570dp，剩下的 380dp 由「上 0.8 权重 : 下 1.0 权重」分摊 ——
         * 三键底下就会留出约 217dp 的空白。
         * 屏幕越高这块空白越大，而且因为权重不对称，空白还全堆在下方，
         * 看起来像"界面没铺满"而不是"版式留白"。
         *
         * 因此让封面按可用预算长到最多 300dp 去吸收这部分空间；剩下的
         * 少量余量再由上下权重平分（见下方 Spacer）。横屏和平板不参与 ——
         * 它们的封面本来就按可用高度收敛过，再放大只会挤压三键。
         */
        val coverBudget = (availableHeight - chrome).coerceAtLeast(72.dp)
        val idealCover = when {
            isLandscape || isTablet -> baseCover
            else -> minOf(300.dp, coverBudget * 0.62f)
        }
        val coverSize = minOf(idealCover, coverBudget)

        // 顶栏固定占 44dp：显隐只做淡入淡出，内容不跟着上下跳。
        // 这里用 alpha 动画而不是 AnimatedVisibility —— 顶栏包在 Box 里，
        // 隐式受体是 BoxScope，会撞上 ColumnScope.AnimatedVisibility 的重载解析。
        val topBarAlpha by animateFloatAsState(
            targetValue = if (controlsVisible) 1f else 0f,
            animationSpec = tween(if (controlsVisible) 180 else 160),
            label = "topBarAlpha",
        )

        /*
         * 手势层是一份 Modifier，视频态贴在"画面区域"上、音频态贴在整屏上。
         * 抽出来共用，是为了视频态的手势不会漏到下面的控制台上 ——
         * 否则在进度条上左右滑会连带快进，在播放键上上下滑会改音量。
         */
        val gestureLayer = Modifier.playerGestures(
            durationMs = state.durationMs,
            positionMs = state.positionMs,
            onToggleControls = {
                controlsVisible = !controlsVisible
                gestureHint = null
            },
            onTogglePlay = onTogglePlay,
            onBrightnessDelta = { delta ->
                brightness = (brightness + delta).coerceIn(0f, 1f)
                onSetBrightness(brightness)
                gestureHint = GestureHint.Brightness(brightness)
            },
            onVolumeDelta = { delta ->
                val v = (state.volume + delta).coerceIn(0f, 1f)
                onSetVolume(v)
                gestureHint = GestureHint.Volume(v)
            },
            onScrubStart = {
                isScrubbing = true
                scrubPosition = state.positionMs.toFloat()
            },
            onScrubChange = { position, delta ->
                scrubPosition = position
                gestureHint = GestureHint.Seek(position.toLong(), delta)
            },
            onScrubEnd = {
                onSeekTo(scrubPosition.toLong())
                isScrubbing = false
                gestureHint = null
            },
            onGestureEnd = { gestureHint = null },
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                PlayerTopBar(
                    isVideo = state.isVideo,
                    isLandscape = isLandscape,
                    onBack = onBack,
                    onOpenOptions = onOpenOptions,
                    onToggleFullscreen = onToggleFullscreen,
                    modifier = Modifier.graphicsLayer { this.alpha = topBarAlpha },
                )
            }

            if (state.isVideo) {
                /*
                 * 视频态 · 画面上 / 控制台下，两块永不重叠。
                 *
                 * 控制台最容易犯的错是浮在画面之上：叠层挪到底部也只是把遮挡
                 * 从中央换到下方，字还是压在画上。这里把它们**移出画面**：
                 * 画面独占上方 weight(1f) 的区域，控制台在它下面自成一区；
                 * 点画面收起控制台时画面随之长高。
                 */
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(
                            start = if (isLandscape) 0.dp else 10.dp,
                            end = if (isLandscape) 0.dp else 10.dp,
                            top = 2.dp,
                        ),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(if (isLandscape) 0.dp else 12.dp))
                            .background(Color.Black)
                    ) {
                        videoContent()

                        Box(Modifier.fillMaxSize().then(gestureLayer))

                        GestureHintOverlay(
                            hint = gestureHint,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .widthIn(max = Layout.MaxPlayerControlsWidth)
                                .padding(
                                    horizontal = if (isLandscape) 18.dp else 26.dp,
                                    vertical = if (isLandscape) 4.dp else 8.dp,
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            VideoMetaAndTransport(
                                state = state,
                                itemName = itemTitle,
                                isLandscape = isLandscape,
                                displayPositionMs = displayPositionMs,
                                isScrubbing = isScrubbing,
                                scrubPosition = scrubPosition,
                                onScrub = {
                                    isScrubbing = true
                                    scrubPosition = it
                                },
                                onCommit = {
                                    onSeekTo(scrubPosition.toLong())
                                    isScrubbing = false
                                },
                                onPrevious = onPrevious,
                                onTogglePlay = onTogglePlay,
                                onNext = onNext,
                            )
                        }
                    }
                }
            } else {
                /*
                 * 音频态：封面 + 控制台居中。
                 *
                 * 不能无条件用「两个 Spacer(weight) 夹住内容」—— 权重只分配
                 * **剩余**空间，内容固有高度超过可用高度时两个权重都被压成 0，
                 * 内容并不会跟着缩小，于是最后一行（三键）被顶出屏幕。
                 * 横屏 1080px 高：三键会正好顶到屏幕下界，只露出一点点。
                 *
                 * 因此分两种情况：
                 * · 放得下 → 用权重居中（竖屏绝大多数场景）；
                 * · 放不下 → 关掉权重、改用 verticalScroll，内容变成可滚动，
                 *   三键一定够得着。
                 *
                 * 注意：因为上面 coverSize 已经被压到 coverBudget 以内，正常
                 * 情况下 fitsWithoutScroll 恒为 true。这条滚动分支只在
                 * 「可用高度小到连 72dp 的封面预算都撑不住」时才会走（分屏、
                 * 极窄横屏），是兜底而不是主路径 —— 真正保证横屏不被裁的，是上面
                 * 重算 reserve + 收缩封面的那段。
                 */
                val fitsWithoutScroll = coverSize <= (availableHeight - chrome).coerceAtLeast(0.dp)
                val audioScroll = rememberScrollState()

                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(gestureLayer),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        Modifier
                            .widthIn(max = Layout.MaxPlayerControlsWidth)
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .then(
                                if (fitsWithoutScroll) Modifier
                                else Modifier.verticalScroll(audioScroll)
                            )
                            .padding(horizontal = if (isLandscape) 18.dp else 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (fitsWithoutScroll) {
                            // 上下权重取 1:1 —— 封面吸收掉大部分余量之后，
                            // 剩下的几十 dp 若按 0.8:1 分摊会让整块内容略微偏上，
                            // 看起来没居中对齐。等分才是真居中。
                            Spacer(Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.height(if (isLandscape) 8.dp else 16.dp))
                        }

                        CoverArt(
                            name = itemName,
                            index = state.queueIndex + 1,
                            size = coverSize,
                        )

                        Spacer(Modifier.height(if (isLandscape) 14.dp else 20.dp))

                        // 标题：17sp Bold，单行省略，去扩展名。
                        Text(
                            text = itemTitle,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.025f).em,
                            color = Palette.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // 副行：队列序号 · 文件名 · 时长
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = queueSubtitle(state),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.5.sp,
                            letterSpacing = 0.14.em,
                            color = Palette.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Spacer(Modifier.height(if (isLandscape) 14.dp else 20.dp))

                        // 进度：上行时间，下行胶囊
                        TimeRow(
                            positionMs = displayPositionMs,
                            durationMs = state.durationMs,
                        )
                        Spacer(Modifier.height(8.dp))

                        CapsuleScrubber(
                            positionMs = displayPositionMs,
                            durationMs = state.durationMs,
                            isScrubbing = isScrubbing,
                            onScrub = {
                                isScrubbing = true
                                scrubPosition = it
                            },
                            onCommit = {
                                onSeekTo(scrubPosition.toLong())
                                isScrubbing = false
                            },
                        )

                        Spacer(Modifier.height(if (isLandscape) 16.dp else 24.dp))

                        TransportRow(
                            isPlaying = state.isPlaying,
                            isBuffering = state.isBuffering,
                            hasPrev = state.hasPrev,
                            hasNext = state.hasNext,
                            onPrevious = onPrevious,
                            onTogglePlay = onTogglePlay,
                            onNext = onNext,
                        )

                        // 音频态：底部权重把封面+控制台整体上推居中。
                        // 可滚分支里不能用 weight（scrollable 的 Column 高度是无限的，
                        // 权重会直接抛 IllegalStateException），改用固定尾距。
                        if (fitsWithoutScroll) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.height(if (isLandscape) 12.dp else 24.dp))
                        }
                    }

                    GestureHintOverlay(
                        hint = gestureHint,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        }

        // ── 错误提示：一条细边，不用大色块 ─────────────────────
        state.error?.let { err ->
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Palette.Danger.copy(alpha = 0.16f))
                    .border(1.dp, Palette.Danger.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    err,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Palette.Danger,
                )
            }
        }
    }
}
/* ───────────────────── 视频态控制台 ───────────────────── */

/**
 * 去掉扩展名的显示名。
 *
 * 播放页大标题若直接拿 `displayName`，最大的一行字会是 `10 结语.wav` ——
 * 而正上方封面卡里同一首歌写的是 `CHAPTER 06 / 结语`。同一屏两种写法，
 * 是设计上的自相矛盾。标题是给人读的，扩展名是给系统认的：
 * 只有"最近使用/详情/交给系统打开"这类场景才需要全名。
 *
 * 只砍最后一个点之后的部分，且要求长度像真扩展名（<= 5 且全是字母数字），
 * 否则 `2024.10 会议` 这种文件名会被误伤成 `2024`。
 */
internal fun displayTitle(name: String): String {
    val base = name.trim()
    val dot = base.lastIndexOf('.')
    if (dot <= 0 || dot == base.lastIndex) return base
    val ext = base.substring(dot + 1)
    if (ext.length > 5 || ext.any { !it.isLetterOrDigit() }) return base
    return base.substring(0, dot).ifBlank { base }
}

/**
 * 副行文案：队列序号 · 时长。
 *
 * 不拼文件名：标题就在它正上方 —— `1 / 6 · 10 结语.wav · 0:05` 里真正有用的
 * 只有 `1 / 6` 和 `0:05`，中间那段是把上一行重抄一次，白占一行的信息密度。
 * 文件名交给标题和封面卡，副行只留"在队列里的位置"和"这首歌多长"。
 *
 * 时长未知（0）时不追加 —— 否则会出现 `1 / 6 · 0:00`，
 * 那比不写更糟：它看起来像"这首歌是 0 秒"。
 */
private fun queueSubtitle(state: PlayerUiState): String = buildString {
    if (state.queueSize > 1) {
        append(state.queueIndex + 1).append(" / ").append(state.queueSize)
    }
    if (state.durationMs > 0) {
        if (isNotEmpty()) append(" · ")
        append(formatDuration(state.durationMs))
    }
}.ifBlank { "正在播放" }

/**
 * 时间行：左「已播」青柠，右「剩余」灰。
 *
 * 剩余时间不能无条件拼 `"−" + formatDuration(durationMs - positionMs)`：
 * 播到最后、或者 duration 还没解析出来时，屏幕上会挂着一个 `−0:00` ——
 * 一个负号加一个零时长，读起来像"还剩负零秒"，是纯粹的视觉噪音。
 * 所以剩余为 0 时不显示负号，直接 `0:00`。
 */
@Composable
private fun TimeRow(positionMs: Long, durationMs: Long) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatDuration(positionMs),
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.06.em,
            color = Palette.Ember,
        )
        Spacer(Modifier.weight(1f))
        val remaining = (durationMs - positionMs).coerceAtLeast(0L)
        Text(
            // 只有真的还剩时间才配得上那个负号。
            text = (if (remaining > 0) "−" else "") + formatDuration(remaining),
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            letterSpacing = 0.06.em,
            color = Palette.TextTertiary,
        )
    }
}

/**
 * 视频态控制台的内容。
 *
 * 它不住在画面里，所以不透明、不需要靠渐变保证可读性 ——
 * 这也让字不必再靠半透明压暗来托底。
 */
@Composable
private fun VideoMetaAndTransport(
    state: PlayerUiState,
    itemName: String,
    isLandscape: Boolean,
    displayPositionMs: Long,
    isScrubbing: Boolean,
    scrubPosition: Float,
    onScrub: (Float) -> Unit,
    onCommit: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    Text(
        text = itemName,
        fontSize = if (isLandscape) 14.sp else 17.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.025f).em,
        color = Palette.TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )

    // 横屏高度只有 ~400dp：副行是"可以等横屏之外再给"的信息，先收起来。
    if (!isLandscape) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = queueSubtitle(state),
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            letterSpacing = 0.14.em,
            color = Palette.TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Spacer(Modifier.height(if (isLandscape) 8.dp else 12.dp))

    TimeRow(positionMs = displayPositionMs, durationMs = state.durationMs)
    Spacer(Modifier.height(8.dp))

    CapsuleScrubber(
        positionMs = displayPositionMs,
        durationMs = state.durationMs,
        isScrubbing = isScrubbing,
        onScrub = onScrub,
        onCommit = onCommit,
    )

    Spacer(Modifier.height(if (isLandscape) 8.dp else 14.dp))

    TransportRow(
        isPlaying = state.isPlaying,
        isBuffering = state.isBuffering,
        hasPrev = state.hasPrev,
        hasNext = state.hasNext,
        onPrevious = onPrevious,
        onTogglePlay = onTogglePlay,
        onNext = onNext,
    )
}

/* ───────────────────── 手势 ───────────────────── */

/**
 * 播放页手势层。
 *
 * 双击播放/暂停、单击收放控件、左半上下滑调亮度、右半调音量、横滑快进，
 * 松手才真正 seek —— 视频态和音频态用同一份实现，只是贴在不同的区域上。
 */
private fun Modifier.playerGestures(
    durationMs: Long,
    positionMs: Long,
    onToggleControls: () -> Unit,
    onTogglePlay: () -> Unit,
    onBrightnessDelta: (Float) -> Unit,
    onVolumeDelta: (Float) -> Unit,
    onScrubStart: () -> Unit,
    onScrubChange: (positionMs: Float, deltaMs: Long) -> Unit,
    onScrubEnd: () -> Unit,
    onGestureEnd: () -> Unit,
): Modifier = this
    .pointerInput(Unit) {
        detectTapGestures(
            onTap = { onToggleControls() },
            onDoubleTap = { onTogglePlay() },
        )
    }
    .pointerInput(Unit) {
        // 纵向：左亮度 / 右音量
        var mode: DragMode? = null
        detectVerticalDragGestures(
            onDragStart = { offset ->
                mode = if (offset.x < size.width / 2f) DragMode.BRIGHTNESS else DragMode.VOLUME
            },
            onDragEnd = {
                mode = null
                onGestureEnd()
            },
            onDragCancel = {
                mode = null
                onGestureEnd()
            },
        ) { change, dragAmount ->
            change.consume()
            val delta = -dragAmount / size.height
            when (mode) {
                DragMode.BRIGHTNESS -> onBrightnessDelta(delta)
                DragMode.VOLUME -> onVolumeDelta(delta)
                else -> Unit
            }
        }
    }
    .pointerInput(durationMs) {
        // 横向：快进快退，松手才真正 seek。整屏宽约等于 90 秒。
        var accumulated = 0f
        detectHorizontalDragGestures(
            onDragStart = {
                accumulated = 0f
                onScrubStart()
            },
            onDragEnd = { onScrubEnd() },
            onDragCancel = { onGestureEnd() },
        ) { change, dragAmount ->
            change.consume()
            accumulated += dragAmount
            val deltaMs = (accumulated / size.width) * 90_000f
            val target = (positionMs + deltaMs).coerceIn(0f, durationMs.toFloat())
            onScrubChange(target, deltaMs.toLong())
        }
    }

/**
 * 手势提示浮层。
 *
 * 单独抽出来是为了避开作用域重载：它被两处调用，其中一处在 Column 里的 Box 内，
 * 隐式受体是 ColumnScope，直接写 AnimatedVisibility 会解析到
 * ColumnScope.AnimatedVisibility 并报 "cannot be called in this context"。
 */
@Composable
private fun GestureHintOverlay(
    hint: GestureHint?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = hint != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        hint?.let { GestureHintPill(it) }
    }
}

/** 手势提示：亮度 / 音量 / 快进，一颗半透明黑胶囊。 */
@Composable
private fun GestureHintPill(hint: GestureHint) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.78f))
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (hint) {
            is GestureHint.Brightness -> {
                Icon(
                    Icons.Rounded.Brightness6,
                    contentDescription = null,
                    tint = Palette.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
                HintText("${(hint.value * 100).toInt()}%", Palette.TextPrimary)
            }
            is GestureHint.Volume -> {
                HintText("音量 ${(hint.value * 100).toInt()}%", Palette.TextPrimary)
            }
            is GestureHint.Seek -> {
                val sign = if (hint.deltaMs >= 0) "+" else "−"
                HintText("$sign${formatDuration(abs(hint.deltaMs))}", Palette.Ember)
                HintText(formatDuration(hint.targetMs), Palette.TextTertiary)
            }
        }
    }
}
/* ───────────────────────── 顶栏 ───────────────────────── */

@Composable
private fun PlayerTopBar(
    isVideo: Boolean,
    isLandscape: Boolean,
    onBack: () -> Unit,
    onOpenOptions: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 20.dp)
    ) {
        HeadButton(
            icon = null,
            label = "返回",
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            // 1.4px 圆头描边 chevron，不是 Material 实心箭头
            ChevronBack(
                modifier = Modifier.size(16.dp, 12.dp),
                tint = Palette.TextPrimary,
            )
        }

        Text(
            text = "正在播放",
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.24.em,
            color = Palette.TextTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center),
        )

        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 视频态才有全屏 —— 设计稿的播放器屏是音频态，没有这个按钮；
            // 但播放器是全屏路由，砍掉全屏会丢掉视频唯一的退出通道。
            if (isVideo) {
                HeadButton(
                    icon = if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    label = if (isLandscape) "退出全屏" else "全屏",
                    onClick = onToggleFullscreen,
                )
                Spacer(Modifier.width(8.dp))
            }
            DotsMenuButton(
                label = "更多",
                onClick = onOpenOptions,
                tint = Palette.TextSecondary,
            )
        }
    }
}

/** 26dp 圆形头部按钮：SurfaceHigh 底 + 按压缩放。 */
@Composable
private fun HeadButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Palette.TextPrimary,
    content: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    // 自绘图标（content 非空）没有 Icon 的 contentDescription，得手动补一个，
    // 否则无障碍和 UI 测试都找不到这个按钮。
    val a11y = if (content != null) {
        Modifier.semantics { contentDescription = label }
    } else {
        Modifier
    }
    Box(
        modifier
            .size(26.dp)
            .pressScale(interaction, pressedScale = 0.88f)
            .clip(CircleShape)
            .background(Palette.SurfaceHigh)
            .clickableNoRipple(interactionSource = interaction, onClick = onClick)
            .then(a11y),
        contentAlignment = Alignment.Center,
    ) {
        if (content != null) {
            content()
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/* ───────────────────────── 封面 ───────────────────────── */

/**
 * 216dp 封面卡：三层渐变叠出来的光斑方块。
 *
 * 顺序不能反 —— 底层是 158° 的深色线性渐变（#2C2C3A → #16161E → #0C0C11），
 * 上面压两个径向光斑：右上角青柠（18% 实心，44% 收干净）、左下角紫
 * （55% 透明度，26% 实心，58% 收干净）。光斑边缘用多段 colorStops 硬切，
 * 而不是两个色标线性过渡，否则中间会多出一圈脏灰。
 *
 * 外发光两层：黑色 26dp 投影给体积，青柠 spotColor 给一圈边光。
 */
@Composable
private fun CoverArt(
    name: String,
    index: Int,
    size: Dp,
) {
    val shape = RoundedCornerShape(32.dp)
    // 序号字号跟着封面缩放，横屏压缩时不会顶出画面
    val glyphScale = (size.value / 216f).coerceIn(0.55f, 1.5f)
    val digits = index.toString().padStart(2, '0')

    Box(
        modifier = Modifier
            .size(size + 32.dp)
            .offset(y = (-16).dp),
        contentAlignment = Alignment.Center,
    ) {
        // 青柠光晕：一圈落在封面外缘附近的软光
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        0.56f to Color.Transparent,
                        0.74f to Palette.Ember.copy(alpha = 0.26f),
                        1f to Color.Transparent,
                    ),
                    center = center,
                    radius = r,
                ),
                radius = r,
                center = center,
            )
        }

        Box(
            Modifier
                .size(size)
                .shadow(26.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .shadow(
                    22.dp,
                    shape,
                    ambientColor = Palette.Ember.copy(alpha = 0.18f),
                    spotColor = Palette.Ember.copy(alpha = 0.34f),
                )
                .clip(shape)
                .background(coverBaseBrush())
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = this.size.width
                val h = this.size.height

                // 右上青柠光斑：circle at 72% 22%
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Palette.Ember,
                            0.18f to Palette.Ember,
                            0.44f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                        center = Offset(w * 0.72f, h * 0.22f),
                        radius = w * 1.06f,
                    ),
                    center = Offset(w * 0.72f, h * 0.22f),
                    radius = w * 1.06f,
                )

                // 左下紫光斑：circle at 22% 84%
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Palette.Violet.copy(alpha = 0.55f),
                            0.26f to Palette.Violet.copy(alpha = 0.55f),
                            0.58f to Color.Transparent,
                            1f to Color.Transparent,
                        ),
                        center = Offset(w * 0.22f, h * 0.84f),
                        radius = w * 1.146f,
                    ),
                    center = Offset(w * 0.22f, h * 0.84f),
                    radius = w * 1.146f,
                )
            }

            // 左上角类型角标
            Text(
                text = "CHAPTER " + digits,
                fontFamily = FontFamily.Monospace,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.24.em,
                color = Color.White.copy(alpha = 0.45f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 14.dp),
            )

            // 正中央两位序号
            Text(
                text = digits,
                fontSize = (56f * glyphScale).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.06f).em,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )

            // 左下副名：取文件名里的章节名
            Text(
                text = chapterSubtitle(name),
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                letterSpacing = 0.18.em,
                color = Color.White.copy(alpha = 0.38f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 16.dp, bottom = 13.dp),
            )
        }
    }
}

/**
 * 封面底层线性渐变：CSS `linear-gradient(158deg, #2C2C3A, #16161E 56%, #0C0C11)`。
 *
 * Compose 的 linearGradient 只认起点/终点，所以把 158° 换算成方向向量
 * （sin158°, -cos158°）再按渐变线长度展开，避免用固定角点近似后
 * 在非正方形封面（平板放大）上出现色带偏移。
 */
private fun coverBaseBrush(): Brush {
    val deg = 158.0 * Math.PI / 180.0
    val dirX = Math.sin(deg).toFloat()
    val dirY = (-Math.cos(deg)).toFloat()
    // 归一化后按单位盒处理：中心 0.5,0.5，半长取 |dx|+|dy| 的一半
    val half = 0.5f * (abs(dirX) + abs(dirY))
    val start = Offset(0.5f - dirX * half, 0.5f - dirY * half)
    val end = Offset(0.5f + dirX * half, 0.5f + dirY * half)
    return Brush.linearGradient(
        colorStops = arrayOf(
            0f to Color(0xFF2C2C3A),
            0.56f to Color(0xFF16161E),
            1f to Color(0xFF0C0C11),
        ),
        start = start,
        end = end,
    )
}

/* ───────────────────────── 进度 ───────────────────────── */

/**
 * 6dp 高的全圆角胶囊进度条。
 *
 * 命中区 22dp、视觉轨道 6dp：胶囊太细，手指按不准，所以外面套一层
 * 不可见的高命中区。拖动与点按都按同一套坐标映射 —— 把手圆心活动区
 * 一律收窄到 [r, w - r]，外观是圆角胶囊轨道 + 青柠横向渐变填充。
 */
@Composable
private fun CapsuleScrubber(
    positionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    onScrub: (Float) -> Unit,
    onCommit: () -> Unit,
) {
    val fraction = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animated by animateFloatAsState(
        targetValue = fraction,
        // 拖动中直接跟手，不要让 180ms 的补间再拖一层延迟
        animationSpec = tween(if (isScrubbing) 0 else 180),
        label = "capsule",
    )
    // 按住时把手放大，松开缩回。半径变化用 120ms 补间，
    // 拖起来是"鼓一下"而不是硬切。
    val pressR by animateFloatAsState(
        targetValue = if (isScrubbing) 9.5f else 7f,
        animationSpec = tween(120),
        label = "capsulePress",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .pointerInput(durationMs) {
                // thumb 圆心只能在 [r, w-r] 之间移动，手势坐标必须用同一套
                // 映射，否则点在轨道最左端会算出 0 而点在 thumb 右侧图像上却偏小。
                val r = 7.dp.toPx()
                fun toMs(x: Float): Float {
                    val travel = (size.width - r * 2f).coerceAtLeast(1f)
                    return ((x - r) / travel).coerceIn(0f, 1f) * durationMs
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (durationMs > 0) onScrub(toMs(offset.x))
                    },
                    onDragEnd = { onCommit() },
                    onDragCancel = { onCommit() },
                ) { change, _ ->
                    change.consume()
                    if (durationMs > 0) onScrub(toMs(change.position.x))
                }
            }
            .pointerInput(durationMs) {
                val r = 7.dp.toPx()
                fun toMs(x: Float): Float {
                    val travel = (size.width - r * 2f).coerceAtLeast(1f)
                    return ((x - r) / travel).coerceIn(0f, 1f) * durationMs
                }
                detectTapGestures { offset ->
                    if (durationMs > 0) onScrub(toMs(offset.x))
                    onCommit()
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val track = 6.dp.toPx()
            val top = (size.height - track) / 2f
            val radius = CornerRadius(track / 2f, track / 2f)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.09f),
                topLeft = Offset(0f, top),
                size = Size(size.width, track),
                cornerRadius = radius,
            )

            val boxR = 7.dp.toPx()
            val boxTravel = (size.width - boxR * 2f).coerceAtLeast(0f)
            val thumbCx = boxR + boxTravel * animated
            // 已播段画到 thumb 圆心，而不是按整宽比例 —— 否则 thumb 会被甩在
            // 已播段后面或前面一点，看起来像没对齐。
            val played = thumbCx
            if (played > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Palette.Tangerine, Palette.Ember),
                        startX = 0f,
                        endX = size.width,
                    ),
                    topLeft = Offset(0f, top),
                    size = Size(played, track),
                    cornerRadius = radius,
                )
            }

            /*
             * thumb 的绘制。
             *
             * 只画轨道的话，整条进度条是一个 6dp 高的纯色胶囊 —— 视觉上
             * 完全看不出"哪里是可以抓的把手"，用户只能猜。拖动其实一直好用，
             * 但 affordance 缺失等于功能不存在。这里按 14dp 直径画一个实心圆，
             * 中心对齐当前进度点，外加一圈 Canvas 底色的描边把它从轨道上"抠"出来
             * （否则在已播的青柠段上会糊成一片）。
             *
             * 位置做了 7dp 内缩：thumb 在 0% / 100% 时圆心贴边会被裁掉半圈，
             * 所以把可运动区间收窄到 [r, w - r]，视觉上仍是满宽。
             */
            drawCircle(
                color = Palette.Canvas,
                radius = pressR.dp.toPx() + 1.5.dp.toPx(),
                center = Offset(thumbCx, size.height / 2f),
            )
            drawCircle(
                color = Palette.Ember,
                radius = pressR.dp.toPx(),
                center = Offset(thumbCx, size.height / 2f),
            )
        }
    }
}

/* ───────────────────────── 三个大按钮 ───────────────────────── */

@Composable
private fun TransportRow(
    isPlaying: Boolean,
    isBuffering: Boolean,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 上一集不禁用：队列第一首时它仍然要能"回到本集开头"
        CircleActionButton(
            icon = Icons.Rounded.SkipPrevious,
            label = "上一集",
            onClick = onPrevious,
            dimmed = !hasPrev,
        )
        PlayPauseButton(
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            onClick = onTogglePlay,
        )
        CircleActionButton(
            icon = Icons.Rounded.SkipNext,
            label = "下一集",
            onClick = onNext,
            enabled = hasNext,
        )
    }
}

/** 46dp 侧键：SurfaceHigh 底 + 1px 白描边 + 按压缩放/提亮。 */
@Composable
private fun CircleActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    dimmed: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = if (pressed) 0.9f else 0.5f,
            stiffness = if (pressed) 900f else 380f,
        ),
        label = "sideScale",
    )

    Box(
        Modifier
            .size(46.dp)
            .graphicsLayerScale(scale)
            .clip(CircleShape)
            .background(
                if (pressed && enabled) Palette.SurfaceHighest else Palette.SurfaceHigh
            )
            .border(1.dp, Color.White.copy(alpha = 0.06f), CircleShape)
            .clickableNoRipple(
                enabled = enabled,
                interactionSource = interaction,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = when {
                !enabled -> Palette.TextTertiary.copy(alpha = 0.4f)
                dimmed -> Palette.TextSecondary
                else -> Palette.TextPrimary
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 70dp 主播放键：实心青柠圆 + 一圈青柠投影。 */
@Composable
private fun PlayPauseButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(
            dampingRatio = if (pressed) 0.9f else 0.5f,
            stiffness = if (pressed) 900f else 380f,
        ),
        label = "playScale",
    )

    Box(
        Modifier
            .size(70.dp)
            .graphicsLayerScale(scale)
            .shadow(
                elevation = 12.dp,
                shape = CircleShape,
                ambientColor = Palette.Ember.copy(alpha = 0.4f),
                spotColor = Palette.Ember.copy(alpha = 0.6f),
            )
            .clip(CircleShape)
            .background(Palette.Ember)
            .clickableNoRipple(interactionSource = interaction, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Palette.Canvas,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "暂停" else "播放",
                tint = Palette.Canvas,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/* ───────────────────────── 手势提示文本 ───────────────────────── */

private sealed interface GestureHint {
    data class Brightness(val value: Float) : GestureHint
    data class Volume(val value: Float) : GestureHint
    data class Seek(val targetMs: Long, val deltaMs: Long) : GestureHint
}

private enum class DragMode { BRIGHTNESS, VOLUME }

@Composable
private fun HintText(text: String, color: Color) {
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        letterSpacing = 0.06.em,
        color = color,
        fontWeight = FontWeight.Bold,
    )
}

/* ───────────────────────── 文案与取值 ───────────────────────── */

/**
 * 从文件名里抠出章节名，作为封面左下角的副名。
 * "01 - 第一章 出发.mp3" → "第一章 出发"
 * 去扩展名 → 去掉开头的序号与分隔符 → 截断到 14 个字。
 */
private fun chapterSubtitle(name: String): String {
    val base = name.substringAfterLast('/').substringBeforeLast('.')
    val cleaned = base.replace(Regex("^[0-9\\s_.、-]+"), "").trim()
    val text = cleaned.ifBlank { base }.trim()
    return if (text.length > 14) text.take(14) else text
}

/* ───────────────────────── 公共按钮（全工程共用） ───────────────────────── */

@Composable
fun CircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    enabled: Boolean = true,
    /*
     * dimmed 与 enabled 是两件事，不能合并。
     * 「上一集」在队列第一首时仍然要能点：PlayerController.previous() 有
     * 「播放超过 3 秒先回本集开头」的语义，禁用按钮会把这条有用行为一起砍掉。
     * 所以这里只降视觉权重，保留点击通道。
     */
    dimmed: Boolean = false,
) {
    // 按下时底色亮一档 + 轻微缩小，两个通道一起表达"按住了"。
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val bg by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.20f else 0.06f,
        animationSpec = tween(if (pressed) 90 else 220),
        label = "iconBg",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = if (pressed) 0.9f else 0.5f,
            stiffness = if (pressed) 900f else 380f,
        ),
        label = "iconScale",
    )

    Box(
        Modifier
            .size(size)
            .graphicsLayerScale(scale)
            .clip(CircleShape)
            .background(
                when {
                    !enabled -> Color.Transparent
                    dimmed -> Color.White.copy(alpha = bg * 0.5f)
                    else -> Color.White.copy(alpha = bg)
                }
            )
            .clickableNoRipple(
                enabled = enabled,
                interactionSource = interaction,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = when {
                !enabled -> Palette.TextTertiary.copy(alpha = 0.4f)
                dimmed -> Palette.TextTertiary
                else -> Palette.TextPrimary
            },
            modifier = Modifier.size(iconSize),
        )
    }
}

/** 只有缩放的轻量封装，保持按压反馈需要的那一条通道。 */
private fun Modifier.graphicsLayerScale(scale: Float): Modifier =
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
