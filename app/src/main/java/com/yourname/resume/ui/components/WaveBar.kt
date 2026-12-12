package com.yourname.resume.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yourname.resume.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

/**
 * 迷你播放条上的霓虹波形。
 *
 * 为什么不用 Visualizer：它要 RECORD_AUDIO 运行时权限，部分机型还不支持，
 * 为了一个装饰性动画去要录音权限完全不值得。这里用播放位置驱动的确定性包络 ——
 * 同一帧号永远算出同一组高度，看起来像真频谱，但零权限、零额外耗电。
 *
 * 性能上刻意只用一个 Canvas + 一个 Int 状态：
 * 40 根条各自 animateFloatAsState 会开 40 个动画协程，滚动列表时会掉帧。
 */
@Composable
fun NeonWaveBar(
    modifier: Modifier = Modifier,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    minBars: Int = 12,
    barWidth: Dp = 3.2.dp,
    barGap: Dp = 3.6.dp,
    maxHeight: Dp = 20.dp,
    color: Color = Palette.Ember,
    topColor: Color = Color(0xFFE6FFA0),
) {
    // 帧号只在播放时推进：暂停后画面彻底静止，不空转。
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(isPlaying, isBuffering) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            delay(if (isBuffering) 260L else 120L)
            frame++
        }
    }

    // 单根弹簧控制整体振幅，暂停时所有条平滑落下而不是瞬间全灭。
    val amplitude by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.55f,
        animationSpec = spring(
            dampingRatio = if (isPlaying) 0.5f else Spring.DampingRatioLowBouncy,
            stiffness = if (isPlaying) 900f else 220f,
        ),
        label = "waveAmplitude",
    )

    Canvas(modifier) {
        val bw = barWidth.toPx()
        val gap = barGap.toPx()
        val full = maxHeight.toPx()
        val base = 2.5.dp.toPx()
        val slot = bw + gap
        /*
         * 条数按可用宽度自适应，从最左边铺到最右边。
         * 第一版是固定 22 根再居中，结果两边各留一大块空白，
         * 看起来像一排孤零零的圆点而不是一条波形。
         */
        val count = ((size.width + gap) / slot).toInt().coerceAtLeast(1)
        val startX = 0f
        val centerY = size.height / 2f
        if (count < minBars) return@Canvas

        for (i in 0 until count) {
            val env = envelope(i, frame, amplitude)
            // 中线上下对称：整条波形占满高度，暂停时也是一条"静止的波形"，
            // 而不是一排贴在底边的圆点（第一版的观感问题就出在这里）。
            val h = (base * 2f + (full - base * 2f) * env).coerceIn(base * 2f, size.height)
            val x = startX + i * slot
            drawWaveBar(x, centerY - h / 2f, bw, h, color, topColor)
        }
    }
}

/**
 * 确定性包络：两路不同频率的正弦叠乘，再乘整体振幅。
 * i 决定左右的横向差异，frame 决定时间上的起伏 —— 视觉上像真实频谱。
 */
private fun envelope(i: Int, frame: Int, amplitude: Float): Float {
    val f = frame.toFloat()
    val slow = abs(sin(i * 0.42f + f * 0.85f))
    val fast = 0.5f + 0.5f * abs(sin(i * 1.31f - f * 0.37f))
    val third = 0.5f + 0.5f * abs(sin(i * 0.17f + f * 0.23f))
    val raw = 0.22f + 0.78f * slow * fast * third
    return (raw * amplitude).coerceIn(0f, 1f)
}

/** 一根圆头条：先铺一层低透明度霓虹做辉光，再压一条实心并提亮顶端。 */
private fun DrawScope.drawWaveBar(
    x: Float,
    top: Float,
    width: Float,
    height: Float,
    color: Color,
    topColor: Color,
) {
    val r = CornerRadius(width / 2f, width / 2f)
    // 辉光：同一条向外扩 1.6px，低透明度叠加两次
    val glowPad = 1.1.dp.toPx()
    drawRoundRect(
        color = color.copy(alpha = 0.16f),
        topLeft = Offset(x - glowPad, top - glowPad),
        size = Size(width + glowPad * 2, height + glowPad * 2),
        cornerRadius = CornerRadius((width + glowPad * 2) / 2f, (width + glowPad * 2) / 2f),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(x, top),
        size = Size(width, height),
        cornerRadius = r,
    )
    // 顶端提亮，模拟灯管高光
    val capH = (height * 0.34f).coerceAtMost(4.dp.toPx())
    if (capH > 0.5f) {
        drawRoundRect(
            color = topColor,
            topLeft = Offset(x, top),
            size = Size(width, capH),
            cornerRadius = r,
        )
    }
}
