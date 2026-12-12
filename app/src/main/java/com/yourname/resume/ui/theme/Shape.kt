package com.yourname.resume.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * 形状语言：M3 Expressive 的超大圆角。
 * 卡片 28dp、按钮药丸形、播放器封面 32dp。
 */
val ResumeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

object Radius {
    val Card = RoundedCornerShape(28.dp)
    val Hero = RoundedCornerShape(32.dp)
    val Chip = RoundedCornerShape(50)
    val Sheet = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
}
