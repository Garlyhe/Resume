package com.yourname.resume.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity

/**
 * 播放器 UI 状态。单一 StateFlow 源，所有界面订阅它。
 */
data class PlayerUiState(
    val currentItem: MediaItemEntity? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val bufferedMs: Long = 0,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val hasNext: Boolean = false,
    val hasPrev: Boolean = false,
    val queueIndex: Int = 0,
    val queueSize: Int = 0,
    val queueTitle: String = "",
    val error: String? = null,
    /** 定时关闭剩余秒数，null 表示未启用 */
    val sleepTimerRemainingSec: Long? = null,
    /**
     * 定时关闭当前选的是几分钟，0 表示关。
     *
     * 只有 remainingSec 是不够的 —— 面板要显示"哪一档被选中"，
     * 而剩余秒数会从 1800 一路倒数到 1799，没法反推设定的是 30 分还是
     * 45 分。所以选中态必须由设定值本身承载，倒计时只是它的投影。
     */
    val sleepTimerMinutes: Int = 0,
    val videoAspect: Float = 16f / 9f,
    val isVideo: Boolean = false,
    /** 0=关 1=单曲 2=队列 */
    val repeatMode: Int = 0,
    /** 音效预设 0=原声 1=人声 2=流行 3=低音 */
    val audioPresetIndex: Int = 0,
    /** 增益毫贝 0..1500 */
    val audioGainMb: Int = 0,
) {
    val progressFraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    val bufferedFraction: Float
        get() = if (durationMs > 0) (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/**
 * 从 ProgressEntity 恢复播放起点。
 * 已完成的从 0 开始，未完成的从上次位置开始；
 * 但如果只剩不到 10 秒，从头开始（避免"一打开就结束"）。
 */
object ProgressRestorer {
    fun restorePosition(progress: ProgressEntity?, durationMs: Long): Long {
        if (progress == null) return 0L
        if (progress.completed) return 0L
        val pos = progress.positionMs
        if (pos <= 0) return 0L
        val dur = if (durationMs > 0) durationMs else progress.durationMs
        /*
         * 近尾判定必须按比例，不能写死 10 秒。
         * 写死 10 秒的后果：任何短于 10 秒的素材（测试用 5~8 秒的样本、
         * 很短的提示音、单句朗读）里"每一个位置"都满足 pos >= dur - 10s，
         * 于是永远被判定成"到片尾了，从头放"—— 用户看到的
         * "圆环明明 18%，一点开就变 0%" 就是这么来的。
         * 现在取「剩余不足 10 秒」或「剩余不足 1/10」，谁更小听谁的。
         */
        val tail = (dur / 10).coerceIn(500L, 10_000L)
        if (dur > 0 && pos >= dur - tail) return 0L
        return pos.coerceAtLeast(0L)
    }
}

/**
 * 电量监听：低电量时自动降低到 1x，避免"边充边放"被系统限流。
 * 这是个细节但海外 App 普遍会做。
 */
class BatteryWatcher(context: Context) {
    private val appContext = context.applicationContext
    @Volatile
    var isLowBattery: Boolean = false
        private set

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (level >= 0 && scale > 0) {
                val pct = level * 100 / scale
                isLowBattery = pct <= 15
            }
        }
    }

    fun start() {
        runCatching {
            appContext.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
    }

    fun stop() {
        runCatching { appContext.unregisterReceiver(receiver) }
    }
}
