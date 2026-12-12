package com.yourname.resume.playback

import android.content.Context
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer

/**
 * 音频效果：均衡器 + 响度增益。
 *
 * 注意：ExoPlayer 在 Android 上通过 audioSessionId 暴露效果器挂载点。
 * 若 API 不支持或设备拒绝，全部静默降级，不阻塞播放。
 */
class AudioEffects(context: Context) {

    private var equalizer: Equalizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var sessionId: Int = 0

    var isEnabled: Boolean = false
        private set

    var gainMb: Int = 0
        private set

    fun attach(session: Int) {
        if (session == 0 || session == sessionId) return
        release()
        sessionId = session
        isEnabled = true
        runCatching {
            equalizer = Equalizer(0, session).apply {
                enabled = true
            }
        }
        runCatching {
            loudness = LoudnessEnhancer(session)
        }
    }

    /** 预设档位。0=平直 1=低音 2=人声 3=清晰 4=夜间 */
    fun applyPreset(index: Int) {
        val eq = equalizer ?: return
        runCatching {
            val bands = eq.numberOfBands.toInt()
            if (bands <= 0) return@runCatching
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            val mid = (min + max) / 2

            val levels = when (index) {
                1 -> intArrayOf(max, max, mid + (max - mid) / 2, mid, mid - 2)
                2 -> intArrayOf(min + 2, mid - 2, max, mid + 2, min + 3)
                3 -> intArrayOf(mid - 2, mid, mid + 2, max, max - 2)
                4 -> intArrayOf(min + 1, min + 3, mid, mid - 2, min)
                else -> IntArray(bands) { mid }
            }

            for (b in 0 until bands) {
                val level = levels.getOrElse(b) { mid }.coerceIn(min, max).toShort()
                eq.setBandLevel(b.toShort(), level)
            }
        }
    }

    /** 响度增益，单位毫贝，0..1500 */
    fun setGainMb(mb: Int) {
        gainMb = mb.coerceIn(0, 1500)
        runCatching {
            loudness?.setTargetGain(gainMb)
            loudness?.enabled = gainMb > 0
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        loudness = null
        sessionId = 0
        isEnabled = false
    }
}
