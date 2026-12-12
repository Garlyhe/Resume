package com.yourname.resume.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.yourname.resume.data.model.MediaItemEntity
import com.yourname.resume.data.model.ProgressEntity
import com.yourname.resume.data.repo.LibraryRepository
import com.yourname.resume.data.repo.ProgressRepository
import com.yourname.resume.data.repo.resumeGateMs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 播放控制器 —— UI 与 ExoPlayer 之间的唯一桥。
 *
 * 职责：
 * 1. 把 MediaItemEntity 队列喂给 ExoPlayer
 * 2. 每次切歌前先写盘上一个的进度，切完立刻恢复新一个的进度
 * 3. 对外暴露一个干净的 PlayerUiState
 * 4. 处理"播放结束自动下一集"
 */
@OptIn(UnstableApi::class)
class PlayerController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val libraryRepo: LibraryRepository,
    private val progressRepo: ProgressRepository,
) {
    private var session: MediaSession? = null
    private var player: Player? = null

    /** audioSessionId 只存在于 ExoPlayer 具体类上，Player 接口没有这个属性。 */
    private val exoPlayer: ExoPlayer?
        get() = player as? ExoPlayer

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<PlaybackEvent> = _events.asSharedFlow()

    private var writer: ProgressWriter? = null
    private var tickerJob: Job? = null
    private var sleepJob: Job? = null

    private var queue: List<MediaItemEntity> = emptyList()
    private var queueFolderId: Long = 0
    private var queueTitle: String = ""

    private val audioEffects = AudioEffects(context)

    /** 是否已经完成过一次"开机恢复"，避免重复自动播放 */
    var hasRestoredOnLaunch: Boolean = false
        private set

    fun bind(mediaSession: MediaSession) {
        session = mediaSession
        val bound = mediaSession.player
        player = bound
        writer = ProgressWriter(scope, progressRepo)
        attachListeners(bound)
        startTicker()
        // 朗读开口 → 播放器让路。
        // 这里只注册、不主动暂停：暂停会写进度、刷新通知，而"没人朗读"
        // 是绝大多数情况，不能为了极少数情况给常态路径加开销。
        AudioArbiter.onReaderStarted = readerStartedHandler
    }

    private val readerStartedHandler: () -> Unit = {
        scope.launch {
            runCatching { if (_state.value.isPlaying) pause() }
        }
    }

    fun unbind() {
        tickerJob?.cancel()
        sleepJob?.cancel()
        writer?.release()
        writer = null
        audioEffects.release()
        player = null
        session = null
        if (AudioArbiter.onReaderStarted === readerStartedHandler) {
            AudioArbiter.onReaderStarted = null
        }
        _state.value = PlayerUiState()
    }

    private fun attachListeners(p: Player) {
        p.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                runCatching {
                    _state.value = _state.value.copy(isPlaying = isPlaying)
                    if (!isPlaying) {
                        writer?.flush(p.currentPosition)
                    } else {
                        // 音频 / 视频 / 朗读只能有一路出声。
                        // 播放器一旦真的开始响，就让朗读闭口。
                        AudioArbiter.playerStarted()
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                runCatching {
                    val buffering = playbackState == Player.STATE_BUFFERING
                    _state.value = _state.value.copy(isBuffering = buffering)

                    if (playbackState == Player.STATE_ENDED) {
                        onTrackEnded()
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem != null) {
                    scope.launch { runCatching { syncCurrentItem(mediaItem) } }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                runCatching {
                    _state.value = _state.value.copy(
                        error = error.localizedMessage ?: "播放失败",
                        isBuffering = false,
                        isPlaying = false,
                    )
                    _events.tryEmit(PlaybackEvent.Error(error.localizedMessage ?: "播放失败"))
                }
            }

            override fun onVolumeChanged(volume: Float) {
                runCatching { _state.value = _state.value.copy(volume = volume) }
            }
        })
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val p = player ?: break
                if (p.isPlaying) {
                    pushProgress()
                }
                delay(500)
            }
        }
    }

    private fun pushProgress() {
        runCatching {
            val p = player ?: return
            /*
             * p.duration 为 0 时**只有在还是同一条曲目**才回退到
             * _state.durationMs。
             *
             * onTrackEnded() 是 seekTo(idx + 1) 切歌的，切完之后 ExoPlayer 要
             * 重新 prepare 才拿得到新曲目的时长；而 syncCurrentItem() 是在
             * onMediaItemTransition 里 launch 出去的异步任务。这中间 ticker
             * 完全可能先跑一次 pushProgress —— 那时 p.duration 是 0（或
             * C.TIME_UNSET），若无脑回退成上一首的时长并写进 state，
             * 新曲目一上来就顶着上一首的分母，进度条几乎满格且看不出还剩多少。
             */
            val curIdx = p.currentMediaItemIndex
            val sameItem = _state.value.currentItem?.uri == queue.getOrNull(curIdx)?.uri
            val dur = p.duration.let {
                if (it > 0) it else if (sameItem) _state.value.durationMs else 0L
            }
            val pos = p.currentPosition
            _state.value = _state.value.copy(
                positionMs = pos,
                durationMs = dur,
                bufferedMs = p.bufferedPosition,
            )
            writer?.onProgress(pos, dur)
        }
    }

    /**
     * 播放一整个队列。startIndex 从 0 开始。
     * 这就是"按序号排队播放"的入口。
     */
    fun playQueue(
        items: List<MediaItemEntity>,
        startIndex: Int,
        folderTitle: String,
        autoPlay: Boolean = true,
    ) {
        val p = player ?: return
        if (items.isEmpty()) return

        // 下标必须先收敛再全程复用。只给 setMediaItems 收敛是不够的：
        // 后面仍然拿原始 startIndex 去取 items[startIndex]，
        // 一旦调用方传进越界值就是 IndexOutOfBounds 直接闪退。
        val idx = startIndex.coerceIn(0, items.lastIndex)
        val target = items[idx]

        queue = items
        queueFolderId = target.folderId
        queueTitle = folderTitle

        writer?.flush(p.currentPosition)

        // 整段用 runCatching 包住：播放启动失败对用户应该是一句可读的提示，
        // 不是整个 App 消失。异常会写进 state.error，界面顶部有展示位。
        runCatching {
            val mediaItems = items.map { it.toMediaItem() }
            p.setMediaItems(mediaItems, idx, 0L)
            p.prepare()
        }.onFailure { e ->
            _state.value = _state.value.copy(
                error = e.message ?: "无法开始播放",
                isBuffering = false,
                isPlaying = false,
            )
            return
        }

        _state.value = _state.value.copy(
            queueSize = items.size,
            queueIndex = idx,
            queueTitle = folderTitle,
            hasNext = idx < items.lastIndex,
            hasPrev = idx > 0,
            isVideo = target.isVideo,
            error = null,
            // 归零：上一首的位置不能残留到新曲目上，否则圆环会先显示旧百分比。
            positionMs = 0L,
            /*
             * 时长也必须跟着归零。
             *
             * 只重置 positionMs 是不够的：durationMs 会留着上一首的值，
             * 而下面那段「续播才写 state」的分支只在 startAt > 0 时执行 ——
             * 也就是说**从头开始播的曲目永远拿不到自己的时长**，界面一直
             * 顶着上一首的分母，直到 ExoPlayer 进 READY 才被 pushProgress 纠正。
             * 中间这段时间（本地大文件要几百毫秒）用户看到的就是错的总时长。
             * 所以按本条自己的 durationMs 重置，扫描阶段为 0 就先显示 0。
             */
            durationMs = target.durationMs.coerceAtLeast(0L),
        )

        if (autoPlay) runCatching { p.playWhenReady = true }

        scope.launch {
            runCatching {
                val progress = progressRepo.find(target.uri)
                val startAt = ProgressRestorer.restorePosition(progress, target.durationMs)
                if (startAt > 0) {
                    p.seekTo(idx, startAt)
                    /*
                     * 立刻把位置写进 state。
                     * 只 seek 不写 state 的话，_state.positionMs 只由 pushProgress() 更新，
                     * pushProgress() 又被 ticker 的 500ms 间隔调用 —— 于是"点的一瞬间圆环显示 0%"，
                     * 半秒后才跳回真实值。用户看到的就是一次假归零。
                     */
                    /*
                     * 这里**不能**回退到 _state.durationMs。
                     *
                     * 若写成 `target.durationMs.takeIf { it > 0 } ?: _state.durationMs`，
                     * 而 target.durationMs 在扫描阶段恒为 0（SafScanner 不解析时长），
                     * 新曲目刚一进来就继承了**上一首**的时长，进度条几乎满格
                     * 且看不出还能剩多少 —— 因为分母还是上一首的。
                     *
                     * 所以只认本条自己的 durationMs；为 0 就先显示 0，
                     * 等 ExoPlayer 进 READY（syncCurrentItem / pushProgress）再填真值。
                     */
                    _state.value = _state.value.copy(
                        positionMs = startAt,
                        durationMs = target.durationMs.coerceAtLeast(0L),
                    )
                    _events.tryEmit(PlaybackEvent.Resumed(startAt))
                }
            }
        }
    }

    /**
     * 冷启动续播：取最近一条未完成记录，自动排队并跳到位。
     * 这是"打开即接着上次"的核心实现。
     */
    suspend fun restoreLastSession(): Boolean {
        if (hasRestoredOnLaunch) return false
        hasRestoredOnLaunch = true

        val recent = progressRepo.findLatestOnce() ?: return false
        if (recent.completed) return false
        // 门槛与 ProgressRepository.save 保持一致，否则"存下来了却恢复不了"。
        if (recent.positionMs < resumeGateMs(recent.durationMs)) return false

        val item = libraryRepo.findItemByUri(recent.mediaUri)
            ?: libraryRepo.findItem(recent.mediaId)
            ?: return false

        val siblings = libraryRepo.listItems(item.folderId)
        if (siblings.isEmpty()) return false

        val folder = libraryRepo.findFolder(item.folderId)
        val idx = siblings.indexOfFirst { it.id == item.id }.coerceAtLeast(0)

        playQueue(
            items = siblings,
            startIndex = idx,
            folderTitle = folder?.displayName.orEmpty(),
            autoPlay = false, // 冷启动不自动出声，等用户点一下
        )

        val p = player ?: return false
        p.seekTo(idx, recent.positionMs)
        _state.value = _state.value.copy(positionMs = recent.positionMs)
        return true
    }

    private suspend fun syncCurrentItem(mediaItem: MediaItem) {
        val uri = mediaItem.localConfiguration?.uri?.toString() ?: return
        val entity = libraryRepo.findItemByUri(uri)
        val p = player ?: return

        val dur = p.duration.takeIf { it > 0 } ?: entity?.durationMs ?: 0L
        writer?.onItemChanged(entity, dur)
        exoPlayer?.let { audioEffects.attach(it.audioSessionId) }

        val idx = p.currentMediaItemIndex
        _state.value = _state.value.copy(
            currentItem = entity,
            durationMs = dur,
            isVideo = entity?.isVideo ?: false,
            queueIndex = idx,
            hasNext = idx < queue.lastIndex,
            hasPrev = idx > 0,
            queueTitle = queueTitle.ifEmpty { "播放队列" },
        )

        /*
         * 这里**故意**不恢复该条自己的历史进度。
         *
         * 断点续播只发生在「主动开始播这个队列」的那一刻 —— 那一步在
         * playQueue() 里已经显式 seek 过了。而切歌（下一集/上一集/自动
         * 连播）是用户想听**这一条**，此时若再按 progressRepo 里的旧位置
         * seek，就会出现「点了下一集，却从这首唱到一半的地方开始」，听感
         * 上像是切歌错乱。行业里所有播放器切歌也是从头起。
         *
         * 所以本函数只负责同步 UI 状态，不碰播放位置。
         */
    }

    private fun onTrackEnded() {
        val p = player ?: return
        val idx = p.currentMediaItemIndex
        scope.launch {
            val uri = queue.getOrNull(idx)?.uri
            if (uri != null) {
                progressRepo.markCompleted(uri, p.duration.coerceAtLeast(0))
            }
            if (idx < queue.lastIndex) {
                p.seekTo(idx + 1, 0L)
                p.playWhenReady = true
            } else {
                _state.value = _state.value.copy(isPlaying = false)
                _events.tryEmit(PlaybackEvent.QueueEnded)
            }
        }
    }

    // ── 播放控制 ──────────────────────────────────────────

    fun togglePlayPause() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
            writer?.flush(p.currentPosition)
        } else {
            p.play()
        }
    }

    fun play() { player?.play() }

    fun pause() {
        val p = player ?: return
        p.pause()
        writer?.flush(p.currentPosition)
    }

    fun seekTo(positionMs: Long) {
        val p = player ?: return
        p.seekTo(positionMs.coerceAtLeast(0))
        _state.value = _state.value.copy(positionMs = positionMs)
        writer?.onProgress(positionMs, _state.value.durationMs)
    }

    fun seekBy(deltaMs: Long) {
        val p = player ?: return
        seekTo((p.currentPosition + deltaMs).coerceAtLeast(0))
    }

    fun next() {
        val p = player ?: return
        writer?.flush(p.currentPosition)
        if (p.currentMediaItemIndex < queue.lastIndex) {
            p.seekToNextMediaItem()
            p.playWhenReady = true
        }
    }

    fun previous() {
        val p = player ?: return
        writer?.flush(p.currentPosition)
        // 播放超过 3 秒，上一集键先回到本集开头（行业惯例）
        if (p.currentPosition > 3_000L) {
            seekTo(0)
            return
        }
        if (p.currentMediaItemIndex > 0) {
            p.seekToPreviousMediaItem()
            p.playWhenReady = true
        }
    }

    fun playItemInQueue(index: Int) {
        val p = player ?: return
        if (index in queue.indices) {
            writer?.flush(p.currentPosition)
            p.seekTo(index, 0L)
            p.playWhenReady = true
        }
    }

    fun setSpeed(speed: Float) {
        val p = player ?: return
        p.setPlaybackSpeed(speed.coerceIn(0.5f, 2.5f))
        _state.value = _state.value.copy(speed = speed)
        writer?.onSpeedChanged(speed)
    }

    fun setVolume(v: Float) {
        player?.volume = v.coerceIn(0f, 1f)
    }

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _state.value = _state.value.copy(sleepTimerRemainingSec = null, sleepTimerMinutes = 0)
            return
        }
        _state.value = _state.value.copy(sleepTimerMinutes = minutes)
        sleepJob = scope.launch {
            var left = minutes * 60L
            _state.value = _state.value.copy(sleepTimerRemainingSec = left)
            while (left > 0 && isActive) {
                delay(1000)
                left--
                _state.value = _state.value.copy(sleepTimerRemainingSec = left)
            }
            if (left <= 0) {
                pause()
                _state.value = _state.value.copy(sleepTimerRemainingSec = null, sleepTimerMinutes = 0)
                _events.tryEmit(PlaybackEvent.SleepTimerFired)
            }
        }
    }

    fun applyAudioPreset(index: Int) {
        audioEffects.applyPreset(index)
        _state.value = _state.value.copy(audioPresetIndex = index)
    }

    fun setAudioGain(mb: Int) {
        audioEffects.setGainMb(mb)
        _state.value = _state.value.copy(audioGainMb = mb.coerceIn(0, 1500))
    }

    /** 0=关 1=单曲 2=队列。对应 ExoPlayer 的 REPEAT_MODE_OFF / ONE / ALL。 */
    fun setRepeatMode(mode: Int) {
        val m = mode.coerceIn(0, 2)
        player?.repeatMode = when (m) {
            1 -> Player.REPEAT_MODE_ONE
            2 -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        _state.value = _state.value.copy(repeatMode = m)
    }

    fun currentQueue(): List<MediaItemEntity> = queue

    /**
     * 给 Compose 的 AndroidView 用的 Player 句柄。
     * 单独开一个方法而不是把 player 字段暴露成 public，
     * 是为了让"UI 只能读、不能替换 player"这个约束保持在类型层面。
     */
    fun exoPlayerForView(): ExoPlayer? = exoPlayer

    private fun MediaItemEntity.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setUri(Uri.parse(uri))
            .setMediaId(id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(displayName)
                    .setAlbumTitle(queueTitle)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

    companion object {
        const val TAG = "PlayerController"
    }
}

sealed interface PlaybackEvent {
    data class Resumed(val positionMs: Long) : PlaybackEvent
    data class Error(val message: String) : PlaybackEvent
    data object QueueEnded : PlaybackEvent
    data object SleepTimerFired : PlaybackEvent
}
