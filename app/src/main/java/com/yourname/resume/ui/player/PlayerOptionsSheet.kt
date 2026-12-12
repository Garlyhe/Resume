package com.yourname.resume.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import com.yourname.resume.ui.components.clickableNoRipple
import com.yourname.resume.ui.components.formatDuration
import com.yourname.resume.ui.theme.Layout
import com.yourname.resume.ui.theme.Palette
import com.yourname.resume.data.model.MediaItemEntity

/**
 * 播放选项面板。
 *
 * 设计取舍：不用 Material3 的 ModalBottomSheet。
 * 它的 scrim + 圆角 + 拖拽把手组合在纯暗色 App 里会显得"笨重"，
 * 而且自带一层灰色遮罩会把整个画面压灰。
 * 这里用底部浮起的卡片 + 纯黑半透明遮罩，视觉上更轻。
 */
@Composable
fun PlayerOptionsSheet(
    visible: Boolean,
    dragOffset: Animatable<Float, AnimationVector1D>,
    speed: Float,
    sleepTimerRemainingSec: Long?,
    sleepTimerMinutes: Int,
    audioPresetIndex: Int,
    audioGainMb: Int,
    repeatMode: Int,
    queueSize: Int = 0,
    onOpenQueue: () -> Unit = {},
    onDismiss: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onRepeatModeChange: (Int) -> Unit,
    onSleepTimer: (Int) -> Unit,
    onAudioPreset: (Int) -> Unit,
    onAudioGain: (Int) -> Unit,
) {
    // 遮罩单独一层，点空白处关闭。透明度跟随拖拽进度渐隐，
    // 这样往下拖的时候下面的画面会逐渐透出来，而不是整块黑到底。
    val scrimAlpha by remember(dragOffset) {
        derivedStateOf { 0.72f * (1f - dragOffset.value) }
    }
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickableNoRipple(onClick = onDismiss)
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(280)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(160)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    // 平板上限宽：1280dp 宽的底部弹层会把每一行都拉成一米长，
                    // 选项之间的视觉关系反而丢了。限宽居中后读起来像一张卡片。
                    .widthIn(max = Layout.MaxSheetWidth)
                    // 拖拽位移：内容整体跟着手指走。
                    // 用 graphicsLayer 而不是 Modifier.offset，前者只在绘制阶段生效，
                    // 不触发布局重算，逐帧拖动时不会掉帧。
                    .graphicsLayer {
                        translationY = dragOffset.value * size.height
                    }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Palette.Surface)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                // 拖拽把手（视觉暗示，真正的手势由系统返回手势驱动）
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Palette.SurfaceHighest)
                )

                Spacer(Modifier.height(18.dp))

                /*
                 * 播放队列入口。
                 * 放在最顶上一行，是因为它是"换个位置继续听"这类最高频的动作，
                 * 而速度/循环/定时都是调参 —— 先看到播放列表、再调速更合理。
                 * 只在队列多于一项时才出现：单曲播放时点开是一个只有一行、
                 * 且那一行就是当前项的列表，纯属浪费一次点击。
                 */
                if (queueSize > 1) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Palette.SurfaceHigh)
                            .clickableNoRipple(onClick = onOpenQueue)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "播放队列",
                            style = MaterialTheme.typography.labelLarge,
                            color = Palette.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "$queueSize 项",
                            style = MaterialTheme.typography.labelMedium,
                            color = Palette.TextTertiary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "›",
                            style = MaterialTheme.typography.titleMedium,
                            color = Palette.TextTertiary,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }

                SectionLabel("播放速度")
                Spacer(Modifier.height(10.dp))
                SpeedRow(current = speed, onSelect = onSpeedChange)

                Spacer(Modifier.height(20.dp))
                SectionLabel("循环")
                Spacer(Modifier.height(10.dp))
                RepeatRow(current = repeatMode, onSelect = onRepeatModeChange)

                Spacer(Modifier.height(20.dp))
                SectionLabel(
                    if (sleepTimerRemainingSec != null) {
                        "定时关闭 · 剩余 ${formatTimer(sleepTimerRemainingSec)}"
                    } else {
                        "定时关闭"
                    }
                )
                Spacer(Modifier.height(10.dp))
                SleepRow(selectedMinutes = sleepTimerMinutes, onSelect = onSleepTimer)

                Spacer(Modifier.height(20.dp))
                SectionLabel("音效")
                Spacer(Modifier.height(10.dp))
                AudioPresetRow(current = audioPresetIndex, onSelect = onAudioPreset)

                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "增益",
                        style = MaterialTheme.typography.labelMedium,
                        color = Palette.TextTertiary,
                    )
                    /* 增益滑杆与播放页进度条同源：都是胶囊轨道 + 圆点把手。
                     *
                     * 不用 M3 的 Slider —— 它会带竖直胶囊 thumb + 轨道两端
                     * 的 stop indicator 圆点，那是 Material 3 默认语言，跟
                     * 这个 App 的「细线胶囊 + 圆点把手」完全不是一个体系，
                     * 放在这一排自定义小按钮中间像贴了块别的库的控件。
                     */
                    /*
                     * 滑杆两端的静态刻度标签。
                     *
                     * 只有行尾那个跟随当前值的 "+6 dB" 时，用户不知道这根滑杆
                     * 的满量程是多少，也就不知道自己还能往上推多少 —— 端点
                     * 标签把它变成一根有刻度的尺子。滑杆本体自绘，不带 M3 的
                     * stop indicator，所以满量程刻度只能画在两端。
                     */
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                    ) {
                        GainSlider(
                            valueMb = audioGainMb,
                            onValueChange = onAudioGain,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "0 dB",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = Palette.TextTertiary.copy(alpha = 0.7f),
                            )
                            Text(
                                "+15 dB",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = Palette.TextTertiary.copy(alpha = 0.7f),
                            )
                        }
                    }
                    Text(
                        "+${audioGainMb / 100} dB",
                        style = MaterialTheme.typography.labelSmall,
                        color = Palette.TextSecondary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(48.dp),
                    )
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/* ───────────────────────── 播放队列 ───────────────────────── */

