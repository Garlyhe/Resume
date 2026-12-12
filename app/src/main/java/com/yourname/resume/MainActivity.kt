package com.yourname.resume

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.playback.PlaybackService
import com.yourname.resume.ui.reader.DocumentScreen
import com.yourname.resume.ui.components.CoverPlaceholder
import com.yourname.resume.ui.components.NeonWaveBar
import com.yourname.resume.ui.components.ThinProgressBar
import com.yourname.resume.ui.components.clickableNoRipple
import com.yourname.resume.ui.components.formatDuration
import com.yourname.resume.ui.components.pressScale
import com.yourname.resume.ui.home.HomeScreen
import com.yourname.resume.ui.home.HomeViewModel
import com.yourname.resume.ui.player.PlayerOptionsSheet
import com.yourname.resume.ui.player.PlayerQueueSheet
import com.yourname.resume.ui.player.PlayerScreen
import com.yourname.resume.ui.player.VideoSurface
import com.yourname.resume.ui.theme.Motion
import com.yourname.resume.ui.theme.Palette
import com.yourname.resume.ui.theme.ResumeTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 画布永远是纯黑，状态栏/导航栏图标必须锁定为浅色。
        // 不传 SystemBarStyle 的话 enableEdgeToEdge() 跟随系统深浅色，
        // 浅色模式下会把图标刷成深色，在黑底上完全看不见。
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        requestMediaPermissions()
        connectToSession()

        setContent {
            ResumeTheme {
                Surface(Modifier.fillMaxSize(), color = Palette.Canvas) {
                    ResumeRoot()
                }
            }
        }
    }

    private fun requestMediaPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= 33) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    /** 连上 MediaSessionService：UI 只持有 controller，播放寿命超出 Activity。 */
    private fun connectToSession() {
        val token = SessionToken(
            this,
            ComponentName(this, PlaybackService::class.java),
        )
        controllerFuture = MediaController.Builder(this, token).buildAsync().also { future ->
            future.addListener({
                runCatching {
                    (application as ResumeApp).attachController(future.get())
                }
            }, MoreExecutors.directExecutor())
        }
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }
}

