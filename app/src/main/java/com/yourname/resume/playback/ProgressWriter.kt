package com.yourname.resume.playback

import android.util.Log
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.repo.ProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * 进度写盘器：把频繁的 onProgress 回调节流成可控的数据库写入。
 *
 * 策略（这决定了续播的"准不准"）：
 * - 播放中每 2 秒最多写一次
 * - 暂停 / 切歌 / 退出 / 拔耳机 立即写（force）
 * - 位置变化小于 1 秒不写，省 IO
 *
 * 关于"串行"：这里不 cancel 上一次写入。
 * 用 pendingJob?.cancel() 来防止乱序会把 Room 正在执行的
 * suspend 写操作直接中断 —— 恰恰在最需要落盘的时刻（暂停、退出）丢数据。
 * 所以把写操作全部丢进一个单并发调度器，天然串行且不会互相取消。
 */
class ProgressWriter(
    private val scope: CoroutineScope,
    private val repo: ProgressRepository,
) {
    companion object {
        private const val TAG = "ProgressWriter"
        private const val THROTTLE_MS = 2_000L
        private const val MIN_DELTA_MS = 1_000L

        /** 单并发：全局同一时刻只有一个写盘任务，保证顺序。 */
        @OptIn(ExperimentalCoroutinesApi::class)
        private val writeDispatcher = Dispatchers.IO.limitedParallelism(1)
    }

    private val lastWrittenAt = AtomicLong(0)
    private val lastWrittenPos = AtomicLong(-1)

    @Volatile
    private var currentUri: String = ""

    @Volatile
    private var currentDuration: Long = 0

    @Volatile
    private var currentSpeed: Float = 1f

    @Volatile
    private var currentMedia: MediaItemEntity? = null

    fun onItemChanged(media: MediaItemEntity?, durationMs: Long) {
        // 切歌前先把上一首的位置落盘。这条回调来自 ExoPlayer 的
        // onMediaItemTransition —— 在主线程上，绝不能 runBlocking。
        flushNowOrAsync()
        currentMedia = media
        currentUri = media?.uri.orEmpty()
        currentDuration = durationMs
        lastWrittenPos.set(-1)
        lastWrittenAt.set(0)
    }

    fun onSpeedChanged(speed: Float) {
        currentSpeed = speed
        requestWrite(force = true)
    }

    /**
     * 播放中调用。节流写入。
     */
    fun onProgress(positionMs: Long, durationMs: Long) {
        /*
         * 时长只接受"已知的真值"。
         *
         * pushProgress() 在切歌瞬间可能拿不到新曲目时长（ExoPlayer 还在
         * prepare），此时它会传 0 进来 —— 这是对的，界面上不该继承上一首
         * 的分母。但**落盘不能跟着写 0**：save() 里 completed 判定和续播门槛
         * 都依赖 durationMs，一旦把 0 写进库，这条记录的时长就永久没了，
         * 首页圆环和标题右侧的时间都会归零。
         * 所以这里只在 > 0 时更新，0 表示"暂时未知，保留上次已知值"。
         */
        if (durationMs > 0) currentDuration = durationMs
        requestWrite(force = false, position = positionMs)
    }

    /**
     * 关键事件（暂停/切换/退出）：立刻写，不等节流窗口。
     */
    fun flush(positionMs: Long = lastWrittenPos.get().coerceAtLeast(0)) {
        requestWrite(force = true, position = positionMs)
    }

    private fun requestWrite(force: Boolean, position: Long = lastWrittenPos.get()) {
        val uri = currentUri
        if (uri.isBlank() || position < 0) return

        val now = System.currentTimeMillis()
        val lastAt = lastWrittenAt.get()
        val lastPos = lastWrittenPos.get()

        if (!force) {
            if (now - lastAt < THROTTLE_MS) return
            if (lastPos >= 0 && kotlin.math.abs(position - lastPos) < MIN_DELTA_MS) return
        }

        lastWrittenAt.set(now)
        lastWrittenPos.set(position)

        val duration = currentDuration
        val speed = currentSpeed
        val media = currentMedia

        scope.launch {
            withContext(writeDispatcher) {
                runCatching {
                    repo.save(uri, position, duration, speed, media)
                }.onFailure {
                    Log.w(TAG, "save progress failed: ${it.message}")
                }
            }
        }
    }

    /** 同步落盘，用于 onDestroy 这类来不及等协程的场合 */
    private fun flushBlocking() {
        val uri = currentUri
        val pos = lastWrittenPos.get()
        if (uri.isBlank() || pos < 0) return
        runCatching {
            kotlinx.coroutines.runBlocking(writeDispatcher) {
                repo.save(uri, pos, currentDuration, currentSpeed, currentMedia)
            }
        }
    }

    /**
     * 需要"立刻落盘"时用这个，而不是直接 flushBlocking。
     *
     * runBlocking 在协程里是反模式，在**主线程**上更是灾难：Room 的写入
     * 要走 IO，主线程一旦被 runBlocking 卡住，轻则掉帧，重则 ANR ——
     * 而 onItemChanged 是从 ExoPlayer 的切歌回调里调用的，正好在主线程。
     * 所以：主线程只排异步写，非主线程（服务销毁等）才允许阻塞等结果。
     */
    private fun flushNowOrAsync() {
        val onMain = android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
        if (onMain) flush() else flushBlocking()
    }

    fun release() {
        flushNowOrAsync()
        currentUri = ""
        currentMedia = null
    }
}