/**
 * 播放队列面板。
 *
 * 没有这个面板，用户就没有地方能看到"接下来会播什么"。
 * 队列是扫描时按自然序号静默排好的，`队列 3 / 6` 只告诉你一共几首、
 * 现在是第几首，但不知道后面那三首具体是谁。想跳到某一首只能连点
 * 下一集 —— 而"下一集"是会真的切歌的，不是浏览。
 *
 * 所以做成一个独立的底部弹层：列出整个队列，当前项用 Ember 高亮 + 左侧
 * 竖条标记，点任意一行直接跳到那一首。字数多的名字单行省略，不给换行 ——
 * 队列是用来扫读的，行高必须稳定。
 */
@Composable
fun PlayerQueueSheet(
    visible: Boolean,
    queue: List<MediaItemEntity>,
    currentIndex: Int,
    queueTitle: String,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickableNoRipple(onClick = onDismiss)
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(280)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(160)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = Layout.MaxSheetWidth)
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Palette.Surface)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Palette.SurfaceHighest)
                )

                Spacer(Modifier.height(16.dp))
                SectionLabel(queueTitle.ifBlank { "播放队列" })
                Spacer(Modifier.height(2.dp))
                Text(
                    "${queue.size} 项 · 当前第 ${currentIndex + 1} 项",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.TextTertiary,
                )
                Spacer(Modifier.height(12.dp))

                // 队列可能很长（整个文件夹），限高滚动，别把面板顶出屏幕。
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    queue.forEachIndexed { i, item ->
                        val active = i == currentIndex
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) Palette.SurfaceHigh else Color.Transparent)
                                .clickableNoRipple(onClick = { onPick(i) })
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 左侧竖条：当前项标记。用固定宽度的槽位而不是条件插入，
                            // 保证所有行的文字左边缘对齐。
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .height(16.dp)
                                    .clip(CircleShape)
                                    .background(if (active) Palette.Ember else Color.Transparent)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = (i + 1).toString().padStart(2, '0'),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) Palette.Ember else Palette.TextTertiary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.width(22.dp),
                            )
                            Text(
                                text = displayTitle(item.displayName),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (active) Palette.TextPrimary else Palette.TextSecondary,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (item.durationMs > 0) formatDuration(item.durationMs) else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = Palette.TextTertiary,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/* ───────────────────────── 内部小部件 ───────────────────────── */

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Palette.TextTertiary,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun SpeedRow(current: Float, onSelect: (Float) -> Unit) {
    val options = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { s ->
            val active = kotlin.math.abs(current - s) < 0.01f
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) Palette.Ember else Palette.SurfaceHigh)
                    .clickableNoRipple(onClick = { onSelect(s) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (s == s.toInt().toFloat()) "${s.toInt()}x" else "${s}x",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) Palette.Canvas else Palette.TextSecondary,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun RepeatRow(current: Int, onSelect: (Int) -> Unit) {
    val options = listOf("关" to 0, "单曲" to 1, "队列" to 2)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (label, value) ->
            val active = current == value
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) Palette.Aqua else Palette.SurfaceHigh)
                    .clickableNoRipple(onClick = { onSelect(value) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) Palette.Canvas else Palette.TextSecondary,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun SleepRow(selectedMinutes: Int, onSelect: (Int) -> Unit) {
    // 0 表示取消
    val options = listOf("关" to 0, "15分" to 15, "30分" to 30, "60分" to 60)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { (label, minutes) ->
            // 选中态按 selectedMinutes 精确高亮：点 15/30/60 之后四个按钮必须有
            // 看得见的差别，否则用户没法知道定时到底设上了没有、设的是哪一档 ——
            // 只能靠上面那行小字去猜。选中的用 Ember 实底，「关」用 SurfaceHighest，
            // 其余保持 SurfaceHigh。
            val selected = minutes == selectedMinutes
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            selected && minutes == 0 -> Palette.SurfaceHighest
                            selected -> Palette.Ember
                            else -> Palette.SurfaceHigh
                        }
                    )
                    .clickableNoRipple(onClick = { onSelect(minutes) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = when {
                        selected && minutes == 0 -> Palette.TextPrimary
                        selected -> Palette.Canvas
                        else -> Palette.TextSecondary
                    },
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * 增益滑杆。
 *
 * 手绘一条 4dp 细轨 + 14dp 圆点把手，跟播放页的 CapsuleScrubber 同一套语言：
 * 未填充部分是半透明白，已填充部分是 Aqua，把手是实心圆点外加一圈底色描边
 * （保证压在已填充段上时轮廓仍然清晰）。
 *
 * 满量程 0..1500 毫贝，映射成 0..1 的比例。
 */
@Composable
private fun GainSlider(
    valueMb: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = (valueMb / 1500f).coerceIn(0f, 1f)
    Box(
        modifier
            .height(30.dp)
            .pointerInput(Unit) {
                // 与 Canvas 用同一套映射：把手圆心只能在 [r, w-r] 内移动，
                // 所以手势坐标要先减去 r 再归一化，否则点最左端会得到负进度。
                val r = 7.dp.toPx()
                fun emit(x: Float) {
                    val travel = (size.width - r * 2f).coerceAtLeast(1f)
                    val f = ((x - r) / travel).coerceIn(0f, 1f)
                    onValueChange((f * 1500f).toInt())
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset -> emit(offset.x) },
                    onDragEnd = {},
                    onDragCancel = {},
                ) { change, _ ->
                    change.consume()
                    emit(change.position.x)
                }
            }
            .pointerInput(Unit) {
                val r = 7.dp.toPx()
                fun emit(x: Float) {
                    val travel = (size.width - r * 2f).coerceAtLeast(1f)
                    val f = ((x - r) / travel).coerceIn(0f, 1f)
                    onValueChange((f * 1500f).toInt())
                }
                detectTapGestures { offset -> emit(offset.x) }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 7.dp.toPx()
            val travel = (size.width - r * 2f).coerceAtLeast(1f)
            val cy = size.height / 2f
            val track = 4.dp.toPx()
            val top = cy - track / 2f
            val radius = CornerRadius(track / 2f, track / 2f)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.09f),
                topLeft = Offset(0f, top),
                size = Size(size.width, track),
                cornerRadius = radius,
            )

            val cx = r + travel * fraction
            if (cx > 0f) {
                drawRoundRect(
                    color = Palette.Aqua,
                    topLeft = Offset(0f, top),
                    size = Size(cx, track),
                    cornerRadius = radius,
                )
            }
            // 描边圈用面板底色，把手从轨道里"抠"出来。
            drawCircle(color = Palette.SurfaceHigh, radius = r + 1.5.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = Palette.Aqua, radius = r, center = Offset(cx, cy))
        }
    }
}

@Composable
private fun AudioPresetRow(current: Int, onSelect: (Int) -> Unit) {
    val presets = listOf("原声", "人声", "流行", "低音")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        presets.forEachIndexed { i, label ->
            val active = current == i
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) Palette.Aqua else Palette.SurfaceHigh)
                    .clickableNoRipple(onClick = { onSelect(i) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) Palette.Canvas else Palette.TextSecondary,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

private fun formatTimer(sec: Long): String {
    val m = sec / 60
    val s = sec % 60
    return "%d:%02d".format(m, s)
}
