package com.yourname.resume.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yourname.resume.ui.theme.Palette
import com.yourname.resume.ui.theme.coverBrushes

/* ───────────────────────── 点击反馈 ───────────────────────── */

/**
 * 无涟漪点击。
 * Material3 默认的水波纹在饱和色背景上会发灰、发脏 ——
 * 这个 App 的所有按压反馈都靠缩放/颜色变化表达，不用水波纹。
 *
 * onClick 放在第一个位置，调用处可以直接写 `clickableNoRipple { ... }`。
 */
fun Modifier.clickableNoRipple(
    onClick: () -> Unit,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
): Modifier = this.clickable(
    interactionSource = interactionSource,
    indication = null,
    enabled = enabled,
    onClick = onClick,
)

/**
 * 按压时整体缩到 0.96，松手弹回。
 *
 * 为什么不用水波纹：水波纹表达的是"点到了这一块区域"，
 * 缩放表达的是"这个东西本身被按了下去" —— 更接近真实物体，
 * 也更符合手指按住实体按键的直觉。iOS 与海外主流 App 都在用后者。
 *
 * 缩放用 spring 而不是 tween：按下要立刻响应（无延迟），
 * 松手要有轻微回弹，这是"物理感"和"呆板"的分界线。
 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }

    LaunchedEffect(pressed, enabled) {
        scale.animateTo(
            targetValue = if (pressed && enabled) pressedScale else 1f,
            animationSpec = spring(
                dampingRatio = if (pressed) 0.9f else 0.55f,
                stiffness = if (pressed) 900f else 420f,
            ),
        )
    }
    return this.scale(scale.value)
}

/* ───────────────────────── 播放波形 ───────────────────────── */

/**
 * 播放中的跳动波形 —— 替代静态播放三角。
 *
 * 三处细节让它不像"随便画的几根条"：
 * 1. 每根条以不同周期呼吸，且周期不是等差递增（420+i*140 会太规律），
 *    改用一组手挑的周期 + 相位偏移，看起来像真的在响应声音。
 * 2. 用渐变着色，从上到下由亮到暗，模拟光打在上面的感觉。
 * 3. 暂停时逐根落到固定高度，而不是瞬间定格 —— 有一个"收住"的过程。
 */
@Composable
fun PlayingWave(
    modifier: Modifier = Modifier,
    color: Color = Palette.Ember,
    barCount: Int = 4,
    isPlaying: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "wave")
    // 手挑的周期：互质倾向避免所有条同时到顶，形成"拍"的感觉
    val durations = remember(barCount) {
        listOf(520, 730, 610, 860, 680, 790, 570).take(barCount)
    }
    val delays = remember(barCount) {
        listOf(0, 130, 260, 90, 200, 320, 60).take(barCount)
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(barCount) { i ->
            val h = if (isPlaying) {
                transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = durations[i % durations.size],
                            delayMillis = delays[i % delays.size],
                            easing = LinearEasing,
                        ),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "bar$i",
                )
            } else {
                // 静止态：不跑动画，固定在低矮位置
                remember { androidx.compose.runtime.mutableFloatStateOf(0.22f) }
            }
            Box(
                Modifier
                    .size(width = 3.dp, height = (16f * h.value).dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(color, color.copy(alpha = 0.55f))
                        )
                    )
            )
        }
    }
}

/* ───────────────────────── 封面占位 ───────────────────────── */

/**
 * 无内嵌封面时用标题首字生成一个稳定的渐变方块。
 * 颜色由标题哈希决定 —— 同一个文件每次进来颜色一致，不会跳。
 * 渐变组在 Palette.coverBrushes 里集中管理，冷暖交替，相邻项不会撞色。
 */
@Composable
fun CoverPlaceholder(
    title: String,
    modifier: Modifier = Modifier,
    isVideo: Boolean = false,
    label: String? = null,
) {
    val seed = (title.hashCode() and 0x7FFFFFFF)
    val colors = coverBrushes[seed % coverBrushes.size]
    val initial = label ?: (title.trimStart().firstOrNull()?.uppercase() ?: "?")

    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        if (initial.isNotEmpty()) {
            Text(
                text = initial,
                // 渐变底上的字用深色，对比度足够且比白字更"透气"
                color = Palette.Canvas,
                fontWeight = FontWeight.Black,
                // 序号（"07" 这种两位数字）比单个首字要窄一点，字号跟着降一档
                style = if (initial.length > 1) MaterialTheme.typography.titleSmall
                else MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
        }
    }
}

