package com.yourname.resume.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration

/**
 * 窗口尺寸分级。
 *
 * 分档阈值沿用 Material 3 的 window size class，而不是自己拍脑袋定：
 * 这套数字已经被 Android 生态里几乎所有 App 验证过，用户换设备时
 * 各 App 的"什么时候该变布局"是一致的，学习成本最低。
 *
 * - Compact  < 600dp  ：手机竖屏
 * - Medium   600~839dp：手机横屏 / 7~8 寸小平板
 * - Expanded >= 840dp ：10 寸以上平板、12.8 寸平板、折叠屏展开
 *
 * 12.8 寸平板（2560×1600 @ 320dpi）算下来约 1280dp，落在 Expanded，
 * 横屏也是 Expanded —— 所以平板不管竖着横着都走同一套双栏布局，
 * 不会出现"转个屏就换了个 App"的割裂感。
 */
enum class WindowSize { Compact, Medium, Expanded }

@Composable
@ReadOnlyComposable
fun rememberWindowSize(): WindowSize {
    val width = LocalConfiguration.current.screenWidthDp
    return when {
        width >= 840 -> WindowSize.Expanded
        width >= 600 -> WindowSize.Medium
        else -> WindowSize.Compact
    }
}

/**
 * 全局布局尺寸。
 *
 * 为什么集中在一个对象里：平板适配最容易翻车的地方是"每处各写各的
 * if (isTablet)"，改一个阈值要翻十几个文件。这里把每条与尺寸相关的
 * 决策收敛成命名常量，改一处全 App 一致。
 */
object Layout {

    /** 内容最大宽度。屏幕再宽，正文也不铺满 —— 一行 1500dp 的列表没人能扫读。 */
    val MaxContentWidth: Dp = 1080.dp

    /** 列表单栏最大宽度。超过这个宽度目录行会变得又长又空。 */
    val MaxListWidth: Dp = 760.dp

    /** 平板左侧信息栏宽度。 */
    val RailWidth: Dp = 372.dp

    /** 页面左右安全边距。 */
    fun gutter(size: WindowSize): Dp = when (size) {
        WindowSize.Compact -> 24.dp
        WindowSize.Medium -> 32.dp
        WindowSize.Expanded -> 48.dp
    }

    /** 顶部让出状态栏的呼吸空间。 */
    fun topInset(size: WindowSize): Dp = when (size) {
        WindowSize.Compact -> 56.dp
        WindowSize.Expanded -> 72.dp
        else -> 40.dp
    }

    /** 列表行的纵向节奏。平板行高更松，手指/鼠标点击同样好点。 */
    fun rowSpacing(size: WindowSize): Dp = if (size == WindowSize.Compact) 4.dp else 6.dp

    /** 播放页控制台的最大宽度：横屏大屏上让控制条居中收窄，不要横贯全屏。 */
    val MaxPlayerControlsWidth: Dp = 880.dp

    /** 底部选项弹层最大宽度。手机上它自然铺满，平板上限宽后更像一张卡片。 */
    val MaxSheetWidth: Dp = 720.dp

    /** 迷你播放条的最大宽度。 */
    val MaxMiniBarWidth: Dp = 620.dp

    /**
     * 列表内容内边距：平板在列表栏内部再补一层水平内边距，
     * 让目录行与左栏之间有明确的分栏呼吸，而不是贴在一起。
     */
    fun listPadding(size: WindowSize, bottom: Dp): PaddingValues = PaddingValues(
        start = if (size == WindowSize.Compact) 16.dp else 8.dp,
        end = if (size == WindowSize.Compact) 16.dp else 8.dp,
        bottom = bottom,
    )
}