@Composable
private fun ResumeRoot() {
    val activity = LocalContext.current
    val app = activity.applicationContext as ResumeApp
    val controller = app.playerController
    val playerState by controller.state.collectAsState()

    val homeVm: HomeViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(app) as T
        }
    )
    val homeState by homeVm.state.collectAsState()

    // 冷启动恢复上次播放位置（不自动出声，用户点一下才继续）
    LaunchedEffect(Unit) { controller.restoreLastSession() }

    var showOptions by remember { mutableStateOf(false) }
    // 播放队列是独立弹层，和选项面板同级但互斥 —— 开着队列时
    // 选项面板不会同时开着，反过来也一样（点队列入口时先关选项面板）。
    var showQueue by remember { mutableStateOf(false) }

    /*
     * 阅读器是一个独立的覆盖层，不走播放页那套 reveal 动画 ——
     * 它不是"从首页推进去的播放页"，而是另一种模态：
     * 打开一份文档时用户要的是一整块可读区域，没有半透明的中间态。
     * 但仍然要参与返回分层（见下面的 PredictiveBackHandler）。
     */
    var readingItem by remember { mutableStateOf<MediaItemEntity?>(null) }
    val documentVisible = readingItem != null
    // 阅读进度落库需要协程；用组合作用域，离开界面自动取消
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    /*
     * 阅读器的退场进度，0 = 完全在屏上，1 = 完全退出。
     * 与播放页的 reveal 反向：reveal 是"盖上来多少"，documentExit 是"退出去多少"。
     * 之所以不复用同一个 Animatable，是因为两者的默认态相反 ——
     * 播放页常态是 0（没盖上来），阅读器常态是 0（在屏上）。
     */
    val documentExit = remember { Animatable(0f) }
    LaunchedEffect(documentVisible) {
        if (documentVisible) documentExit.snapTo(0f)
        else if (documentExit.value > 0f) documentExit.snapTo(0f)
    }

    /*
     * 播放页的露出进度由两层共同驱动：
     *   reveal = 1 → 完全盖住首页
     *   reveal = 0 → 完全退到屏幕外
     *
     * 用 Animatable 而不是 AnimatedVisibility，是因为返回手势要求
     * "页面跟着手指走" —— 必须能在任意中间值上手动 snapTo，
     * 声明式的进出场动画做不到这一点，只能等手势结束才整段播放。
     */
    var playerVisible by remember { mutableStateOf(false) }
    val reveal = remember { Animatable(0f) }

    /*
     * playerLayer 和 playerVisible 不是一回事：
     *   playerVisible = false 只表示"开始退场"，
     *   此时页面还在屏幕上往下滑，仍然占着返回栈的一层。
     *
     * 直接拿 `playerVisible || reveal.value > 0.001f` 判断是否组合是不行的：
     * 退场那 260ms 里返回处理器会被禁用 → 手指一划，Activity 直接结束。
     * 用一个稳定的布尔量覆盖整段"在屏幕上"的时间，才是对的。
     */
    var playerLayer by remember { mutableStateOf(false) }

    LaunchedEffect(playerVisible) {
        if (playerVisible) playerLayer = true
        reveal.animateTo(
            targetValue = if (playerVisible) 1f else 0f,
            animationSpec = if (playerVisible) {
                spring(dampingRatio = 0.86f, stiffness = 380f)
            } else {
                // 退场比入场快一点，手感才利落；拖尾太长会显得迟钝
                tween(durationMillis = 260, easing = Motion.Emphasized)
            },
        )
        if (!playerVisible) playerLayer = false
    }

    /*
     * 选项面板的拖拽进度：0 = 完全展开，1 = 完全滑出屏幕。
     * 手势期间逐帧 snapTo，所以面板是"跟着手指走"的，
     * 不是等松手才整段播一遍动画。
     */
    val sheetDrag = remember { Animatable(0f) }
    LaunchedEffect(showOptions) {
        if (showOptions) sheetDrag.snapTo(0f)
    }

    // 当前项消失时自动退回首页
    LaunchedEffect(playerState.currentItem) {
        if (playerState.currentItem == null) {
            showOptions = false
            playerVisible = false
        }
    }

    /*
     * ── 逐级返回 ──────────────────────────────────────────────
     * 不接管返回键的话，在播放页按返回 = Activity.finish()，
     * 整个 App 直接退出。这里按层级接管：
     *   [选项面板] → [播放页] → [系统处理，留在桌面]
     * 并且用 PredictiveBackHandler 让用户在滑动过程中就能看到
     * 下一页正在被推出去，松手前可以撤销。
     *
     * enabled 用 playerLayer 而不是 playerVisible：
     * 退场动画那 260ms 页面仍在屏幕上，此时必须继续拦截，
     * 否则用户连划两下就会直接退到桌面。
     */
    PredictiveBackHandler(
        enabled = showQueue || showOptions || documentVisible || playerLayer
    ) { progress ->
        /*
         * 队列弹层排在最前 —— 它可能叠在播放页之上打开，
         * 返回时应该先关它，而不是直接退播放页（否则用户点开队列后
         * 想回播放页，一按返回就整个退到首页了）。
         * 队列没有跟手位移（它是标准底部弹层，AnimatedVisibility 自己管进出场），
         * 所以这里只消费进度、不驱动任何动画。
         */
        val exitingQueue = showQueue
        val exitingOptions = !exitingQueue && showOptions
        val exitingDocument = !exitingQueue && !exitingOptions && documentVisible
        try {
            progress.collect { event ->
                val p = event.progress.coerceIn(0f, 1f)
                when {
                    exitingQueue -> Unit
                    // 面板：往下拖，跟手
                    exitingOptions -> sheetDrag.snapTo(p)
                    // 阅读器：往右退出（文档是从左边推进来的，回去的方向也就该是横的）
                    exitingDocument -> documentExit.snapTo(p)
                    // 播放页：往下推，跟手
                    else -> reveal.snapTo((1f - p))
                }
            }
            // 松手且越过阈值 → 真正返回一层
            when {
                exitingQueue -> showQueue = false
                exitingOptions -> {
                    showOptions = false
                    sheetDrag.snapTo(0f)
                }
                exitingDocument -> {
                    documentExit.snapTo(1f)
                    readingItem = null
                }
                else -> playerVisible = false
            }
        } catch (e: CancellationException) {
            // 中途撒手 → 弹回原位
            when {
                exitingQueue -> Unit
                exitingOptions -> sheetDrag.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 460f))
                exitingDocument -> documentExit.snapTo(0f)
                else -> reveal.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 500f))
            }
            throw e
        }
    }

    // 把文档交给系统里能打开它的应用。我们的内嵌阅读器只抽文字，排版会丢，
    // 用户想看清原样时要有这个出口。
    val openDocumentExternally: (MediaItemEntity) -> Unit = remember(activity) {
        { item ->
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(item.uri), item.mimeType.ifBlank { "*/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                activity.startActivity(intent)
            }.onFailure {
                android.widget.Toast.makeText(
                    activity, "没有应用能打开这个文件", android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    // 分享文档：入口在阅读器的三点菜单里。
    // 不复制文件，直接把 content:// 句柄发出去。
    val shareDocument: (MediaItemEntity) -> Unit = remember(activity) {
        { item ->
            runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = item.mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uri))
                    putExtra(Intent.EXTRA_TITLE, item.displayName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                activity.startActivity(
                    Intent.createChooser(intent, "分享「${item.displayName}」"),
                )
            }.onFailure {
                android.widget.Toast.makeText(
                    activity, "没有应用可以接收这个文件", android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    // SAF 目录选择器。注意 OpenDocumentTree 返回的 tree uri 需要先申请持久权限，
    // 这部分在 LibraryRepository.importFolder 里通过 takePersistableUriPermission 完成。
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                activity.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            homeVm.importFolder(uri.toString())
        }
    }

    Box(Modifier.fillMaxSize().background(Palette.Canvas)) {

        // ── 底层：首页常驻 ────────────────────────────────────
        // 不销毁重建，播放页退出时首页是"已经在那儿"的状态，
        // 不会闪一下白屏或重跑一遍列表动画。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val r = reveal.value
                    // 被上层盖住时轻微后退 —— 空间纵深，不是简单的叠加
                    val s = 1f - 0.06f * r
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0.35f)
                    alpha = 1f - 0.45f * r
                }
        ) {
            HomeScreen(
                state = homeState,
                player = playerState,
                onImportFolder = { folderPicker.launch(null) },
                onRescan = homeVm::rescan,
                onSortChange = homeVm::setSort,
                onPlayItem = { item, _ ->
                    /*
                     * 队列只能是音视频，文档必须挡在外面。
                     * 直接把整份混合列表塞进播放器会让 PDF 变成一个
                     * 播不动的队位 —— 播到它时 ExoPlayer 报错、进度条卡死，
                     * 而且"下一集"会停在文档上不动。
                     * 用 item 的 uri 反查队列下标，而不是信任列表下标：
                     * 列表里有文档时两者本来就不相等。
                     */
                    val playable = homeState.playableItems
                    val startIndex = playable.indexOfFirst { it.uri == item.uri }
                        .coerceAtLeast(0)
                    if (playable.isNotEmpty()) {
                        /*
                         * 整条启动链路兜底。播放启动涉及跨进程 MediaSession、
                         * 解码器初始化、音频会话分配 —— 任何一步在某些机型上
                         * 都可能抛（解码器缺失、audio session 抢不到、SAF 授权
                         * 已失效）。对用户来说这些都不该表现为"点一下就闪退"，
                         * 而是一句能读懂的话。
                         */
                        val started = runCatching {
                            controller.playQueue(
                                items = playable,
                                startIndex = startIndex,
                                folderTitle = homeState.folder?.displayName.orEmpty(),
                            )
                            true
                        }.getOrElse { e ->
                            android.util.Log.e("Resume", "playQueue failed", e)
                            homeVm.reportPlaybackFailure(e)
                            false
                        }
                        // 即使启动失败也进播放页：那里有错误提示位，
                        // 比让用户停在首页反复点、反复闪退要好。
                        playerVisible = started || playable.isNotEmpty()
                    }
                },
                onOpenPlayer = { playerVisible = true },
                onOpenDocument = { item ->
                    readingItem = item
                },
                onRemoveFolder = {
                    homeState.folder?.let { homeVm.removeFolder(it) }
                },
            )

            // 迷你播放条
            /*
             * 只把条身收到 56dp 还不够：条身之外还有挂载点自己的上下留白，
             * 那部分在竖屏算"呼吸"，在横屏就是纯浪费。所以横屏连留白一起
             * 收到 4dp，条身 56 + 上下各 4 = 64dp 的整高。
             */
            val barLandscape =
                LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            AnimatedVisibility(
                visible = !playerVisible && playerState.currentItem != null,
                enter = slideInVertically(tween(280)) { it } + fadeIn(tween(280)),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(
                        horizontal = 16.dp,
                        vertical = if (barLandscape) 4.dp else 12.dp,
                    ),
            ) {
                /*
                 * 迷你条是浮层，不占布局 —— 列表滚到底时最后一行会从
                 * 它下面穿过去，被条的上沿硬切掉半截，看起来像渲染错位。
                 * 外面再包一层 Box，专门腾出条上方 24dp 的一条带子做
                 * 「透明 → Canvas」的竖向渐变：穿模就变成了渐隐。
                 *
                 * 为什么渐变层写在 MiniPlayerBar 之前：Compose 同层级按
                 * 声明顺序叠放，先声明的在下面；渐变本身用 offset 上移，
                 * 和条身不重叠，谁在上其实都不影响，但放在前面能保证它
                 * 永远不会盖到条的圆角和内容上。
                 */
                Box(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .align(Alignment.TopCenter)
                            .offset(y = (-24).dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Palette.Canvas),
                                ),
                            ),
                    )
                    MiniPlayerBar(
                        title = playerState.currentItem?.displayName.orEmpty(),
                        isVideo = playerState.isVideo,
                        positionMs = playerState.positionMs,
                        durationMs = playerState.durationMs,
                        isPlaying = playerState.isPlaying,
                        isBuffering = playerState.isBuffering,
                        onToggle = controller::togglePlayPause,
                        onOpen = { playerVisible = true },
                    )
                }
            }
        }

        // ── 上层：播放页 ──────────────────────────────────────
        // 用 playerLayer 而不是 reveal.value 判断：退场动画跑到一半时
        // reveal 已经很小，但这一帧还得继续画，否则会闪一帧黑。
        if (playerLayer) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val r = reveal.value
                        translationY = (1f - r) * size.height
                        // 跟随位移做一点点缩放，让"推出去"有重量感，
                        // 单纯的平移会像贴纸滑动，缺体积。
                        val s = 0.94f + 0.06f * r
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        // 退到后面时圆角逐渐显现，模拟被推走的卡片。
                        // 必须收敛到 [0, 1]：入场用 spring(dampingRatio = 0.86f)
                        // 会过冲，r 会短暂超过 1f，1f - r 变负 → RoundedCornerShape
                        // 直接抛 "Corner size in Px can't be negative"。
                        val rClamped = r.coerceIn(0f, 1f)
                        val radiusPx = (1f - rClamped) * 56.dp.toPx()
                        shape = RoundedCornerShape(radiusPx)
                        clip = radiusPx > 0.5f
                    }
            ) {
                PlayerScreen(
                    state = playerState,
                    onBack = { playerVisible = false },
                    onTogglePlay = controller::togglePlayPause,
                    onNext = controller::next,
                    onPrevious = controller::previous,
                    onSeekTo = controller::seekTo,
                    onSeekBy = controller::seekBy,
                    onSetVolume = controller::setVolume,
                    onSetBrightness = { v ->
                        // 只在当前窗口生效，不改系统亮度 —— 这是播放器类 App 的惯例做法，
                        // 退出播放器后亮度自动复原，不会影响用户的其他使用。
                        val win = (activity as? android.app.Activity)?.window
                        win?.attributes = win?.attributes?.apply {
                            screenBrightness = v.coerceIn(0.02f, 1f)
                        }
                    },
                    onOpenOptions = { showOptions = true },
                    onToggleFullscreen = {
                        val act = activity as? android.app.Activity
                        if (act != null) {
                            val nowLandscape = act.resources.configuration.orientation ==
                                android.content.res.Configuration.ORIENTATION_LANDSCAPE
                            act.requestedOrientation = if (nowLandscape) {
                                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                            } else {
                                android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        }
                    },
                    videoContent = {
                        VideoSurface(
                            controller = controller,
                            isPlaying = playerState.isPlaying,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                )

                // 播放选项面板浮在播放器之上
                PlayerOptionsSheet(
                    visible = showOptions,
                    dragOffset = sheetDrag,
                    speed = playerState.speed,
                    sleepTimerRemainingSec = playerState.sleepTimerRemainingSec,
                    sleepTimerMinutes = playerState.sleepTimerMinutes,
                    audioPresetIndex = playerState.audioPresetIndex,
                    audioGainMb = playerState.audioGainMb,
                    repeatMode = playerState.repeatMode,
                    queueSize = playerState.queueSize,
                    // 进队列前先关掉选项面板，两个弹层不叠。
                    onOpenQueue = { showOptions = false; showQueue = true },
                    onDismiss = { showOptions = false },
                    onSpeedChange = { controller.setSpeed(it); showOptions = false },
                    onRepeatModeChange = controller::setRepeatMode,
                    /*
                     * 定时关闭选完不关面板。
                     *
                     * 若写成 `setSleepTimer(it); showOptions = false` —— 点「30分」
                     * 面板立刻消失，用户得不到任何确认：既看不到按钮被选中，
                     * 也看不到"剩余 30:00"那行字，只能怀疑自己是不是没点上。
                     * 定时类设置本来就该当场看到结果，所以这里保留面板。
                     * 速度不一样（要立刻听得出快慢），仍然选中即关。
                     */
                    onSleepTimer = controller::setSleepTimer,
                    onAudioPreset = controller::applyAudioPreset,
                    onAudioGain = controller::setAudioGain,
                )

                // 播放队列弹层。和选项面板同层，但不会同时出现（见上）。
                PlayerQueueSheet(
                    visible = showQueue,
                    queue = controller.currentQueue(),
                    currentIndex = playerState.queueIndex,
                    queueTitle = playerState.queueTitle,
                    onDismiss = { showQueue = false },
                    onPick = { index ->
                        controller.playItemInQueue(index)
                        showQueue = false
                    },
                )
            }

        }

        /*
         * ── 阅读器层（最上） ────────────────────────────────
         * 与播放页不同，它不参与 reveal 的纵深联动：
         * 阅读器打开时首页和播放页都被完全遮住，没有"半透明中间态"。
         * 但退出时仍然跟着手指横向平移，保持和系统返回手势一致的方向感。
         */
        val docItem = readingItem
        if (docItem != null) {
            DocumentScreen(
                item = docItem,
                onBack = { readingItem = null },
                onOpenWithSystem = { openDocumentExternally(it) },
                onShare = { shareDocument(it) },
                progress = homeState.progress[docItem.uri],
                onProgress = { page, pageCount, anchorRatio ->
                    // 阅读进度与播放进度共用一张表，单位是"页码"
                    scope.launch {
                        app.progressRepo.saveReading(
                            uri = docItem.uri,
                            page = page,
                            pageCount = pageCount,
                            media = docItem,
                            anchorRatio = anchorRatio,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val e = documentExit.value
                        translationX = e * size.width
                        alpha = 1f - 0.25f * e
                    },
            )
        }
    }

    // 离开播放页时把窗口亮度还原，避免首页一直暗着
    LaunchedEffect(playerVisible) {
        if (!playerVisible) {
            val win = (activity as? android.app.Activity)?.window
            win?.attributes = win?.attributes?.apply {
                screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }

    /*
     * 全屏跟随横屏：进入横屏就隐藏状态栏和导航栏，退出时恢复。
     *
     * 这里不用 WindowInsetsControllerCompat 的 hide()，而是直接改系统栏可见性 ——
     * 因为 Activity 的 configChanges 已经声明了 orientation，转屏不会重建 Activity，
     * 直接操作 window 里的 decorView 最稳，也不会和 edge-to-edge 打架。
     */
    LaunchedEffect(playerLayer) {
        val act = activity as? android.app.Activity ?: return@LaunchedEffect
        val win = act.window
        if (!playerLayer) {
            act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            win.decorView.systemUiVisibility = win.decorView.systemUiVisibility and
                (android.view.View.SYSTEM_UI_FLAG_FULLSCREEN.inv())
        }
    }
}

@Composable
private fun MiniPlayerBar(
    title: String,
    isVideo: Boolean,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isBuffering: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    val fraction = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f

    val barInteraction = remember { MutableInteractionSource() }
    val playing = barInteraction.collectIsPressedAsState().value
    val barScale = remember { Animatable(1f) }
    LaunchedEffect(playing) {
        barScale.animateTo(
            if (playing) 0.975f else 1f,
            spring(dampingRatio = if (playing) 0.9f else 0.55f, stiffness = if (playing) 900f else 420f),
        )
    }

    val btnInteraction = remember { MutableInteractionSource() }

    /*
     * 横屏时这条浮层会吃掉屏幕高度的 16%（1080p 量到 173px）。
     * 横屏本来就矮，它每多占一口，下面能看到的目录就少一行 —— 而用户
     * 在横屏首页本来是"快速挑一个文件"的状态，不在盯播放详情。
     * 所以横屏只留"封面 + 标题 + 播放键"三件非看不可的东西：进度线、
     * 波形、时长都是看久了才有用的补充信息，竖屏有的是地方放它们。
     */
    val isLandscape =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = barScale.value
                scaleY = barScale.value
            }
            .clip(RoundedCornerShape(if (isLandscape) 18.dp else 26.dp))
            /*
             * 背板必须是实色（SurfaceHigh 不透明）：条的上沿有
             * 一段向 Canvas 收的渐隐，如果这里用半透明底，滚过去的卡片
             * 会从条身里透出来，渐隐就成了"露馅"。
             */
            .background(Palette.SurfaceHigh)
            .clickableNoRipple(onClick = onOpen)
    ) {
        // 顶部细进度线。横屏省掉：那 2dp 换不来一次滑动的流畅感，
        // 播放进度在横屏点开播放页才是有意义的读数场景。
        if (!isLandscape) {
            ThinProgressBar(
                fraction = fraction,
                trackColor = Palette.SurfaceHighest,
                progressColor = Palette.Ember,
                height = 2.dp,
            )
        }

        Row(
            Modifier
                // 横屏把整条钉死在 56dp：靠内边距收不回高度，得给个硬尺寸
                .then(if (isLandscape) Modifier.height(56.dp) else Modifier)
                .padding(
                    start = if (isLandscape) 10.dp else 12.dp,
                    end = if (isLandscape) 8.dp else 10.dp,
                    top = if (isLandscape) 0.dp else 10.dp,
                    bottom = if (isLandscape) 0.dp else 10.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(if (isLandscape) 34.dp else 42.dp)
                    .clip(RoundedCornerShape(if (isLandscape) 10.dp else 12.dp)),
            ) {
                CoverPlaceholder(
                    title = title,
                    isVideo = isVideo,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.width(if (isLandscape) 10.dp else 12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Palette.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 横屏到标题为止 —— 波形与时长都在播放页里有，这里不重复占高度
                if (!isLandscape) {
                    Spacer(Modifier.height(4.dp))
                    /*
                     * 这里放波形而不是灰色的 "0:00 / 0:00"。
                     * 左边的 0 不是数字算错 —— 位置只在 ticker 里刷新，
                     * 切歌瞬间必然先显示一次 0:00，短素材又真的只播很短。
                     * 霓虹波形让这一行从"读数"变成"在跳"的反馈；
                     * 时长仍以极小的字留在右边，需要精确读数时能扫到。
                     */
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NeonWaveBar(
                            modifier = Modifier.weight(1f).height(20.dp),
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (durationMs > 0) formatDuration(durationMs) else "--:--",
                            color = Palette.TextTertiary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            Box(
                Modifier
                    .size(44.dp)
                    .pressScale(btnInteraction, pressedScale = 0.88f)
                    .clip(RoundedCornerShape(50))
                    .background(Palette.Ember)
                    .clickableNoRipple(interactionSource = btnInteraction, onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Palette.Canvas,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        tint = Palette.Canvas,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
