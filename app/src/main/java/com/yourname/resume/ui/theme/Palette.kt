package com.yourname.resume.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Resume 配色 —— 青柠系（用户确认的原始方向）。
 *
 * 方向：近黑底 + 荧光青柠主强调 + 紫/青做极少量冷色点缀。
 *
 * 三条约束（都是刻意的）：
 * 1. 底色是近黑的 #08080B，不是纯黑的 #000000。纯黑在 OLED 上会让
 *    边界消失，层次全靠描边撑，反而显得粗糙；带一点蓝的近黑能托住
 *    荧光色，同时保留 OLED 省电优势。
 * 2. 青柠是唯一的大面积强调色。当前项、进度、播放键都用它；
 *    一旦出现第二个同权重的强调色，青柠的"信号"属性就废了。
 * 3. 紫（Violet）与青（Aqua）只做极小面积点缀（类型角标、状态胶囊），
 *    用来在单色强调体系里区分信息类别，不参与大面积铺色。
 *
 * 语义对照：Ember = 青柠主色，Tangerine = 青柠暗一档，Aqua = 青色冷点。
 */
object Palette {

    // ── 背景层次：四级 surface，近黑带蓝 ──────────────────────
    val Canvas = Color(0xFF08080B)
    val Surface = Color(0xFF121218)
    val SurfaceHigh = Color(0xFF1B1B24)
    val SurfaceHighest = Color(0xFF25252F)

    // ── 主强调：荧光青柠 ──────────────────────────────────────
    /** 主强调色。播放键、当前项、进度。 */
    val Ember = Color(0xFFC8FF3D)
    /** 同色系暗一档，用于渐变收尾与次级强调。 */
    val Tangerine = Color(0xFF9BD400)

    // ── 冷色点缀：只在类型角标/状态胶囊上用 ───────────────────
    val Aqua = Color(0xFF3DE0FF)
    val AquaDim = Color(0xFF2A9FBD)

    // ── 紫：极少量，用于区分第二类信息 ────────────────────────
    val Violet = Color(0xFF9B5CFF)
    val VioletDim = Color(0xFF6E2FE0)

    // ── 文本 ────────────────────────────────────────────────
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0x99F5F5F7)
    val TextTertiary = Color(0x5CF5F5F7)

    // ── 状态 ────────────────────────────────────────────────
    val Success = Color(0xFF3DFF9E)
    val Warning = Color(0xFFFFC53D)
    val Danger = Color(0xFFFF4D6D)
}

/* ───────────────────────── 渐变 ───────────────────────── */

/**
 * 品牌签名渐变。青柠亮 → 青柠暗，一个色系内的明度走位。
 *
 * 为什么不用双色相渐变：青柠本身就是这套配色的识别点，
 * 让它和紫/青混在一起会稀释掉"看到青柠就是 Resume"的条件反射。
 */
fun signatureBrush(): Brush = Brush.linearGradient(
    colors = listOf(Palette.Ember, Palette.Tangerine),
)

/**
 * 主视觉用的斜向版本。给大面积色块用 —— 斜向比横向更有体积感，
 * 横向渐变铺在大卡片上会显得平坦。
 */
fun heroBrush(): Brush = Brush.linearGradient(
    colors = listOf(Palette.Ember, Palette.Tangerine, Palette.Ember),
)

/**
 * 封面占位用的渐变组。按标题哈希取一组，保证同一个文件每次颜色一致。
 *
 * 以青柠为主、紫与青为辅：第一组是纯青柠（最常见），其余三组少量
 * 混入冷色，让长列表有呼吸感，但不会跳出整体色系。
 */
val coverBrushes: List<List<Color>> = listOf(
    listOf(Color(0xFFC8FF3D), Color(0xFF9BD400)),
    listOf(Color(0xFF9B5CFF), Color(0xFFC8FF3D)),
    listOf(Color(0xFF3DE0FF), Color(0xFF9B5CFF)),
    listOf(Color(0xFFC8FF3D), Color(0xFF3DE0FF)),
    listOf(Color(0xFF9BD400), Color(0xFFC8FF3D)),
)
