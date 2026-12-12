package com.yourname.resume.ui.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.yourname.resume.playback.PlayerController
import kotlinx.coroutines.delay

/**
 * 视频画面。
 *
 * 三条实现约束：
 * 1. **必须复用同一个 PlayerView 实例**。Compose 的 AndroidView 在重组时会
 *    重新 factory，如果每次新建 PlayerView 并 setPlayer，旧 view 被回收时
 *    会把 Surface 一起销毁，表现为"画面黑一下再回来"，视频帧率也会抖。
 *    所以用 remember { } 持有，并在 DisposableEffect 里解绑。
 * 2. resizeMode 用 FIT 而不是 FILL：本地视频宽高比千奇百怪，拉伸会很难看。
 *    用 FIT + 黑色背景，观感和其他海外播放器一致。
 * 3. 不让 PlayerView 自己画控制器（useController = false）。
 *    我们的 Compose 控制器才是唯一交互层，否则会出现两套进度条互相打架。
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(
    controller: PlayerController,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    // 只在首次组合时创建一个 PlayerView，之后一直复用
    val playerView = remember {
        PlayerView(context).apply {
            useController = false
            // 保持视频原始比例，不拉伸
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(android.graphics.Color.BLACK)
            // 音频焦点交给我们自己管理，避免 PlayerView 抢焦点导致播放暂停
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }

    // player 是延迟绑定到 service 的，需要在它可用后再挂上去
    LaunchedEffect(Unit) {
        // 轮询等待 controller 拿到 player（通常几帧内就绪）
        repeat(60) {
            if (controller.exoPlayerForView() != null) return@LaunchedEffect
            delay(50)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            playerView.player = null
        }
    }

    // 每帧检查一次 player 引用，服务重启后能自愈
    AndroidView(
        factory = { playerView },
        update = { view ->
            val p = controller.exoPlayerForView()
            if (view.player !== p) view.player = p
        },
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    )
}

/**
 * 音频播放时的可视化：
 * 一层缓慢呼吸的渐变光晕，中心是专辑封面的占位图形。
 * 这是整个 App 视觉上最"重"的一块，刻意做得克制 —— 只有两层径向渐变，
 * 不用粒子、不用频谱，避免在低端机上掉帧。
 */
@Composable
fun AudioVisualizerBackdrop(
    isPlaying: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val pulse by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.72f,
        animationSpec = tween(1400),
        label = "pulse",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // 外层光晕
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.16f * pulse),
                            Color.Transparent,
                        ),
                        center = Offset.Unspecified,
                        radius = 900f * pulse,
                    )
                )
        )
        // 第二层更小的光晕，制造纵深感
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.04f * pulse),
                            Color.Transparent,
                        ),
                        center = Offset.Unspecified,
                        radius = 420f * pulse,
                    )
                )
        )
    }
}
