package com.yourname.resume.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * 动效：M3 Expressive 的弹簧优先策略。
 * 不用 ease-in-out 这种"死"缓动，全部走带过冲的物理弹簧。
 */
object Motion {
    /** 强调元素入场：轻过冲，有弹性但不夸张 */
    fun <T> expressiveSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** 图标/小元件：干脆利落 */
    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    const val PageTransitionMs = 320
    const val ChipTransitionMs = 200
}

fun <T> pageTween() = tween<T>(durationMillis = Motion.PageTransitionMs, easing = Motion.Emphasized)