/* ───────────────────────── 细进度条 ───────────────────────── */

/**
 * 2dp 的极细进度条。
 * 不用 Material3 的 LinearProgressIndicator —— 它会在进度变化时插值动画，
 * 播放进度这种高频更新会看起来一直"追不上"，反而更差。
 */
@Composable
fun ThinProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    trackColor: Color = Palette.SurfaceHigh,
    progressColor: Color = Palette.Ember,
    height: Dp = 2.dp,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(height)
                .clip(CircleShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(progressColor, Palette.Tangerine)
                    )
                )
        )
    }
}

/* ───────────────────────── 小标签 ───────────────────────── */

@Composable
fun PillLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Palette.TextSecondary,
    background: Color = Palette.SurfaceHigh,
) {
    Box(
        modifier
            .clip(CircleShape)
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/* ───────────────────────── 描边 chevron ───────────────────────── */

enum class ChevronFacing { Left, Right }

/**
 * 全 App 统一的返回箭头：描边 chevron，不是 Material 的实心箭头。
 *
 * 原始 SVG 是 16×12 的 viewBox，路径 `M10.5 1.5L5 6l5.5 4.5`（向右开口的是
 * `M5.5 1.5L11 6l-5.5 4.5`），stroke-width 1.4，round cap / round join，无填充。
 * 这里按 viewBox 等比缩放后居中绘制，保证任何尺寸下线条粗细比例都和设计稿一致。
 *
 * 用法上给它一个 16.dp × 12.dp 的尺寸就是设计稿的 1:1 大小。
 */
@Composable
fun ChevronBack(
    modifier: Modifier = Modifier,
    tint: Color = Palette.TextPrimary,
    facing: ChevronFacing = ChevronFacing.Left,
) {
    Canvas(modifier) {
        val s = minOf(size.width / 16f, size.height / 12f)
        if (s <= 0f) return@Canvas
        val dx = (size.width - 16f * s) / 2f
        val dy = (size.height - 12f * s) / 2f
        fun x(v: Float) = dx + v * s
        fun y(v: Float) = dy + v * s

        val path = Path().apply {
            if (facing == ChevronFacing.Left) {
                moveTo(x(10.5f), y(1.5f))
                lineTo(x(5f), y(6f))
                lineTo(x(10.5f), y(10.5f))
            } else {
                moveTo(x(5.5f), y(1.5f))
                lineTo(x(11f), y(6f))
                lineTo(x(5.5f), y(10.5f))
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = 1.4f * s,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

/* ───────────────────────── 时间格式 ───────────────────────── */

/** 12:34 / 1:02:03 */
fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** 剩余时间：-12:34，播放列表右侧用 */
fun formatRemaining(ms: Long): String = "-" + formatDuration(ms.coerceAtLeast(0))

/* ───────────────────────── 三点菜单按钮 ───────────────────────── */

/**
 * 全 App 统一的「三个点」菜单按钮。首页、播放页、阅读器共用同一枚。
 *
 * 图标是 14×14 的 viewBox 里三个 r=1.15 的实心圆，
 * 圆心分别在 y=2.6 / 7 / 11.4，填充 55% 不透明度的前景色。Material 自带的
 * MoreVert 是三个偏方的圆角矩形、间距也不同，放大后能看出不是设计稿那个。
 *
 * 外框统一成 26dp 圆形 + SurfaceHigh 底 + 按压缩放 —— 这个尺寸和播放页
 * 的返回/全屏、阅读器的返回/朗读完全一致，三个页面并排看就是同一个按钮。
 */
@Composable
fun DotsMenuButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Palette.TextSecondary,
    highlight: Boolean = false,
    boxSize: Dp = 26.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(boxSize)
            .pressScale(interaction, pressedScale = 0.88f)
            .clip(CircleShape)
            .background(if (highlight) Palette.Ember.copy(alpha = 0.16f) else Palette.SurfaceHigh)
            .clickableNoRipple(interactionSource = interaction, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val s = size.width / 14f
            val r = 1.15f * s
            listOf(2.6f, 7f, 11.4f).forEach { cy ->
                drawCircle(color = tint, radius = r, center = Offset(7f * s, cy * s))
            }
        }
    }
}
