package com.yourname.resume.playback

/**
 * 全 App 的「同一时刻只出一个声」仲裁器。
 *
 * 音频播放、视频声音、文档朗读这三路音源如果各自为政 ——
 * 一边放着歌一边点朗读，两个声音就叠在一起，谁也听不清谁。
 * Android 的音频焦点（audio focus）解决不了这个问题：
 * 系统 TTS 引擎通常**不**申请焦点，Media3 申请的焦点也不会通知到它。
 * 所以这里自己写一个极小的仲裁点，两方各自注册一个"请让路"回调。
 *
 * 用法只有两条：
 *  - 朗读开始 → [readerStarted]，播放器收到后暂停；
 *  - 播放器开始出声 → [playerStarted]，朗读收到后停口。
 *
 * 两个字段都是可空回调：没人注册（没开过播放器/没进过阅读器）时调用是空操作。
 * 用 @Volatile 是因为播放器的 listener 在播放线程回调，而注册发生在主线程。
 */
object AudioArbiter {

    /** 播放器注册：有人开始朗读时，请把播放暂停。 */
    @Volatile
    var onReaderStarted: (() -> Unit)? = null

    /** 朗读注册：播放器开始出声时，请停下朗读。 */
    @Volatile
    var onPlayerStarted: (() -> Unit)? = null

    /** 朗读方调用：我要出声了，别的音源让开。 */
    fun readerStarted() {
        onReaderStarted?.invoke()
    }

    /** 播放器方调用：我要出声了，别的音源让开。 */
    fun playerStarted() {
        onPlayerStarted?.invoke()
    }
}
